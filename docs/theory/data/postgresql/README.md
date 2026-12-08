# PostgreSQL

[Базы данных и кеши](../README.md) · [Все конспекты](../../README.md)

## Запросы, схема и крупные таблицы

| Тема | Где читать |
| --- | --- |
| JOIN, NULL, оконные функции, ключи, ограничения и нормализация | [SQL и схема](sql-and-schema.md) |
| Зерно результата, интервалы из событий, LATERAL и рекурсивный CTE | [SQL для истории и отчётности](query-patterns.md) |
| Составные индексы, оценка строк и EXPLAIN | [Индексы и планы запросов](indexes-and-query-plans.md) |
| Секции, pruning, BRIN и HOT | [Большие таблицы](large-tables.md) |

## Транзакции и работа из Java

| Тема | Где читать |
| --- | --- |
| ACID, MVCC, уровни изоляции, блокировки и write skew | [Транзакции PostgreSQL](transactions.md) |
| Пул JDBC, ожидание блокировки, pg_stat_statements и поиск дорогого запроса | [Диагностика PostgreSQL](diagnostics.md) |
| Hikari, PgBouncer и бюджет соединений при выкатке и отказе | [Пулы соединений](connection-pooling.md) |
| Дедлайны, отмена через драйвер, rollback и возврат соединения | [Отмена SQL](query-cancellation.md) |
| Row-Level Security, контекст арендатора и повторное использование соединения | [RLS и JDBC-пул](rls-and-jdbc-pooling.md) |

## Изменения и восстановление

| Тема | Где читать |
| --- | --- |
| Expand/migrate/contract, backfill и DDL-блокировки | [Миграции схемы](schema-migrations.md) |
| Возраст XID и MultiXact, freeze и диагностика VACUUM | [Возраст транзакций и freeze](xid-freeze.md) |
| WAL, LSN, репликация, failover, резервные копии и PITR | [Репликация и восстановление](recovery.md) |

## Практика и собеседования

- [Конкурентное обновление в двух сессиях](../../../labs/spring-and-postgresql/README.md#postgresql-потерянное-обновление) и [поиск блокировщика в трёх сессиях](../../../labs/postgresql/lock-triage.md).
- [Ожидание JDBC и блокировки на H2](../../../labs/postgresql/connection-and-lock-waits.md) и [стенд PostgreSQL с репликацией и восстановлением](../../../labs/postgresql/README.md).
- [Базовые вопросы по SQL](../../../interview/data/sql-basics.md) и [продвинутые задачи по PostgreSQL](../../../interview/data/postgresql.md).
