# Базы данных, кеши и хранилища

[Все конспекты](../README.md)

**Маршрут Tech Lead:** сначала защити денежный инвариант и разбери конкурентную запись, затем отличи очередь блокировок от дорогого плана. После этого спланируй совместимый релиз схемы, разыграй потерю primary и пересчёт витрины. Результат каждого блока — проверка и решение с обозначенным компромиссом, а не список терминов.

| Контрольный кейс | Что показать прежде чем идти дальше |
| --- | --- |
| [Два возврата одного платежа](postgresql/transactions.md#сериализовать-возвраты-по-строке-владельцу) | Какое правило защищено, кто все писатели и как повтор не создаёт вторую проводку |
| [Новый статус при rolling update](postgresql/schema-migrations.md#сценарий-с-новой-колонкой) | Матрицу совместимости, критерий перехода и последнюю версию, на которую ещё можно откатиться |
| [База без кеша](cache-failures.md#практика-бюджет-холодного-пути) | Общий предел fallback, наблюдаемые метрики и контракт при устаревании |
| [Возврат неизвестен после тайм-аута](reconciliation.md) | Полноту среза, проверку обеих сторон и исправление без второго денежного эффекта |
| [Пересборка отчёта](derived-views.md#backfill-и-проверка-результата) | Позицию входа, проверку полноты, способ переключения и обратный маршрут |

| Тема | Где читать |
| --- | --- |
| JOIN, NULL, оконные функции, ключи, ограничения и нормализация | [SQL и схема](postgresql/sql-and-schema.md) |
| Зерно результата, интервалы из событий, LATERAL и рекурсивный CTE | [SQL для истории и отчётности](postgresql/query-patterns.md) |
| Составные индексы, плохая оценка строк, EXPLAIN и безопасный rollout | [Индексы и планы](postgresql/performance.md) |
| Секции, pruning, BRIN, HOT и операции хранения истории | [Большие таблицы PostgreSQL](postgresql/large-tables.md) |
| Возраст XID и MultiXact, freeze и диагностика VACUUM | [Почему стареет холодный архив](postgresql/xid-freeze.md) |
| Изоляция данных, политика RLS и контекст в JDBC-пуле | [Одна сессия, разные арендаторы](postgresql/rls-and-jdbc-pooling.md) |
| ACID, MVCC, уровни изоляции, блокировки, write skew | [Транзакции PostgreSQL](postgresql/transactions.md) |
| JDBC-пул, lock waits, pg_stat_statements и диагностика планов | [Диагностика PostgreSQL](postgresql/diagnostics.md) |
| PgBouncer, режимы pooling, очереди и бюджет соединений на релиз и отказ | [Пулы соединений](postgresql/connection-pooling.md) · [Локальная лабораторная](../../labs/database-wait-layers.md) |
| Дедлайны, driver cancel, rollback и повторное получение JDBC | [Отмена SQL](postgresql/query-cancellation.md) |
| Expand/migrate/contract, backfill, DDL-блокировки и ограничения | [Миграции схемы](postgresql/schema-migrations.md) |
| WAL, LSN, репликация, failover, резервные копии и PITR | [Реплики и восстановление PostgreSQL](postgresql/recovery.md) |
| Кеш цен, TTL, счётчики, Sentinel, Cluster и Streams | [Redis для начинающих](redis-and-caching.md#гайд-для-начинающих) · [Конспект](redis-and-caching.md#содержание) |
| Холодный кеш, single flight, L1/L2, слоты и восстановление pending | [Кеши при сбое](cache-failures.md) |
| Документы, индексы, транзакции, репликация и Change Streams | [MongoDB для начинающих](mongodb.md#гайд-для-начинающих) · [Конспект](mongodb.md#на-интервью) |
| От событий до отчёта, Parquet, снимки, Iceberg и поздние данные | [Data Lake для начинающих](data-lake.md#гайд-для-начинающих) · [Конспект](data-lake.md#на-интервью) |
| SQL, NoSQL, OLTP и OLAP: что подходит под запросы и гарантии | [Выбор хранилища](storage-selection.md) |
| Аналитика версий, удаление и повтор события | [ClickHouse](clickhouse.md) |
| Релевантность, свежесть, пагинация и переиндексация | [Elasticsearch](elasticsearch.md) |
| Версии производных документов, снимки Iceberg и пересчёт витрин | [От событий к MongoDB и Iceberg](derived-views.md) |

**Практика:** [две сессии PostgreSQL](../../labs/spring-postgres-outbox.md#postgresql-потерянное-обновление) · [диагностика блокировки в трёх сессиях](../../labs/postgresql/lock-triage.md) · [репликация и восстановление PostgreSQL](../../labs/postgresql/README.md) · [Redis](../../../src/main/java/ru/learn/redis/README.md) · [MongoDB](../../../src/main/java/ru/learn/mongo/README.md) · [Data Lake](../../../src/main/java/ru/learn/datalake/README.md)

**Собеседование:** [SQL и PostgreSQL](../../interview/base/sql.md) · [MongoDB и Data Lake](../../interview/base/data.md) · [Redis, MongoDB и Data Lake](../../interview/advanced/storage.md)

Для [проблемы N+1 и планов загрузки](../spring/jpa.md) смотри раздел Spring. Для [CAP, репликации и шардирования](../architecture/distributed-data.md) — архитектуру.
