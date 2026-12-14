# Как доказать, что правило выдерживает сбой

[Карта двух проектов](README.md) · [Классы и таблицы](code-map.md) · [Практикум](../../../../labs/sdia/README.md)

Интеграционный тест показал, что платёж проходит в штатном режиме. Это ещё не говорит, что повтор команды безопасен после падения между двумя подтверждениями.

*В какой точке выключить участника?* **Выбери границу долговечного эффекта**, затем проверь бизнес-результат, очередь и возможность восстановления, а не только HTTP-статус.

Проходи сценарий по четырём вопросам. Что зафиксировано до отказа? Где находится долговечное намерение продолжить? Какой ID переживёт повтор? Что подтвердит бизнес-результат после восстановления?

## Границы гарантий

Каждая гарантия относится к тому компоненту, который сохраняет запись или подтверждает переход. Сверяй наблюдение с этой границей, прежде чем делать вывод о всей операции.

| Что может повториться | Ключ и механизм | Что этим защищено | От чего зависит остальное |
| --- | --- | --- | --- |
| HTTP создания оплаты | Мерчант + `Idempotency-Key`, хеш нормализованного запроса и уникальная запись в `accepted_payments` | Один локальный запуск для того же намерения. Другое тело под тем же ключом конфликтует. | После клиентского тайм-аута ключ должен остаться прежним. [PaymentAdmission](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/PaymentAdmission.java#L53) |
| Вызов внешнего charge или refund | Публичный UUID как request/reference у провайдера. Если внешний reference уже известен, воркер опрашивает статус. | Один логический вызов при выполнении контракта провайдера. | Транспортная ошибка оставляет неопределённость. Сверяй выписку, статус или проверенный колбэк. [ChargeWorker](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/ChargeWorker.java#L77) · [ProviderClient.refund](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/integration/ProviderClient.java#L53) |
| HTTP-колбэк | `Idempotency-Key`, а при его отсутствии `eventId` входящего HTTP. Уникальный `dedup_key` в `provider_callbacks`. | Один прием этого ключа в HTTP-inbox. | Значимость результата определяется типом, совпадением операции, суммы/валюты и текущим статусом. [CallbackInbox](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/CallbackInbox.java#L33) |
| AMQP-доставка | `eventId` сохраняется у отправителя и в inbox получателя. Эффект и inbox входят в одну локальную транзакцию. | Дубли **того же сообщения** не повторяют применение. | Разные сообщения с одним бизнес-смыслом требуют предметного ключа. [Outbox.first](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Outbox.java#L51) |
| Подтверждение шага | `operationId` выбирает экземпляр, `commandId` сопоставляется с переменной `expected`. | Ответ прежнего круга не двигает текущее ожидание. | Наличие сообщения в inbox ещё не доказывает, что оно подходит конкретному ожиданию. [SagaMessages](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/SagaMessages.java#L57) |
| Денежное движение | `(operation_id, kind)` в `money_journals`; блокировка платежа; версия баланса. | Один CAPTURE или REFUND данного вида на операцию, даже при разных `eventId`. | Записи проводок, балансов и переход фиксируются у Billing. [Ключ](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/resources/db/migration/V2__module2.sql#L37) · [Денежная ветка](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/PaymentService.java#L155) |
| Завершение фонового HTTP | `lease_token`, а у возврата ещё условие `status='PENDING'`. | Старый владелец не перезапишет результат в БД, если задание перехвачено или результат уже применён. | Для HTTP-побочного эффекта нужен свой стабильный ключ. [RefundWorker](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/RefundWorker.java#L49) · [NotificationService](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-notifications/src/main/java/com/sdia/payments/notifications/internal/service/NotificationService.java#L143) |
| Повтор записи отчёта | `event_id` для дедупликации, `version` для полного снимка операции, отдельное правило для `SENT`. | Повтор и старая версия не меняют рассчитанное состояние. | Новая запись может быть видна с задержкой; позиции показывают догон. [Запрос отчёта](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/ReportService.java#L26) |

## Что уже проверяет учебный код learn

Учебный код воспроизводит отдельные сбои в контролируемых опытах. Выбери тест по факту, который он проверяет после отказа.

| Задача | Тест | Контрольная точка |
| --- | --- | --- |
| Откат записи Outbox вместе с запросом | [WalletOutboxTest.businessRequestAndOutboxRollBackTogether](../../../../../src/test/java/ru/learn/delivery/WalletOutboxTest.java) | После отката отсутствуют и намерение, и запись для отправки. |
| Публикация произошла, но отметка не сохранилась | [WalletOutboxTest.committedRequestSurvivesBeforeSendAndInboxAbsorbsRetryAfterBrokerAck](../../../../../src/test/java/ru/learn/delivery/WalletOutboxTest.java) | Повтор использует тот же event ID; баланс изменился один раз. |
| Два потребителя или откат обработчика | [WalletLedgerTest](../../../../../src/test/java/ru/learn/delivery/WalletLedgerTest.java) | Уникальный inbox разрешает одного победителя; rollback освобождает marker. |
| Confirm при отсутствии маршрута, commit перед ACK, DLQ | [RabbitMqLabIntegrationTest](../../../../../src/test/java/ru/learn/rabbitmq/RabbitMqLabIntegrationTest.java) | Реальный RabbitMQ сообщает return и redelivery. Учебный publisher/consumer является отдельной реализацией. |
| Конкурентная запись и прокси Spring | [PostgresConcurrencyLabTest](../../../../../src/test/java/ru/learn/interview/PostgresConcurrencyLabTest.java) · [ProxyTransactionLabTest](../../../../../src/test/java/ru/learn/interview/ProxyTransactionLabTest.java) | Потеря обновления на read-modify-write и результат исправления; при self-invocation аннотация не открывает границу через прокси. |
| Ожидание, повтор job, раннее сообщение и incident | [CamundaLabIntegrationTest](../../../../../src/test/java/ru/learn/interview/CamundaLabIntegrationTest.java) | Маршрут заказа в Zeebe и идемпотентный резерв. Настройка запуска в [лабораторной](../../../../labs/camunda/README.md). |

## Что проверяет SDIA

SDIA позволяет пройти по нескольким сервисам и сопоставить их данные. Пойми, какое свойство можно проверить только на сквозном маршруте.

| Уровень | Где открыть | Что доказывает |
| --- | --- | --- |
| Доменное правило | [PaymentStatusTest](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/test/java/com/sdia/payments/billing/api/PaymentStatusTest.java) · [MoneyUtilTest](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/test/java/com/sdia/payments/billing/internal/util/MoneyUtilTest.java) | Успешное состояние защищено; поздний успех допустим после ряда отказов; расчёт округляется по заданному правилу. |
| Исполнимая BPMN-модель | [PaymentSagaModelTest](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/test/java/com/sdia/openbpm/PaymentSagaModelTest.java#L46) | Внешняя задача появляется после `paymentSaved`. Пока Billing не подтвердил успех, постобработка не вызывается. Отдельный тест переводит отказ в поздний успех по нижней ветке. Движок настоящий, outbox тестовый. |
| Состояние в PostgreSQL | [PaymentFlowIT](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/test/java/com/sdia/payments/billing/PaymentFlowIT.java#L53) | Дубликат результата не удваивает capture. Ответ 404 от провайдера возврата сохраняет резерв до подтверждённого отказа. Компенсация восстанавливает остаток, а оракул видит отсутствие нарушений. |
| Код и права владения | [ApplicationModulesTest](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/test/java/com/sdia/payments/ApplicationModulesTest.java) · [ModuleBoundariesTest](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/test/java/com/sdia/payments/ModuleBoundariesTest.java) · [TableOwnershipTest](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/test/java/com/sdia/payments/TableOwnershipTest.java) | Разделение точек входа, зависимостей и конфигурации. Доступы отдельных ролей проверяются дополнительными SQL-проверками стенда. |
| Полный HTTP-путь | [PaymentPlatformSmokeIT](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/test/java/com/sdia/payments/PaymentPlatformSmokeIT.java) · [scripts/smoke.ps1](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/smoke.ps1) | Принятие, денежный итог, доставка, отчёт. Для HTTP IT нужен работающий стенд через `SDIA_ACCEPTANCE_URL`. |
| Чистые и мигрированные данные при отказах | [Скрипт отказов](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/module2-failures.ps1) · [Протокол](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md) · [Миграция](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/module2-migration.ps1) | Billing продолжает работу после остановки, Reporting догоняет, а записи во время пересборки остаются видимы. В протоколе есть условия и результаты конкретных прогонов. |

## Четыре упражнения с ожидаемым результатом

В упражнениях возьми одну операцию и перенеси сбой на разные границы. До проверки запиши, какие факты сохранятся и какой шаг должен повториться.

### A. Провайдер подтвердил списание, Billing остановлен

В `act_hi_actinst` ищи ожидание Billing. В outbox OpenBPM ищи команду `payment.complete`. Наличие `published_at` означает, что её принял брокер. При остановленном Billing платежу допустимо оставаться `PROCESSING`. После запуска Billing ожидай тот же UUID, один ключ CAPTURE и сбалансированный журнал. Затем отправь тот же результат в упражнении из протокола и сравни количество эффектов до и после. [Фактический сценарий](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md#L72)

### B. Ранний или запоздалый ответ

В `learn` ранний `PaymentReceived` буферизует Camunda 8 согласно настройкам упражнения. В SDIA команда Billing видна брокеру после коммита транзакции, сохранившей ожидание. Для повторов дополнительно важен `expected`. Укажи в двух диаграммах, где хранится ожидание, чем его адресуют и какой ответ будет отброшен как устаревший. [Лабораторная Zeebe](../../../../labs/camunda/README.md) · [Код SDIA](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/SagaMessages.java#L57)

### C. Остановился потребитель ClickHouse

Проверь наличие события у издателя, затем в `event_log` и `projection`. Измерь каждое отставание отдельно. Когда потребитель вернулся, одна запись в отчёте должна отражать последнюю версию даже при нескольких доставках. В опыте с rebuild нужен платёж, появившийся **после** исходной позиции снимка. [Протокол Reporting](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md#L82) · [Сборка проекции](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/Projection.java#L215)

### D. Возврат получил отказ, резерв ещё удержан

Здесь две строки описывают два этапа: `refunds.status=FAILED` и `refund_compensations.status=PENDING`. После успешного прохода компенсации ожидай `reserved=false` и `DONE`; суммы `available` и `pending` вернутся к значению до резерва, если параллельно других денежных действий не было. Проверь отсутствие `REFUND` для этой операции. `INCIDENT` имеет отдельный путь разбора и повтора. [Правила](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/RefundService.java#L146) · [Ожидаемое наблюдение](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md#L96)

**Дополнительная проверка: поздний успех и конкурирующий возврат.** Возьми платёж на 1 000 и два разных ключа: возврат A на 700 и B на 500. Сначала построй ожидаемые результаты на бумаге, затем выбери управляемый симулятор на отдельном стенде. Следующие комбинации проверяют границы кода; это не описание уже проведённых прогонов.

| Порядок | Что наблюдать |
| --- | --- |
| A принят, результат неизвестен, B пытается вернуть 500 | B не создаёт второе обязательство сверх 1 000; A не освобождается от одного тайм-аута. Проверь состояние держателя, баланс и отсутствие журнала A до доказанного результата |
| A получил отказ, компенсация ещё `PENDING`, затем A получил доказанный поздний успех | Удержание потребляется единожды, REFUND один, компенсация не возвращает резерв повторно |
| Компенсация A успела завершиться, B уже успешно выплачен, потом A подтверждён как успех | Новый резерв A не помещается. Локально A требует ручного разбора; нельзя скрывать внешний успешный факт или автоматически создать журнал сверх остатка |
| Два одинаковых внешних результата с разными eventId | Inbox может различить доставки; предметный ключ журнала всё равно не позволяет двойной эффект |

Зафиксируй UUID и ID попыток, исходные суммы/валюту, статус резерва, ключи журналов и факт провайдера. Проверяй, что при приёме нового возврата его сумма и учитываемые активные заявки не превышают платёж. После позднего сильного расхождения проверь отдельно лимит фактически зарезервированных и проведённых сумм, состояние ручного разбора и баланс журналов. Отдельно запиши, что именно доказывает ноль строк оракула: согласованность проверенных локальных таблиц на выбранном снимке, а не отсутствие скрытого внешнего расхождения. [Порядок проверок по коду](code-map.md#как-расследовать-спорный-возврат).

Остановки и повтор публикаций из протокола рассчитаны на отдельный учебный стенд. Для просмотра существующего платежа используй [практикум чтения](../../../../labs/sdia/README.md#2-пройди-один-платёж-по-таблицам).
