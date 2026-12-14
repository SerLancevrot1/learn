# Kafka: журнал, группы потребителей и транзакции

[Брокеры сообщений](../README.md) · [Лабораторные Java](../../../../src/main/java/ru/learn/kafka/README.md) · [Стенд с тремя брокерами](../../../labs/kafka/README.md)

[Replay и восстановление offset](replay-recovery.md) · [Восстановление Kafka Connect и CDC](connect-cdc-recovery.md) · [Kafka Streams и контракты](streams-and-contracts.md)

После ускорения consumer платежи обрабатываются быстрее, но после рестарта появляются повторные проводки. *Какой этап подтвердили: запись в журнале, позицию группы или бизнес-результат?* **У каждой из этих гарантий своя граница.** Ни одна настройка Kafka не превращает вызов внешней системы в транзакцию Kafka.

## 3. Устройство Kafka

Топик делится на партиции. Партиция — упорядоченный журнал с собственными offsets. Продвижение offset группы не удаляет данные: retention удаляет сегменты по настроенным ограничениям, а compaction постепенно убирает старые версии по ключу. Compaction служит восстановлению состояния по ключу, а не мгновенной дедупликации или сохранению полной истории.

### 3.3. KRaft и Kafka 4.x

KRaft использует кворум контроллеров для метаданных кластера. В Kafka 4.0 режим ZooKeeper удалён. **Кворум метаданных и репликация данных партиции решают разные задачи.** При планировании обновления проверь фактическую версию брокера, клиента, поддерживаемые протоколы и состояние миграции; клиентские defaults проверяй отдельно.

## 4. Producer: ключи, acks, идемпотентность

Producer выбирает, куда попадёт запись, и ждёт результат отправки. От ключа и настроек зависят порядок, подтверждение и поведение при повторе.

### 4.1. Ключ и партиционирование

Ключ `paymentId` позволяет направлять события платежа в одну партицию при согласованном partitioner и неизменном разбиении. Горячий ключ из-за этого перегружает одну партицию; случайное распределение повышает параллелизм ценой порядка. Изменение числа партиций может отправить новые записи ключа в другую партицию. Для критичного порядка заранее спланируй переход: например, разграничь версии потока и дочитай старый перед переключением ключа.

### 4.2. acks, ISR и min.insync.replicas

Лидер реплицирует журнал. `acks=all` ждёт подтверждения от ISR (реплик, считающихся синхронными), а `min.insync.replicas` при `acks=all` ограничивает минимальный размер ISR для принятия записи. При RF=3 и min ISR=2 ожидаем приём при доступном лидере и двух ISR; при одном ISR запись должна быть отклонена. Это осознанный обмен доступности записи на сохранность, а не обещание «всегда ждём все три брокера». После сетевого тайм-аута исход записи может быть неизвестен.

### 4.3. Идемпотентный producer и значения по умолчанию

Идемпотентный producer защищает от дублирования собственных повторов в пределах механизма producer ID и последовательности на партиции. Он не распознаёт повторную пользовательскую команду от другого процесса. В стандартном Java producer Kafka 3.0+ `acks=all` и `enable.idempotence=true` по умолчанию, если с идемпотентностью не конфликтует явная настройка. Для неё требуются `acks=all`, ненулевые retries и `max.in.flight.requests.per.connection ≤ 5`. **Смотри эффективную конфигурацию клиента**, включая настройки фреймворка. [Конфигурация producer](https://kafka.apache.org/44/configuration/producer-configs/).

## 5. Consumer groups и offset

В обычной группе партиция назначена не более чем одному участнику; отдельная группа читает журнал независимо. При 12 партициях и 15 равноправных участниках максимум 12 получают работу. При этом горячую партицию не ускоряет добавление пустующего экземпляра.

### 5.2. Rebalance и KIP-848

При изменении участников или топологии назначения меняются. Классический протокол координирует перераспределение через группу; cooperative assignor уменьшает число одновременно отозванных партиций. Новый consumer group protocol (KIP-848) переносит расчёт назначения на сторону брокера и меняет характер перераспределения; не путай его с выбором cooperative assignor. Проверяй поддерживаемые версии и `group.protocol`. При отзыве партиции останови приём её работы, ограничь ожидание выполняемых задач, не подтверждай неполный прогресс, учитывай повтор на новом владельце.

### 5.3. Commit offset и lag

Успешная обработка записи `42` обычно позволяет закоммитить `43`, то есть позицию **следующей** записи. `position` после `poll` может продвинуться раньше бизнес-обработки. Lag по offsets показывает отставание позиции; большой lag не всегда равен числу реально видимых необработанных записей. Смотри **lag и возраст** по партициям, а также скорость входа и успешных эффектов. Reset offset переигрывает доставку или пропускает данные; сначала согласуй эффект и проверку дедупликации, не используй reset как способ сделать график зелёным.

## 6. Порядок сообщений

Kafka сохраняет порядок журнала **внутри партиции**, но worker pool и retry topic могут закончить более позднюю операцию раньше ранней. Если статус заявки не должен вернуться из `PAID` в `CREATED`, обеспечь последовательность по ключу в обработчике либо пусть владелец состояния проверяет версию и допустимый переход. Дубли и нарушение порядка требуют разных проверок.

## 7. Гарантии доставки и транзакции

Гарантии доставки описывают, какие повторы и потери возможны относительно обработки. Разберём, как транзакция связывает входную позицию с выходными записями в Kafka.

### 7.1. Три гарантии

Сопоставь точки сбоя с тем, какие записи переживут повтор или могут остаться без обработки. Так проще отличить три заявляемые гарантии.

| Когда зафиксирован прогресс | Что видим после падения |
| --- | --- |
| До эффекта, at-most-once | Эффект может быть потерян |
| После эффекта, at-least-once при доступности данных и повторах | Эффект мог уже произойти; нужен безопасный повтор |
| Kafka → обработка → Kafka в одной транзакции | Выходные записи и offsets фиксируются или не фиксируются вместе; downstream читает через `read_committed` |

### 7.2. Транзакции Kafka

**Транзакция Kafka объединяет записи в нескольких партициях одного кластера и, при необходимости, offsets входной consumer group в один commit.** Читатели с `isolation.level=read_committed` получают подтверждённые транзакционные записи и обычные записи.

- **Атомарная публикация.** Сервис пишет заказ в `orders` и аудит в `order-audit`. Если вторая отправка ломается, abort скрывает первую запись от читателей с `read_committed`.
- **Consume → transform → produce.** Worker читает заказ с offset `42`, публикует результат и сохраняет для группы позицию `43` в той же транзакции. При падении до commit результат остаётся невидимым для `read_committed`, а позиция группы остаётся прежней. После успешного commit доступны результат и новый прогресс группы. Тело обработчика может исполниться повторно.

| Граница эффекта | Как обеспечить согласованность |
| --- | --- |
| Kafka → Kafka в одном кластере | Выход и прогресс входной группы в одной Kafka-транзакции. Для Kafka Streams применяется тот же принцип, включая [состояние топологии](streams-and-contracts.md). |
| Kafka → PostgreSQL | Inbox и бизнес-изменение в одной транзакции БД, commit offset после commit БД. [Идемпотентный consumer и Inbox](../event-delivery/README.md#8-идемпотентный-consumer-и-inbox). |
| PostgreSQL → Kafka | Бизнес-изменение и запись события в одной транзакции БД, затем публикация через relay или CDC. Повторы обрабатываются по ID события. [Outbox и CDC](../event-delivery/README.md#9-outbox-и-cdc). |
| Kafka → HTTP | Ключ идемпотентности на стороне получателя и способ проверить результат при тайм-ауте. |

#### Что происходит у брокера

Проследи, как брокер принимает и хранит транзакционные записи и в какой момент читатель может их увидеть.

1. **Инициализация.** По `transactional.id` клиент находит transaction coordinator. В `initTransactions()` координатор разрешает состояние предыдущей транзакции с тем же ID и выдаёт producer ID (`PID`) и `epoch`. Epoch позволяет отклонять запросы прежнего экземпляра producer. Поэтому одновременно работающим producer нужны разные ID, а замене того же логического producer можно назначить прежний ID.
2. **Запись.** После `beginTransaction()` вызовы `send()` добавляют записи в журналы целевых партиций. Координатор отслеживает участвующие партиции и хранит метаданные в реплицируемом топике `__transaction_state`. Если вызван `sendOffsetsToTransaction()`, group coordinator записывает ожидающие фиксации offsets в партицию `__consumer_offsets`. Эта партиция также участвует в транзакции.
3. **Завершение.** По `commitTransaction()` или `abortTransaction()` координатор сохраняет решение в журнале транзакций и отправляет лидерам участвующих партиций запрос на запись маркера `COMMIT` или `ABORT`. Маркер распространяется вместе с журналом. При смене координатора брокер может продолжить завершение по сохранённому состоянию.
4. **Чтение.** Откат оставляет уже записанные данные в журнале до их обычного удаления политиками хранения. `read_uncommitted` может вернуть эти записи, а `read_committed` пропускает их по метаданным об отменённых транзакциях. Приложение не получает служебные маркеры. Пока исход транзакции не стабилен, чтение ограничивает [Last Stable Offset](#read-committed-молчит-хотя-в-топик-продолжают-писать).

[Протокол транзакций, KIP-98](https://cwiki.apache.org/confluence/spaces/KAFKA/pages/66854913/KIP-98%2B-%2BExactly%2BOnce%2BDelivery%2Band%2BTransactional%2BMessaging) · [Проверка членства в группе, KIP-447](https://cwiki.apache.org/confluence/spaces/KAFKA/pages/103093950/KIP-447%2BProducer%2Bscalability%2Bfor%2Bexactly%2Bonce%2Bsemantics).

#### Как использовать Java API

Задай producer `transactional.id`. Эта настройка требует идемпотентного режима. Настрой у входного consumer `enable.auto.commit=false`, а у читателей транзакционных топиков, включая входной consumer при транзакционном источнике, — `isolation.level=read_committed`. Подпиши входной consumer через `subscribe`, чтобы он участвовал в группе. Перед первой транзакцией один раз вызови `producer.initTransactions()`.

В примере `consumer` и `producer` работают с ключами и значениями типа `String`. Одна транзакция охватывает пакет из одного `poll()`.

```java
var records = consumer.poll(Duration.ofMillis(500));
if (!records.isEmpty()) {
    var offsets = new HashMap<TopicPartition, OffsetAndMetadata>();
    producer.beginTransaction();
    for (var record : records) {
        producer.send(new ProducerRecord<>("orders.processed", record.key(),
                "processed:" + record.value()));
        var partition = new TopicPartition(record.topic(), record.partition());
        offsets.put(partition, new OffsetAndMetadata(record.offset() + 1));
    }
    producer.sendOffsetsToTransaction(offsets, consumer.groupMetadata());
    producer.commitTransaction();
}
```

Здесь обрабатывается весь пакет последовательно. Offset хранит следующую позицию **для каждой партиции**. Если `42` и `44` обработаны, а `43` ещё нет, безопасная позиция равна `43` при условии, что выход для `44` тоже не фиксируется этой транзакцией. Отдельные `commitSync()` и `commitAsync()` обходят общую границу. Для атомарной публикации без входного consumer достаточно `beginTransaction()` → `send()` → `commitTransaction()`.

| Сбой | Действие |
| --- | --- |
| Ошибка обработки или другая ошибка, после которой API допускает abort | Вызови `abortTransaction()`. Перед повтором верни локальную позицию consumer к началу отменённого пакета на всё ещё назначенных партициях либо пересоздай consumer с той же группой и возобновись с сохранённых offsets. `poll()` уже сдвинул локальную позицию. |
| Группа отклонила offsets из-за устаревшего членства (`CommitFailedException`) | Отмени транзакцию. Продолжи обработку после восстановления актуального назначения партиций. |
| `ProducerFencedException` или другая фатальная ошибка producer | Закрой producer. При fencing проверь, кто владеет `transactional.id`, прежде чем снова создавать producer с этим ID. |
| `commitTransaction()` завершился `TimeoutException` | Commit уже мог быть принят. Повтори тот же вызов в пределах бюджета либо закрой producer. Для Kafka → Kafka после переинициализации возобновись с подтверждённых offsets группы. Для публикации без входной группы учитывай возможный ранее успешный commit при повторе команды. |

`commitTransaction()` дожидается отправок и выдаёт ошибку при неуспешной отправке из этой транзакции. Время открытой транзакции ограничивает `transaction.timeout.ms`, верхний предел задаёт брокер через `transaction.max.timeout.ms`. Время блокировки `commitTransaction()` ограничивает `max.block.ms`, а интервал между вызовами `poll()` — `max.poll.interval.ms`. Подбирай размер пачки так, чтобы обработка и commit укладывались в эти ограничения. Длинные транзакции задерживают чтение через LSO, а частые мелкие транзакции увеличивают долю запросов к координатору и маркеров.

[KafkaProducer API](https://kafka.apache.org/39/javadoc/org/apache/kafka/clients/producer/KafkaProducer.html) · [Настройки producer](https://kafka.apache.org/39/configuration/producer-configs/) · [Настройки consumer](https://kafka.apache.org/39/configuration/consumer-configs/) · [Настройки брокера](https://kafka.apache.org/39/configuration/broker-configs/).

#### Как использовать Spring Kafka

В Spring Kafka нужно связать настройки producer, listener и границу завершения операции. По примерам видно, кто управляет транзакцией и повтором.

- В Spring Boot задай `spring.kafka.producer.transaction-id-prefix` с уникальным префиксом на экземпляр приложения. Для потребителей транзакционных топиков задай `spring.kafka.consumer.isolation-level=read_committed`, для транзакционного контейнера — `spring.kafka.consumer.enable-auto-commit=false`.
- Для отдельной публикации используй `KafkaTemplate.executeInTransaction(...)`. В проекте [AtomicOrderPublisher](../../../../src/main/java/ru/learn/kafka/transactions/AtomicOrderPublisher.java) так пишет заказ и аудит в одной транзакции.
- Для Kafka → Kafka подключи `KafkaTransactionManager` к listener container. Контейнер открывает транзакцию перед listener, `KafkaTemplate.send()` в этой обработке использует тот же транзакционный producer, а после успешного возврата контейнер добавляет offsets и делает commit. Вызов `executeInTransaction()` внутри listener откроет отдельную транзакцию для этих отправок и лишит их общего commit с входными offsets. Исключение должно дойти до контейнера, чтобы тот откатил транзакцию и применил политику повторной обработки. Смотри `exactlyOnceKafkaListenerContainerFactory` в [KafkaListenerConfiguration](../../../../src/main/java/ru/learn/kafka/KafkaListenerConfiguration.java).

[Транзакции в Spring Kafka 3.3](https://docs.spring.io/spring-kafka/reference/3.3/kafka/transactions.html) · [Exactly-once в listener container](https://docs.spring.io/spring-kafka/reference/3.3/kafka/exactly-once.html).

### Разбор гарантий доставки Kafka

На тесте останови мыслительный эксперимент в двух местах: (1) до commit эффекта, (2) после commit эффекта, но до сохранения позиции. Во втором случае новый владелец снова получает запись; корректность проверяй по бизнес-таблице, а не по числу вызовов listener. [At-least-once, Inbox и тесты доставки](../event-delivery/README.md#8-идемпотентный-consumer-и-inbox).

### Разбор транзакций Kafka

В практикуме есть три опыта на Embedded Kafka. Проверь публикацию в два топика, видимость результата после abort и повторную обработку в Spring listener. Предскажи, что прочитает каждый consumer и каким станет committed offset группы. Команда запуска и точки входа собраны в разделе [Kafka на практике — Транзакции](../../../../src/main/java/ru/learn/kafka/README.md#3-транзакции). Для отказа лидера есть [отдельный трёхброкерный стенд](../../../labs/kafka/README.md).

### READ COMMITTED молчит, хотя в топик продолжают писать

На партиции offset 40 завершён, транзакция открыта с 41, после неё пришла обычная запись 42. *Когда её увидит consumer с `read_committed`?* Не сейчас: видимая граница **LSO** (last stable offset, здесь следующая позиция 41) стоит у первой открытой транзакции. Даже запись 42, которая сама не входит в эту транзакцию, ждёт движения границы в этой партиции.

В терминах `KafkaConsumer.endOffsets()` LSO — **исключающая** граница. Consumer может получить записи с offsets меньше LSO. LSO равен минимуму из high watermark и offset первой записи незавершённой транзакции. Если незавершённых транзакций нет, LSO равен high watermark.

| Граница | Что измеряем | Что не следует из числа |
| --- | --- | --- |
| High watermark | Доступный реплицированный хвост для `read_uncommitted` | `read_committed` не обязан видеть его сейчас |
| LSO | Видимая конечная позиция для consumer с `read_committed` | Пустой fetch не означает отсутствие записей после границы |
| Consumer position / committed offset | Следующая позиция чтения / сохранённая позиция возобновления | Запись в БД могла ещё не состояться; committed offset надо читать вместе с обработкой |

После commit транзакции оба результата могут стать видимы; после abort её запись пропускается, обычная 42 становится видна. Не переключай в `read_uncommitted` ради нулевого lag: это меняет контракт и допускает отменённые записи. Сопоставь возраст самой старой открытой транзакции, позицию LSO, реплицированный хвост и время до бизнес-результата. Метрика fetch lag у `read_committed` может измерять до LSO и скрыть свежесть, если смотрят только клиентский график.

**Практика:** в [KafkaExactlyOnceIntegrationTest](../../../../src/test/java/ru/learn/kafka/KafkaExactlyOnceIntegrationTest.java) метод `openTransactionDelaysVisibilityOfLaterNonTransactionalRecord` воспроизводит окно на Embedded Kafka. Предскажи два результата до завершения и после, затем объясни, когда добавление consumer не ускорит чтение. **Ответ:** «Проверю, ждём ли мы данных до LSO или бизнес-обработки после fetch. Увеличение пула не закроет чужую открытую транзакцию». [Kafka 4.4: KafkaConsumer и endOffsets](https://kafka.apache.org/44/javadoc/org/apache/kafka/clients/consumer/KafkaConsumer.html)

### Вопросы о транзакциях Kafka на собеседовании

Для каждого вопроса укажи, какие записи входят в транзакцию и кто читает их итог. Отдельно пройди случай с внешней базой.

<details>
<summary>Зачем нужны транзакции, если уже есть enable.idempotence=true?</summary>

Идемпотентный producer распознаёт повтор того же batch при сетевом ретрае по producer ID, epoch и последовательности в партиции. Транзакция задаёт общий исход нескольких отправок и позволяет добавить offsets группы в тот же commit. Две успешные транзакции с одним `eventId` всё равно могут записать два события. За уникальность бизнес-операции отвечает приложение.

</details>

<details>
<summary>send().get() вернул RecordMetadata. Потребитель уже видит запись?</summary>

Подтверждена отправка конкретной записи. `read_uncommitted` может прочитать её после репликации до итогового решения. `read_committed` получит её после успешного commit, когда LSO продвинется за её offset. Abort оставит её пропущенной, даже если `send()` ранее завершился успешно.

</details>

<details>
<summary>В одной транзакции записали два топика. Получит ли consumer обе записи в одном poll()?</summary>

Гарантирован общий итог commit или abort. Партиции читаются независимо, маркеры могут стать видимы в разное время, а `poll()` ограничен объёмом выдачи и назначением партиций. Если приложению нужно применить оба события вместе, спроектируй этот контракт явно, например передай оба изменения в одном сообщении.

</details>

<details>
<summary>Offset группы был 42. Обработчик отправил результат и упал, так и не вызвав commit. Что будет после восстановления?</summary>

После разрешения открытой транзакции группа возобновит чтение с `42`. Повтор может записать новый результат в журнал, а `read_committed` пропустит результат отменённой попытки. Если первая попытка уже успела списать деньги через HTTP, повтор может вызвать списание снова. Платёжный API должен узнавать тот же ключ операции.

</details>

<details>
<summary>Почему после запуска второй реплики появился ProducerFencedException? Как здесь связан rebalance?</summary>

Проверь, не получили ли два активных producer одинаковый `transactional.id`. Инициализация нового экземпляра с этим ID делает старый epoch недействительным. При rebalance данные из `consumer.groupMetadata()` позволяют group coordinator отклонить попытку закоммитить входные offsets со старым членством в группе.

</details>

<details>
<summary>Producer продолжает писать, consumer с read_committed ничего не получает. Что проверить?</summary>

Сравни LSO и high watermark по проблемным партициям, затем проверь возраст старейшей незавершённой транзакции и ошибки её producer. Если LSO отстал, даже более поздние обычные записи ждут завершения транзакции. Если границы совпадают, исследуй назначение партиций, позицию consumer и обработку после `poll()`.

</details>

<details>
<summary>commitTransaction() выбросил TimeoutException. Можно сразу сделать abort и отправить данные заново?</summary>

Брокер мог сохранить решение о commit, даже если клиент не дождался ответа. Java API допускает повтор того же `commitTransaction()` или закрытие producer. После восстановления Kafka → Kafka опирайся на committed offset группы. При публикации без входного offset повтор бизнес-команды требует защиты от дубля.

</details>

<details>
<summary>Spring сначала закоммитил PostgreSQL, а commit Kafka упал. Что произойдёт?</summary>

Изменение в PostgreSQL уже сохранено. Синхронизация двух Spring transaction managers задаёт порядок двух commit, поэтому процесс может упасть между ними. Для обработки входного события inbox позволяет безопасно пережить повтор, а для публикации после записи в БД outbox оставляет сохранённое событие для повторной отправки.

</details>

## 10. Обработка ошибок: retry, DLQ, fail-fast

При кратком сбое используй ограниченные повторы с backoff и jitter внутри общего бюджета. Если retry блокирует партицию, отложенный retry topic освобождает её, но меняет порядок. Невалидное событие отправляй в DLQ по явной политике с причиной, версией контракта и владельцем разбора. Не сохраняй offset раньше подтверждённой передачи в retry/DLQ, если иначе теряется работа. При раздельных записях повтор публикации возможен: уточни защиту от дублей. Переигрывание DLQ проверяй на ограниченной группе сообщений.

## 11. Share groups: очереди в Kafka

Share group подходит, когда внутри группы независимые workers могут одновременно получать записи одной партиции, а результат подтверждается по записи, не общим префиксом. Это другая модель; не переноси на неё ожидание обычного порядка обработки и не обещай отсутствие повторов. Проверь версию и состояние функции на том кластере, куда выкатываешься. Ниже сохранён отдельный пример для 4.4.0.

## 13. Пропускная способность Kafka

Пропускная способность зависит от размера работы на запись, числа партиций и скорости обработчика. Начнём с наблюдений, по которым можно выделить ограничивающий ресурс.

| Наблюдение | Что проверить до изменения |
| --- | --- |
| У producer много мелких запросов | Batch, сжатие, лимиты задержки. Больший batch может поднять throughput и задержку |
| Lag растёт у одной партиции | Распределение ключей и длительность обработки топ-ключей |
| Lag растёт везде, удлинилось ожидание БД | Бюджет соединений, время транзакций и число одновременно выполняемых работ; больше consumer может усугубить проблему |
| Растёт lag при частых перераспределениях | Время обработки пакета относительно poll, сбои клиентов и длительность rebalance |

### Параллельная обработка: какой offset можно сохранить

Из пакета `42, 43, 44` готовы 42 и 44, но не 43. **Безопасная позиция — 43**, а не 45. Готовность 44 держи в ограниченной структуре завершений до закрытия пропуска; не подтверждай более поздний offset выше дырки. Веди прогресс по каждой партиции и назначению. Ограничивай окно работы, иначе медленная запись удержит неограниченное число результатов. Если нужен порядок бизнес-эффектов, одного безопасного offset мало: 44 уже завершился раньше 43.

### Как выкатить новый consumer и доказать выигрыш

Сравни **успешные уникальные эффекты в секунду**, lag/возраст по партициям, p99 обработки и давление на БД при сопоставимом входе. У обычной группы v1 и v2 могут получить разные по нагрузке партиции, поэтому простое сравнение версий вводит в заблуждение. Shadow consumer в отдельной группе читает то же, но работает без реальных эффектов. Для выпуска заранее назначь владельца, критерий остановки и способ обработки уже принятых записей. Пример порога: остановить расширение, если возраст старейших записей устойчиво растёт **и** БД близка к проверенному пределу, даже если сообщений прочитано больше.

***Рубеж готовности:*** защити переход с последовательной на параллельную обработку. Покажи, что будет при дырке в offsets, отзыве партиции и падении после эффекта. Различи тест на at-least-once и тест недоступности лидера. Приложение ниже сохраняет отдельные примеры, ранее проверенные на Kafka 4.4.0 и OpenJDK 25; повторный запуск в этот редакторский проход не входил.

## Приложение: код лабораторных

Исходники лабораторных показывают, как управлять моментом сбоя и проверять состояние Kafka после него. Найди пример, соответствующий разобранной гарантии.

<details>
<summary>KafkaLab.java — значения по умолчанию producer и транзакции</summary>

Запуск: `java -cp "kafka_2.13-4.4.0/libs/*" KafkaLab.java` при работающем брокере на `localhost:9092`.

```java
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.*;
import java.time.Duration;
import java.util.*;

public class KafkaLab {
    static final String BS = "localhost:9092";

    public static void main(String[] args) throws Exception {
        String topic = "tx-demo-" + System.currentTimeMillis();
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", BS))) {
            admin.createTopics(List.of(new NewTopic(topic, 1, (short) 1))).all().get();
        }

        Properties p = new Properties();
        p.put("bootstrap.servers", BS);
        p.put("key.serializer", StringSerializer.class.getName());
        p.put("value.serializer", StringSerializer.class.getName());
        ProducerConfig cfg = new ProducerConfig(p);
        for (String k : List.of("acks", "enable.idempotence", "linger.ms", "batch.size",
                "max.in.flight.requests.per.connection", "retries", "delivery.timeout.ms", "compression.type"))
            System.out.println("default " + k + " = " + cfg.values().get(k));

        p.put("transactional.id", "lab-tx");
        try (KafkaProducer<String, String> prod = new KafkaProducer<>(p)) {
            prod.initTransactions();
            prod.beginTransaction();
            prod.send(new ProducerRecord<>(topic, "order-1", "committed-A"));
            prod.send(new ProducerRecord<>(topic, "order-1", "committed-B"));
            prod.commitTransaction();
            prod.beginTransaction();
            prod.send(new ProducerRecord<>(topic, "order-1", "aborted-C"));
            prod.flush();
            prod.abortTransaction();
        }
        for (String iso : List.of("read_uncommitted", "read_committed")) {
            Properties c = new Properties();
            c.put("bootstrap.servers", BS);
            c.put("group.id", "g-" + iso + System.nanoTime());
            c.put("auto.offset.reset", "earliest");
            c.put("isolation.level", iso);
            c.put("key.deserializer", StringDeserializer.class.getName());
            c.put("value.deserializer", StringDeserializer.class.getName());
            try (KafkaConsumer<String, String> cons = new KafkaConsumer<>(c)) {
                cons.subscribe(List.of(topic));
                List<String> got = new ArrayList<>();
                long end = System.currentTimeMillis() + 8000;
                while (System.currentTimeMillis() < end && got.size() < 3)
                    for (var r : cons.poll(Duration.ofMillis(500))) got.add(r.value() + "@" + r.offset());
                System.out.println(iso + ": " + got);
            }
        }
    }
}
```

</details>

<details>
<summary>ShareLab.java — share group с RELEASE и повторной доставкой</summary>

```java
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.serialization.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

public class ShareLab {
    static final String BS = "localhost:9092";

    public static void main(String[] args) throws Exception {
        String topic = "share-" + System.currentTimeMillis(), group = "sg-" + System.nanoTime();
        try (Admin a = Admin.create(Map.of("bootstrap.servers", BS))) {
            a.createTopics(List.of(new NewTopic(topic, 1, (short) 1))).all().get();
            var res = new ConfigResource(ConfigResource.Type.GROUP, group);
            a.incrementalAlterConfigs(Map.of(res, List.of(new AlterConfigOp(
                    new ConfigEntry("share.auto.offset.reset", "earliest"), AlterConfigOp.OpType.SET)))).all().get();
        }
        Properties p = new Properties();
        p.put("bootstrap.servers", BS);
        p.put("key.serializer", StringSerializer.class.getName());
        p.put("value.serializer", StringSerializer.class.getName());
        try (var prod = new KafkaProducer<String, String>(p)) {
            for (int i = 1; i <= 12; i++) prod.send(new ProducerRecord<>(topic, "job-" + i));
        }
        Map<String, List<String>> seen = new ConcurrentHashMap<>();
        Set<String> done = ConcurrentHashMap.newKeySet();
        ExecutorService ex = Executors.newFixedThreadPool(2);
        for (String name : List.of("C1", "C2")) ex.submit(() -> {
            Properties c = new Properties();
            c.put("bootstrap.servers", BS);
            c.put("group.id", group);
            c.put("share.acknowledgement.mode", "explicit");
            c.put("max.poll.records", "2");
            c.put("key.deserializer", StringDeserializer.class.getName());
            c.put("value.deserializer", StringDeserializer.class.getName());
            try (var cons = new KafkaShareConsumer<String, String>(c)) {
                cons.subscribe(List.of(topic));
                long end = System.currentTimeMillis() + 20000;
                while (System.currentTimeMillis() < end && done.size() < 12) {
                    for (var r : cons.poll(Duration.ofMillis(500))) {
                        int attempt = r.deliveryCount().orElse((short) 0);
                        seen.computeIfAbsent(name, k -> Collections.synchronizedList(new ArrayList<>()))
                            .add(r.value() + "#" + attempt);
                        Thread.sleep(150);
                        if (r.value().equals("job-5") && attempt == 1) cons.acknowledge(r, AcknowledgeType.RELEASE);
                        else { cons.acknowledge(r, AcknowledgeType.ACCEPT); done.add(r.value()); }
                    }
                    cons.commitSync();
                }
            } catch (Exception e) { e.printStackTrace(); }
            return null;
        });
        ex.shutdown();
        ex.awaitTermination(30, TimeUnit.SECONDS);
        System.out.println("C1: " + seen.get("C1"));
        System.out.println("C2: " + seen.get("C2"));
        System.out.println("accepted: " + done.size());
    }
}
```

</details>
