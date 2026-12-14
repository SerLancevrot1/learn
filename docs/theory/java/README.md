# Java: язык, JVM и многопоточность

[Все конспекты](../README.md)

**Маршрут Tech Lead.** Начни с локального инварианта, затем спроектируй границы общего бюджета и докажи причину на измерениях. На каждом этапе ответь без конспекта: какую гарантию команда обещает, где она заканчивается, как проверяется на выкатке и что надо откатить при ухудшении.

| Блок | Контрольная точка перед переходом |
| --- | --- |
| [Публикация и общий остаток](concurrency/README.md#2-java-memory-model-и-happens-before) | Воспроизведи раннюю публикацию на Java 17/21; назови границу между JMM и общей записью в БД |
| [Исполнение checkout и нагрузка](concurrency/task-execution.md#8-executors-и-пулы-потоков) | Рассчитай предел обращения к зависимости с учётом перекрытия pod; проверь [насыщение thread dump](../../labs/java/executor-triage.md) |
| [Композиция, дедлайн и ресурс](concurrency/completable-future.md#практикум-дедлайн-сработал-permit-ещё-занят) | Объясни, почему клиент получил fallback, а зависимость всё ещё занята; предложи сигнал остановки и сверку эффекта |
| [JVM и инцидент после выкатки](jvm/README.md#53-от-симптома-к-проверяемой-гипотезе) | Отличи аллокации, удержание, нативную память и ожидание; задай проверку и измеримый порог отката |
| [Контракты Java и совместимый артефакт](language/README.md#14-пробное-собеседование) | Проверь модель результата, типы и совместимость между Java 17/21; докажи работу того же артефакта на минимальной версии |

## Язык и стандартная библиотека

Этот блок посвящён правилам языка и типам стандартной библиотеки. Начни с того, какие значения входят в метод и что его результат может обещать вызывающему коду.

| Тема | Где читать |
| --- | --- |
| Передача параметров, перегрузка, equals и hashCode, generics, Optional, record | [Язык и контракты](language/README.md) |
| Value objects, sealed-результаты и совместимость поведения | [Доменные типы](language/domain-types.md) |
| Время и зоны, Unicode, файлы, деньги и округление | [Стандартная библиотека](language/standard-library.md) |
| HTTP-клиент, тайм-ауты фаз, чтение тела, HTTP/2 и прокси | [Сетевые вызовы Java](http-clients/README.md) |

## Коллекции и Stream API

Коллекции хранят значения, а Stream API описывает их обработку. Сопоставь контракт входной структуры с формой итогового результата.

| Тема | Где читать |
| --- | --- |
| List, Set, Map, Queue, устройство HashMap, представления и итераторы | [Коллекции](collections/README.md) |
| Comparator, выбор ключа, живые представления и атомарность Map | [Контракты и композиция коллекций](collections/collection-contracts.md) · [Цена LRU](collections/collection-contracts.md#lru-чтение-меняет-структуру) |
| Ленивый обход, groupingBy, toMap, reduce и parallel stream | [Stream API](collections/streams.md) |
| Стирание, bridge, heap pollution, инварианты Collector и Spliterator | [Проверка дженериков и конвейеров](collections/generics-and-stream-invariants.md) |

## JVM и сборка

Артефакт запускается на JVM с конкретными условиями сборки и среды. Эти темы помогают проследить, как код попадает в процесс и где искать причину сбоя.

| Тема | Где читать |
| --- | --- |
| Загрузка классов, JIT, heap, GC, JFR, профилирование | [JVM](jvm/README.md) |
| Classpath, модули, jlink и расследование проблем процесса | [Сценарии работы JVM](jvm/runtime-cases.md) · [Посмотреть монитор в записи JFR](jvm/runtime-cases.md#практикум-jfr-два-стека-одна-причина) |
| Фазы Maven, scopes, BOM, Java release и диагностика classpath | [Сборка Maven](maven/README.md) |

## Многопоточность и выполнение задач

Здесь разберём, кто выполняет задачу, как потоки видят общие данные и как ограничивать занятую работу при ошибке или остановке.

| Тема | Где читать |
| --- | --- |
| Java Memory Model, happens-before, volatile, CAS, блокировки, гонки | [Многопоточность](concurrency/README.md) |
| Атомарные инварианты, публикация снимков, лимиты и отмена | [Общее состояние в нескольких потоках](concurrency/concurrent-state.md) |
| Plain, opaque, acquire/release и volatile | [Что публикует VarHandle](concurrency/varhandle-publication.md) |
| Ограниченная очередь, Single Flight, владение состоянием, отмена и fan-out | [Паттерны конкурентного кода](concurrency/design-patterns.md) · [Остановка по фазам](concurrency/design-patterns.md#остановка-инварианты-для-принятой-работы) |
| Executor, очередь и отклонение задач, Fork/Join, виртуальные потоки и ThreadLocal | [Выполнение задач](concurrency/task-execution.md) |
| Композиция, обработка ошибок, тайм-ауты и отмена отдельных цепочек | [CompletableFuture](concurrency/completable-future.md) |

**Практика:** [коллекции](../../../src/main/java/ru/learn/collections/README.md) · [дженерики](../../../src/main/java/ru/learn/generic/README.md) · [Stream API](../../../src/main/java/ru/learn/stream/api/README.md) · [CompletableFuture](../../../src/main/java/ru/learn/cuncurrent/async/README.md) · [многопоточность](../../../src/main/java/ru/learn/cuncurrent/README.md)

**Собеседование:** [Java Core и JVM](../../interview/java/core.md) · [Многопоточность](../../interview/java/concurrency.md) · [Коллекции и Stream API](../../interview/java/collections.md)
