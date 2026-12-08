# Архитектура и system design

[Все конспекты](../README.md) · [Кейсы проектирования](cases/README.md) · [Тренировка system design](../../interview/architecture/system-design-practice.md)

Для существующей системы начни с [требований и исходных замеров](design/README.md), затем определи [границы и владельцев данных](design/domain-boundaries.md) и запиши [контракты](service-contracts/README.md). В [кейсе платежей](cases/payment-system-design/README.md) эти шаги связаны в одном примере.

## Требования и границы

| Тема | Где читать |
| --- | --- |
| Аудит кода, архитектурные драйверы, C4 и ADR | [Процесс системного дизайна](design/README.md) |
| SLI, SLO, SLA, p99, error budget, RPO и RTO | [Нефункциональные требования](design/non-functional-requirements.md) |
| Bounded context, карта контекстов, данные, Spring Modulith и ArchUnit | [Границы системы](design/domain-boundaries.md) |
| Архитектурные стили, монолит и микросервисы, Saga, CQRS, миграции | [Архитектура сервисов](design/service-architecture.md) |
| Ответственность за данные, shadow read, смена владельца и откат | [Выделение сервиса](design/service-extraction.md) |
| SOLID и 23 паттерна GoF с примерами Java | [Проектирование кода](design/design-patterns.md) |
| Микросервисы, доставка, отказоустойчивость, декомпозиция, выкатка и эксплуатация | [Каталог паттернов и маршрут практики](patterns/README.md) |

## Межсервисные контракты

| Тема | Где читать |
| --- | --- |
| Команды, события, REST и gRPC, дедлайны, HTTP-кеш и совместимость API | [Контракты между сервисами](service-contracts/README.md) |
| gRPC, Protobuf, четыре формы RPC и выбор транспорта | [gRPC между сервисами](grpc/README.md) · [Практикум](../../labs/grpc/README.md) |
| Приём команды, неизвестный исход, опрос, SSE, WebSocket и возобновление потока | [Асинхронный API и потоковые ответы](service-contracts/async-api-and-streaming.md) |
| Keyset, формат курсора, конкурентные изменения и согласованный снимок | [Пагинация API](service-contracts/pagination-contracts.md) |

## Распределённые данные

| Тема | Где читать |
| --- | --- |
| CAP, PACELC, согласованность, репликация и шардирование | [Распределённые данные](distributed-data/README.md) |
| История и две оси времени, поздние события, пересборка и сверка проекций | [Изменяющиеся данные](distributed-data/changing-data-and-rebuilds.md) |
| Контроль удаления после restore, replay и пересборки проекций | [Защита от возврата удалённых данных](distributed-data/deletion-after-restore.md) |
| Мультитенантность, выбор хранилища, pool/bridge/silo, ячейки и отказ зоны | [Изоляция и размещение арендаторов](distributed-data/tenant-isolation-and-placement.md) |
| Журнал Raft, чтение с лидера, кворумы, lease и fencing | [Консенсус и владение](distributed-data/consensus-and-leases.md) |

## Масштабирование и отказы

| Тема | Где читать |
| --- | --- |
| Балансировка L4/L7, API Gateway, BFF, CDN, закон Литтла и горячий ключ | [Масштабирование и трафик](scaling/README.md) |
| Утрата региона, право записи, реальный RPO и возврат назад | [Два региона: аварийное переключение](reliability/multi-region-failover.md) |
| Deadline, retry, circuit breaker, bulkhead и backpressure | [Устойчивость](reliability/README.md) |
| Бюджеты ресурсов, рост очереди, отказ на входе и расчёт времени восстановления | [Перегрузка сервиса](reliability/overload-scenarios.md) |

## Кейсы system design

В каталоге можно выбрать задачу по ограничению. Например, у платежей это повтор с неизвестным результатом, у импорта — прогресс после сбоя, у лимитера — общий бюджет ресурса. [Все кейсы проектирования](cases/README.md)

**Собеседование:** [ход интервью и оценки](../../interview/architecture/system-design-practice.md) · [базовые вопросы](../../interview/architecture/basics.md) · [продвинутые вопросы](../../interview/architecture/advanced.md) · [SOLID и паттерны](../../interview/architecture/patterns-basics.md)
