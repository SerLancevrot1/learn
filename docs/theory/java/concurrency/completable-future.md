# CompletableFuture на собеседовании

[Java](../README.md) · [45 задач](../../../../src/main/java/ru/learn/cuncurrent/async/EXERCISES.md) · [Шпаргалка по методам](../../../../src/main/java/ru/learn/cuncurrent/async/README.md#шпаргалка)

У checkout есть обязательная цена и необязательные акции. Профиль нужен до расчёта цены. Акции можно начать сразу. **Контракт результата определяет граф выполнения, положение fallback и владельца отмены.** Перед каждым ответом представь цепочку, а затем назови, какие вычисления действительно закончились и что должен увидеть вызывающий.

## Модель и композиция

Начнём с того, как описать незавершённый результат и связать его с другими этапами. Вопросы помогают выбрать оператор по форме зависимости.

### 01. Чем отличаются Future, CompletionStage и CompletableFuture?

<details>
<summary>Ответ</summary>

Ревью checkout начинается не с названия класса, а с того, **кто владеет завершением**. `Future` даёт ожидание, статус и попытку отмены. `CompletionStage` выражает зависимости. `CompletableFuture` представляет и этап, и наблюдаемый результат; владелец может явно его завершить. Передача результата API ещё не должна давать право завершить внутреннюю операцию; см. вопрос 17.

</details>

### 02. Когда выбирать thenApply, thenCompose и thenCombine?

<details>
<summary>Ответ</summary>

Профиль клиента нужен, чтобы запросить цену: `profile.thenCompose(priceClient::forProfile)`. Готовую цену можно преобразовать: `price.thenApply(mapper::toDto)`. Акции могут стартовать независимо: создай отдельный этап заранее, затем объедини с ценой через `thenCombine`. **Combine не запускает ещё не созданные задачи.**

</details>

### 03. Чем отличаются apply, accept и run?

<details>
<summary>Ответ</summary>

`apply` возвращает вычисленное значение, `accept` принимает результат для действия, `run` не читает результат. Последние возвращают этап `Void`, но сохраняют его статус и ошибки. Если обязательное сохранение аудита — часть обещанного результата, не бросай зависимый этап `thenAccept`. Если метрика необязательна, изолируй её сбой.

</details>

### 04. Где выполнится thenApply? Что меняет Async?

<details>
<summary>Ответ</summary>

Дешёвый mapper может остаться на потоке завершения, но тяжёлый JSON не должен неожиданно исполняться на event loop HTTP-клиента. Без `Async` конкретный поток контрактом не закреплён. У обычного `CompletableFuture` на Java 17 неявный `Async` использует общий ForkJoinPool, кроме случая параллелизма ниже двух (поток на задачу). **Явный executor задаёт политику, а не обязательно другой поток:** `Runnable::run` выполняет inline; соседний этап executor не наследует. [Java 17: CompletableFuture](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/CompletableFuture.html) · [CompletionStage](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/CompletionStage.html).

</details>

### 05. В каком порядке выполнится несколько подписчиков?

<details>
<summary>Ответ</summary>

`price.thenRun(save)` и `price.thenRun(send)` не упорядочены относительно друг друга. Если клиенту обещано «сначала сохранить, затем послать», связывай отправку с завершением сохранения. Если гарантия нужна и при рестарте между ними, одной цепочки недостаточно: опиши устойчивую запись и доставку отдельно.

</details>

### 06. Как получить типизированный итог от нескольких этапов?

<details>
<summary>Ответ</summary>

`allOf` ждёт все входы, даже если один упал, и возвращает `Void`. Для однородных значений сохрани типизированный список и прочитай готовые значения после успешного барьера. Для частичных результатов преврати каждый успех/ошибку в обычное типизированное значение через `handle`. Если важны причины обеих ошибок, сохраняй их на ветках: исключительный агрегат не обещает их полный список.

</details>

### 07. Чем отличаются anyOf и первый успешный ответ?

<details>
<summary>Ответ</summary>

Резервная и основная копии справочника отвечают с переменной скоростью. `anyOf` принимает **первый исход, в том числе ошибку**; `applyToEither` при ошибке одного из входов тоже не обещает гарантированно дождаться успеха другого. Для «первого пригодного ответа» отдельно обработай успех, считай отказы до исчерпания кандидатов, проверь общий дедлайн и отдельно реши судьбу проигравшей работы. Пустой `allOf()` уже готов, пустой `anyOf()` остаётся открытым.

</details>

## Ошибки, таймауты и отмена

Ошибка, истечение времени ожидания и отмена меняют судьбу future в разных точках. На примерах проследи, какой этап и какой вызывающий код увидят итог.

### 08. Как ошибка проходит через цепочку?

<details>
<summary>Ответ</summary>

Ошибка цены пропускает продолжения успеха и идёт по зависимой ветке. Успешный fallback возвращает цепочку в обычный маршрут — значит, его положение определяет, **что дальше увидит код**. Обычная карточка без акций допустима, пустая цена — нет: ставь восстановление на акции до объединения, а обязательную ошибку оставляй видимой.

</details>

### 09. Чем отличаются exceptionally, exceptionallyCompose, handle и whenComplete?

<details>
<summary>Ответ</summary>

Выбирай по виду решения: `exceptionally` подставляет значение, `exceptionallyCompose` начинает запасной асинхронный путь, `handle` переводит оба исхода в новый тип (успешный `null` не равен ошибке), `whenComplete` наблюдает. Наблюдатель, который бросил при успехе источника, делает **свой зависимый этап** ошибочным; при ошибке источника она сохраняет приоритет.

</details>

### 10. Что бросают get, join и getNow?

<details>
<summary>Ответ</summary>

`get` прерываем, выдаёт `ExecutionException` при сбое; таймовая перегрузка выдаёт `TimeoutException` ожидания. `join` ждёт результат, исключительный этап обычно оборачивает в непроверяемый `CompletionException`. Для самого отменённого этапа оба бросают `CancellationException`. `getNow` даёт запасное значение только пока этап не готов; готовая ошибка не становится fallback. Раскрывай обёртку при классификации и сохраняй первичную причину для диагностики.

</details>

### 11. Чем таймаут get отличается от orTimeout и completeOnTimeout?

<details>
<summary>Ответ</summary>

`get(time, unit)` ограничивает ожидание вызывающего, а `orTimeout` и `completeOnTimeout` меняют **тот же этап**, ошибкой или значением. Checkout и админка могут делить вычисление цены: личный лимит checkout поставь на `shared.copy()`, иначе истечение его бюджета испортит результат админки. Реальный дедлайн внешней операции задаётся отдельно.

</details>

### 12. Прервёт ли cancel(true) вычисление?

<details>
<summary>Ответ</summary>

`cancel(true)` у `CompletableFuture` завершает этап отменой, но не прерывает его вычисление. Отмена потомка автоматически не распространяется на источник и соседние ветки. **Закрытие клиентского этапа и освобождение слота поставщика — разные события.** Если нужна остановка, свяжи её с механизмом transport/task и проверь освобождение ресурса; не обещай откат уже отправленного платежа.

</details>

### 13. Что происходит, когда callback и таймер одновременно завершают future?

<details>
<summary>Ответ</summary>

Callback оплаты и локальный дедлайн конкурируют за завершение одного этапа. `complete` / `completeExceptionally` вернут `true` только у выигравшего завершения. Привяжи уведомление клиента к единственному итоговому переходу, но не привязывай освобождение permit к таймеру видимого результата: его освобождает завершившаяся работа. Если callback пришёл после дедлайна, он всё ещё может содержать факт реальной оплаты — его сверка отдельна от клиентского ответа.

</details>

## Сервисные сценарии

В сервисе цепочка живёт внутри ограничения по времени, потокам и пропускной способности зависимостей. Посмотри, как это меняет выбор executor и способ чтения результата.

### 14. Почему join внутри пула может остановить прогресс?

<details>
<summary>Ответ</summary>

В одном checkout-worker уже выполняется внешний шаг; он ставит дочерний в свою очередь и ждёт `join`. Очередь ждёт именно того worker, которого занял родитель. Не увеличивай max вслепую: вырази связь через continuation и проверь полную очередь. `join` после успешного `allOf` прочитает готовые значения: это другой случай.

</details>

### 15. Как выбрать исполнитель для CPU и блокирующего I/O?

<details>
<summary>Ответ</summary>

Дорогому маппингу нужен CPU-бюджет, удалённым акциям — лимит поставщика и изоляция от обязательной цены. План при заполнении запросов укажи явно. Постановка работы через `supplyAsync` при `AbortPolicy` может бросить `RejectedExecutionException` до возврата Future; отложенные постановки измеряй в точке запуска. Отдельно наблюдай ожидание очереди и время вызова.

</details>

### 16. Зачем общий дедлайн, если каждый вызов уже имеет timeout?

<details>
<summary>Ответ</summary>

Бюджет checkout 500 мс. Профиль занял 180 мс, ещё 70 мс потеряно в очереди; цене и отправке ответа осталось не больше 250 мс. Два локальных тайм-аута по 400 мс не укладываются. Считай остаток от общего монотонного дедлайна, ограничь повтор и заранее реши, какие внешние эффекты можно повторять с тем же ключом.

</details>

### 17. Достаточно ли вернуть CompletableFuture под типом CompletionStage?

<details>
<summary>Ответ</summary>

Тип `CompletionStage` сам по себе не защищает исходник: обычный `CompletableFuture.toCompletableFuture()` возвращает себя. На границе владения используй `minimalCompletionStage()` для ограничения контрактом или `copy()` для отдельного изменяемого этапа. **Отдели право наблюдать результат от права завершать вычисление.**

</details>

### 18. Как тестировать асинхронный код и переносить контекст?

<details>
<summary>Ответ</summary>

Проверь три независимых факта: результат клиентской ветки, судьбу запуска и возврат ресурса после окончания работы. Для порядка используй управляемые Future, защёлки/барьеры и ручной executor, не случайные sleep. Контекст запроса передавай параметром или захватывай на submit; после задачи восстанови прошлое значение в `finally`. Не переноси JDBC-транзакцию простой установкой ThreadLocal.

</details>

## Разбор кода

Фрагменты можно проверить в `main` с импортами `java.util.*`, `java.util.concurrent.*`, статическими импортами `CompletableFuture.*` и `TimeUnit.*`. Для вызова `get` добавь `throws Exception`.

### 19. Какой этап уже готов?

Проследи порядок завершения источника и продолжений. Перед ответом выпиши состояние каждого этапа в указанной точке.

```java
var name = new CompletableFuture<String>();
var nested = completedFuture(7).thenApply(id -> name);
var flat = completedFuture(7).thenCompose(id -> name);
System.out.println(nested.isDone() + " " + flat.isDone());
```

<details>
<summary>Ответ</summary>

**true false.** `thenApply` вернул объект future как значение внешнего этапа, а `thenCompose` ждёт его результат. На ревью найди, когда измеряется завершение: внешний future уже готов, но цена ещё неизвестна.

</details>

### 20. Как положение fallback меняет результат?

Отметь, к какому этапу относится обработчик ошибки. Затем предскажи, какой сбой попадёт в него и что получит следующий этап.

```java
var broken = CompletableFuture.<Integer>failedFuture(new IllegalStateException());
var first = broken.exceptionally(error -> 7).thenApply(x -> x * 2);
var second = broken.thenApply(x -> x * 2).exceptionally(error -> 7);
System.out.println(first.join() + " " + second.join());
```

<details>
<summary>Ответ</summary>

**14 7.** В первом пути запасное значение дошло до умножения. Во втором умножение пропущено и запасное значение стало итогом. Для карточки это означает, что поставить fallback «сверху» над обязательным действием и поставить его на конкретной ветке — разные контракты.

</details>

### 21. Какие барьеры завершатся после отказа?

Сопоставь условия завершения разных барьеров. После отказа одного источника проверь состояние других этапов по отдельности.

```java
var first = new CompletableFuture<Integer>();
var second = new CompletableFuture<Integer>();
var any = anyOf(first, second);
var all = allOf(first, second);
first.completeExceptionally(new IllegalArgumentException());
System.out.println(any.isCompletedExceptionally() + " " + all.isDone());
second.complete(7);
System.out.println(all.isCompletedExceptionally());
```

<details>
<summary>Ответ</summary>

Сначала **true false**, затем **true**. Ошибка побеждает в гонке `anyOf`, а `allOf` ждёт второй вход. Агрегатор результатов не является политикой отмены для запущенной работы.

</details>

### 22. Затронет ли локальный таймаут источник?

Сравни результат ожидания с состоянием вычисления, которое его поставляет. Проследи обе точки до и после истечения времени.

```java
var shared = new CompletableFuture<String>();
var view = shared.copy().completeOnTimeout("cached", 0, MILLISECONDS);
System.out.println(view.get(2, SECONDS));
System.out.println(shared.complete("fresh") + " " + shared.join());
```

<details>
<summary>Ответ</summary>

**cached**, затем **true fresh**. Истёк дедлайн копии, свежий результат источника доступен позже. Смотри следующий практикум: отдельный потребитель перестал ждать, но ресурс ещё занят.

</details>

### 23. Гарантирует ли Async другой поток?

Найди в примере исполнитель, которому передали продолжение. По его контракту объясни, какой поток может выполнить работу.

```java
var source = new CompletableFuture<Integer>();
Executor inline = Runnable::run;
var result = source.thenApplyAsync(value -> Thread.currentThread().getName(), inline);
source.complete(1);
System.out.println(result.join().equals(Thread.currentThread().getName()));
```

<details>
<summary>Ответ</summary>

**true.** Продолжение передано inline-исполнителю. На ревью помимо `Async` проверь фактический executor, настройки CallerRuns и очередь.

</details>

### 24. Какую ошибку увидит подписчик whenComplete?

У источника и обработчика завершения могут быть разные ошибки. Предскажи, что получит наблюдатель и на каком этапе.

```java
var source = CompletableFuture.<String>failedFuture(new IllegalArgumentException("source"));
var observed = source.whenComplete((value, error) -> {
    throw new IllegalStateException("observer");
});
System.out.println(observed.handle((value, error) -> error.getCause().getMessage()).join());
```

<details>
<summary>Ответ</summary>

**source.** Если упали оба, приоритет у исходной ошибки; при успешном источнике зависимый этап упадёт с причиной `observer`. Поэтому сбой необязательной метрики не должен менять успешный ответ без явного решения.

</details>

### 25. Где осталась ошибка, если join прошёл успешно?

Проследи цепочку до каждого читателя результата. Сравни состояние исходного этапа со значением, которое вернул join.

```java
var root = completedFuture("ok");
var child = root.thenApply(value -> {
    throw new IllegalStateException("mapping");
});
System.out.println(root.join() + " " + child.isCompletedExceptionally());
```

<details>
<summary>Ответ</summary>

**ok true.** Ошибка относится к потомку. Если цена включает обязательную проверку, API должен вернуть проверенный этап, а не результат до проверки. Если потомок необязателен, наблюдай его сбои отдельно.

</details>

## Практикум: дедлайн сработал, permit ещё занят

Представь, что операция уже дошла до платёжного провайдера. Для клиента можно вернуть сохранённый результат. *Можно ли сразу освободить следующий слот поставщика?* Нет: он освободится, когда работа реально закончится либо отменится по подтверждённому сигналу. Сохрани код в отдельной временной папке как `PermitAfterTimeout.java`, выполни `java PermitAfterTimeout.java` на JDK 17 или 21. Защёлка удерживает имитацию I/O до проверки дедлайна, поэтому опыт не опирается на случайную паузу.

```java
import java.util.concurrent.*;

class PermitAfterTimeout {
    public static void main(String[] args) throws Exception {
        var limit = new Semaphore(1);
        var started = new CountDownLatch(1);
        var finishIo = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var operation = CompletableFuture.supplyAsync(() -> {
                limit.acquireUninterruptibly();
                try {
                    started.countDown();
                    finishIo.await();
                    return "fresh";
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new CompletionException(e);
                } finally {
                    limit.release();
                }
            }, executor);
            if (!started.await(2, TimeUnit.SECONDS)) {
                throw new IllegalStateException("I/O did not start");
            }
            var client = operation.copy()
                .completeOnTimeout("cached", 1, TimeUnit.MILLISECONDS);
            System.out.printf("%s, permits=%d%n",
                client.get(2, TimeUnit.SECONDS), limit.availablePermits());
            finishIo.countDown();
            System.out.printf("%s, permits=%d%n",
                operation.get(2, TimeUnit.SECONDS), limit.availablePermits());
        } finally {
            finishIo.countDown();
            executor.shutdownNow();
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
                throw new IllegalStateException("executor did not stop");
            }
        }
    }
}
```

```text
cached, permits=0
fresh, permits=1
```

**На разборе Tech Lead** назови два отдельных счётчика: ранний клиентский ответ и реально занятые слоты. Предложи способ освободить связанные операции на shutdown. Укажи, какие действия безопасно повторить после неопределённого ответа, как подтверждается реальный эффект и кто отвечает за неуспешный аудит. После ответа проверь решения на [итоговом проекте](../../../../src/main/java/ru/learn/cuncurrent/async/EXERCISES.md#45-итоговый-проект-собрать-предложение-для-карточки-товара).
