# Spring Framework: контейнер, proxy и транзакции

Spring управляет объектами приложения и может добавлять поведение на границах их вызова. Разберём контейнер, прокси и транзакции на примерах, где эта граница меняет результат.

[Spring и JPA](../README.md) · [JPA](../persistence/README.md) · [Транзакционные сценарии](../transactions/README.md)

## На интервью

Метод отмены заказа вызвал `this.reserve()`, затем упал. Резерв сохранился. При исправлении вызова резерв откатился, но запись об *успешной* отмене осталась в аудите. *Почему одна аннотация не объясняет оба исхода?* В первом случае выясни, сработал ли proxy. Во втором посчитай физические транзакции и спроси, что должна означать запись аудита.

***Нарисуй путь вызова, ресурсы и точки фиксации.*** Если не можешь назвать запись, которую увидит новый сеанс после сбоя, объяснение ещё неполное.

**Версии.** Основной [pom.xml](../../../../pom.xml) использует Java 17 и Spring Boot 3.4.3 (Spring Framework 6.2.x). Самостоятельные примеры в [приложении](#приложение-код-лабораторных) демонстрируют Spring 7.0.10, OpenJDK 25 и H2; это не зависимости основного приложения.

## Как пользоваться файлом

Сначала ответь на вопрос вслух. Затем предскажи результат лабораторной и объясни одно изменение условий: другой вызывающий объект, checked exception вместо unchecked или внешний эффект до commit.

## Содержание

- [Быстрое повторение](#0-быстрое-повторение)
- [Контейнер](#1-ioc-контейнер) · [Жизненный цикл](#2-жизненный-цикл-bean) · [DI и scope](#3-внедрение-зависимостей-и-scope)
- [Proxy](#4-aop-и-proxy) · [@Transactional](#5-transactional-основы) · [Propagation и isolation](#6-propagation-и-isolation)
- [Асинхронность](#7-async) · [Resilience в Spring 7](#8-resilience-в-spring-framework-7) · [Автоконфигурация Boot](#9-spring-boot-автоконфигурация)
- [Решение Tech Lead](#решение-tech-lead-аннотация-или-явно-заданная-транзакция) · [Пробное интервью](#10-пробное-собеседование) · [Источники](#11-источники) · [Код лабораторных](#приложение-код-лабораторных)

## 0. Быстрое повторение

Таблица связывает работу контейнера, вызов метода и состояние транзакции. Используй её перед опытом с вызовом через прокси.

| Симптом | Куда смотреть первым |
| --- | --- |
| Класс доступен, bean отсутствует | [Регистрация определения](#1-ioc-контейнер) или [условия Boot](#9-spring-boot-автоконфигурация) |
| На методе есть аннотация, а SQL остался | [Proxy](#4-aop-и-proxy) и [физическая транзакция](#5-transactional-основы) |
| Исключение уже поймали, но commit не состоялся | [Rollback-only](#61-propagation) и состояние БД |
| После вложенного аудита p95 вырос, CPU БД нет | [Диагностика пула и блокировок](../transactions/README.md#недоступность-соединения-из-за-requires_new) |
| Перенесли работу в executor, потом потеряли запись | [Асинхронность](#7-async) и [outbox](../../messaging/event-delivery/README.md#9-outbox-и-cdc) |

## 1. IoC-контейнер

Spring строит реестр **BeanDefinition**: класс или фабрика, scope, зависимости, правила инициализации. Определение появляется при scanning, разборе конфигурации или явной регистрации. **BeanFactory** предоставляет семантику создания и получения bean. **ApplicationContext** добавляет события, ресурсы, i18n и интегрирует распознаваемые post-processors. При обычном `refresh()` он заранее создаёт неленивые singleton, поэтому ошибки обязательных зависимостей видны при старте.

`BeanFactoryPostProcessor` работает с конфигурацией *до* обычных экземпляров; `BeanPostProcessor` получает уже создаваемые объекты и может вернуть обёртку. При расследовании сначала различи «определение не зарегистрировано», «не удалось создать» и «создан другой тип/обёртка». Разница меняет следующий шаг диагностики.

## 2. Жизненный цикл bean

Обычный bean проходит конструктор, внедрение полей/сеттеров и aware callbacks. Перед инициализацией Spring запускает post-processors; в этой фазе типичный процессор вызывает `@PostConstruct`. Затем идут `afterPropertiesSet` и пользовательский метод инициализации, если они настроены. После этого стандартная AOP-инфраструктура обычно выдаёт proxy. При остановке singleton получает настроенные callbacks уничтожения. У prototype Spring отвечает за создание, но не за вызов destroy.

*Почему тяжёлая инициализация из `@PostConstruct` ломает запуск?* Сам объект ещё инициализируется, внутренний вызов обходит proxy, а доступность внешней системы внезапно стала условием старта. Короткую локальную проверку оставь при инициализации. Для обязательной загрузки определи readiness и бюджет; для необязательной работы используй отдельное состояние и повтор. Когда нужно вызвать другой bean через proxy после создания контекста, проверь конкретный lifecycle-hook, а не только имя аннотации.

## 3. Внедрение зависимостей и scope

Контейнеру нужно определить, как объект получает зависимости и сколько экземпляров создаётся. Разберём оба решения и их влияние на время жизни объекта.

### 3.1. Способы внедрения

Обязательные зависимости делай видимыми в конструкторе. Для одного конструктора `@Autowired` не требуется; unit-тест может дать зависимости через `new`. При двух реализациях порта уточни роль `@Qualifier` или обозначь дефолт `@Primary`. Коллекцию реализаций внедряй, если выбор действительно делает use case, а не чтобы скрыть неоднозначность. Цикл конструкторов не исправляется переносом зависимостей в поля: выясни, не раздробили ли одну ответственность.

### 3.2. Scope

Scope описывает, как долго bean существует и с какими вызовами делит состояние. Проверь, что меняется при обращении из компонента с другим временем жизни.

- **Singleton:** один экземпляр на определение bean в контейнере. `final Map` не делает содержимое потокобезопасным; пользовательский ID держи в аргументе или подходящем request scope.
- **Prototype:** новый при получении из контейнера. Внедрённый напрямую в singleton экземпляр создаётся один раз; `ObjectProvider<T>.getObject()` получает новый при явном обращении.
- **Request/session:** жизненный цикл веб-запроса или сессии. Если долгоживущий bean получает короткоживущую зависимость, осознанно используй provider или scoped proxy.

## 4. AOP и proxy

Spring может выполнить дополнительное действие вокруг вызова метода через прокси. Разберём, какая форма прокси появляется и какие вызовы проходят через неё.

### 4.1. JDK proxy и CGLIB

**Proxy открывает границу поведения вокруг вызова.** JDK proxy предоставляет методы интерфейсов; class-based proxy создаёт подкласс. Сам Framework выбирает тип по конфигурации и доступным интерфейсам; Boot по умолчанию предпочитает class-based proxy, если AOP auto-configuration применяется. Не угадывай по наличию интерфейса: проверь экземпляр и конфигурацию. Обычное обращение к полю не проходит через advice.

### 4.2. Self-invocation

`aProxy.reserve()` вызывает interceptor и target. Внутренний `this.reserve()` минует interceptor. Если внешней транзакции нет, аннотация reserve сама её не откроет. Если внешняя уже есть, работа продолжится внутри неё; `REQUIRES_NEW` на внутреннем методе не сработает.

```text
Публичный вход контроллера → service proxy → reserve()  → отдельная граница возможна
Публичный вход контроллера → service proxy → cancel() → this.reserve() → только граница cancel
```

Перенеси аннотацию на use case, если нужно охватить все локальные записи. Вынеси работу в другой явно вызываемый bean, если нужен иной контракт. Для retry со свежей транзакцией подойдёт `TransactionTemplate` вокруг каждой попытки. В чистом proxy-режиме self-injection скрывает границу, а не упрощает её.

### 4.3. Какие методы проксируются

Class-based proxy не перехватывает private и final методы; final класс нельзя наследовать. Начиная со Spring 6, class-based proxy может по умолчанию применять `@Transactional` к protected и package-visible методам при наружном вызове. Через JDK proxy метод должен быть публичным и входить в проксируемый интерфейс. Не переносите эти правила на AspectJ weaving, где модель другая. [Spring 6.2: применение @Transactional](https://github.com/spring-projects/spring-framework/blob/v6.2.3/framework-docs/modules/ROOT/pages/data-access/transaction/declarative/annotations.adoc)

## 5. @Transactional: основы

Interceptor определяет менеджер и открывает или присоединяет локальную транзакцию. Для императивного JDBC ресурс связан с потоком; `JdbcTemplate` использует связанное соединение подходящего DataSource. Для JPA менеджер связывает EntityManager. Получение другого соединения вручную, смена потока и удалённый вызов не наследуют эту границу. Реактивный драйвер переносит контекст в подписке, а не через ThreadLocal. [Смешанные ресурсы и потоки](../transactions/README.md#потоки-и-несколько-менеджеров)

### 5.1. Правила rollback

По умолчанию Spring откатывает при выброшенных из advised-вызова `RuntimeException` и `Error`, но не при произвольной checked exception. Согласуй правило `rollbackFor` для конкретного контракта; в Spring 6.2 можно изменить общий дефолт через `@EnableTransactionManagement(rollbackOn = ALL_EXCEPTIONS)`. Не меняй глобальное правило без проверки сценариев, которые намеренно фиксировали результат при бизнес-исключении. Если исключение поймано внутри метода, proxy может увидеть обычный результат; ранее поставленный rollback-only при этом не исчезает.

### 5.2. readOnly

`readOnly` — атрибут для менеджера/ресурса, не запрет записи в Java. Реальный эффект зависит от менеджера, драйвера и СУБД. Если нужен запрет записи, используй права/проверяемый режим БД; если нужна реплика, отдельно реши, как прочитать только что записанный результат при lag.

### 5.3. Типичные ошибки

Ошибки с транзакциями часто видны как неожиданный commit или сохранённая после исключения строка. Сопоставь симптом с путём вызова и правилом отката.

| Ошибка | Доказательство вместо предположения |
| --- | --- |
| Проверка «репозиторий вызван» считается доказательством commit | Принудительный сбой до commit и чтение независимым соединением |
| Удалённая отправка помещена внутрь транзакции | Доказать, что при rollback внешний эффект всё равно возможен; вынести сетевой этап за границу |
| Async с тем же EntityManager | Передавать ID, открыть отдельную транзакцию worker; отложить работу до commit или хранить намерение |
| Всё, что упало, ретраится | Разделить rollback с известным исходом и потерю ответа на commit; для второго искать ключ команды |

## 6. Propagation и isolation

Propagation определяет, как новый вызов использует транзакцию, а isolation — что он увидит при конкурентной работе. Сравним их на последовательности вызовов.

### 6.1. Propagation

Перед выбором propagation отметь, есть ли внешняя транзакция. Затем проверь, где произойдёт commit и какие действия откатятся вместе.

| Режим | При существующей транзакции | Без неё |
| --- | --- | --- |
| `REQUIRED` | Присоединяется к той же физической | Создаёт |
| `REQUIRES_NEW` | Приостанавливает внешнюю, открывает отдельную | Создаёт |
| `NESTED` | Savepoint, если поддерживается менеджером и ресурсом | Создаёт |
| `SUPPORTS` / `NOT_SUPPORTED` | Присоединяется / приостанавливает | Выполняется без физической |
| `MANDATORY` / `NEVER` | Присоединяется / исключение | Исключение / выполняется без |

Внутренний `REQUIRED` пометил общую транзакцию rollback-only. Наружный метод поймал exception и вернулся. **Успешное завершение метода не совместимо с успешным commit, если физическая транзакция уже помечена**, поэтому Spring сообщает `UnexpectedRollbackException`. У `REQUIRES_NEW` независимый исход и обычно второе соединение; у `NESTED` локальный rollback к savepoint, но общий commit всё равно один. Откат savepoint не обязан восстанавливать изменённые Java-объекты Hibernate.

### 6.2. Isolation

Новая транзакция получает уровень от менеджера/БД; внутренний `REQUIRED` не превращает внешнюю `READ COMMITTED` в `SERIALIZABLE`. При необходимости убедись, что несовпадающие настройки не молча игнорируются: подходящий менеджер может проверить существующую транзакцию через `setValidateExistingTransaction(true)`. Читай актуальный уровень на соединении и проверяй конфликт отдельными транзакциями. [Spring 6.2: propagation](https://github.com/spring-projects/spring-framework/blob/v6.2.3/framework-docs/modules/ROOT/pages/data-access/transaction/declarative/tx-propagation.adoc) · [PostgreSQL: уровни изоляции](../../data/postgresql/transactions.md)

### Как доказать порядок нескольких advice

Retry и `@Transactional` стоят рядом на одном методе. На первом commit PostgreSQL сообщает `40001`. *Увидит ли ошибку retry?* Не по порядку аннотаций в исходнике: порядок определяет фактическая цепочка proxy.

```text
Retry → TX(read → write → commit)    повтор видит сбой commit; следующая попытка открывает новую TX
TX → Retry(read → write) → commit    retry может не видеть сбой commit вообще
```

У advice с более высоким приоритетом вход происходит раньше, выход позже. Если ответственность разделена между владельцами, легче доказать границу отдельными bean или `TransactionTemplate`, чем комбинацией неявных настроек. При присоединении через `REQUIRED` проверь, нет ли **внешней** транзакции: новый вызов сам по себе не означает новый снимок.

**Упражнение Tech Lead:** обозначь в тесте вход/выход каждой обёртки, вызови ошибку на *commit*, а не прямо из метода. Посмотри, началась ли вторая физическая транзакция. Потом сравни две метрики: p95 внутри тела метода и p95 вместе с commit и повтором. **Ответ на интервью:** «Я покажу границы и физический ресурс. Retry должен огибать транзакцию и её commit; внешний эффект повторю только по отдельному договору об идемпотентности». [Spring 6.2: порядок transactional advice](https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/declarative/applying-more-than-just-tx-advice.html)

## 7. @Async

`@Async` через proxy передаёт вызов executor, а не транзакцию вызывающего потока. Internal call выполняется напрямую. В чистом Spring без выбранного executor возможен `SimpleAsyncTaskExecutor`; в Boot реальные настройки зависят от конфигурации. Проверяй очередь, отказ при насыщении и лимит ресурса. Ограничения на число JDBC-соединений не исчезают при виртуальных потоках.

Следи за результатом `CompletableFuture`; для `void` настрой обработку необработанных ошибок. Контекст безопасности или трассировки переносится только при соответствующей настройке. Если работа намеренно отложена и не должна теряться после рестарта, executor не заменяет outbox.

## 8. Resilience в Spring Framework 7

У Spring Framework 7 есть `@Retryable`, `@ConcurrencyLimit` и программный `RetryTemplate`. Для аннотаций нужна инфраструктура `@EnableResilientMethods`. **`maxRetries` считает повторы сверх первого вызова**; для `maxRetries = 3` возможны четыре попытки. Это не прежний API Spring Retry и не поведение основного проекта Boot 3.4.

Для окончательного отказа валидации повтор бесполезен; для неопределённого внешнего эффекта сначала сверь состояние по устойчивому ключу. Лимит конкурентности действует локально, не заменяет кластерный rate limit. Рядом с `@Transactional` проверь фактический порядок interceptor: новая попытка не должна попасть в уже откатываемую транзакцию. [Spring Framework 7: resilience](https://docs.spring.io/spring-framework/reference/core/resilience.html)

## 9. Spring Boot: автоконфигурация

Стартер приносит зависимости. Autoconfiguration в Boot 3 подбирается по списку `AutoConfiguration.imports` и условиям по classpath, свойствам и существующим beans. Пользовательская реализация заменяет стандартную, если конкретное условие предусмотрело back-off. `--debug` показывает положительные и отрицательные условия; типизированное свойство проверяй отдельно от фактического применения в клиенте. [Разбор запуска и безопасная миграция свойства](../boot/README.md#разбор-отсутствующего-клиента)

## Решение Tech Lead: аннотация или явно заданная транзакция

Способ задания транзакции влияет на читаемость её границы и управление шагами внутри. Сравни варианты на коде с несколькими операциями и обработкой ошибок.

| Намерение | Граница | Критерий приёмки |
| --- | --- | --- |
| Отменить локальный заказ и сохранить outbox | Один внешний вызов через proxy, один ресурс | После искусственного сбоя не видно ни отмены, ни события |
| Повторить попытку из-за serialization failure | Внешний retry вызывает транзакционный bean или template | Первый commit конфликтует; второй читает свежие данные; эффект один |
| Независимо записать *попытку* аудита | Короткая самостоятельная фиксация без чтения под lock внешней | Попытка осталась, успех нигде не заявлен |

**Что мерить при выкладке:** p95 ожидания пула и всего запроса, возраст транзакций, retry на команду, количество эффектов по ключу. При откате прекрати новые попытки совместимой версией; уже опубликованные факты и завершённые действия не откатываются флагом. Отдельно договорись, как прочитать outbox и сверить незавершённое.

## 10. Пробное собеседование

Ответь на вопрос о прокси, затем запусти опыт и сравни состояние БД после разных путей вызова. Так можно проверить, где открылась транзакция.

Запусти из корня: `.\mvnw.cmd '-Dtest=ProxyTransactionLabTest' test`. Перед тестом [ProxyTransactionLabTest](../../../../src/test/java/ru/learn/interview/ProxyTransactionLabTest.java) предскажи результат трёх сценариев: внутренний вызов, вызов через другой bean, пойманная ошибка внутреннего REQUIRED. Тест использует H2; не доказывает блокировки, изоляцию и время ожидания PostgreSQL. Следующий шаг — [практикум с тремя PostgreSQL-сессиями](../../../labs/postgresql/lock-triage.md).

**Переходи дальше, когда можешь без подсказки:**

1. Нарисовать оба пути вызова и сказать, где открылась транзакция и какой её результат увидит новый сеанс.
2. Объяснить четыре случая: checked exception по умолчанию, unchecked до commit, пойманная ошибка с rollback-only, потеря ответа после commit.
3. Различить переполнение пула и блокировку строки в кейсе `REQUIRES_NEW` и предложить разные проверки.
4. Определить минимальную границу транзакции для локальной записи, outbox и внешнего аудита; назвать тест, при котором решение можно выкатывать.

## 11. Источники

- [Spring 6.2: транзакционные аннотации](https://github.com/spring-projects/spring-framework/blob/v6.2.3/framework-docs/modules/ROOT/pages/data-access/transaction/declarative/annotations.adoc) и [правила propagation](https://github.com/spring-projects/spring-framework/blob/v6.2.3/framework-docs/modules/ROOT/pages/data-access/transaction/declarative/tx-propagation.adoc).
- [Spring Boot 3.4: автоконфигурация](https://docs.spring.io/spring-boot/3.4/reference/using/auto-configuration.html).
- [Spring Framework 7: resilience](https://docs.spring.io/spring-framework/reference/core/resilience.html) и [релиз 7.0](https://spring.io/blog/2025/11/13/spring-framework-7-0-general-availability/).

## Приложение: код лабораторных

Зависимости: `spring-context`, `spring-jdbc`, `spring-aspects` 7.0.10, `jakarta.annotation-api` 3.0.0, `h2` 2.5.252. Запуск через `mvn exec:java` или `java -cp`.

<details>
<summary>Main.java — жизненный цикл, proxy, транзакции, @Async, scope, resilience</summary>

```java
package demo;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import jakarta.annotation.*;
import org.springframework.beans.factory.*;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.resilience.annotation.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.aop.support.AopUtils;

public class Main {
    @Configuration
    @EnableTransactionManagement
    @EnableAsync
    @EnableResilientMethods
    @ComponentScan("demo")
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource("jdbc:h2:mem:lab;DB_CLOSE_DELAY=-1", "sa", ""); }
        @Bean PlatformTransactionManager txManager(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean JdbcTemplate jdbc(DataSource ds) { var j = new JdbcTemplate(ds); j.execute("create table orders(id int primary key, status varchar(20))"); return j; }
    }

    public static void main(String[] args) throws Exception {
        try (var ctx = new AnnotationConfigApplicationContext(Config.class)) {
            var svc = ctx.getBean(OrderService.class);
            var jdbc = ctx.getBean(JdbcTemplate.class);
            System.out.println("== proxy: " + AopUtils.isCglibProxy(svc));
            System.out.println("== tx via proxy: " + svc.txActiveDirect());
            System.out.println("== self-invocation: " + svc.callInternally());
            try { svc.insertThenRuntime(1); } catch (RuntimeException e) {}
            System.out.println("== RuntimeException -> rows id=1: " + count(jdbc, 1));
            try { svc.insertThenChecked(2); } catch (Exception e) {}
            System.out.println("== checked Exception -> rows id=2: " + count(jdbc, 2));
            try { svc.insertThenCheckedRollbackFor(3); } catch (Exception e) {}
            System.out.println("== checked + rollbackFor -> rows id=3: " + count(jdbc, 3));
            try { svc.outerWithInnerRequiresNew(4); } catch (RuntimeException e) {}
            System.out.println("== outer rolled back, REQUIRES_NEW audit kept: orders=" + count(jdbc, 4) + " audit=" + count(jdbc, 1004));
            try { svc.outerCatchesInnerRequired(5); }
            catch (UnexpectedRollbackException e) { System.out.println("== inner REQUIRED failed, outer caught -> " + e.getClass().getSimpleName()); }
            var async = ctx.getBean(AsyncService.class);
            System.out.println("== @Async via proxy thread: " + async.whoRuns().get());
            System.out.println("== @Async self-invocation thread: " + async.selfCall());
            var holder = ctx.getBean(SingletonHolder.class);
            System.out.println("== prototype injected into singleton same? " + (holder.injected() == holder.injected())
                + "; via ObjectProvider same? " + (holder.fresh() == holder.fresh()));
            var flaky = ctx.getBean(FlakyClient.class);
            System.out.println("== field through proxy: " + flaky.attempts);
            System.out.println("== @Retryable result: " + flaky.call() + " attempts=" + flaky.attempts());
            var limited = ctx.getBean(LimitedService.class);
            try (var ex = Executors.newVirtualThreadPerTaskExecutor()) { for (int i = 0; i < 10; i++) ex.submit(limited::work); }
            System.out.println("== @ConcurrencyLimit(2) max parallel: " + limited.maxSeen());
        }
    }

    static int count(JdbcTemplate jdbc, int id) {
        return jdbc.queryForObject("select count(*) from orders where id=?", Integer.class, id);
    }
}

@Component
class OrderService {
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    OrderService(JdbcTemplate jdbc, AuditService audit) { this.jdbc = jdbc; this.audit = audit; }
    void insert(int id) { jdbc.update("insert into orders values(?, 'NEW')", id); }
    @Transactional public boolean txActiveDirect() { return TransactionSynchronizationManager.isActualTransactionActive(); }
    public boolean callInternally() { return txActiveDirect(); }
    @Transactional public void insertThenRuntime(int id) { insert(id); throw new IllegalStateException(); }
    @Transactional public void insertThenChecked(int id) throws Exception { insert(id); throw new Exception("checked"); }
    @Transactional(rollbackFor = Exception.class)
    public void insertThenCheckedRollbackFor(int id) throws Exception { insert(id); throw new Exception("checked"); }
    @Transactional public void outerWithInnerRequiresNew(int id) { insert(id); audit.logNewTx(1000 + id); throw new IllegalStateException(); }
    @Transactional public void outerCatchesInnerRequired(int id) { insert(id); try { audit.failRequired(); } catch (RuntimeException ignored) {} }
}

@Component
class AuditService {
    private final JdbcTemplate jdbc;
    AuditService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logNewTx(int id) { jdbc.update("insert into orders values(?, 'AUDIT')", id); }
    @Transactional public void failRequired() { throw new IllegalStateException("inner"); }
}

@Component
class AsyncService {
    @Async public CompletableFuture<String> whoRuns() { return CompletableFuture.completedFuture(Thread.currentThread().getName()); }
    public String selfCall() throws Exception { return whoRuns().get(); }
}

@Component @Scope("prototype") class Proto {}

@Component
class SingletonHolder {
    private final Proto proto; private final ObjectProvider<Proto> provider;
    SingletonHolder(Proto proto, ObjectProvider<Proto> provider) { this.proto = proto; this.provider = provider; }
    Proto injected() { return proto; }
    Proto fresh() { return provider.getObject(); }
}

@Component
class FlakyClient {
    final AtomicInteger attempts = new AtomicInteger();
    public int attempts() { return attempts.get(); }
    @Retryable(maxRetries = 3, delay = 50)
    public String call() { if (attempts.incrementAndGet() < 3) throw new IllegalStateException("temporary"); return "ok"; }
}

@Component
class LimitedService {
    final AtomicInteger inside = new AtomicInteger(), max = new AtomicInteger();
    public int maxSeen() { return max.get(); }
    @ConcurrencyLimit(2)
    public void work() {
        int n = inside.incrementAndGet(); max.accumulateAndGet(n, Math::max);
        try { Thread.sleep(50); } catch (InterruptedException e) {}
        inside.decrementAndGet();
    }
}

@Component
class LifeBean implements BeanNameAware, InitializingBean, DisposableBean {
    LifeBean() { System.out.println("[life] 1 constructor"); }
    @jakarta.annotation.Resource void setDep(AuditService a) { System.out.println("[life] 2 dependency injection"); }
    public void setBeanName(String n) { System.out.println("[life] 3 BeanNameAware " + n); }
    @PostConstruct void pc() { System.out.println("[life] 5 @PostConstruct"); }
    public void afterPropertiesSet() { System.out.println("[life] 6 afterPropertiesSet"); }
    @PreDestroy void pd() { System.out.println("[life] 8 @PreDestroy"); }
    public void destroy() { System.out.println("[life] 9 DisposableBean.destroy"); }
}

@Component
class LoggingBpp implements BeanPostProcessor {
    public Object postProcessBeforeInitialization(Object b, String n) { if (b instanceof LifeBean) System.out.println("[life] 4 BPP before init"); return b; }
    public Object postProcessAfterInitialization(Object b, String n) { if (b instanceof LifeBean) System.out.println("[life] 7 BPP after init (here proxies are created)"); return b; }
}
```

</details>

<details>
<summary>Main2.java — видимость методов и readOnly</summary>

```java
package demo2;

import javax.sql.DataSource;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public class Main2 {
    @Configuration @EnableTransactionManagement @ComponentScan("demo2")
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource("jdbc:h2:mem:lab2;DB_CLOSE_DELAY=-1", "sa", ""); }
        @Bean PlatformTransactionManager txManager(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean JdbcTemplate jdbc(DataSource ds) { var j = new JdbcTemplate(ds); j.execute("create table t(id int)"); return j; }
    }
    public static void main(String[] a) {
        try (var ctx = new AnnotationConfigApplicationContext(Config.class)) {
            var s = ctx.getBean(Svc.class);
            System.out.println("public          tx=" + s.pub());
            System.out.println("package-private tx=" + s.pkg());
            System.out.println("protected       tx=" + s.prot());
            System.out.println("final public    tx=" + s.fin());
            System.out.println("readOnly        readOnlyFlag=" + s.ro());
            try { s.roWrite(); System.out.println("readOnly + INSERT: прошло, строк="
                    + ctx.getBean(JdbcTemplate.class).queryForObject("select count(*) from t", Integer.class)); }
            catch (Exception e) { System.out.println("readOnly + INSERT: " + e.getClass().getSimpleName()); }
        }
    }
}

@Component
class Svc {
    private final JdbcTemplate jdbc;
    Svc(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    static boolean tx() { return TransactionSynchronizationManager.isActualTransactionActive(); }
    @Transactional public boolean pub() { return tx(); }
    @Transactional boolean pkg() { return tx(); }
    @Transactional protected boolean prot() { return tx(); }
    @Transactional public final boolean fin() { return tx(); }
    @Transactional(readOnly = true) public boolean ro() { return TransactionSynchronizationManager.isCurrentTransactionReadOnly(); }
    @Transactional(readOnly = true) public void roWrite() { jdbc.update("insert into t values(1)"); }
}
```

</details>
