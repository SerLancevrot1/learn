# Лабораторные и практикумы

В лабораторных можно проверить механизм на небольшом стенде или тесте. Выбери интересующее поведение и запиши, что должно измениться после действия и по какому признаку ты это увидишь.

[Конспекты](../theory/README.md) · [Собеседования](../../INTERVIEW.md)

Подбираешь упражнение для интервью? Начни с [ситуационных задач](../interview/scenarios/README.md): там ответы скрыты, а стенд нужен только для отдельных проверок.

| Что изучить | Где запустить |
| --- | --- |
| Git: коммиты, ветки, конфликты, командная работа и восстановление | [13 лабораторных в отдельной песочнице](git/README.md) |
| Git bisect: регрессия с непроверяемой версией | [Разбор с кодом выхода 125 и повторной проверкой](git/bisect-evidence.md) |
| Redis, Kafka, RabbitMQ, MongoDB и Data Lake через тесты | [Практикум по внешним сервисам](../../LABS.md) |
| Spring proxy, транзакции PostgreSQL и доставка событий | [Spring, PostgreSQL и Outbox/Inbox](spring-and-postgresql/README.md) |
| gRPC между сервисами: unary, streaming, статусы и дедлайн | [Сервис заказов и склад на Java без Docker](grpc/README.md) |
| Совместимость двух версий, Outbox и сверка денежных эффектов | [Практикумы по возвратам](payments/README.md) |
| Java: конкурентный инвариант, насыщение пула и дамп потоков | [Практикумы по многопоточности](java/README.md) |
| Hikari и JDBC: очередь пула против блокировки строки | [Три опыта на H2](postgresql/connection-and-lock-waits.md) |
| Метрики: p99 среди 2xx, сбросы и несовместимые бакеты | [Три проверяемые модели без стенда](observability/metric-evidence.md) |
| Дедлайн, умножение ретраев, занятый permit и неизвестный денежный исход | [Четыре опыта на JDK без Docker](resilience/README.md) |
| Изолированное восстановление, ограждение старой версии, проверка отзыва | [Локальная модель защиты от возврата данных](../theory/architecture/distributed-data/deletion-after-restore.md#практика-отрицательное-доказательство-за-3040-минут) |
| Гарантии Kafka при отказе реплик | [Стенд Kafka](kafka/README.md) |
| Сбор логов и метрик, диагностика Nginx | [Стенд observability](observability/README.md) |
| Неготовый pod при выкатке: диагностика и откат | [Учебный rollout Kubernetes](kubernetes/README.md) |
| Нагрузочный прогон, чтение отчёта и проверка порогов | [Практика с k6](../theory/operations/load-testing/README.md#первый-прогон) |
| OAuth 2.0, OpenID Connect, Keycloak и PKCE | [Стенд OAuth](oauth/README.md) |
| Диагностика блокировки PostgreSQL | [Три сессии: владелец, ждущий запрос и диагностика](postgresql/lock-triage.md) |
| Репликация и PITR | [Стенд PostgreSQL](postgresql/README.md) |
| BPMN, обработка заказа, повторы и incidents | [Стенд Camunda 8](camunda/README.md) |
| От учебного Outbox до реального BPMN, проводки и отчёта | [Практикум по SDIA](sdia/README.md) |

Если впервые запускаешь стенд, начни с [команд Docker Compose](../interview/tech-lead/README.md#как-запускать-стенды-в-docker). Для подготовки к повторному собеседованию есть [план на четыре недели](../interview/tech-lead/README.md).

## Три локальные проверки без Docker

Эти проверки можно выполнить только с JDK и проектом. Они позволяют увидеть поведение приложения по результатам Maven-тестов без отдельной инфраструктуры.

Из корня Learn на JDK 17 или 21:

```powershell
.\mvnw.cmd '-Dtest=ConcurrencyInvariantsLabTest,DatabaseWaitLayersLabTest,MetricEvidenceLabTest' '-Dlabs.external=false' '-Dspring.docker.compose.enabled=false' test
```

Сначала предскажи исход по [четырём опытам Java](java/concurrency-invariants.md), [очередям Hikari и БД](postgresql/connection-and-lock-waits.md) и [трём задачам по метрикам](observability/metric-evidence.md). Команда запускает десять проверок; H2 не подменяет PostgreSQL с PgBouncer, а модели метрик не подменяют работающий Prometheus.
