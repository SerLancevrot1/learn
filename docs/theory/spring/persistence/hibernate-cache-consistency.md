# Кеши Hibernate: какой слой вернул старые данные

[Spring](../README.md) · [JPA и Hibernate](README.md#кеши-равенство-и-время-жизни) · [Отдельно: Spring Cache и commit](../cache/README.md#commit-invalidation-и-гонка-старого-чтения)

Оператор отключил настройку в PostgreSQL через JDBC-скрипт. Прямой SELECT показывает новое значение. Один экземпляр сервиса всё ещё показывает старое; другой после перезапуска уже вернул новое. *Что здесь можно заключить из одного SQL?* Только состояние прочитанной БД. Нужно выяснить, не вернул ли Hibernate данные из существующего persistence context, региона сущности или сохранённого результата запроса. Spring `@Cacheable` — ещё один независимый слой; его invalidation не очищает Hibernate.

## Три слоя и три разных ключа

Кеши Hibernate хранят разные представления данных. Сопоставь для каждого слой, ключ и сведения, которые нужны для проверки свежести.

| Слой | Ключ и содержимое | Что проверять |
| --- | --- | --- |
| **L1: persistence context** | Тип + ID внутри одного Session/EntityManager; возвращает тот же managed-объект | Повтори `find` в той же сессии, затем в новой; `clear` отсоединяет, `refresh` перечитывает конкретный объект. Свежесть ещё зависит от транзакционного снимка |
| **L2: регион сущности** | Состояние строки по ID, не тот же Java-объект; регион переживает сессию | Новый EntityManager той же фабрики может получить старые поля без SQL. Общий ли кеш у двух JVM, решает provider и топология |
| **L2: регион коллекции** | Ключ владельца + роль коллекции (например, `Catalog.items`); для связи сущностей хранит идентификаторы членов, для коллекции значений — значения | Состав коллекции может оказаться старым при актуальных полях отдельных сущностей. Инвалидация региона сущности не заменяет проверку роли коллекции |
| **Query cache** | Конкретный запрос с параметрами/ограничениями и сохранённый результат; проверяет отметки изменения затронутых пространств запросов | Hit нового запроса не следует из hit L2 сущности; результат может хранить не только ID. Измеряй попадания отдельно и проверяй правильные строки |

В Learn Boot 3.4.3 управляет Hibernate ORM 6.6.8.Final. В Hibernate 6.5+ `hibernate.cache.query_cache_layout=AUTO` выбирает shallow layout для кешируемых сущностей/коллекций и full для остальных. **SHALLOW** хранит идентификаторы/ключи и при промахе отдельного региона может вызвать догрузки. **FULL** может хранить загруженное состояние и экономить SQL, но дороже по памяти, GC и дублированию. Поэтому старое правило «query cache всегда хранит только ID» не подходит. Query cache включается отдельно и запрос отмечается cacheable; включение L2 для сущности не включает кеш каждого запроса. Не выставляй region отметок изменений в LRU или короткий TTL: Hibernate использует эти данные для проверки свежести результатов. [Hibernate ORM 6.6: кеширование и query cache](https://docs.hibernate.org/orm/6.6/userguide/html_single/) · [Hibernate ORM 6.5: изменение layout](https://docs.hibernate.org/orm/6.5/migration-guide/)

## Какие записи Hibernate видит

Чтобы обновить кеш после записи, Hibernate должен знать о её результате. Сравним, какие пути изменения проходят через механизм ORM.

- **Обычный ORM UPDATE.** При корректном mapping и поддерживаемой стратегии Hibernate координирует обновление регионов с транзакцией. Для неизменяемого справочника рассмотри `READ_ONLY`; `NONSTRICT_READ_WRITE` подходит только при явно допустимом окне старых данных. `READ_WRITE` координирует известные Hibernate обновления, но не делает кеш сериализуемым и не ловит изменения независимого writer. `TRANSACTIONAL` требует реальной поддержки со стороны кеша/транзакционной среды, а не одного значения аннотации.
- **HQL/JPQL bulk UPDATE/DELETE.** Hibernate знает о мутации и выполняет очистку затронутого shared cache; конкретный охват зависит от mapping и пространств запроса. Он **не** переписывает уже управляемый объект в текущем L1. Уже прочитанная сущность после bulk всё ещё может содержать прежнее поле; используй новый контекст либо осознанный flush/clear/refresh. Bulk сам по себе не обязан увеличивать `@Version`. [Hibernate 6.6: bulk cleanup](https://docs.hibernate.org/orm/6.6/javadocs/org/hibernate/action/internal/BulkOperationCleanupAction.html) · [JPA: версии и bulk](README.md#конкурентность-версии-и-bulk-update)
- **Native query через Hibernate.** Не угадывай область влияния. Семантика flush, объявления synchronized query spaces и сброса регионов зависит от способа вызова; проверь SQL и статистику для выбранного API. [Hibernate 6.6: NativeQuery](https://docs.hibernate.org/orm/6.6/javadocs/org/hibernate/query/NativeQuery.html)
- **Независимый JDBC/скрипт/другое приложение.** Hibernate не получает уведомление, даже если изменилось поле `@Version`. Явно договорись об invalidation каждого затронутого региона после commit, о допустимом TTL или не кешируй так изменяемые данные. Evict в одной JVM не очищает локальные кеши остальных; короткий TTL не гарантирует read-your-writes. Для незаметных изменений внешнего writer критичный read должен обращаться к авторитетной БД с нужной гарантией. [Hibernate 6.6: регионы и Cache API](https://docs.hibernate.org/orm/6.6/javadocs/org/hibernate/Cache.html)

## Практика: сначала докажи L1, потом проверь две JVM

**Контроль L1 без cache provider:** H2 в памяти, `READ COMMITTED`, L2/query cache отключены. Запиши `Label(42, v1)`, открой Session A и вызови `find`. Из другого JDBC-соединения с autocommit измени строку на v2. В A повторный `find` возвращает тот же Java-объект v1. После `refresh` A видит v2. Этот контроль показывает обычный persistence context, **не** cache hit L2. В реальной БД с `REPEATABLE READ` для проверки свежести выйди из старой транзакции. В репозитории [JpaFetchLabTest](../../../../src/test/java/ru/learn/interview/JpaFetchLabTest.java) использует тот же минимальный Hibernate/H2 bootstrap; готового теста L2 в Learn нет.

<details>
<summary>Проверенный JShell-фрагмент: два соединения и L1</summary>

Запусти JShell с test runtime classpath проекта. Если есть отчёт Surefire после запуска `JpaFetchLabTest`, из PowerShell в корне Learn:

```powershell
$report = [xml](Get-Content 'target/surefire-reports/TEST-ru.learn.interview.JpaFetchLabTest.xml' -Raw)
$cp = ($report.testsuite.properties.property | Where-Object { $_.name -eq 'java.class.path' }).value
jshell --class-path $cp
```

Вставь в JShell следующий код. Он использует только отдельную in-memory БД; `create-drop` не подключается к инфраструктуре приложения.

```java
import jakarta.persistence.*;
import org.hibernate.cfg.Configuration;
import java.sql.DriverManager;
@Entity(name = "Label") @Table(name = "catalog_label")
class Label {
    @Id int id;
    @Column(name = "label_value") String value;
    protected Label() {}
    Label(int id, String value) { this.id = id; this.value = value; }
}
String url = "jdbc:h2:mem:learn-cache-l1;DB_CLOSE_DELAY=-1";
var factory = (new Configuration()
    .addAnnotatedClass(Label.class)
    .setProperty("hibernate.connection.url", url)
    .setProperty("hibernate.connection.username", "sa")
    .setProperty("hibernate.connection.password", "")
    .setProperty("hibernate.hbm2ddl.auto", "create-drop")
    .setProperty("hibernate.cache.use_second_level_cache", "false")
    .setProperty("hibernate.cache.use_query_cache", "false")
    .buildSessionFactory());
factory.inTransaction(s -> s.persist(new Label(42, "v1")));
try (var s = factory.openSession()) {
    var tx = s.beginTransaction();
    var first = s.find(Label.class, 42);
    try (var c = DriverManager.getConnection(url, "sa", "");
         var statement = c.prepareStatement("update catalog_label set label_value='v2' where id=42")) {
        statement.executeUpdate();
    }
    var same = s.find(Label.class, 42);
    System.out.println("before=" + same.value + ", same=" + (first == same));
    s.refresh(first);
    System.out.println("after=" + first.value);
    tx.commit();
}
factory.close();
```

В Learn на Hibernate 6.6.8.Final ожидается `before=v1, same=true`, затем `after=v2`.

</details>

**План на 20 минут, если есть совместимый provider:** запусти две JVM с отдельными SessionFactory, одной учебной БД и тем же cache provider/region factory, что используешь в работе. Начни с локальных регионов, затем повтори с реальной кластерной конфигурацией. В каждой JVM заведи независимые короткие сессии, включи SQL/Statistics; не записывай Hibernate metadata, сырые запросы с секретами или конфигурацию доступа в общие логи.

1. Добавь отдельные регионы сущности и коллекции; включи query cache только для тестового перечня. На чтении 42 и повторном списке из новых сессий сверь SQL, `secondLevelCacheHitCount` и `queryCacheHitCount`. Одинаковая ссылка доказывает L1, а не hit L2.
2. Из A через HQL bulk измени статус 42. Прочитай свежими сессиями A и B. Отдельно повтори с независимым JDBC, не очищая вручную регионы. Отметь, где старое поле, где устарел состав списка и где изменилась сама выборка. Для независимого JDBC появление старого результата — ожидаемый риск, не гарантированный hit.
3. Проверь выборочную invalidation: через `SessionFactory.getCache()` очищай в тесте только нужный регион сущности, затем коллекции, затем результатов. Сравни обе JVM. Для `FULL` результат кешируемого запроса может не измениться лишь от удаления записи сущности. Проверяй содержимое, не только hit rate.

**Что выбрать при выкатке:** перед включением назови writer-ов, версию mapping/region schema, допустимый возраст и возможность обходить кеш для критичного пути. На canary сравни ответ с авторитетным чтением в ограниченной выборке; измерь p95, SQL на запрос, число invalidations, память регионов и БД при холодном старте. При смене mapping или несовместимого формата изолируй версии регионов, если provider это поддерживает, и оставь рабочий путь отката. При расхождении отключи проблемный query/L2 путь и следи, выдерживает ли БД приток запросов. Полная очистка на всех репликах одновременно не является бесплатным rollback.

**Вопрос Tech Lead:** «По ID сущность уже свежая, а фильтр показывает старый список. Что проверишь?» **Ответ:** «В новой сессии сравню сам SELECT и SQL Hibernate. Hit L2 по ID не говорит о составе коллекции или query cache; сверю регионы, отметки query spaces и writer, который менял таблицу. Затем повторю на двух JVM и соглашусь на кеш только при измеримом окне согласованности».
