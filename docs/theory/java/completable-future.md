# CompletableFuture на собеседовании

[Java](README.md) · [45 задач](../../../src/main/java/ru/learn/cuncurrent/async/EXERCISES.md) · [Шпаргалка по методам](../../../src/main/java/ru/learn/cuncurrent/async/README.md#шпаргалка)

Сначала ответь вслух и только потом раскрой краткий ответ. В разделе с кодом предскажи значение или исключение, какие действия сработают и какие ветки останутся открытыми. Контракты и примеры рассчитаны на Java 17.

## Модель и композиция

### 01. Чем отличаются Future, CompletionStage и CompletableFuture?

<details>
<summary>Ответ</summary>

`Future<T>` даёт ожидание, статус и попытку отмены. `CompletionStage<T>` описывает продолжения и зависимости между этапами. `CompletableFuture<T>` реализует оба интерфейса и позволяет владельцу явно завершить результат. Сам объект может представлять готовое значение, работу у исполнителя или ответ, который позже доставит callback.

</details>

### 02. Когда выбирать thenApply, thenCompose и thenCombine?

<details>
<summary>Ответ</summary>

`thenApply` подходит для `T → U`, например для преобразования ответа в DTO. `thenCompose` подходит для `T → CompletionStage<U>`, например для запроса цены по полученному SKU. `thenCombine` объединяет два независимо полученных этапа. Он задаёт зависимость объединения, а запуск входных операций задаёт код, который их создаёт.

</details>

### 03. Чем отличаются apply, accept и run?

<details>
<summary>Ответ</summary>

`apply` получает значение и возвращает новое, `accept` получает значение для действия, `run` выполняет действие без значения. Последние две формы возвращают этап с `Void`, так что к ним можно присоединить следующий шаг и наблюдать его ошибки.

</details>

### 04. Где выполнится thenApply? Что меняет Async?

<details>
<summary>Ответ</summary>

Продолжение без `Async` может выполнить поток, завершающий исходный future, или вызывающий поток, например при подписке на уже готовый future. Для обычного `CompletableFuture` на Java 17 `Async` без явного исполнителя использует `ForkJoinPool.commonPool()`. Если параллелизм общего пула ниже двух, для задачи создаётся новый поток. С явным `Executor` действуют правила этого исполнителя. Например, `Runnable::run` выполняет код в вызывающем потоке. Исполнитель соседнего этапа автоматически не наследуется. [Javadoc CompletableFuture](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/CompletableFuture.html) · [Javadoc CompletionStage](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/CompletionStage.html)

</details>

### 05. В каком порядке выполнится несколько подписчиков?

<details>
<summary>Ответ</summary>

Зависимость задаёт порядок только между связанными этапами. У двух независимых `source.thenRun(...)` гарантии порядка по регистрации нет. Если действие B должно идти после A, присоедини B к этапу, который представляет завершение A.

</details>

### 06. Как получить типизированный итог от нескольких этапов?

<details>
<summary>Ответ</summary>

`allOf` возвращает `CompletableFuture<Void>` и ждёт все входы, в том числе при ошибке одного из них. После успешного барьера можно прочитать готовые входы из сохранённого списка через `join`. Для частичных результатов сначала преврати каждый успех или ошибку в обычное типизированное значение через `handle`. При нескольких ошибках общей ветки сохраняй каждую явно, если нужны все причины.

</details>

### 07. Чем отличаются anyOf и первый успешный ответ?

<details>
<summary>Ответ</summary>

`anyOf` возвращает первый исход, включая ошибку, а успешное значение имеет тип `Object`. Даже у `applyToEither` контракт допускает исключительный итог, когда один вход упал, а другой успешен. Для гарантии первого успеха подпишись на все входы и заверши итог при первом успехе или после получения всех отказов. Проигравшие ветки сами продолжают жить. `allOf()` без аргументов уже готов, а `anyOf()` остаётся открытым. [Javadoc CompletableFuture](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/CompletableFuture.html) · [Правила исключительного завершения CompletionStage](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/CompletionStage.html)

</details>

## Ошибки, таймауты и отмена

### 08. Как ошибка проходит через цепочку?

<details>
<summary>Ответ</summary>

Обычные продолжения успеха пропускаются, а зависимые этапы наследуют исключительный исход. Обработчик ошибок видит сбои, которые произошли выше по его ветке. Если обработчик успешно вернул запасное значение, следующие обычные продолжения снова выполняются. Обработчик рядом с необязательной веткой позволяет сохранить ошибки обязательной.

</details>

### 09. Чем отличаются exceptionally, exceptionallyCompose, handle и whenComplete?

<details>
<summary>Ответ</summary>

`exceptionally` вычисляет запасное значение при ошибке. `exceptionallyCompose` возвращает запасной этап при ошибке. `handle` вычисляет новый результат для обоих исходов, включая успех с `null`. `whenComplete` подходит для наблюдения. Если его действие бросит исключение при успехе источника, зависимый этап упадёт. Если источник уже упал, его ошибка имеет приоритет.

</details>

### 10. Что бросают get, join и getNow?

<details>
<summary>Ответ</summary>

`get()` ждёт с поддержкой прерывания и бросает `ExecutionException` при ошибке вычисления. У варианта с временем добавляется `TimeoutException` ожидания. `join()` ждёт до исхода и обычно отдаёт ошибку как непроверяемый `CompletionException`. У непосредственно отменённого future оба бросают `CancellationException`. `getNow` сразу отдаёт готовое значение или переданный запасной результат при незавершённом future. Готовая ошибка будет выброшена. Исключения из продолжений могут быть обёрнуты. Для классификации причины раскрывай `CompletionException` и `ExecutionException`, сохраняя исходную ошибку для диагностики.

</details>

### 11. Чем таймаут get отличается от orTimeout и completeOnTimeout?

<details>
<summary>Ответ</summary>

`get(time, unit)` ограничивает ожидание вызывающего. `orTimeout` завершает сам future ошибкой, `completeOnTimeout` завершает его запасным значением. Оба возвращают тот же объект. Для личного таймаута на разделяемом вычислении подойдёт `shared.copy().orTimeout(...)`. Таймаут внешней операции задаётся отдельно на уровне клиента, SQL или другого механизма, который выполняет работу.

</details>

### 12. Прервёт ли cancel(true) вычисление?

<details>
<summary>Ответ</summary>

У `CompletableFuture` отмена — исключительный исход с `CancellationException`. Параметр `true` здесь не прерывает рабочий поток. Зависимые ожидающие этапы получают исключительный исход, обычно с обёрткой. Отмена зависимого этапа автоматически не идёт к источнику и соседним веткам. Реальную работу останавливают через API клиента, поддерживаемый сигнал отмены или interrupt для задачи, которая умеет корректно на него реагировать.

</details>

### 13. Что происходит, когда callback и таймер одновременно завершают future?

<details>
<summary>Ответ</summary>

При обычных попытках завершения future фиксирует один исход. `complete` и `completeExceptionally` возвращают `true`, если именно этот вызов его завершил. Побочные эффекты тоже нужно привязать к выигравшему переходу или к единственному наблюдателю результата. Слоты, соединения и другие ресурсы освобождай по сигналу завершения работы. Клиентский таймаут может наступить раньше.

</details>

## Сервисные сценарии

### 14. Почему join внутри пула может остановить прогресс?

<details>
<summary>Ответ</summary>

У однопоточного исполнителя внешняя задача занимает единственного работника и ждёт внутреннюю задачу, которая стоит в той же очереди. С `thenCompose` работник освобождается, после чего внутренняя задача может выполниться. `join` после успешного `allOf` читает уже готовые значения. Блокирующее ожидание обычно остаётся на явно синхронной границе.

</details>

### 15. Как выбрать исполнитель для CPU и блокирующего I/O?

<details>
<summary>Ответ</summary>

Для CPU используй ограниченный параллелизм относительно доступных ядер. Для блокирующего I/O выдели исполнитель и ограничь очередь или число активных вызовов по возможностям зависимости. Передавай явный исполнитель для тяжёлых этапов. При перегрузке выбери понятный исход запроса. Например, исходный вызов `supplyAsync` может сразу бросить `RejectedExecutionException`, если постановку отклонили. Продолжения и отложенные постановки проверяй в точке их фактического запуска.

</details>

### 16. Зачем общий дедлайн, если каждый вызов уже имеет timeout?

<details>
<summary>Ответ</summary>

Два последовательных вызова с таймаутом по 100 мс могут занять почти 200 мс. Вычисли один дедлайн по монотонному времени и передавай каждой попытке остаток. Перед повтором проверяй, что остался бюджет и предыдущая ошибка подходит для повтора. Для операции с побочным эффектом заранее определи контракт идемпотентности и учитывай, что таймаут мог наступить уже после применения эффекта.

</details>

### 17. Достаточно ли вернуть CompletableFuture под типом CompletionStage?

<details>
<summary>Ответ</summary>

Обычный `CompletableFuture.toCompletableFuture()` возвращает тот же объект, и получатель может его завершить. `minimalCompletionStage()` ограничивает доступ контрактом этапа, а преобразование из такого представления создаёт отдельный future. `copy()` сразу даёт отдельный изменяемый future. Это удобно, когда клиенту нужно применить личный таймаут.

</details>

### 18. Как тестировать асинхронный код и переносить контекст?

<details>
<summary>Ответ</summary>

Для порядка и ошибок используй управляемые future, ручной исполнитель и подставное время. Для настоящего межпоточного сценария используй затворы и таймаут ожидания теста. Проверяй содержимое ответа, вызовы зависимостей и жизненный цикл ресурса. Контекст вроде `ThreadLocal` принадлежит потоку. Захвати нужные значения на границе запроса и передай в аргументах или явно восстанови в рабочем потоке, очистив или вернув предыдущее значение в `finally`.

</details>

## Разбор кода

Фрагменты можно проверить в `main` с импортами `java.util.*`, `java.util.concurrent.*`, статическими импортами `CompletableFuture.*` и `TimeUnit.*`. Для вызова `get` добавь `throws Exception`.

### 19. Какой этап уже готов?

```java
var name = new CompletableFuture<String>();
var nested = completedFuture(7).thenApply(id -> name);
var flat = completedFuture(7).thenCompose(id -> name);
System.out.println(nested.isDone() + " " + flat.isDone());
```

<details>
<summary>Ответ</summary>

`true false`. Внешний этап уже отдал объект `name` как значение. Скомпонованный этап ждёт результата `name`.

</details>

### 20. Как положение fallback меняет результат?

```java
var broken = CompletableFuture.<Integer>failedFuture(new IllegalStateException());
var first = broken.exceptionally(error -> 7).thenApply(x -> x * 2);
var second = broken.thenApply(x -> x * 2).exceptionally(error -> 7);
System.out.println(first.join() + " " + second.join());
```

<details>
<summary>Ответ</summary>

`14 7`. В первой цепочке умножение получает запасное значение. Во второй цепочке умножение пропускается, а fallback становится итогом.

</details>

### 21. Какие барьеры завершатся после отказа?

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

Сначала `true false`, затем `true`. Первая ошибка побеждает в гонке `anyOf`. `allOf` ждёт завершения второго входа и после него тоже сообщает ошибку.

</details>

### 22. Затронет ли локальный таймаут источник?

```java
var shared = new CompletableFuture<String>();
var view = shared.copy().completeOnTimeout("cached", 0, MILLISECONDS);
System.out.println(view.get(2, SECONDS));
System.out.println(shared.complete("fresh") + " " + shared.join());
```

<details>
<summary>Ответ</summary>

`cached`, затем `true fresh`. Таймер завершает копию. Исходник остаётся доступен для свежего ответа.

</details>

### 23. Гарантирует ли Async другой поток?

```java
var source = new CompletableFuture<Integer>();
Executor inline = Runnable::run;
var result = source.thenApplyAsync(value -> Thread.currentThread().getName(), inline);
source.complete(1);
System.out.println(result.join().equals(Thread.currentThread().getName()));
```

<details>
<summary>Ответ</summary>

`true`. Продолжение передано указанному исполнителю, который запускает команду сразу в том же потоке.

</details>

### 24. Какую ошибку увидит подписчик whenComplete?

```java
var source = CompletableFuture.<String>failedFuture(new IllegalArgumentException("source"));
var observed = source.whenComplete((value, error) -> {
    throw new IllegalStateException("observer");
});
System.out.println(observed.handle((value, error) -> error.getCause().getMessage()).join());
```

<details>
<summary>Ответ</summary>

`source`. При двух ошибках приоритет у исходной. Если исходник заменить успешным `completedFuture("ok")`, зависимый этап упадёт с причиной `observer`.

</details>

### 25. Где осталась ошибка, если join прошёл успешно?

```java
var root = completedFuture("ok");
var child = root.thenApply(value -> {
    throw new IllegalStateException("mapping");
});
System.out.println(root.join() + " " + child.isCompletedExceptionally());
```

<details>
<summary>Ответ</summary>

`ok true`. Исключение принадлежит зависимому этапу. Если сервис возвращает исходник и теряет ссылку на зависимый этап, вызывающий увидит успех. Возвращай этап, представляющий завершение всей обещанной работы, или явно наблюдай отдельный побочный эффект.

</details>

После разбора кода ответь ещё раз на вопросы 04, 07, 11, 12 и 16. Затем проверь эти ответы на практике в [итоговом проекте](../../../src/main/java/ru/learn/cuncurrent/async/EXERCISES.md#45-итоговый-проект-собрать-предложение-для-карточки-товара). Для вопросов об общем состоянии и пулах продолжи [разбор многопоточности](../../interview/advanced/concurrency.md#пулы-и-future).
