# Практикум: от учебного Outbox до платежа в SDIA

[Все лабораторные](../README.md) · [Маршрут по двум проектам](../../theory/architecture/cases/sdia/README.md) · [Карта кода и таблиц](../../theory/architecture/cases/sdia/code-map.md)

Цель — собрать доказательство по одному платежу. К концу практикума у тебя должны быть `paymentId`, `processInstanceId`, ID команды и её ответа, состояние денежного журнала и позиция отчётного снимка. Начни с существующего учебного платежа, чтобы отделить разбор от настройки стенда.

## 1. Воспроизведи механизм в learn

Начни с коротких тестов, которые изолируют один механизм. Их результат станет ориентиром для проверки платежа через несколько сервисов.

Из корня `learn` запусти небольшие тесты с локальной БД в памяти.

```powershell
.\mvnw.cmd '-Dtest=WalletLedgerTest,WalletOutboxTest,ProxyTransactionLabTest' test
```

Открой `WalletOutboxTest.committedRequestSurvivesBeforeSendAndInboxAbsorbsRetryAfterBrokerAck`. Найди место, где отправка уже произошла, но тест намеренно завершает попытку исключением. Ответь, какую запись relay прочитает снова и какой ID сохранится у повторной публикации. Затем найди, где `WalletLedger.applyOnce()` изменяет баланс в той же транзакции, что и inbox.

[Тест Outbox](../../../src/test/java/ru/learn/delivery/WalletOutboxTest.java) · [Тест Inbox](../../../src/test/java/ru/learn/delivery/WalletLedgerTest.java) · [Исходный практикум](../spring-and-postgresql/README.md)

В SDIA есть ещё одна защита. Inbox распознаёт тот же `eventId`, а уникальная запись `(operation_id, kind)` защищает денежную проводку даже от двух сообщений, описывающих один эффект. [Бизнес-ключ проводки](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/resources/db/migration/V2__module2.sql#L37)

## 2. Пройди один платёж по таблицам

Возьми один UUID и проследи платёж в нескольких сервисах. На каждом шаге отметь, где хранится факт и что ещё может быть в пути.

### Выбери стенд и UUID

Перейди **в корень SDIA**, где лежит `infra/docker-compose.yml`. Запросы используют выбранный Compose-проект и локальные контейнеры. Пример имени проекта замени своим.

```powershell
docker compose ls
$SdiaProject = 'sdia-w2-lab'
$SdiaCompose = @('compose', '-p', $SdiaProject, '-f', 'infra/docker-compose.yml')
docker @SdiaCompose ps
docker @SdiaCompose port gateway 8080
```

Подставь публичный UUID уже известного платежа в `$PaymentId`. Если его нет, для чтения возьми один ранее завершившийся BPMN-экземпляр. Встроенные записи seed и платежи старого модуля могут существовать без BPMN, поэтому этот SELECT начинает с истории движка.

```powershell
$SdiaLastCompleted = & docker @SdiaCompose exec -T postgres psql -XAt -U payments -d openbpm -v ON_ERROR_STOP=1 -c "SELECT business_key_ FROM public.act_hi_procinst WHERE proc_def_key_='paymentSaga' AND end_act_id_='done' ORDER BY end_time_ DESC LIMIT 1"
if ($LASTEXITCODE -ne 0) { throw 'Не удалось прочитать историю OpenBPM выбранного стенда.' }
if (-not $SdiaLastCompleted) { throw 'У этого стенда пока нет завершённых платёжных саг.' }
$PaymentId = [Guid]$SdiaLastCompleted.Trim()
$PaymentId
```

Если завершившихся экземпляров пока нет, на отдельном стенде сначала выполни [smoke SDIA](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/smoke.ps1) с адресами этого проекта. Скрипт создаёт учебные данные и ходит в симулятор. Путь запуска и требования описаны в [README SDIA](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/README.md#L5).

### Открой историю OpenBPM

Один UUID объединяет таблицу принятия, историю BPMN и исходящие команды. `processInstanceId` нужен для соединения таблиц движка.

```powershell
@'
BEGIN READ ONLY;

SELECT operation_id, saved
FROM public.accepted_payments WHERE operation_id = :'pay'::uuid;

SELECT proc_inst_id_, state_, start_time_, end_time_, end_act_id_
FROM public.act_hi_procinst WHERE business_key_ = :'pay';

SELECT a.act_id_, a.act_type_, a.start_time_, a.end_time_
FROM public.act_hi_actinst a
JOIN public.act_hi_procinst p ON p.proc_inst_id_ = a.proc_inst_id_
WHERE p.business_key_ = :'pay'
ORDER BY a.start_time_, a.sequence_counter_, a.id_;

SELECT position, event_id, type, published_at
FROM public.outbox WHERE body::jsonb->>'operationId' = :'pay'
ORDER BY position;

ROLLBACK;
'@ | docker @SdiaCompose exec -T postgres psql -X -U payments -d openbpm -v ON_ERROR_STOP=1 -v "pay=$PaymentId" -f -
```

Забери `event_id` команды `payment.complete`. Если их несколько, выбери именно ту попытку, которую разбираешь. Сопоставь наличие `done` и время конца процесса. При разборе незавершённого экземпляра таблица `act_ru_event_subscr` отвечает за ожидание сообщений, `act_ru_ext_task` — за внешние задачи, `act_ru_job` — за работу по таймеру. Для уже завершённого используй `act_hi_*`.

[Шаги в BPMN](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/resources/payment-saga.bpmn) · [Что запускает процесс](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/PaymentAdmission.java#L88) · [Карта ожиданий](../../theory/architecture/cases/sdia/code-map.md#b2-провайдер-и-bpmn)

### Найди ответ Billing и денежный эффект

Сверь ответ Billing с локальными данными о деньгах. После этого можно отдельно объяснить, что знает оркестратор и где искать подтверждение проводки.

```powershell
@'
BEGIN READ ONLY;

SELECT id, public_id, status, amount, currency, provider_reference
FROM billing.payments WHERE public_id = :'pay'::uuid;

SELECT o.event_id AS billing_reply, o.type, o.published_at,
       o.body::jsonb #>> '{payload,commandId}' AS openbpm_command,
       i.received_at AS command_inbox,
       o.body::jsonb #>> '{payload,status}' AS billing_status
FROM billing.outbox o
LEFT JOIN billing.inbox i ON i.event_id::text = o.body::jsonb #>> '{payload,commandId}'
WHERE o.body::jsonb->>'operationId' = :'pay'
  AND o.type IN ('payment.saved','payment.completed')
ORDER BY o.position;

SELECT l.journal_id,
       count(*) AS entry_count,
       sum(CASE WHEN l.direction = 'DEBIT' THEN l.amount ELSE -l.amount END) AS net
FROM billing.ledger_entries l
JOIN billing.payments p ON p.id = l.payment_id
WHERE p.public_id = :'pay'::uuid AND l.refund_id IS NULL
GROUP BY l.journal_id;

SELECT operation_id, kind FROM billing.money_journals
WHERE operation_id = :'pay'::uuid;

SELECT event_type, delivery_key, status
FROM notifications.notifications WHERE payment_uuid = :'pay'::uuid ORDER BY id;

ROLLBACK;
'@ | docker @SdiaCompose exec -T postgres psql -X -U payments -d payments -v ON_ERROR_STOP=1 -v "pay=$PaymentId" -f -
```

В `openbpm_command` должен быть тот же ID, который найден в outbox OpenBPM. `billing_reply` — новый ID. Для `SUCCEEDED` ищи запись `CAPTURE`, один журнал оплаты и нулевую сумму разницы дебета и кредита. Несколько строк в одном журнале представляют разные стороны одной проводки. Пустая выборка Notifications допустима, если у мерчанта нет webhook URL или обработка доставки ещё не догнала. [Применение платежа](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/PaymentService.java#L122) · [Проводки](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/util/AccountingHelper.java#L68)

### Проверь, где сейчас отчёт

Проверь, дошёл ли платёж до модели чтения и какие данные там уже видны. Сравни их с результатом в сервисе, который сохраняет денежный эффект.

```powershell
@"
SELECT position, event_id, type,
       JSONExtractString(payload,'status') AS status,
       JSONExtractUInt(payload,'version') AS version
FROM reporting.event_log
WHERE operation_id = toUUID('$PaymentId')
   OR JSONExtractString(payload,'paymentId') = '$PaymentId'
ORDER BY position;

SELECT position, event_id, kind, version, status
FROM reporting.projection
WHERE payment_id = toUUID('$PaymentId')
ORDER BY position;
"@ | docker @SdiaCompose exec -T clickhouse sh -c 'exec clickhouse-client --user reporting --password "$CLICKHOUSE_PASSWORD" --database reporting --multiquery'
```

`event_id` из журнала можно искать в проекции. Версия снимка и позиция доставки отвечают на разные вопросы. Повтор, прошедший с новой позицией, не должен сделать вторую оплату в отчёте. Для вебхука `SENT` — агрегированный факт успешной доставки по платежу, а отдельные попытки остаются у Notifications. [Журнал и проекция](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/resources/reporting.sql) · [Правила выбора строки](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/ReportService.java#L26)

## 3. Сравни две BPMN-модели

В двух моделях одни и те же решения могут быть отражены разными шагами. Сравни, где процесс ждёт, чем продолжается и как показывает отказ.

1. Через [лабораторную Camunda 8](../camunda/README.md) найди в заказе ожидание оплаты, таймер, boundary event и worker. Для раннего `PaymentReceived` открой [тест заказа](../../../src/test/java/ru/learn/interview/CamundaLabIntegrationTest.java).
2. В SDIA открой [тест `PaymentSagaModelTest`](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/test/java/com/sdia/openbpm/PaymentSagaModelTest.java#L46). До `paymentSaved` задачи провайдера нет. После корреляции появляется `provider-charge`. Только `paymentCompleted` с `SUCCEEDED` вызывает `payment.postprocess`. Сравни это с Job API лабораторной.
3. Перейди к тесту позднего результата. Отметь на схеме прерываемый подпроцесс и две стрелки к постобработке. Затем открой [фактическую гонку HTTP и колбэка](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/ChargeWorker.java#L112). В какой момент проверяется, что external task ещё существует?

Из корня SDIA тест модели можно запустить с JDK 21 и Maven.

```powershell
mvn -pl sdia-openbpm -am '-Dtest=PaymentSagaModelTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

## 4. Проверь себя после чтения

Вопросы ниже проверяют, можешь ли ты по одному UUID объяснить путь платежа, источник каждого факта и результат сбоя между шагами.

| Ситуация | Что искать первым |
| --- | --- |
| HTTP оборвался после запуска | `accepted_payments` по мерчанту и ключу. Повтор того же запроса должен идти с прежним ключом. |
| `published_at` есть, BPMN ещё стоит | Получателя, ответ с правильным `commandId` и текущее ожидание. |
| Платёж `SUCCEEDED`, отчёт старый | Один `eventId` по пути Billing outbox → `event_log` → `projection`. |
| Возврат `FAILED`, резерв остался | `refund_compensations`, после чего сверить `reserved` и баланс. |
| К какой строке привязать лог | Публичный UUID и `eventId` для бизнес-цепочки. `X-Operation-Id` Gateway и `traceparent` помогают связать технические наблюдения, но могут иметь другие значения. |

Для опытов с отключением потребителя используй отдельный Compose-проект. Готовые сценарии и исходные условия есть в [протоколе отказов](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md) и [карте проверок](../../theory/architecture/cases/sdia/verification.md).
