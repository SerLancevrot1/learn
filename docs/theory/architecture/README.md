# Архитектура и system design

[Все конспекты](../README.md)

Для существующей системы начни с [требований и исходных замеров](design-process.md), затем определи [границы и владельцев данных](domain-boundaries.md) и запиши [контракты](communications.md). В [кейсе платежей](cases/payments.md) эти шаги связаны в одном примере.

**На повторение:** если есть 10 минут, сформулируй [SLO и RPO/RTO](non-functional-requirements.md) для одного сценария; если 25, разбери [перегрузку и догон очереди](overload-scenarios.md); если 45, пройди [пробный кейс](system-design-interview.md#11-пробное-собеседование) под таймер.

| Тема | Где читать |
| --- | --- |
| Аудит кода, архитектурные драйверы, C4 и ADR | [Процесс системного дизайна](design-process.md) |
| Bounded context, карта контекстов, данные, Spring Modulith и ArchUnit | [Границы системы](domain-boundaries.md) |
| Команды, события, REST и gRPC, дедлайны, HTTP-кеш и совместимость API | [Коммуникации и контракты](communications.md) |
| gRPC, Protobuf, четыре формы RPC, выбор транспорта и вопросы | [gRPC между сервисами](grpc.md) · [Практикум](../../labs/grpc/README.md) |
| RPC и неоднозначный исход, опрос, SSE/WebSocket, согласованный снимок и возобновление | [Сетевой контракт в работе](service-protocols.md) |
| Keyset, формат курсора, конкурентные изменения и согласованный снимок | [Пагинация API](pagination-contracts.md) |
| Архитектурные стили, монолит и микросервисы, Saga, CQRS, миграции | [Архитектура сервисов](service-architecture.md) |
| Ответственность за данные, shadow read, смена владельца и откат | [Выделение сервиса](service-extraction.md) |
| SOLID и 23 паттерна GoF с примерами Java | [Проектирование кода](design-patterns.md) |
| Микросервисы, доставка, отказоустойчивость, декомпозиция, выкатка и эксплуатация | [Каталог паттернов и маршрут практики](patterns/README.md) |
| SLI, SLO, SLA, p99, error budget, RPO и RTO | [Нефункциональные требования](non-functional-requirements.md) |
| Балансировка L4/L7, API Gateway, BFF, CDN, закон Литтла и горячий ключ | [Масштабирование и трафик](scaling.md) |
| CAP, PACELC, согласованность, репликация и шардирование | [Распределённые данные](distributed-data.md) |
| История и две оси времени, поздние события, пересборка и сверка проекций | [Изменяющиеся данные](changing-data-and-rebuilds.md) |
| Контроль удаления после restore, replay и пересборки проекций | [Защита от возврата удалённых данных](deletion-after-restore.md) |
| Мультитенантность, выбор хранилища, pool/bridge/silo, ячейки и отказ зоны | [Изоляция и размещение tenant](tenant-isolation-and-placement.md) |
| Журнал Raft, чтение с лидера, кворумы, lease и fencing | [Консенсус и владение](consensus-and-leases.md) |
| Утрата региона, право записи, реальный RPO и возврат назад | [Два региона: аварийное переключение](multi-region-failover.md) |
| Deadline, retry, circuit breaker, bulkhead и backpressure | [Устойчивость](reliability.md) |
| Бюджеты ресурсов, рост очереди, отказ на входе и расчёт времени восстановления | [Перегрузка сервиса](overload-scenarios.md) |
| План интервью, оценки QPS и объёма данных | [Ход system design интервью](system-design-interview.md) |

**Собеседование:** [базовые вопросы](../../interview/base/design.md) · [продвинутые вопросы](../../interview/advanced/system-design.md) · [SOLID и паттерны](../../interview/base/patterns.md)

## Кейсы system design

- [Платёжная система: состояния, возвраты и идемпотентность](cases/payments.md) · [Конкурентные частичные возвраты](cases/payments.md#конкурентные-частичные-возвраты)
- [Пробное интервью: API зелёное, возвраты зависли](cases/refund-incident-interview.md)
- [Платёжная платформа SDIA: решения в коде и проверка отказами](cases/payment-platform.md) · [Карта выполнения, хронология и практикум](cases/sdia/README.md)
- [Бронирование ресурсов и гонка истечения резерва](cases/reservations.md)
- [Массовый импорт файлов и возобновление работы](cases/bulk-import.md)
- [Поиск по каталогу и смена поискового индекса](cases/catalog-search.md)
- [Rate limiter](cases/rate-limiter.md)
- [Короткие ссылки](cases/short-url.md)
- [Чат](cases/chat.md)
- [Лента](cases/news-feed.md)
- [Key-value-хранилище](cases/key-value.md)
- [Генератор ID](cases/id-generator.md)
- [Веб-краулер](cases/web-crawler.md)
- [SMS и уведомления](cases/notifications.md)
