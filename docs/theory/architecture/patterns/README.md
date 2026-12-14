# Микросервисные паттерны: карта решений для Java Tech Lead

[Архитектура](../README.md) · [Сценарий подготовки](../../study-guide/java-tech-lead-plan.md) · [Лабораторная без Docker](../../../labs/resilience/README.md)

У Checkout одна команда хочет вынести отчёты, другая добивается независимого релиза платежей, третья пытается остановить тайм-ауты провайдера. *Один паттерн поможет всем?* Нет: нужно отдельно ответить, **кто имеет право менять данные, когда клиент узнаёт результат и что изолировано при отказе**. Отсюда и выбирается группа решений.

Это практическая карта: основные группы из [каталога Криса Ричардсона](https://microservices.io/patterns/index.html) плюс полезные варианты из [Azure Architecture Center](https://learn.microsoft.com/en-us/azure/architecture/patterns/) и практик SRE. У паттернов нет единого закрытого перечня. Здесь разборы по проблемам вместо списка технологий: похожие названия сведены в одну тему, а соседние главы дают код и более глубокую практику.

## Куда пойти от конкретного вопроса

Начни с проблемы, замеченной в системе. Таблица связывает симптомы и архитектурные вопросы с разбором подходящих паттернов.

| Сложность | Что разбирать | Где читать и проверять |
| --- | --- | --- |
| Сервисы делят общую схему и релизятся вместе | Monolith / Microservices, модульный монолит, границы по бизнес-возможности и поддомену, Self-contained Service, сервис на команду, ownership | [Эволюция](evolution.md) · [Границы системы](../design/domain-boundaries.md) |
| Нужны новые владельцы, но остановить старую систему нельзя | Strangler Fig, Branch by Abstraction, Anti-Corruption Layer, Vertical Slice, Parallel Change / Expand–Contract, canary, blue-green, shadow, feature flags | [Эволюция](evolution.md) · [Выделение сервиса](../design/service-extraction.md) · [Лабораторная миграции](../../../labs/payments/refund-schema-rollout.md) |
| Путь клиента состоит из вызовов нескольких сервисов | API Gateway, BFF, API Composition, client/server discovery, registry, самостоятельная регистрация и регистрация платформой, Sidecar/Adapter/Ambassador, service mesh, синхронный RPC или доменный протокол, UI Composition | [Интеграции](integration.md) · [Сборка UI](advanced-cases.md#ui-composition-кто-владеет-экраном) · [Gateway и BFF](../scaling/README.md#84-api-gateway-и-bff) |
| После сбоя нужно восстановить действие без повторного эффекта | Database per Service / Shared Database, Transactional Outbox, Polling Publisher и журнал CDC, Inbox/Idempotent Consumer, Saga, компенсация, 2PC, reconciliation | [Данные и транзакции](service-data.md) · [Лабораторная Outbox/Inbox](../../../labs/spring-and-postgresql/README.md) |
| Модель чтения не успевает или событие не должно потеряться | Domain Event, Event Sourcing, CQRS, материализованная проекция, replicas, freshness fence и Command-side Replica | [Данные и транзакции](service-data.md) · [Command-side replica](advanced-cases.md#command-side-replica-читает-не-отчёт-а-команда) · [Распределённые данные](../distributed-data/README.md) |
| Работу надо принять и выполнить позже | Pub/Sub, Competing Consumers, Async Request–Reply, correlation, routing, resequencing, очередь недоставленных сообщений (DLQ) и redrive, Claim Check, Sequential Convoy, Scheduler–Agent–Supervisor | [Интеграции](integration.md) · [Пять пограничных сценариев](advanced-cases.md) · [RabbitMQ на практике](../../messaging/rabbitmq/recovery.md) |
| Зависимость стала медленной, колеблется или недоступна | Deadline, Retry Budget, Backoff + Jitter, Circuit Breaker, Bulkhead, Admission / Load Shedding, Backpressure, Rate Limiting, Adaptive Concurrency, Fallback/Graceful Degradation, Hedging, Cache-Aside, отказ региона, failback и fencing | [Отказоустойчивость](resilience.md) · [Разбор общего дедлайна и повторов](../../../labs/resilience/README.md) |
| Одна настройка или выкатка затрагивает всех | Deployment Stamps, размещение host/VM/container/serverless, Chassis и Service Template, Externalized Configuration, Health Check API и drain | [Размещение и диагностика](production.md) · [Релизы Kubernetes](../../operations/kubernetes/rollouts.md) |
| Команды не замечают, что сломали обещание | Consumer/Provider contract tests, Component Test, Log Aggregation, Application Metrics, Audit Logging, Exception Tracking, Distributed Tracing, журнал развёртываний, Access Token и проверка прав у владельца | [Контракты](integration.md) · [Почему одному графику нельзя верить](production.md) · [Тестирование инвариантов](../../spring/testing/README.md) · [Контракты идентичности](../../security/oauth-and-oidc/README.md) |

## Как читать в три захода

В первом чтении выдели контракт, во втором проверь поведение при сбое, в третьем перенеси решение на свой кейс. Ниже есть ориентиры для каждого шага.

1. **90 минут: данные и доставка.** Проследи возврат от запроса до журнала. Остановись между commit БД и ACK, затем на неизвестном ответе провайдера. Назови ключ и владельца, который может восстановить исход.
2. **90 минут: время и нагрузка.** Пройди [практикум](../../../labs/resilience/README.md). Посчитай, сколько попыток реально дошло до зависимости, сколько времени осталось и в какой момент освобождается слот. Наложи свои числа на пороги SLO и допустимую деградацию.
3. **90 минут: эволюция и коммуникация.** Покажи совместимость старой и новой версии в одном сценарии. Сделай карточку: что проверяет команда, по какому сигналу останавливаем rollout, какие записи переживут rollback и кто ими занимается.

***Проверка уровня Tech Lead:*** собеседник меняет одно условие: зависимость теперь частично недоступна, старый клиент не обновится неделю или БД уже содержит новый формат. Не перечисляй паттерны. Покажи, что изменилось в гарантии, какое обратимое решение выберешь и чем подтвердил бы результат.
