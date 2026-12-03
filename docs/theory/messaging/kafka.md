# Kafka: журнал, группы потребителей и транзакции

[Брокеры сообщений](README.md) · [Лабораторные Java](../../../src/main/java/ru/learn/kafka/README.md) · [Стенд с тремя брокерами](../../labs/kafka/README.md)

После ускорения consumer платежи обрабатываются быстрее, но после рестарта появляются повторные проводки. *Какой этап подтвердили: запись в журнале, позицию группы или бизнес-результат?* **У каждой из этих гарантий своя граница.** Ни одна настройка Kafka не превращает вызов внешней системы в транзакцию Kafka.

## 3. Устройство Kafka

Топик делится на партиции. Партиция — упорядоченный журнал с собственными offsets. Продвижение offset группы не удаляет данные: retention удаляет сегменты по настроенным ограничениям, а compaction постепенно убирает старые версии по ключу. Compaction служит восстановлению состояния по ключу, а не мгновенной дедупликации или сохранению полной истории.

### 3.3. KRaft и Kafka 4.x

KRaft использует кворум контроллеров для метаданных кластера. В Kafka 4.0 режим ZooKeeper удалён. **Кворум метаданных и репликация данных партиции решают разные задачи.** При планировании обновления проверь фактическую версию брокера, клиента, поддерживаемые протоколы и состояние миграции; клиентские defaults проверяй отдельно.

## 4. Producer: ключи, acks, идемпотентность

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

### 7.1. Три гарантии

| Когда зафиксирован прогресс | Что видим после падения |
| --- | --- |
| До эффекта, at-most-once | Эффект может быть потерян |
| После эффекта, at-least-once при доступности данных и повторах | Эффект мог уже произойти; нужен безопасный повтор |
| Kafka → обработка → Kafka в одной транзакции | Выходные записи и offsets фиксируются или не фиксируются вместе; downstream читает через `read_committed` |

### 7.2. Транзакции Kafka

Начни транзакцию, запиши результаты в Kafka, добавь исходные offsets, затем commit. При abort читатель `read_committed` не получает отменённые записи; открытая транзакция может задержать видимость более поздних записей в той же партиции. **Внешняя БД или HTTP не входят в эту границу.** Для БД сохрани признак обработки и эффект в одной транзакции, offset подтверди после её commit. Для публикации после записи в БД используй [Outbox](delivery-patterns.md#9-outbox-и-cdc). Для внешнего вызова заранее выясни контракт идемпотентности и сверки при неизвестном исходе. [Гарантии в документации Kafka](https://kafka.apache.org/44/design/design/).

### Разбор гарантий доставки Kafka

На тесте останови мыслительный эксперимент в двух местах: (1) до commit эффекта, (2) после commit эффекта, но до сохранения позиции. Во втором случае новый владелец снова получает запись; корректность проверяй по бизнес-таблице, а не по числу вызовов listener. [At-least-once, Inbox и тесты доставки](delivery-patterns.md#8-идемпотентный-consumer-и-inbox).

### Разбор транзакций Kafka

В [KafkaExactlyOnceIntegrationTest](../../../src/test/java/ru/learn/kafka/KafkaExactlyOnceIntegrationTest.java) сопоставь abort и последующий повтор с поведением читателя. В [AtomicOrderPublisherIntegrationTest](../../../src/test/java/ru/learn/kafka/transactions/AtomicOrderPublisherIntegrationTest.java) объясни, что должно быть видно из двух целевых топиков после commit и abort. Запуск из корня: `.\mvnw.cmd '-Dtest=KafkaExactlyOnceIntegrationTest,AtomicOrderPublisherIntegrationTest' test`. Embedded Kafka в этих тестах не воспроизводит отказ лидера трёхброкерного кластера; для него нужен [отдельный стенд](../../labs/kafka/README.md).

### READ COMMITTED молчит, хотя в топик продолжают писать

На партиции offset 40 завершён, транзакция открыта с 41, после неё пришла обычная запись 42. *Когда её увидит consumer с `read_committed`?* Не сейчас: видимая граница **LSO** (last stable offset, здесь следующая позиция 41) стоит у первой открытой транзакции. Даже запись 42, которая сама не входит в эту транзакцию, ждёт движения границы в этой партиции.

| Граница | Что измеряем | Что не следует из числа |
| --- | --- | --- |
| High watermark | Доступный реплицированный хвост для `read_uncommitted` | `read_committed` не обязан видеть его сейчас |
| LSO | Видимая конечная позиция для consumer с `read_committed` | Пустой fetch не означает отсутствие записей после границы |
| Consumer position / committed offset | Следующая позиция чтения / сохранённая позиция возобновления | Запись в БД могла ещё не состояться; committed offset надо читать вместе с обработкой |

После commit транзакции оба результата могут стать видимы; после abort её запись пропускается, обычная 42 становится видна. Не переключай в `read_uncommitted` ради нулевого lag: это меняет контракт и допускает отменённые записи. Сопоставь возраст самой старой открытой транзакции, позицию LSO, реплицированный хвост и время до бизнес-результата. Метрика fetch lag у `read_committed` может измерять до LSO и скрыть свежесть, если смотрят только клиентский график.

**Практика:** в [KafkaExactlyOnceIntegrationTest](../../../src/test/java/ru/learn/kafka/KafkaExactlyOnceIntegrationTest.java) метод `openTransactionDelaysVisibilityOfLaterNonTransactionalRecord` воспроизводит окно на Embedded Kafka. Предскажи два результата до завершения и после, затем объясни, когда добавление consumer не ускорит чтение. **Ответ:** «Проверю, ждём ли мы данных до LSO или бизнес-обработки после fetch. Увеличение пула не закроет чужую открытую транзакцию». [Kafka 4.4: KafkaConsumer и endOffsets](https://kafka.apache.org/44/javadoc/org/apache/kafka/clients/consumer/KafkaConsumer.html)

## 10. Обработка ошибок: retry, DLQ, fail-fast

При кратком сбое используй ограниченные повторы с backoff и jitter внутри общего бюджета. Если retry блокирует партицию, отложенный retry topic освобождает её, но меняет порядок. Невалидное событие отправляй в DLQ по явной политике с причиной, версией контракта и владельцем разбора. Не сохраняй offset раньше подтверждённой передачи в retry/DLQ, если иначе теряется работа. При раздельных записях повтор публикации возможен: уточни защиту от дублей. Переигрывание DLQ проверяй на ограниченной группе сообщений.

## 11. Share groups: очереди в Kafka

Share group подходит, когда внутри группы независимые workers могут одновременно получать записи одной партиции, а результат подтверждается по записи, не общим префиксом. Это другая модель; не переноси на неё ожидание обычного порядка обработки и не обещай отсутствие повторов. Проверь версию и состояние функции на том кластере, куда выкатываешься. Ниже сохранён отдельный пример для 4.4.0.

## 13. Пропускная способность Kafka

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
