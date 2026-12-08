# Базы данных, кеши и хранилища

[Все конспекты](../README.md) · [Практикумы](../../labs/README.md) · [Вопросы и задачи](../../interview/data/README.md)

## Хранилища и кеши

| Раздел | Что внутри |
| --- | --- |
| [PostgreSQL](postgresql/README.md) | SQL и схема, индексы, транзакции, диагностика, миграции и восстановление |
| [Redis](redis/README.md) | Ключи и TTL, структуры данных, Sentinel, Cluster, Streams и [сбои кеширования](redis/cache-failures.md) |
| [MongoDB](mongodb/README.md) | Документы, индексы, транзакции, репликация и Change Streams |
| [ClickHouse](clickhouse/README.md) | Аналитика версий, удаление и повтор события |
| [Elasticsearch](elasticsearch/README.md) | Релевантность, свежесть, пагинация и переиндексация |
| [Data Lake](data-lake/README.md) | Parquet, снимки, Iceberg, поздние события и отчёты |
| [Проектирование хранилищ](storage-design/README.md) | Выбор хранилища, [пересчёт витрин](storage-design/derived-views.md) и [сверка платежей](storage-design/payment-reconciliation.md) |

У Redis, MongoDB и Data Lake есть гайды для первого запуска. [Redis](redis/README.md#гайд-для-начинающих) · [MongoDB](mongodb/README.md#гайд-для-начинающих) · [Data Lake](data-lake/README.md#гайд-для-начинающих)

## Маршрут Tech Lead

Сначала проверь денежный инвариант при конкурентной записи. Затем разбери замедление запроса, спланируй совместимый релиз схемы и проверь восстановление данных и витрин.

| Контрольный кейс | Что показать прежде чем идти дальше |
| --- | --- |
| [Два возврата одного платежа](postgresql/transactions.md#сериализовать-возвраты-по-строке-владельцу) | Какое правило защищено, кто все писатели и как повтор не создаёт вторую проводку |
| [Новый статус при rolling update](postgresql/schema-migrations.md#сценарий-с-новой-колонкой) | Матрицу совместимости, критерий перехода и последнюю версию, на которую ещё можно откатиться |
| [База без кеша](redis/cache-failures.md#практика-бюджет-холодного-пути) | Общий предел fallback, наблюдаемые метрики и контракт при устаревании |
| [Возврат неизвестен после тайм-аута](storage-design/payment-reconciliation.md) | Полноту среза, проверку обеих сторон и исправление без второго денежного эффекта |
| [Пересборка отчёта](storage-design/derived-views.md#backfill-и-проверка-результата) | Позицию входа, проверку полноты, способ переключения и обратный маршрут |

**Практика:** [PostgreSQL](postgresql/README.md#практика-и-собеседования) · [Redis](../../../src/main/java/ru/learn/redis/README.md) · [MongoDB](../../../src/main/java/ru/learn/mongo/README.md) · [Data Lake](../../../src/main/java/ru/learn/datalake/README.md)

Для [проблемы N+1 и планов загрузки](../spring/persistence/README.md) смотри раздел Spring. Для [CAP, репликации и шардирования](../architecture/distributed-data/README.md) — архитектуру.
