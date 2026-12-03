# Лабораторные и практикумы

[Конспекты](../theory/README.md) · [Собеседования](../../INTERVIEW.md)

| Что изучить | Где запустить |
| --- | --- |
| Git: коммиты, ветки, конфликты, командная работа и восстановление | [13 лабораторных в отдельной песочнице](git/README.md) |
| Redis, Kafka, RabbitMQ, MongoDB и Data Lake через тесты | [Практикум по внешним сервисам](../../LABS.md) |
| Spring proxy, транзакции PostgreSQL и доставка событий | [Spring, PostgreSQL и Outbox/Inbox](spring-postgres-outbox.md) |
| Совместимость двух версий, backfill, откат данных и Outbox | [Миграция суммы возврата](refund-schema-rollout.md) |
| Насыщение пула Java: два рабочих потока, очередь и thread dump | [Практикум с jcmd](java-executor-triage.md) |
| Гарантии Kafka при отказе реплик | [Стенд Kafka](kafka/README.md) |
| Сбор логов и метрик, диагностика Nginx | [Стенд observability](observability/README.md) |
| Неготовый pod при выкатке: диагностика и откат | [Учебный rollout Kubernetes](kubernetes-rollout.md) |
| Нагрузочный прогон, чтение отчёта и проверка порогов | [Практика с k6](../theory/operations/k6.md#первый-прогон) |
| OAuth 2.0, OpenID Connect, Keycloak и PKCE | [Стенд OAuth](oauth/README.md) |
| Диагностика блокировки PostgreSQL | [Три сессии: владелец, ждущий запрос и диагностика](postgresql/lock-triage.md) |
| Репликация и PITR | [Стенд PostgreSQL](postgresql/README.md) |
| BPMN, обработка заказа, повторы и incidents | [Стенд Camunda 8](camunda/README.md) |
| От учебного Outbox до реального BPMN, проводки и отчёта | [Практикум по SDIA](sdia/README.md) |

Если впервые запускаешь стенд, начни с [команд Docker Compose](../interview/tech-lead.md#как-запускать-стенды-в-docker). Для подготовки к повторному собеседованию есть [план на четыре недели](../interview/tech-lead.md).
