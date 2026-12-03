package ru.learn.interview;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An in-memory model, not an authorization service or a distributed fencing implementation.
 * Each method is one atomic transition in this single-threaded exercise.
 */
class DeletionAfterRestoreLabTest {

    private static final Key A = new Key("A", "42");
    private static final Key B = new Key("B", "42");
    private static final Item OLD_A = new Item(2, "A: old restricted document");
    private static final Item LIVE_B = new Item(4, "B: still allowed");
    private static final Item NEW_B = new Item(5, "B: updated");
    private static final Map<Key, Item> OLD_BACKUP = Map.of(A, OLD_A, B, LIVE_B);

    @Test
    void restoreIsIsolatedUntilRevocationIsReconfirmedAndTheAllowedTenantSurvives() {
        var policy = new PolicyAuthority(previousPolicy());
        var directory = new Projection(policy, OLD_BACKUP);
        assertEquals(Optional.of(OLD_A), directory.directRead(A));

        directory.isolateForRestore(2, 20);
        assertTrue(directory.stageSnapshot(2, OLD_BACKUP));
        assertEquals(Optional.empty(), directory.directRead(A));
        assertEquals(Optional.empty(), directory.directRead(B));
        assertFalse(directory.activate(2)); // Only an older policy cut is visible.

        policy.publish(revokedPolicy());
        assertTrue(directory.activate(2));
        assertEquals(Optional.empty(), directory.directRead(A));
        assertEquals(Set.of(), directory.list("A"));
        assertEquals(Optional.of(LIVE_B), directory.directRead(B));
        assertEquals(Set.of(B), directory.list("B"));
    }

    @Test
    void oldGenerationCannotWriteEvenAnAllowedItemAndReplayCannotResurrectARevocation() {
        var policy = new PolicyAuthority(revokedPolicy());
        var directory = new Projection(policy, OLD_BACKUP);
        directory.isolateForRestore(2, 20);
        assertTrue(directory.stageSnapshot(2, OLD_BACKUP));
        assertTrue(directory.activate(2));

        assertFalse(directory.replay(1, B, NEW_B)); // Allowed item, denied writer generation.
        assertEquals(Optional.of(LIVE_B), directory.directRead(B));
        assertFalse(directory.replay(2, A, OLD_A)); // Current writer, denied item.
        assertFalse(directory.replay(2, A, new Item(4, "different payload")));
        assertFalse(directory.replay(2, new Key("A", "unrecognized"), OLD_A));
        assertEquals(Optional.empty(), directory.directRead(A));
        assertEquals(Set.of(), directory.list("A"));

        assertTrue(directory.replay(2, B, NEW_B));
        assertFalse(directory.replay(2, B, NEW_B)); // Same-version replay has no second effect.
        assertEquals(Optional.of(NEW_B), directory.directRead(B));
    }

    @Test
    void lossOfAuthorityNeverTurnsTheRestoredProjectionIntoAnAuthorizationFallback() {
        var policy = new PolicyAuthority(revokedPolicy());
        var directory = new Projection(policy, OLD_BACKUP);
        directory.isolateForRestore(2, 20);
        assertTrue(directory.stageSnapshot(2, OLD_BACKUP));
        policy.disconnect();
        assertFalse(directory.activate(2));
        assertFalse(directory.replay(2, B, NEW_B));
        assertEquals(Optional.empty(), directory.directRead(B));

        policy.publish(revokedPolicy());
        assertTrue(directory.activate(2));
        assertEquals(Optional.of(LIVE_B), directory.directRead(B));

        policy.publish(new PolicyCut(21, Map.of(A, false, B, false))); // Another revoke after cutover.
        assertEquals(Optional.empty(), directory.directRead(B));
        assertEquals(Set.of(), directory.list("B"));
        policy.disconnect();
        assertEquals(Optional.empty(), directory.directRead(B));

        policy.publish(revokedPolicy()); // Reconnect only sees the older cut, not the latest revoke.
        assertEquals(Optional.empty(), directory.directRead(B));
        assertFalse(directory.replay(2, B, NEW_B));
    }

    private static PolicyCut previousPolicy() {
        return new PolicyCut(19, Map.of(A, true, B, true));
    }

    private static PolicyCut revokedPolicy() {
        return new PolicyCut(20, Map.of(A, false, B, true));
    }

    private record Key(String tenant, String id) {
        // The educational scenario never reuses IDs; production may also need an incarnation.
    }

    private record Item(long version, String document) {
    }

    private record PolicyCut(long position, Map<Key, Boolean> decisions) {
        boolean allows(Key key) {
            return Boolean.TRUE.equals(decisions.get(key)); // Unknown is not authorization.
        }
    }

    private static final class PolicyAuthority {
        private PolicyCut current;

        PolicyAuthority(PolicyCut initial) {
            publish(initial);
        }

        Optional<PolicyCut> current() {
            return Optional.ofNullable(current);
        }

        void publish(PolicyCut cut) {
            current = cut;
        }

        void disconnect() {
            current = null;
        }
    }

    private static final class Projection {
        private final PolicyAuthority authority;
        private final Map<Key, Item> rows = new HashMap<>();
        private long generation = 1;
        private long minimumPolicyPosition;
        private boolean open = true;

        Projection(PolicyAuthority authority, Map<Key, Item> initialRows) {
            this.authority = authority;
            rows.putAll(initialRows);
        }

        void isolateForRestore(long newGeneration, long expectedPolicyPosition) {
            if (newGeneration <= generation) {
                throw new IllegalArgumentException("Restore generation must increase");
            }
            generation = newGeneration;
            minimumPolicyPosition = Math.max(minimumPolicyPosition, expectedPolicyPosition);
            open = false;
            rows.clear();
        }

        boolean stageSnapshot(long writerGeneration, Map<Key, Item> snapshot) {
            if (open || writerGeneration != generation) {
                return false;
            }
            snapshot.forEach(this::applyIfNewer);
            return true;
        }

        boolean activate(long candidateGeneration) {
            if (open || candidateGeneration != generation) {
                return false;
            }
            Optional<PolicyCut> checked = currentPolicy();
            if (checked.isEmpty()) {
                return false;
            }
            rows.keySet().removeIf(key -> !checked.orElseThrow().allows(key));
            open = true;
            return true;
        }

        boolean replay(long writerGeneration, Key key, Item item) {
            if (writerGeneration != generation
                    || currentPolicy().filter(policy -> policy.allows(key)).isEmpty()) {
                return false;
            }
            return applyIfNewer(key, item);
        }

        Optional<Item> directRead(Key key) {
            if (!open || currentPolicy().filter(policy -> policy.allows(key)).isEmpty()) {
                return Optional.empty();
            }
            return Optional.ofNullable(rows.get(key));
        }

        Set<Key> list(String tenant) {
            if (!open) {
                return Set.of();
            }
            return currentPolicy()
                    .map(policy -> rows.keySet().stream()
                            .filter(key -> key.tenant().equals(tenant) && policy.allows(key))
                            .collect(Collectors.toUnmodifiableSet()))
                    .orElseGet(Set::of);
        }

        private Optional<PolicyCut> currentPolicy() {
            Optional<PolicyCut> checked = authority.current()
                    .filter(cut -> cut.position() >= minimumPolicyPosition);
            checked.ifPresent(cut -> minimumPolicyPosition = cut.position());
            return checked;
        }

        private boolean applyIfNewer(Key key, Item item) {
            Item previous = rows.get(key);
            if (previous != null && previous.version() >= item.version()) {
                return false;
            }
            rows.put(key, item);
            return true;
        }
    }
}
