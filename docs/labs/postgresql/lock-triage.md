# Практикум: почему запрос к PostgreSQL ждёт

[Теория](../../theory/data/postgresql/diagnostics.md) · [Уровни изоляции](../../theory/data/postgresql/transactions.md) · [Все лабораторные](../README.md)

**Время:** 20–30 минут. **Цель:** по данным PostgreSQL найти кто, кого и почему блокирует, а затем показать, что после завершения транзакции очередь исчезла.

*Сценарий.* В одном сервисе транзакция обновила заказ и задержалась перед commit. Во втором сервисе обновление того же заказа зависло. Есть подозрение на PostgreSQL и предложение увеличить пул HikariCP. Проверь гипотезу на учебном стенде.

## 1. Запусти изолированный стенд

Нужны работающие Docker и Docker Compose. Выполняй команды из корня Learn. Отдельное имя Compose-проекта создаёт отдельные ресурсы; не используй уже занятое имя.

```powershell
docker compose -p learn-lock-triage -f docs/labs/postgresql/compose.yaml up -d --wait primary
```

Открой три окна PowerShell в корне проекта. В каждом запусти:

```powershell
docker compose -p learn-lock-triage -f docs/labs/postgresql/compose.yaml exec primary psql -X -U learn -d learn
```

## 2. Создай очередь

**Окно A, владелец блокировки:**

```sql
SET application_name = 'lab-holder';
CREATE TABLE IF NOT EXISTS lab_lock_orders (id integer PRIMARY KEY, amount integer NOT NULL);
INSERT INTO lab_lock_orders VALUES (1, 100)
ON CONFLICT (id) DO UPDATE SET amount = EXCLUDED.amount;

BEGIN;
UPDATE lab_lock_orders SET amount = amount + 10 WHERE id = 1;
-- Не делай COMMIT. Оставь приглашение psql открытым.
```

**Окно B, ждущий клиент:**

```sql
SET application_name = 'lab-waiter';
SET lock_timeout = '0';
SET statement_timeout = '5min';
UPDATE lab_lock_orders SET amount = amount + 1 WHERE id = 1 RETURNING amount;
```

B не возвращает результат. *Что должно произойти в A, чтобы B продолжил работу?* Предскажи ответ перед проверкой.

## 3. Найди причину

**Окно C, диагностика:**

```sql
SELECT pid, application_name, state, wait_event_type, wait_event,
       clock_timestamp() - xact_start AS xact_age,
       pg_blocking_pids(pid) AS blocked_by
FROM pg_stat_activity
WHERE datname = current_database()
  AND application_name IN ('lab-holder', 'lab-waiter')
ORDER BY application_name;

SELECT amount FROM lab_lock_orders WHERE id = 1;
```

Запиши PID обеих сессий, `state`, `wait_event_type` и `blocked_by`. Объясни, почему обычное чтение вернуло `100`, хотя UPDATE ждёт, а A уже выполнила UPDATE.

## 4. Проверь гипотезу

В окне A выполни `COMMIT;`. B должна вернуть `111`. Снова запусти диагностику: у B больше нет блокировщика, а чтение в C теперь возвращает `111`. Если упражнение затянулось и тайм-аут в B сработал, повтори её UPDATE после освобождения блокировки и отличи этот новый запрос от прежнего.

<details>
<summary>Ожидаемая картина и ответ на собеседовании</summary>

A находится в `idle in transaction`, B в `active` с `wait_event_type = Lock`; PID A указан у B в `blocked_by`. SELECT в C получает последнюю подтверждённую версию по MVCC. После commit первая надбавка в 10 становится видна, и UPDATE в B добавляет ещё 1.

***Увеличение пула не освободит блокировку.*** Оно пустит больше запросов к занятой строке. Стоит сократить время владения блокировкой: например, убрать медленный сетевой вызов из транзакции, если это допустимо с точки зрения бизнес-гарантий.

</details>

**Усложнение:** повтори шаг 2, но в B перед UPDATE задай `SET lock_timeout = '2s';`. Как отличить ошибку ожидания блокировки от тайм-аута получения соединения? Почему после ошибки явная транзакция и одиночный SQL в autocommit потребуют разных действий?

Закрой три сеанса командой `\q`. Учебный проект можно остановить, сохранив его том для следующего запуска:

```powershell
docker compose -p learn-lock-triage -f docs/labs/postgresql/compose.yaml stop primary
```
