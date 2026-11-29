# Платёжная платформа SDIA: почему решения устроены именно так

[Базовый кейс платежей](payments.md) · [Архитектура](../README.md) · [Карта решений и кода](#карта-решений-и-кода)

Разбор реализации модуля 2. У неё четыре приложения: Billing, OpenBPM, Notifications и Reporting. В каждом разделе есть правило, которое можно перенести в другой проект, и место, где его проверить в коде. [Исходный код, коммит `f0e7ed2`][src]

[Как пройти оба проекта](sdia/README.md) · [Маршрут по классам](sdia/code-map.md) · [Проверки и тесты](sdia/verification.md) · [От замеров к решениям](sdia/evolution.md) · [Практикум с SQL](../../../labs/sdia/README.md)

## Карта решений и кода

В каждой строке можно пройти от общей идеи к решению в SDIA и затем к реализации. Ссылки на SDIA закреплены за коммитом `f0e7ed2`, поэтому откроют ту версию кода, которую разбирает этот кейс. ADR — запись о том, почему выбрали подход, какие варианты рассматривали и когда решение стоит пересмотреть.

| Тема | Теория в learn | Решение в SDIA | Код, с которого начать |
| --- | --- | --- | --- |
| Приём платежа и повторы HTTP | [Идемпотентность платежа](payments.md#не-смешивай-идентификаторы) | [ADR 01. Вызов провайдера и эволюция ответа][adr-http] | [PaymentAdmission.accept()][admission] · [ChargeWorker][charge] |
| Владение сервисами и данными | [Выделение сервиса](../service-extraction.md) | [ADR 03. Разделение данных][adr-extraction] | [Маршруты Gateway][gateway] · [Роли и схемы PostgreSQL][provision] |
| Оркестрация и ожидание подтверждения | [Корреляция и восстановление BPMN](../../workflows/workflow-failures.md#как-связать-ответ-сервиса-с-точкой-ожидания) | [ADR 04. Выбор оркестратора][adr-saga] | [payment-saga.bpmn][bpmn] · [SagaMessages.consume()][correlation] |
| Надёжная доставка и дедупликация | [Inbox и Outbox](../../messaging/delivery-patterns.md#как-найти-команду-ответ-и-денежный-эффект) | [ADR 05. Доставка сообщений][adr-delivery] | [Outbox.add(), first(), publish()][outbox] · [Очереди и DLQ][topology] |
| Возврат, резерв и компенсация | [Конкурентные частичные возвраты](payments.md#конкурентные-частичные-возвраты) | [Границы транзакций][transaction-note] · [Сага и восстановление][saga-note] | [RefundService.accept()][refund] · [RefundWorker.runOne()][refund-worker] · [AccountingHelper][accounting] |
| Вебхук и повтор HTTP | [Фоновые задачи с lease](../../spring/scheduled-work.md#возврат-и-вебхук-с-арендой) | [ADR 02. Доставка уведомлений][adr-webhook] | [NotificationService.receive()][notifications] |
| CQRS, версии, пересборка | [Производные данные в ClickHouse](../../data/derived-views.md#clickhouse-журнал-доставки-версия-и-переключение-проекции) | [ADR 06. Хранилище модели чтения][adr-cqrs] | [OperationEvents][versions] · [Projection][projection] · [ReportService][report] |
| Перенос и сверка до переключения | [Миграция с коротким окном](../service-extraction.md#короткое-окно-переключения-на-примере-sdia) | [План переноса таблиц по владельцам][ownership-note] | [Перенос схем][provision] · [Миграционная сверка][migration] |
| Поведение при сбое | [Тестирование инвариантов](../../spring/testing-invariants.md#развести-проверку-процесса-денег-и-восстановления) | [Протокол приёмки и наблюдения][faults] | [Тест BPMN][saga-test] · [Аварийные сценарии][fault-script] · [SQL-инварианты][invariants] |

ADR 01 и 02 показывают исходные предложения. Фактическое поведение модуля 2 проверяй по коду и более поздним решениям. Например, `PaymentAdmission` возвращает `202`, а в ADR 01 первоначально обсуждался `200`.

## Сначала выбери владельца факта

```mermaid
flowchart LR
    M["Мерчант"] -->|HTTP| G["Gateway"]
    G -->|Создать платёж| BPM["OpenBPM<br/>маршрут процесса"]
    G -->|Статус, возврат, колбэк| B["Billing<br/>деньги и состояние"]
    G -->|Отчёт| R["Reporting<br/>ClickHouse"]
    BPM -->|Команды| Q["RabbitMQ"]
    Q --> B
    B -->|Подтверждения, снимки, запрос доставки| Q
    Q --> BPM
    Q --> N["Notifications<br/>задания доставки"]
    N -->|Состояние доставки| Q
    Q --> R
    N -->|HTTP webhook| M
    BPM -->|HTTP charge и status| P["Провайдер"]
    B -->|HTTP refund и выписка| P
    P -->|HTTP callback| G
```

Представь, что провайдер уже списал деньги, Billing остановлен, а процесс стоит в ожидании. Одновременно верны три факта: внешнее списание состоялось, в Billing ещё нет проводки, BPMN ждёт подтверждения. Статус отчёта и факт доставки вебхука добавляют ещё два независимых состояния. Для каждого вопроса выбери источник.

| Вопрос | Где ответ |
| --- | --- |
| Что платформа признала и провела? | `billing.payments`, `refunds`, `payment_status_history`, `ledger_entries` и `balances`. |
| Какое действие осталось выполнить? | База OpenBPM. `act_ru_*` показывает текущее состояние, `act_hi_actinst` — историю шагов. |
| Какой исход известен провайдеру? | Его ответ, колбэк или выписка. Сумма, валюта, тип и reference должны совпасть с ожидаемыми. |
| Что было отправлено мерчанту? | `notifications.notifications` и `notification_attempts`. |
| До какой версии дошёл отчёт? | `reporting.event_log` и `projection` в ClickHouse. |

На стенде Billing и Notifications разделены ролями и схемами PostgreSQL; OpenBPM использует отдельную БД. Сначала это даёт проверяемое владение данными. Изоляция нагрузки и отказов сервера БД потребует отдельных экземпляров или других мер. Reporting синхронно проверяет ключ мерчанта через Billing, поэтому доступность отчёта зависит также от этого вызова. [Роли и схемы][provision] · [Маршруты Gateway][gateway] · [Авторизация отчёта][report]

## 1. У HTTP 202 есть точное обещание

`PaymentAdmission.accept()` проверяет API-ключ и хеш нормализованного запроса. Новый запрос создаёт `accepted_payments` и запускает `paymentSaga` в одной транзакции OpenBPM. Публичный UUID платежа становится `businessKey` процесса. Повтор с тем же ключом и тем же хешем возвращается к прежней операции. При изменении тела под тем же ключом API выдаёт `409`.

Движок сохраняет `payment.save` в своём outbox и доходит до `awaitBillingSave`. Billing потом создаёт платёж и отвечает `payment.saved`. Только после приёма этого подтверждения OpenBPM ставит `saved=true` и HTTP может вернуть `202`. Если HTTP-ожидание истекло, с этого момента клиенту важен прежний ключ: операция уже могла стартовать. Он повторяет запрос с тем же ключом и получает прежний UUID, либо ждёт подтверждения записи.

**Что перенести.** Определи, какой durable-факт означает «принято» в твоём API. Ожидание записи у владельца упрощает немедленный GET, но добавляет зависимость от скорости двух outbox и делает лимит HTTP частью контракта. Другой API может вернуть `202` сразу после сохранения намерения, если его endpoint статуса умеет показывать этот этап. [Приём и ожидание Billing][admission]

## 2. Команда, событие и сигнал внутри BPMN

| Объект | Что означает |
| --- | --- |
| `payment.complete` | Команда OpenBPM: попросить Billing применить известный результат провайдера. |
| `payment.completed` | Ответ Billing: команда применена, итоговый бизнес-статус такой-то. В `payload.commandId` лежит ID команды. Свой `eventId` отвечает за повторную доставку ответа. |
| `paymentCompleted` | Сообщение внутри BPMN. Java-слушатель коррелирует его после проверки ответа и устанавливает `billingStatus`. |
| `operation.changed` | Снимок факта для Reporting. Проекция может применить его с задержкой, сага этот снимок не ждёт. |

Для корреляции нужны два совпадения. `operationId` находит экземпляр процесса, `commandId == expected` показывает, что это ответ на его **текущий** запрос. Если пришёл ответ предыдущего опроса, совпадение платежа ещё ничего не говорит о текущем шаге. Сверка проходит до `correlate()`.

Движок создаёт external task `provider-charge`. Воркер берёт её с lease, делает HTTP и завершает задачу результатом. Затем процесс отправляет команду Billing и выбирает маршрут по **статусу Billing**. При `PROCESSING` срабатывает BPMN-таймер и задача появляется снова. Подтверждённый колбэк может прервать подпроцесс и переключить его на нижнюю ветку. Уже начатый HTTP живёт отдельно. У возвратившегося воркера есть проверка, что задача ещё существует, а повтор к провайдеру защищён стабильным ключом операции.

**Что перенести.** Проектируй ответ вместе с местом ожидания. Если команда записана в той же БД и транзакции, где движок сохраняет ожидание, relay увидит команду после открытия ожидания. Для внешних колбэков нужна отдельная стратегия: Billing сохраняет HTTP-сообщение до обработки, повторяет поиск неизвестной пока операции и проверяет сумму и валюту. [Модель][bpmn] · [Команды][commands] · [Корреляция][correlation] · [Внешний воркер][charge] · [Хранение колбэка][callback]

## 3. У доставки несколько отдельных подтверждений

1. Отправитель фиксирует бизнес-изменение и строку outbox вместе. У Billing, OpenBPM и Notifications собственные outbox.
2. Relay отправляет в RabbitMQ и ждёт publisher confirm. `published_at` выставляется после ACK брокера, если сообщение не вернулось как немаршрутизируемое.
3. Получатель фиксирует `eventId` в inbox в одной транзакции с эффектом. Если consumer откатился, повтор ещё может применить эффект. Если зафиксировал результат, тот же `eventId` пропускается.
4. Для денежного эффекта отдельно защищается `(operation_id, kind)` в `money_journals`. Две команды с разными `eventId` могут описывать одно списание. Одного inbox для этого случая мало.

Отметка `published_at` отвечает на вопрос о RabbitMQ, входящий `eventId` — о получателе, `money_journals` — о применении денег. При одинаковом внешнем симптоме искать придётся в разных местах. В учебном relay используется простая отправка по одной строке с ожиданием confirm под транзакцией. Покупаем простоту ценой удержания соединения и блокировки на время publish. Если первая готовая запись стабильно не публикуется, очередной проход может снова упасть на ней. Для большой нагрузки нужны осознанные правила повторов, ограничения задержки и хранения.

**Что перенести.** Выпиши ключ для каждого повтора: HTTP-ключ запроса, UUID операции у провайдера, `eventId` доставки, ссылка `commandId` у ответа и уникальный ключ денежного эффекта. Они защищают разные границы. [Outbox и inbox][outbox] · [Маршрутизация и DLQ][topology] · [Ключ денежного журнала][money-ddl]

## 4. Резерв возврата существует до внешнего результата

Клиент просит вернуть часть уже проведённого платежа. `RefundService.accept()` блокирует родительский платёж, проверяет остаток с учётом активных возвратов и в той же транзакции переносит сумму из `available` в `pending`. Строка `refunds` хранит и бизнес-состояние, и параметры фоновой обработки. При одновременных возвратах на один платёж проверка лимита выполняется последовательно под блокировкой родителя. Конкуренцию за баланс между разными платежами мерчанта дополнительно защищает `@Version`.

После коммита воркер захватывает задание, делает HTTP без блокировки SQL и принимает результат только с актуальным `lease_token`. Успех потребляет резерв и создаёт `REFUND`, подтверждённый отказ создаёт долговечное задание компенсации. `FAILED` при `reserved=true` означает, что бизнес-исход уже известен, а освобождение ещё не завершилось. Транзакция компенсации возвращает средства из `pending` в `available`, фиксирует `DONE` и снимает флаг резерва. На лимите неудачных попыток остаётся `INCIDENT` для разбора. После освобождения поздний успех требует снова проверить лимит и получить резерв.

**Что перенести.** Определи, какие промежуточные состояния законны, как они видны оператору и какое действие их завершает. Неопределённый ответ провайдера сам по себе не освобождает деньги. Для различения денежных состояний полезны реальные проводки: у capture дебет clearing на полную сумму и кредиты мерчанту за вычетом комиссии и платформе на комиссию. Резерв меняет две части баланса; журнал возврата появляется при подтверждённом успехе. [Возвраты][refund] · [Воркер и компенсация][refund-worker] · [Баланс и проводки][accounting] · [Сверка и ручной разбор][recovery]

## 5. Версии и пересборка проекции

Billing публикует полные снимки платежей и возвратов с версией операции. Reporting хранит входящие события в `event_log` и постепенно переносит их в `projection`. Повтор с тем же `eventId` сворачивается при чтении; наиболее свежая версия выбирается по операции. Если v3 пришла перед v2, отчёт сохраняет v3. Для дельты «прибавь 100» такой пропуск сломал бы сумму.

Правило доставки вебхука отдельное. Для отчёта по платежу `SENT` имеет приоритет над более поздними `PENDING/FAILED`, поскольку показатель означает, что какая-то доставка для этого платежа уже удалась. Статус отдельного вебхука остаётся в Notifications. При пересборке приложение читает журнал до известной позиции, затем догоняет записи, принятые во время сборки, и меняет таблицы атомарно. В этой реализации API временно отвечает `503`. Это выбор в пользу явного окна недоступности при перестроении.

Notifications сначала сохраняет задание по `webhook.requested`, затем отправляет HTTP с `Idempotency-Key`, равным `delivery_key`. При сбое между HTTP и сохранением результата повтор уйдёт с тем же ключом. Факт успешной отправки проверяй по конкретному заданию и попыткам, а его отражение в отчёте — по `webhook.delivery.changed`. [Доставка вебхуков][notifications]

**Что перенести.** Для каждой проекции задай правила дублей, версий, отставания и чтения во время пересборки. Возможность восстановиться после удаления витрины проверь реальным прогоном с новыми событиями на фоне сборки. [Издатель снимков][versions] · [ClickHouse-проекция][projection] · [Запрос отчёта][report]

### Что проверить перед открытием записи после миграции

На учебном стенде прекращают запись старым приложением, переносят таблицы по владельцам и достраивают снимки существующих операций. Gateway держит пишущие маршруты закрытыми. Проверка сверяет множества `eventId` издателей, журнала и проекции, затем UUID, статус и сумму каждой операции и набор платежей с успешной доставкой. Вариант с короткой паузой подходит, когда окно согласовано. Для миграции с продолжающейся записью пришлось бы отдельно доказать границу снимка и догон изменений до момента смены владельца. [Проверка переноса][migration]

## 6. Проверь решение в момент сбоя

| Эксперимент | Какое правило проверять |
| --- | --- |
| Провайдер ответил успехом, consumer Billing остановлен | Запрос на применение сохранён, после запуска та же операция завершается и имеет один capture. |
| Повтори `payment.complete` после коммита | Inbox узнал те же `eventId`; один ключ денежного эффекта и один сбалансированный журнал. |
| Останови Reporting, затем верни его | Денежные операции продолжаются. После догоняющей обработки новые данные видны, дубли и старые версии не меняют итог. |
| Провайдер отклонил возврат | После компенсации `reserved=false`, `pending` и `available` восстановлены, проводки возврата отсутствуют. |
| Пересобери отчёт при продолжающемся приёме событий | Снимок содержит исходные записи и события, появившиеся во время пересборки. |

Это сценарии из протокола проекта. Для измерения сначала сохрани UUID и нужные `eventId`, затем сравни строки и суммы до и после сбоя. HTTP-успех даёт ответ о своём этапе; проверку дополняют SQL-инварианты у владельца данных. [Протокол отказов][faults] · [SQL-инварианты][invariants]

Нагрузочная проблема появилась ещё в синхронном модуле: медленный HTTP к провайдеру удерживал транзакции и соединения с PostgreSQL. При переходе к фоновому выполнению важно отдельно сравнивать скорость приёма и скорость фактического завершения. [Разбор замера и повторной проверки](../../operations/load-test-design.md#sdia-как-задержка-провайдера-заняла-пул-postgresql)

## Практика в learn

- [Outbox и Inbox в лабораторной с кошельком](../../../labs/spring-postgres-outbox.md#кошелёк-outbox-kafka-и-inbox). Поставь мысленный сбой между подтверждением брокера и отметкой отправителя. Назови один ID, который нужно сохранить при повторе.
- [Заказ с Camunda 8](../../../labs/camunda/README.md). Пройди оплаченный путь и объясни, какой вход возобновляет ожидание. В SDIA используется OpenBPM с Camunda-совместимой моделью external task. Контракт ожидания переносится, API воркера у Zeebe отличается.
- [Две SQL-сессии](../../data/postgresql/transactions.md#65-лабораторные-две-сессии). Сначала воспроизведи гонку, затем опиши, на какой строке сериализуются два запроса возврата по одному платежу и зачем всё ещё нужна версия общего баланса.

[adr-http]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/01-call-provider.md
[adr-webhook]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/02-webhook.md
[adr-extraction]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/03-service-extraction.md
[adr-saga]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/04-saga-orchestrator.md
[adr-delivery]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/05-message-delivery.md
[adr-cqrs]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/06-read-model-storage.md
[transaction-note]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/transactions.md#L25
[saga-note]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/saga.md#L28
[ownership-note]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/context-map.md#L89
[saga-test]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/test/java/com/sdia/openbpm/PaymentSagaModelTest.java#L45
[fault-script]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/module2-failures.ps1
[src]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/tree/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e
[provision]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/postgres/module2.sql
[gateway]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/nginx/default.conf.template
[admission]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/PaymentAdmission.java#L53
[bpmn]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/resources/payment-saga.bpmn
[commands]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/SagaCommands.java#L23
[correlation]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/SagaMessages.java#L37
[charge]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/ChargeWorker.java#L55
[callback]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/CallbackInbox.java#L32
[outbox]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Outbox.java#L39
[topology]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Messaging.java#L16
[money-ddl]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/resources/db/migration/V2__module2.sql#L37
[refund]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/RefundService.java#L47
[refund-worker]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/RefundWorker.java#L49
[accounting]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/util/AccountingHelper.java#L68
[recovery]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/RecoveryService.java#L40
[versions]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/OperationEvents.java#L51
[projection]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/Projection.java#L72
[report]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/ReportService.java
[faults]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md
[notifications]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-notifications/src/main/java/com/sdia/payments/notifications/internal/service/NotificationService.java#L59
[migration]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/module2-migration.ps1
[invariants]: https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/module2-invariants.sql
