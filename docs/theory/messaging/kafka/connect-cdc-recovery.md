# Kafka Connect и CDC: как доказать, что после сбоя ничего не пропало

[Брокеры](../README.md) · [Outbox и CDC](../event-delivery/README.md#9-outbox-и-cdc) · [Replay потребителя Kafka](replay-recovery.md) · [PostgreSQL: WAL и восстановление](../../data/postgresql/recovery.md)

У Billing переключился PostgreSQL. Витрина замолчала, Connect показывает `FAILED`, а группа читателей Kafka уверенно проходит хвост. *Почему нельзя просто сбросить offset группы?* Потому что она читает то, что Kafka уже получила. Если Debezium больше не читает WAL от нужной границы, **пропущенные события могут вообще не появиться в Kafka**.

## У Connect свой кластер и своя точка продолжения

Distributed worker — процесс Kafka Connect. Workers с одним `group.id` распределяют коннекторы и задачи между собой. Коннектор описывает источник, параметры и создание задач; task выполняет перенос. Для PostgreSQL в Debezium 3.1 это **одна задача на коннектор**, увеличение `tasks.max` не распараллелит декодирование одного источника. Ещё один worker нужен для замены умершего, а не для второго активного читателя того же слота. Конфигурация `plugin.path`, версии и права должны быть совместимы на всех workers, на которые при перераспределении может попасть task.

| Служебный топик distributed Connect | Что хранит | Что будет при потере |
| --- | --- | --- |
| `config.storage.topic` | Конфигурации коннекторов и задач; один раздел, compacted | Workers не смогут восстановить, что именно запускать |
| `offset.storage.topic` | Позиции источников, сохранённые Connect; compacted | Повтор или новый snapshot зависят от коннектора и его режима. Это не offset группы downstream |
| `status.storage.topic` | Статусы коннекторов и задач; compacted | Теряется часть наблюдаемого состояния, это не хранилище бизнес-фактов |

Кластер workers и его три топика должны быть согласованы. Новый `group.id` со старыми служебными топиками не образует независимый стенд. Нельзя считать internal topics временным кешем и удалять их при перезапуске. На одном учебном брокере replication factor 1 допустим; он не демонстрирует переживание потери узла брокера. **`GET /connectors/<name>/status` — проверка и коннектора, и каждой task; RUNNING не равно «всё уже опубликовано».** Сними также позицию и подтверждение доставки контрольной записи. [Руководство Kafka Connect 3.9](https://kafka.apache.org/39/kafka-connect/user-guide/) · [Конфигурация Debezium 3.1 PostgreSQL](https://debezium.io/documentation/reference/3.1/connectors/postgresql.html).

## Три шкалы, у которых нельзя вычитать числа друг из друга

WAL, позиции коннектора и offsets Kafka относятся к разным журналам. Каждый показатель нужно читать в координатах того компонента, который его хранит.

| Шкала | Как посмотреть | Что означает |
| --- | --- | --- |
| Connect source offset | `GET /connectors/<name>/offsets`, журнал task; интерпретировать поля по версии коннектора | Какой checkpoint источника переживает перезапуск Connect. В нём могут быть LSN и метки snapshot. Не передвигай отдельное поле как целый указатель |
| PostgreSQL WAL/LSN и slot | Подлинная история primary/standby и `pg_replication_slots` | `restart_lsn` ограничивает, какой WAL ещё нужен слоту; `confirmed_flush_lsn` — что подтвердил логический клиент. Ни то ни другое не доказывает применение отчёта |
| Kafka consumer-group offset | `kafka-consumer-groups --describe` для нужной группы, topic/partition, авторитетный sink | Откуда потребитель продолжит читать записи конкретной партиции. Нулевой lag не покрывает ещё не опубликованные из БД события |

Позиция в WAL и offset партиции связаны **конкретной записью**, а не арифметикой. Запиши для контрольного факта ID и версию владельца, source metadata, topic/partition/offset, факт применения в sink и время. Один LSN не обязан быть уникальным ID бизнес-события, а транзакция БД может породить несколько записей. Служебное состояние брокера и статус приложения не доказывают, что внешний денежный эффект был или не был выполнен.

## Смена primary: сначала ограждение, потом продолжение

При смене primary нужно остановить конкурирующий путь записи и определить продолжение для коннектора. Сопоставь позиции перед тем, как снова запустить поток изменений.

1. **Останови возникновение двух истин.** Оградить старый PostgreSQL от записи, включая фоновые jobs и уже открытые соединения. Штатно приостановить/остановить старый connector по плану и проверить, что старая task больше не пишет в выходные топики. `PUT /connectors/<name>/stop` выключает задачи; запрос не доказывает, что они уже остановились. Проверяй REST-статус, логи и отсутствие активного слота у старого читателя. Остановка CDC сама по себе не останавливает записи в БД: учти накопление WAL. Отключи боевые side effects для теневого потребителя.
2. **Докажи, что новая БД — продолжение нужной истории.** Совпавшее имя слота или DNS этого не доказывают. Сверь историю WAL и допустимый RPO: старый primary мог принять данные, которых нет у продвинутого standby. Они даже могли уже попасть в Kafka. Такие «осиротевшие» факты требуют сверки с авторитетным состоянием и внешними эффектами, а не автоматического replay.
3. **Сверь совместимость слота и позиции.** В PostgreSQL 17 возможны failover logical slots. Нужен slot, включённый для failover (Debezium 3.1 может создать его с `slot.failover=true`), физический slot к standby, `hot_standby_feedback`, `sync_replication_slots` и корректные параметры соединения. На primary `synchronized_standby_slots` помогает не дать логическому читателю обогнать соответствующий физический standby, но добавляет зависимость от его прогресса. Синхронизация слотов асинхронна: перед promotion проверь, что slot подготовлен на кандидате, а нужная история пригодна для продолжения. `failover=true` не заменяет проверку. На PostgreSQL ≤16 не приписывай этому флагу свойства PostgreSQL 17.
4. **Переключай один writer в поток.** Если можно продолжить, сохраняй идентичность источника и коннектора, действующие internal topics, имя слота, publication и `topic.prefix`. Меняй endpoint только по согласованному runbook; не придумывай offset и не сбрасывай его через REST ради зелёного статуса. Для логического `START_REPLICATION` сервер начинает не раньше `confirmed_flush_lsn` слота, даже если запросили более ранний LSN. Поэтому «старый WAL есть на месте» и «можно дочитать нужный интервал через этот slot» — не одно и то же.
5. **Проверь перед разблокировкой.** В учётной записи восстановления сохрани старый/новый endpoint и идентичность, версии, slot state и исходный checkpoint без секретов, cutoff по всем выходным партициям, набор контрольных бизнес-ID и дополнительное сравнение с владельцем. Проверь ранние/поздние версии, удаление, неизвестную попытку и отсутствие второго эффекта. Разрешай чтение/запись отдельно, по проверенным условиям.

Диагностика слота на PostgreSQL 17 (в разрешённой сессии, только чтение):

```sql
SELECT slot_name, database, plugin, active, restart_lsn,
       confirmed_flush_lsn, wal_status, safe_wal_size, temporary, failover, synced,
       invalidation_reason
FROM pg_replication_slots
WHERE slot_name = 'learn_orders_slot';
```

На standby перед promotion проверяй готовность синхронизированного **постоянного** слота, в том числе `synced`, `temporary` и `invalidation_reason`; не требуй `synced=true` от обычного слота на primary и не интерпретируй один флаг без серверной роли и истории. `wal_status='lost'` не исправляется переносом offset группы. [PostgreSQL 17: failover логической репликации](https://www.postgresql.org/docs/17/logical-replication-failover.html) · [Условия синхронизации слотов](https://www.postgresql.org/docs/17/logicaldecoding-explanation.html) · [Поля слота](https://www.postgresql.org/docs/17/view-pg-replication-slots.html) · [Протокол START_REPLICATION](https://www.postgresql.org/docs/17/protocol-replication.html).

## Возобновить, перечитать или взять новый снимок

Способ продолжения зависит от доступной позиции и от того, сохранилась ли нужная история. Сравним требования к возобновлению, перечитыванию и новому снимку.

| Что произошло | Решение | Как доказать |
| --- | --- | --- |
| Connect остановился, но тот же источник и валидный slot могут покрыть checkpoint | **Resume CDC:** прежняя идентичность, текущие source offsets, один активный writer | Streaming, а не новый первоначальный snapshot; контрольные поздние ID появились; повтор того же эффекта допустим или дедуплицируется |
| События в выходных топиках есть, ошиблась аналитическая проекция | **Kafka replay:** изолированный reader/sink, проверенный диапазон Kafka | Сверка входа и результата на одинаковом cutoff; source connector и слот не трогаем |
| WAL для продолжения потерян, нужна актуальная копия таблиц | **Re-snapshot:** согласованный срез и поток изменений после него, новое поколение витрины | Сверка покрытия, включая удаления; прежнее состояние не подмешано по умолчанию |
| WAL потерян, а требование — восстановить каждый переход или внешний факт | **Архив и сверка:** взять проверяемый исторический след, отметить невосстановимое | Snapshot текущих строк не восстановит «создали → удалили» или промежуточный статус. Это разрыв контракта, а не штатный успех |

В Debezium 3.1 `initial` строит начальный снимок, когда подходящих предыдущих offsets нет; `when_needed` может выбрать снимок и при недоступной записанной позиции; `no_data` не восстанавливает историческое состояние. При отсутствии checkpoint начало будет зависеть от точки создания слота. Не включай другой режим «чтобы заработало», пока не решишь, куда попадут повторные `op=r` и каким потребителям это разрешено. Прерванный **initial snapshot** может начать снимок заново; incremental snapshot устроен по чанкам, у него другие правила. Для нового поколения сохрани границу snapshot/stream так, чтобы изменение между чтением таблиц и подпиской не исчезло. [Режимы и механизм snapshot Debezium 3.1](https://debezium.io/documentation/reference/3.1/connectors/postgresql.html).

## Практика: одна остановка worker, два источника доказательств

Это **отдельный учебный профиль**, а не готовый сервис в корневом `compose.yaml`. Сохрани следующий YAML как `cdc-overlay.yaml` **вне репозитория** и подставь его абсолютный путь в `$overlay`. Он использует существующий broker `apache/kafka:3.9.0` из [корневого Compose](../../../../compose.yaml) и добавляет PostgreSQL 17 и официальный образ Connect серии Debezium 3.1. В [release notes 3.1](https://debezium.io/releases/3.1/release-notes) указаны Connect 3.9.0 и тестирование с брокерами 3.9.0. Образы `postgres:17` и `connect:3.1` — теги серии; для воспроизводимости запиши фактически скачанные digest и версии. Порт 9092 корневого Compose должен быть свободен; не останавливай ради опыта другие проекты. Connect REST привязан к loopback, малые RF и пароль ниже предназначены **только для пустого локального стенда**. Отдельная учётная роль с минимальными правами и аутентификация REST для эксплуатации здесь не моделируются.

```yaml
services:
  cdc-db:
    image: postgres:17
    profiles: [cdc]
    command: ["postgres", "-c", "wal_level=logical"]
    environment:
      POSTGRES_DB: cdc_lab
      POSTGRES_USER: cdc_lab
      POSTGRES_PASSWORD: local-only-cdc
    healthcheck:
      test: ["CMD", "pg_isready", "-h", "127.0.0.1", "-U", "cdc_lab", "-d", "cdc_lab"]
      interval: 3s
      timeout: 3s
      retries: 20
  connect:
    image: quay.io/debezium/connect:3.1
    profiles: [cdc]
    depends_on:
      kafka:
        condition: service_healthy
      cdc-db:
        condition: service_healthy
    ports:
      - "127.0.0.1:18083:8083"
    environment:
      BOOTSTRAP_SERVERS: kafka:29092
      GROUP_ID: learn-cdc-lab
      CONFIG_STORAGE_TOPIC: learn-cdc-config
      OFFSET_STORAGE_TOPIC: learn-cdc-offset
      STATUS_STORAGE_TOPIC: learn-cdc-status
      CONNECT_CONFIG_STORAGE_REPLICATION_FACTOR: "1"
      CONNECT_OFFSET_STORAGE_REPLICATION_FACTOR: "1"
      CONNECT_STATUS_STORAGE_REPLICATION_FACTOR: "1"
      CONNECT_OFFSET_STORAGE_PARTITIONS: "1"
      CONNECT_STATUS_STORAGE_PARTITIONS: "1"
      CONNECT_KEY_CONVERTER_SCHEMAS_ENABLE: "false"
      CONNECT_VALUE_CONVERTER_SCHEMAS_ENABLE: "false"
      OFFSET_FLUSH_INTERVAL_MS: "1000"
```

Из корня Learn задай новый `-p`, не использованный раньше, и при необходимости проверь синтаксис `docker compose ... config --quiet`. Запусти только указанные сервисы:

```powershell
$overlay = Join-Path $env:TEMP 'cdc-overlay.yaml'
$dc = @('compose','-p','learn-cdc-drill','-f','compose.yaml','-f',$overlay,'--profile','cdc')
docker @dc up -d --wait kafka cdc-db connect
$api = 'http://127.0.0.1:18083'
Invoke-RestMethod "$api/"
Invoke-RestMethod "$api/connector-plugins" |
    Where-Object class -eq 'io.debezium.connector.postgresql.PostgresConnector'
```

Если REST ещё не готов, дождись положительного ответа, проверь логи при ошибке. `/connectors/.../offsets` используй только после проверки версии worker. Создай таблицу, начальную строку и publication до регистрации:

```powershell
docker @dc exec -T cdc-db psql -v ON_ERROR_STOP=1 -U cdc_lab -d cdc_lab -c "CREATE TABLE orders (id int PRIMARY KEY, version int NOT NULL); INSERT INTO orders VALUES (1,1); CREATE PUBLICATION learn_orders_pub FOR TABLE orders;"
$config = @{
  'connector.class' = 'io.debezium.connector.postgresql.PostgresConnector'
  'database.hostname' = 'cdc-db'
  'database.port' = '5432'
  'database.dbname' = 'cdc_lab'
  'database.user' = 'cdc_lab'
  'database.password' = 'local-only-cdc'
  'topic.prefix' = 'learncdc'
  'plugin.name' = 'pgoutput'
  'slot.name' = 'learn_orders_slot'
  'publication.name' = 'learn_orders_pub'
  'publication.autocreate.mode' = 'disabled'
  'table.include.list' = 'public[.]orders'
  'snapshot.mode' = 'initial'
}
Invoke-RestMethod "$api/connectors/learn-orders/config" -Method Put -ContentType 'application/json' -Body ($config | ConvertTo-Json)
Invoke-RestMethod "$api/connectors/learn-orders/status" | ConvertTo-Json -Depth 8
```

1. После RUNNING task прочитай топик и найди `op=r`, `after.id=1`, версия 1. Дождись, пока `GET /connectors/learn-orders/offsets` покажет сохранённый checkpoint и по логу завершился начальный snapshot. Сними позицию слота предыдущим SQL; не сравнивай её число с offset записи Kafka.
2. Останови **только** Connect, не трогай БД или Kafka. Вставь второй заказ и увеличь версию первого. Проверь, что при остановленном worker изменения есть в PostgreSQL, а выходной поток не обновляется им. Запусти прежний контейнер Connect, не регистрируй новый коннектор.

```powershell
docker @dc stop connect
docker @dc exec -T cdc-db psql -v ON_ERROR_STOP=1 -U cdc_lab -d cdc_lab -c "INSERT INTO orders VALUES (2,1); UPDATE orders SET version=2 WHERE id=1;"
docker @dc start connect
```

Команда чтения показывает три записи на чистом стенде; её можно сначала вызвать с `--max-messages 1` для снимка. Не считай соблюдение ровно трёх записей абсолютной гарантией: при повторной доставке дочитай больший диапазон и сравни ключи/версии. Тайм-аут команды — не свидетельство, что Kafka ничего не получила; сравни логи, position и статус.

```powershell
docker @dc exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:29092 --topic learncdc.public.orders --from-beginning --max-messages 3 --timeout-ms 12000 --property print.key=true
Invoke-RestMethod "$api/connectors/learn-orders/offsets" | ConvertTo-Json -Depth 8
```

Ожидание на чистом прогоне: снимок 1/v1, затем вставка 2/v1 (`op=c`) и обновление 1/v2 (`op=u`); итоговая проекция {1:v2, 2:v1}. Не требуй глобального порядка при чтении разных партиций. Остановить свой опыт можно через `docker @dc stop connect cdc-db kafka`; профиль не предлагает удаление томов, reset offsets или удаление слота.

**Граница опыта:** один broker, одна БД и один worker проверяют первичный snapshot, сохранённый checkpoint и возобновление после остановки **Connect**, не штатный PostgreSQL failover, потерю WAL, SLA или exactly-once для внешнего sink. Для этих случаев нужен отдельный многосерверный стенд и доказательство из предыдущих разделов.

## Контрольный инцидент: какой путь выбрать?

Checkpoint коннектора соответствует позиции D в прежней истории. На Kafka читатель дошёл до конца; у владельца есть 3 операции: A/v3, B/v2 и C/v1. Витрина отвечает A/v3, B/v1 и D/v1. Отчётный count совпал.

- **Вариант 1:** standby содержит нужный WAL и catalog history; подготовленный logical slot действительно может продолжить от D. Что выключить и что не трогать?
- **Вариант 2:** slot утерян и новый создан уже после B/v2. В Kafka этого события нет. Нужно только текущее состояние.
- **Вариант 3:** B/v2 затем удалили, а контракт требует показать каждое изменение для аудита.

<details>
<summary>Ответ Tech Lead и минимальные доказательства</summary>

**1.** Оградить старые writer и подтвердить восстановление checkpoint у одного task; не сбрасывать consumer offsets ради источника. Контрольная запись после границы доказывает маршрут до Kafka; затем отдельно сверить версии A/B/C и отсутствие D на одном срезе. Одна лишь равная длина витрины не ловит подмену C на D.

**2.** Перечитывание Kafka не создаст B/v2. У текущей проекции новое поколение начинает с авторитетного снимка и согласованной границы будущих изменений. Если переиспользовать старую таблицу простыми upsert, из неё не уйдёт D, которого уже нет в источнике. Нужны построение отдельно либо явная проверка/снятие отсутствующих ключей. Публикуй после сверки множества ID, версий, удалений и контрольных сумм; остановленный поток не должен вызвать реальные уведомления при пересчёте.

**3.** Текущий snapshot не доказывает ни B/v2, ни его удаление. Ищи отдельный надёжный архив, журнал владельца или подтверждённые внешние факты; если полноценный переход недоказуем, фиксируй пробел истории. Не придумывай «событие по правдоподобию». [Сверка при неизвестном результате](../../data/storage-design/payment-reconciliation.md).

</details>
