# Java: язык, JVM и многопоточность

[Все конспекты](../README.md)

**Маршрут Tech Lead.** Начни с локального инварианта, затем спроектируй границы общего бюджета и докажи причину на измерениях. На каждом этапе ответь без конспекта: какую гарантию команда обещает, где она заканчивается, как проверяется на выкатке и что надо откатить при ухудшении.

| Блок | Контрольная точка перед переходом |
| --- | --- |
| [Публикация и общий остаток](concurrency.md#2-java-memory-model-и-happens-before) | Воспроизведи раннюю публикацию на Java 17/21; назови границу между JMM и общей записью в БД |
| [Исполнение checkout и нагрузка](async.md#8-executors-и-пулы-потоков) | Рассчитай предел обращения к зависимости с учётом перекрытия pod; проверь [насыщение thread dump](../../labs/java-executor-triage.md) |
| [Композиция, дедлайн и ресурс](completable-future.md#практикум-дедлайн-сработал-permit-ещё-занят) | Объясни, почему клиент получил fallback, а зависимость всё ещё занята; предложи сигнал остановки и сверку эффекта |
| [JVM и инцидент после выкатки](jvm.md#53-от-симптома-к-проверяемой-гипотезе) | Отличи аллокации, удержание, нативную память и ожидание; задай проверку и измеримый порог отката |
| [Контракты Java и совместимый артефакт](language.md#14-пробное-собеседование) | Проверь модель результата, типы и совместимость между Java 17/21; докажи работу того же артефакта на минимальной версии |

| Тема | Где читать |
| --- | --- |
| Передача параметров, перегрузка, equals и hashCode, generics, Optional, record | [Язык и контракты](language.md) |
| Value objects, sealed-результаты и совместимость поведения | [Доменные типы](domain-types.md) |
| Время и зоны, Unicode, файлы, деньги и округление | [Стандартная библиотека](standard-library.md) |
| List, Set, Map, Queue, устройство HashMap, представления и итераторы | [Коллекции](collections.md) |
| Comparator, выбор ключа, живые представления и атомарность Map | [Контракты и композиция коллекций](collection-contracts.md) · [Цена LRU](collection-contracts.md#lru-чтение-меняет-структуру) |
| Ленивый обход, groupingBy, toMap, reduce и parallel stream | [Stream API](streams.md) |
| Стирание, bridge, heap pollution, инварианты Collector и Spliterator | [Проверка дженериков и конвейеров](generics-and-stream-invariants.md) |
| Загрузка классов, JIT, heap, GC, JFR, профилирование | [JVM](jvm.md) |
| Classpath, модули, jlink и расследование проблем процесса | [Сценарии работы JVM](jvm-runtime-cases.md) · [Посмотреть монитор в записи JFR](jvm-runtime-cases.md#практикум-jfr-два-стека-одна-причина) |
| Java Memory Model, happens-before, volatile, CAS, блокировки, гонки | [Многопоточность](concurrency.md) |
| Атомарные инварианты, публикация снимков, лимиты и отмена | [Общее состояние в нескольких потоках](concurrent-state.md) |
| Plain, opaque, acquire/release и volatile | [Что публикует VarHandle](varhandle-publication.md) |
| Ограниченная очередь, Single Flight, владение состоянием, отмена и fan-out | [Паттерны конкурентного кода](concurrency-design-patterns.md) · [Остановка по фазам](concurrency-design-patterns.md#остановка-инварианты-для-принятой-работы) |
| Пулы потоков, CompletableFuture, Fork/Join, виртуальные потоки, ThreadLocal | [Выполнение задач](async.md) |
| Композиция, обработка ошибок, таймауты, отмена и разбор кода на интервью | [CompletableFuture](completable-future.md) |
| HTTP-клиент, тайм-ауты фаз, чтение тела, HTTP/2 и прокси | [Сетевые вызовы Java](http-clients.md) |
| Фазы Maven, scopes, BOM, Java release и диагностика classpath | [Сборка Maven](maven.md) |

**Практика:** [коллекции](../../../src/main/java/ru/learn/collections/README.md) · [дженерики](../../../src/main/java/ru/learn/generic/README.md) · [Stream API](../../../src/main/java/ru/learn/stream/api/README.md) · [CompletableFuture](../../../src/main/java/ru/learn/cuncurrent/async/README.md) · [многопоточность](../../../src/main/java/ru/learn/cuncurrent/README.md)

**Собеседование:** [Java Core и JVM](../../interview/base/java.md) · [Многопоточность](../../interview/advanced/concurrency.md) · [Коллекции и Stream API](../../interview/advanced/collections.md)
