package ru.learn.interview;

import org.junit.jupiter.api.Test;
import ru.learn.leet.code.easy.BinaryTreeInorderTraversal;
import ru.learn.leet.code.easy.BinaryTreePostorderTraversal;
import ru.learn.leet.code.easy.BinaryTreePreorderTraversalRecursive;
import ru.learn.leet.code.easy.MaximumDepthBinaryTree;
import ru.learn.leet.code.easy.MinimumDepthBinaryTree;
import ru.learn.leet.code.util.TreeNode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Рабочие контрольные примеры. Не исправляют намеренно незавершённые упражнения Learn. */
class AlgorithmInterviewLabTest {
    private record Frame(TreeNode node, int depth) {}
    private record Bounds(TreeNode node, long lower, long upper) {}

    @Test
    void asymmetricTreeHasThreeDifferentDepthFirstOrders() {
        var root = new TreeNode(8,
                new TreeNode(3, new TreeNode(1), new TreeNode(6)),
                new TreeNode(10, null, new TreeNode(14)));

        assertEquals(List.of(8, 3, 1, 6, 10, 14),
                BinaryTreePreorderTraversalRecursive.preorderTraversal(root));
        assertEquals(List.of(1, 3, 6, 8, 10, 14),
                BinaryTreeInorderTraversal.inorderTraversal(root));
        assertEquals(List.of(1, 6, 3, 14, 10, 8),
                new BinaryTreePostorderTraversal().postorderTraversal(root));
        assertEquals(3, MaximumDepthBinaryTree.maxDepth(root));
        assertEquals(3, new MinimumDepthBinaryTree().minDepth(root));
    }

    @Test
    void missingChildIsNotALeafAndEmptyTreeHasDepthZero() {
        var min = new MinimumDepthBinaryTree();
        assertEquals(0, MaximumDepthBinaryTree.maxDepth(null));
        assertEquals(0, min.minDepth(null));
        assertEquals(List.of(), BinaryTreeInorderTraversal.inorderTraversal(null));

        var chain = new TreeNode(8, null, new TreeNode(10, new TreeNode(9), null));
        assertEquals(3, min.minDepth(chain));
        assertEquals(3, MaximumDepthBinaryTree.maxDepth(chain));

        var uneven = new TreeNode(8, new TreeNode(1), chain);
        assertEquals(2, min.minDepth(uneven));
        assertEquals(4, MaximumDepthBinaryTree.maxDepth(uneven));
    }

    @Test
    void recursiveDepthMatchesQueueModelForAllBinaryShapesThroughFiveNodes() {
        int cases = 0;
        var min = new MinimumDepthBinaryTree();
        for (int nodes = 0; nodes <= 5; nodes++) {
            for (TreeNode root : shapes(nodes)) {
                assertEquals(depthByQueue(root, true), min.minDepth(root), "min; nodes=" + nodes);
                assertEquals(depthByQueue(root, false), MaximumDepthBinaryTree.maxDepth(root),
                        "max; nodes=" + nodes);
                assertEquals(nodes, BinaryTreeInorderTraversal.inorderTraversal(root).size());
                cases++;
            }
        }
        assertEquals(65, cases);
    }

    @Test
    void inheritedBstBoundsCatchGrandchildAndAllowExtremeIntValues() {
        var wrongAncestor = new TreeNode(8,
                new TreeNode(3, null, new TreeNode(9)), new TreeNode(10));
        var duplicate = new TreeNode(8, new TreeNode(8), null);
        var extremeKeys = new TreeNode(0, new TreeNode(Integer.MIN_VALUE),
                new TreeNode(Integer.MAX_VALUE));

        assertFalse(isStrictBst(wrongAncestor));
        assertFalse(isStrictBst(duplicate));
        assertTrue(isStrictBst(extremeKeys));
        assertTrue(isStrictBst(null));
    }

    @Test
    void deepValidTreeCanBeProcessedWithoutUsingCallStackAsStorage() {
        int nodes = 25_000;
        TreeNode root = null;
        for (int key = nodes - 1; key >= 0; key--) {
            root = new TreeNode(key, null, root);
        }
        assertEquals(nodes, depthByQueue(root, true));
        assertEquals(nodes, depthByQueue(root, false));
        assertTrue(isStrictBst(root));
        // Не утверждаем, на какой глубине упадёт рекурсия: это зависит от JVM и -Xss.
    }

    private static List<TreeNode> shapes(int nodes) {
        List<TreeNode> result = new ArrayList<>();
        if (nodes == 0) {
            result.add(null);
            return result;
        }
        for (int left = 0; left < nodes; left++) {
            for (TreeNode l : shapes(left)) {
                for (TreeNode r : shapes(nodes - left - 1)) {
                    result.add(new TreeNode(1, l, r));
                }
            }
        }
        return result;
    }

    private static int depthByQueue(TreeNode root, boolean firstLeaf) {
        if (root == null) return 0;
        var queue = new ArrayDeque<Frame>();
        queue.addLast(new Frame(root, 1));
        int max = 0;
        while (!queue.isEmpty()) {
            var current = queue.removeFirst();
            var node = current.node();
            if (firstLeaf && node.left == null && node.right == null) return current.depth();
            max = Math.max(max, current.depth());
            if (node.left != null) queue.addLast(new Frame(node.left, current.depth() + 1));
            if (node.right != null) queue.addLast(new Frame(node.right, current.depth() + 1));
        }
        return max;
    }

    private static boolean isStrictBst(TreeNode root) {
        if (root == null) return true;
        var stack = new ArrayDeque<Bounds>();
        stack.push(new Bounds(root, Long.MIN_VALUE, Long.MAX_VALUE));
        while (!stack.isEmpty()) {
            var next = stack.pop();
            var node = next.node();
            if (node.val <= next.lower() || node.val >= next.upper()) return false;
            if (node.right != null) stack.push(new Bounds(node.right, node.val, next.upper()));
            if (node.left != null) stack.push(new Bounds(node.left, next.lower(), node.val));
        }
        return true;
    }
}
