# 45 задач по Java CompletableFuture

[Шпаргалка](README.md) · [Теория и вопросы](../../../../../../../docs/theory/java/completable-future.md)

Сначала напиши код по условию и проверь его на указанных примерах. После этого раскрой решение. Короткие фрагменты вставляй в `main`, объявив `throws Exception`. Фрагменты с объявлениями `static` размещай в классе рядом с `main`. Для `assert` включи `-ea` в VM options или перенеси проверки в JUnit 5. Все задания рассчитаны на Java 17.

```java
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

import static java.util.concurrent.CompletableFuture.*;
import static java.util.concurrent.TimeUnit.*;
```

Для проверки порядка используй незавершённые future, которые тест завершает вручную. Для проверок с реальными потоками ограничивай время ожидания и закрывай созданные пулы в `finally`. В коде сервиса оставляй ожидание `get` или `join` вызывающей стороне. После успешного барьера можно читать уже готовые значения через `join`.

## 01–09. Основы

### 01. Готовое значение

Создай `CompletableFuture<String>` со значением `"ready"` без запуска задачи. Проверь, что future завершён и `join()` сразу возвращает строку.

<details>
<summary>Решение</summary>

```java
var result = completedFuture("ready");
assert result.isDone();
assert result.join().equals("ready");
```

</details>

### 02. Завершить вручную

Создай незавершённый future для номера заказа. Попытайся записать сначала `42`, затем `99`. Проверь результаты обеих попыток и прочитай сохранённый номер.

<details>
<summary>Решение</summary>

```java
var order = new CompletableFuture<Integer>();
assert !order.isDone();
boolean first = order.complete(42);
boolean second = order.complete(99);
assert first && !second && order.join() == 42;
```

</details>

### 03. Прочитать готовую ошибку

Создай future с `IllegalArgumentException("bad id")`. Напиши код, который проверяет тип исключения из `join()` и из `get()` и сверяет исходную причину в обоих случаях.

<details>
<summary>Решение</summary>

```java
var cause = new IllegalArgumentException("bad id");
CompletableFuture<Integer> failed = failedFuture(cause);
try {
    failed.join();
    throw new AssertionError("Expected failure");
} catch (CompletionException ex) {
    assert ex.getCause() == cause;
}
try {
    failed.get();
    throw new AssertionError("Expected failure");
} catch (ExecutionException ex) {
    assert ex.getCause() == cause;
}
```

</details>

### 04. Получить значение у исполнителя

Создай однопоточный исполнитель с именем потока `inventory-worker`. В задаче вычисли длину `"inventory"` и добавь к ней имя потока. Ожидается `"9@inventory-worker"`.

<details>
<summary>Решение</summary>

```java
var executor = Executors.newSingleThreadExecutor(
        task -> new Thread(task, "inventory-worker"));
try {
    var result = supplyAsync(() -> "inventory".length() + "@"
            + Thread.currentThread().getName(), executor);
    assert result.get(2, SECONDS).equals("9@inventory-worker");
} finally {
    executor.shutdownNow();
}
```

</details>

### 05. Выполнить действие без результата

Запусти действие, которое устанавливает флаг `sent`. Объяви возвращаемый future с типом `Void` и проверь, что после завершения флаг равен `true`.

<details>
<summary>Решение</summary>

```java
var sent = new AtomicBoolean();
CompletableFuture<Void> result = runAsync(() -> sent.set(true));
result.get(2, SECONDS);
assert sent.get();
```

</details>

### 06. Преобразовать значение дважды

Из future со строкой `"  java  "` удали пробелы по краям и получи длину отдельным этапом. Ожидается future с числом `4`.

<details>
<summary>Решение</summary>

```java
var length = completedFuture("  java  ")
        .thenApply(String::trim)
        .thenApply(String::length);
assert length.join() == 4;
```

</details>

### 07. Записать событие после результата

Создай незавершённый future для номера заказа. После успеха добавь в список `"order:7"`, следующим этапом добавь `"done"`. До завершения список пуст, после завершения события стоят именно в этом порядке.

<details>
<summary>Решение</summary>

```java
var events = new ArrayList<String>();
var order = new CompletableFuture<Integer>();
var result = order.thenAccept(id -> events.add("order:" + id))
        .thenRun(() -> events.add("done"));
assert events.isEmpty();
order.complete(7);
result.join();
assert events.equals(List.of("order:7", "done"));
```

</details>

### 08. Взять результат без ожидания

Прочитай значение незавершённого future с запасной строкой `"pending"`. Затем заверши его успешным `null` и прочитай снова. Проверь, что получилось `"pending"`, затем `null`.

<details>
<summary>Решение</summary>

```java
var value = new CompletableFuture<String>();
assert value.getNow("pending").equals("pending");
value.complete(null);
assert value.isDone() && value.getNow("pending") == null;
```

</details>

### 09. Пропустить продолжение после ошибки

Подпишись на незавершённый future через `thenApply` и увеличь счётчик внутри функции. Заверши исходный future ошибкой. Проверь, что счётчик остался равен нулю, а зависимый этап завершился с той же причиной.

<details>
<summary>Решение</summary>

```java
var calls = new AtomicInteger();
var source = new CompletableFuture<Integer>();
var mapped = source.thenApply(value -> {
    calls.incrementAndGet();
    return value * 2;
});
var failure = new IllegalStateException("missing");
source.completeExceptionally(failure);
assert calls.get() == 0 && mapped.isCompletedExceptionally();
assert mapped.handle((value, error) -> error.getCause()).join() == failure;
```

</details>

## 10–18. Композиция

### 10. Загрузить по ключу из предыдущего этапа

Из `CompletionStage<Integer>` получи ID пользователя, затем вызови `loadName(id)`, возвращающий `CompletionStage<String>`. Убедись, что загрузчик не вызван до получения ID, а итоговый этап ждёт имя. Для ID `7` верни `"Ada"`.

<details>
<summary>Решение</summary>

```java
var id = new CompletableFuture<Integer>();
var name = new CompletableFuture<String>();
var calls = new ArrayList<Integer>();
Function<Integer, CompletionStage<String>> loadName = userId -> {
    calls.add(userId);
    return name;
};
CompletionStage<String> result = id.thenCompose(loadName);
assert calls.isEmpty();
id.complete(7);
assert calls.equals(List.of(7)) && !result.toCompletableFuture().isDone();
name.complete("Ada");
assert result.toCompletableFuture().join().equals("Ada");
```

</details>

### 11. Сложить две независимые цены

Получи стоимость товара и доставки из двух независимых future. При завершении доставки со значением `250` результат ещё недоступен. Когда товар стоит `1200`, итог должен быть `1450` в копейках. Повтори проверку при обратном порядке завершения.

<details>
<summary>Решение</summary>

```java
for (boolean shippingFirst : List.of(true, false)) {
    var goods = new CompletableFuture<Integer>();
    var shipping = new CompletableFuture<Integer>();
    var total = goods.thenCombine(shipping, Integer::sum);
    if (shippingFirst) {
        shipping.complete(250);
        assert !total.isDone();
        goods.complete(1200);
    } else {
        goods.complete(1200);
        assert !total.isDone();
        shipping.complete(250);
    }
    assert total.join() == 1450;
}
```

</details>

### 12. Уведомить после двух успехов

Два future возвращают `"A"` и `"B"`. Когда оба готовы, запиши `"AB"`, затем запиши `"published"` действием, которому не нужны значения. При падении одного входа список должен остаться пустым.

<details>
<summary>Решение</summary>

```java
for (boolean success : List.of(true, false)) {
    var events = new ArrayList<String>();
    var first = new CompletableFuture<String>();
    var second = new CompletableFuture<String>();
    var saved = first.thenAcceptBoth(second, (a, b) -> events.add(a + b));
    var published = saved.runAfterBoth(second, () -> events.add("published"));
    second.complete("B");
    assert events.isEmpty();
    if (success) {
        first.complete("A");
        published.join();
        assert events.equals(List.of("AB", "published"));
    } else {
        first.completeExceptionally(new IllegalStateException("missing"));
        assert published.isCompletedExceptionally() && events.isEmpty();
    }
}
```

Вторая зависимость в `runAfterBoth` здесь нужна для знакомства с методом. В цепочке `saved` она уже учтена, поэтому достаточно `saved.thenRun(...)`.

</details>

### 13. Собрать типизированный список

Напиши `sequence` для списка future одного типа. Входы `[a,b,c]` могут завершиться в порядке `c,a,b`, но результат должен идти в исходном порядке. Пустой вход даёт пустой список. При ошибке одного входа итог завершится ошибкой, когда завершатся все входы.

<details>
<summary>Решение</summary>

```java
static <T> CompletableFuture<List<T>> sequence(List<CompletableFuture<T>> input) {
    var stages = List.copyOf(input);
    return allOf(stages.toArray(CompletableFuture<?>[]::new))
            .thenApply(ignored -> stages.stream().map(CompletableFuture::join).toList());
}
```

После успешного барьера каждый `join` читает готовое значение. Снимок входного списка сохраняет порядок, даже если вызывающий изменит свой список.

</details>

### 14. Получить первый исход

Передай в общую гонку `CompletableFuture<String>` и `CompletableFuture<Integer>`. Заверши первой ветку с числом `7`, проверь значение и тип. Повтори опыт, завершив первой ветку с ошибкой. В обоих случаях позже заверши оставшуюся ветку.

<details>
<summary>Решение</summary>

```java
var text = new CompletableFuture<String>();
var number = new CompletableFuture<Integer>();
CompletableFuture<Object> winner = anyOf(text, number);
number.complete(7);
assert winner.join() instanceof Integer value && value == 7;
assert !text.isDone();
text.complete("later");

var bad = new CompletableFuture<String>();
var slow = new CompletableFuture<Integer>();
var race = anyOf(bad, slow);
bad.completeExceptionally(new IllegalArgumentException("bad response"));
assert race.isCompletedExceptionally() && !slow.isDone();
slow.complete(7);
assert race.isCompletedExceptionally();
```

</details>

### 15. Преобразовать ответ быстрого источника

Два источника возвращают строки и в этом задании дают только успех. Верни длину ответа того, кто завершится первым. Для контролируемого порядка `"east"`, затем `"central"` ожидается `4`.

<details>
<summary>Решение</summary>

```java
var central = new CompletableFuture<String>();
var east = new CompletableFuture<String>();
var length = central.applyToEither(east, String::length);
east.complete("east");
assert length.join() == 4 && !central.isDone();
central.complete("central");
assert length.join() == 4;
```

При смешении ошибки и успеха понадобится другой контракт. Его реализуешь в задаче 37.

</details>

### 16. Записать победителя и отметить готовность

Для двух будущих успешных строк сделай две независимые подписки. Первая записывает значение победителя, вторая отмечает готовность без чтения строки. В тесте заверши источники по очереди. Запись победителя и отметка должны появиться по одному разу, их взаимный порядок свободный.

<details>
<summary>Решение</summary>

```java
var first = new CompletableFuture<String>();
var second = new CompletableFuture<String>();
var saved = new ArrayList<String>();
var count = new AtomicInteger();
var accepted = first.acceptEither(second, saved::add);
var signalled = first.runAfterEither(second, count::incrementAndGet);
second.complete("backup");
first.complete("primary");
allOf(accepted, signalled).join();
assert saved.equals(List.of("backup")) && count.get() == 1;
```

</details>

### 17. Собрать небольшой граф зависимостей

Свяжи незавершённые загрузки заказа и доставки. Доставка доступна независимо, а цена товара начинается только после получения SKU из заказа. Лог до завершения заказа пуст. Для товара `"book"` за `900` и доставки за `150` ожидается итог `1050`.

<details>
<summary>Решение</summary>

```java
var sku = new CompletableFuture<String>();
var delivery = new CompletableFuture<Integer>();
var price = new CompletableFuture<Integer>();
var requests = new ArrayList<String>();
var total = sku.thenCompose(product -> {
    requests.add(product);
    return price;
}).thenCombine(delivery, Integer::sum);

delivery.complete(150);
assert requests.isEmpty();
sku.complete("book");
assert requests.equals(List.of("book")) && !total.isDone();
price.complete(900);
assert total.join() == 1050;
```

</details>

### 18. Запустить пакет запросов до ожидания

Напиши `fetchMany(ids, fetch)`. Сразу после вызова загрузчик должен получить все ID в порядке входа, даже если ни один ответ ещё не пришёл. Сохрани порядок и повторяющиеся ID. Проверь `[3,1,3]`, где последний ответ приходит первым. В этом задании загрузчик всегда возвращает future.

<details>
<summary>Решение</summary>

```java
static <K, T> CompletableFuture<List<T>> fetchMany(
        List<K> ids, Function<K, CompletableFuture<T>> fetch) {
    return sequence(ids.stream().map(fetch).toList());
}
```

Используй `sequence` из задачи 13. Для входа из трёх ID тестовый загрузчик выдаёт три отдельных незавершённых future, даже если ключи совпали.

</details>

## 19–27. Ошибки и таймауты

### 19. Подставить запасное значение

Ошибка необязательного запроса за рекомендациями должна дать пустой список. Успешный список `["book"]` должен остаться таким же. Напиши общий обработчик и проверь оба исхода.

<details>
<summary>Решение</summary>

```java
Function<CompletableFuture<List<String>>, CompletableFuture<List<String>>> read =
        source -> source.exceptionally(error -> List.of());
assert read.apply(failedFuture(new IllegalStateException("offline"))).join().isEmpty();
assert read.apply(completedFuture(List.of("book"))).join().equals(List.of("book"));
```

</details>

### 20. Записать метрику, сохранив итог

Подпишись на успех и ошибку. Запиши `"ok"` или `"error"` по одному разу, сохранив успешное значение либо исходную причину. Затем намеренно сломай наблюдателя на успешном входе и проверь, что зависимый этап упал.

<details>
<summary>Решение</summary>

```java
var events = new ArrayList<String>();
var offline = new IllegalStateException("offline");
BiConsumer<String, Throwable> observe = (value, error) ->
        events.add(error == null ? "ok" : "error");
assert completedFuture("Ada").whenComplete(observe).join().equals("Ada");
var failed = CompletableFuture.<String>failedFuture(offline).whenComplete(observe);
assert failed.handle((value, error) -> error.getCause()).join() == offline;
assert events.equals(List.of("ok", "error"));
var broken = completedFuture("Ada").whenComplete((value, error) -> {
    throw new IllegalStateException("metrics unavailable");
});
assert broken.isCompletedExceptionally();
```

</details>

### 21. Превратить оба исхода в ответ

Преобразуй future в строковый статус. Для `"Ada"` получи `"OK:Ada"`, для успешного `null` — `"OK:null"`, для `IllegalArgumentException` — `"ERROR:IllegalArgumentException"`.

<details>
<summary>Решение</summary>

```java
Function<CompletableFuture<String>, CompletableFuture<String>> status =
        source -> source.handle((value, error) -> error == null
                ? "OK:" + value
                : "ERROR:" + error.getClass().getSimpleName());
assert status.apply(completedFuture("Ada")).join().equals("OK:Ada");
assert status.apply(completedFuture(null)).join().equals("OK:null");
assert status.apply(failedFuture(new IllegalArgumentException())).join()
        .equals("ERROR:IllegalArgumentException");
```

Этот тест передаёт ошибку напрямую через `failedFuture`. В длинной цепочке обработчик может получить обёртку. В задаче 23 нужно проверить конкретную причину.

</details>

### 22. Вызвать запасной сервис только после ошибки

Основной и запасной сервисы возвращают `CompletionStage<String>`. Если основной успешен, загрузчик резерва не вызывается. При ошибке основного итог ждёт ответ резерва и возвращает его значение либо его ошибку.

<details>
<summary>Решение</summary>

```java
static <T> CompletionStage<T> withBackup(
        CompletionStage<T> source, Supplier<CompletionStage<T>> backup) {
    return source.exceptionallyCompose(error -> backup.get());
}
```

Проверяй вызовы счётчиком. Когда основной future падает, оставь резервный незавершённым и проверь, что итог тоже ещё ждёт. В отдельной проверке заверши резерв ошибкой.

</details>

### 23. Гасить только ожидаемую ошибку

При `TimeoutException` верни `"cached"`. При `IllegalArgumentException` или отмене сохрани исключительный исход. Проверь прямую ошибку и ту же ошибку, обёрнутую одним или несколькими `CompletionException`.

<details>
<summary>Решение</summary>

```java
static Throwable unwrap(Throwable error) {
    while ((error instanceof CompletionException || error instanceof ExecutionException)
            && error.getCause() != null) {
        error = error.getCause();
    }
    return error;
}

static CompletionStage<String> cachedOnTimeout(CompletionStage<String> source) {
    return source.exceptionallyCompose(error -> unwrap(error) instanceof TimeoutException
            ? completedFuture("cached")
            : failedFuture(error));
}
```

Отмена входит в исключительные исходы. Она может прийти как причина `CompletionException`, поэтому у зависимого этапа проверяй причину. При успехе с `null` fallback также не срабатывает.

</details>

### 24. Собрать все исходы, включая ошибки

Верни список результатов в исходном порядке. Успешный `null` должен отличаться от ошибки. Для `[success("A"), failure(ex), success(null)]` ожидаются три записи со значением или причиной. Проверь также пустой вход и отменённый элемент.

<details>
<summary>Решение</summary>

```java
record Outcome<T>(T value, Throwable error) {}

static <T> CompletableFuture<List<Outcome<T>>> settled(List<CompletableFuture<T>> sources) {
    var outcomes = sources.stream()
            .map(source -> source.handle((value, error) -> new Outcome<>(value, error)))
            .toList();
    return sequence(outcomes);
}
```

Здесь `sequence` из задачи 13 получает future со значениями `Outcome`. У успешной записи поле `error` равно `null`.

</details>

### 25. Ограничить только время ожидания

Вызови `get` с нулевым таймаутом на незавершённом future. После `TimeoutException` проверь, что future по-прежнему открыт, затем заверши его числом `7` и прочитай число.

<details>
<summary>Решение</summary>

```java
var source = new CompletableFuture<Integer>();
try {
    source.get(0, MILLISECONDS);
    throw new AssertionError("Expected wait timeout");
} catch (TimeoutException expected) {
    assert !source.isDone();
}
boolean completed = source.complete(7);
assert completed && source.join() == 7;
```

</details>

### 26. Завершить сам future по таймауту

На незавершённом future установи `orTimeout`. Проверь идентичность возвращённого объекта, причину завершения и то, что поздний `complete("late")` возвращает `false`. Во втором сценарии выставь таймаут на уже готовый future и проверь сохранение значения.

<details>
<summary>Решение</summary>

```java
var source = new CompletableFuture<String>();
var timed = source.orTimeout(10, MILLISECONDS);
assert timed == source;
var error = timed.handle((value, failure) -> failure).get(2, SECONDS);
assert error instanceof TimeoutException;
boolean late = source.complete("late");
assert !late;
assert completedFuture("ready").orTimeout(0, MILLISECONDS).join().equals("ready");
```

Короткий таймаут запускает проверяемое поведение. Ожидание с запасом защищает тест от зависания без проверки точного времени срабатывания.

</details>

### 27. Дать одному клиенту запасной ответ

Два клиента подписаны на общее вычисление. Первый по истечении времени возвращает `"cached"`, второй ждёт исходное значение `"fresh"`. Первому дай отдельный future и проверь, что его таймаут оставляет общее вычисление открытым.

<details>
<summary>Решение</summary>

```java
var shared = new CompletableFuture<String>();
var impatient = shared.copy().completeOnTimeout("cached", 10, MILLISECONDS);
var patient = shared.copy();
assert impatient.get(2, SECONDS).equals("cached");
assert !shared.isDone() && !patient.isDone();
shared.complete("fresh");
assert patient.join().equals("fresh") && impatient.join().equals("cached");
```

</details>

## 28–36. Потоки и границы

### 28. Управлять местом выполнения продолжения

На готовом future запиши имя потока из `thenApply`. Затем на другом готовом future запиши имя из `thenApplyAsync` с явным исполнителем `cpu-worker`. Повтори обычное продолжение на незавершённом future и заверши его отдельным потоком `client-callback`.

<details>
<summary>Решение</summary>

```java
var cpu = Executors.newSingleThreadExecutor(task -> new Thread(task, "cpu-worker"));
try {
    Function<Integer, String> threadName = value -> Thread.currentThread().getName();
    assert completedFuture(1).thenApply(threadName).join()
            .equals(Thread.currentThread().getName());
    assert completedFuture(1).thenApplyAsync(threadName, cpu).get(2, SECONDS)
            .equals("cpu-worker");

    var source = new CompletableFuture<Integer>();
    var mapped = source.thenApply(threadName);
    new Thread(() -> source.complete(1), "client-callback").start();
    assert mapped.get(2, SECONDS).equals("client-callback");
} finally {
    cpu.shutdownNow();
}
```

Наблюдения относятся к этим трём управляемым сценариям. В общем случае исполнитель без `Async` определяется тем, как и кем завершается этап.

</details>

### 29. Убрать ожидание из рабочего потока

На однопоточном исполнителе воспроизведи ситуацию, когда первая задача ждёт через `get` вторую задачу из того же пула. Используй таймаут, чтобы опыт закончился. Перепиши связку так, чтобы она успешно дала `42` на том же исполнителе.

<details>
<summary>Решение</summary>

```java
var worker = Executors.newSingleThreadExecutor();
try {
    var stuck = supplyAsync(() -> {
        var inner = supplyAsync(() -> 42, worker);
        try {
            return inner.get(20, MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new CompletionException(error);
        } catch (ExecutionException | TimeoutException error) {
            throw new CompletionException(error);
        }
    }, worker);
    assert stuck.handle((value, error) -> unwrap(error)).get(2, SECONDS)
            instanceof TimeoutException;

    var fixed = supplyAsync(() -> 40, worker)
            .thenCompose(value -> supplyAsync(() -> value + 2, worker));
    assert fixed.get(2, SECONDS) == 42;
} finally {
    worker.shutdownNow();
}
```

Используй `unwrap` из задачи 23. В исправленной цепочке исполнитель освобождает рабочий поток до выполнения второго задания.

</details>

### 30. Вернуть future даже при отклонении запуска

Напиши обёртку `submit` для `supplyAsync`. Успешная задача возвращает значение. Если исполнитель бросает `RejectedExecutionException` при постановке, метод возвращает упавший future с этой причиной. Проверь исполнителем, который всегда отклоняет задачу.

<details>
<summary>Решение</summary>

```java
static <T> CompletableFuture<T> submit(Supplier<T> operation, Executor executor) {
    try {
        return supplyAsync(operation, executor);
    } catch (RejectedExecutionException error) {
        return failedFuture(error);
    }
}
```

В тесте передай `Executor rejecting = task -> { throw new RejectedExecutionException("full"); };`. Ошибка внутри самого `operation` уже попадёт в future через `supplyAsync`.

</details>

### 31. Отменить результат и измерить, что стало с работой

Запусти управляемую задачу. Дождись сигнала, что она уже вошла в рабочий код, вызови `cancel(true)` на её `CompletableFuture` и проверь статус отмены. Затем открой затвор и убедись, что рабочий код завершился без прерывания.

<details>
<summary>Решение</summary>

```java
var worker = Executors.newSingleThreadExecutor();
var started = new CountDownLatch(1);
var release = new CountDownLatch(1);
var finished = new CompletableFuture<Boolean>();
try {
    var result = supplyAsync(() -> {
        started.countDown();
        try {
            boolean released = release.await(5, SECONDS);
            finished.complete(released && !Thread.currentThread().isInterrupted());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            finished.complete(false);
        }
        return 42;
    }, worker);
    if (!started.await(2, SECONDS)) {
        throw new AssertionError("Worker never started");
    }
    boolean cancelled = result.cancel(true);
    assert cancelled && result.isCancelled() && !finished.isDone();
    release.countDown();
    assert finished.get(2, SECONDS);
    assert result.isCancelled();
} finally {
    release.countDown();
    worker.shutdownNow();
}
```

</details>

### 32. Адаптировать API с callback

API принимает `BiConsumer<T, Throwable>`. При успехе передаёт значение, включая допустимый `null`, при ошибке — исключение. Напиши адаптер в `CompletableFuture<T>`. Поддержи callback, выполненный прямо при регистрации, отложенный callback, повторный сигнал и синхронное исключение при регистрации.

<details>
<summary>Решение</summary>

```java
static <T> CompletableFuture<T> fromCallback(
        Consumer<BiConsumer<T, Throwable>> register) {
    var result = new CompletableFuture<T>();
    try {
        register.accept((value, error) -> {
            if (error == null) {
                result.complete(value);
            } else {
                result.completeExceptionally(error);
            }
        });
    } catch (RuntimeException error) {
        result.completeExceptionally(error);
    }
    return result;
}
```

Пример для повтора — регистрация вызывает `callback.accept("A", null)`, затем `callback.accept("B", null)`. Побеждает первый сигнал. Для отложенного сценария тест сохраняет callback и вызывает его после выхода из адаптера.

</details>

### 33. Защитить исходный future от изменения

Верни наружу `CompletionStage<String>` внутреннего результата. Получатель должен уметь добавить продолжение, но завершение future, полученного через `toCompletableFuture()`, не должно менять исходник. Сравни с простым возвратом того же объекта под типом `CompletionStage`.

<details>
<summary>Решение</summary>

```java
var source = new CompletableFuture<String>();
CompletionStage<String> exposed = source.minimalCompletionStage();
var count = exposed.thenApply(String::length);
var client = exposed.toCompletableFuture();
client.complete("fake");
assert !source.isDone();
source.complete("server");
assert count.toCompletableFuture().join() == 6;

var unprotected = new CompletableFuture<String>();
CompletionStage<String> typedAsStage = unprotected;
typedAsStage.toCompletableFuture().complete("fake");
assert unprotected.join().equals("fake");
```

</details>

### 34. Отложить отправку работы исполнителю

Поставь задачу в `delayedExecutor` с задержкой `25` миллисекунд и базовым исполнителем `retry-worker`. Проверь имя потока из самой задачи. Ограничь ожидание результата снаружи, а разницу в миллисекундах оставь за пределами проверок.

<details>
<summary>Решение</summary>

```java
var worker = Executors.newSingleThreadExecutor(task -> new Thread(task, "retry-worker"));
try {
    Executor delayed = delayedExecutor(25, MILLISECONDS, worker);
    var result = supplyAsync(() -> Thread.currentThread().getName(), delayed);
    assert result.get(2, SECONDS).equals("retry-worker");
} finally {
    worker.shutdownNow();
}
```

Планировщик задержки лишь передаёт работу базовому исполнителю. Если он отклонит её уже после задержки, полагаться на обработку синхронного отклонения из задачи 30 нельзя. Для управляемого повтора дальше используется отдельный этап задержки с сигналом ошибки.

</details>

### 35. Перенести контекст и очистить рабочий поток

В вызывающем потоке установи `ThreadLocal<String>` с ID запроса. В рабочем потоке прочитай его через обёртку над исполнителем, затем выполни на том же потоке обычную задачу и проверь, что ID не утёк. Если до выполнения в рабочем потоке было своё значение, обёртка должна его восстановить. Для этой задачи `null` означает отсутствие контекста.

<details>
<summary>Решение</summary>

```java
static Executor withContext(Executor delegate, ThreadLocal<String> context) {
    return task -> {
        String captured = context.get();
        delegate.execute(() -> {
            String previous = context.get();
            try {
                if (captured == null) {
                    context.remove();
                } else {
                    context.set(captured);
                }
                task.run();
            } finally {
                if (previous == null) {
                    context.remove();
                } else {
                    context.set(previous);
                }
            }
        });
    };
}
```

Для проверки передай обёртку в `supplyAsync(context::get, wrapped)`, затем передай исходный исполнитель в новый `supplyAsync`. Контекст здесь снимается в момент вызова `execute`. Для продолжения, поставленного после ответа внешнего сервиса, это может быть поток завершения. Чтобы переносить контекст HTTP-запроса, захвати его на входе в запрос и явно передай в работу.

</details>

### 36. Написать детерминированный тест цепочки

Сделай исполнитель, который складывает задания в очередь, а тест сам запускает их по одному. Свяжи незавершённый вход со стадией `thenApplyAsync(x → x + 1)`. Проверь пустую очередь до завершения входа, одну работу после завершения и результат `42` после ручного запуска. Повтори для ошибки на входе, при которой задач в очереди не будет.

<details>
<summary>Решение</summary>

```java
var jobs = new ArrayDeque<Runnable>();
Executor manual = jobs::addLast;
var input = new CompletableFuture<Integer>();
var result = input.thenApplyAsync(value -> value + 1, manual);
assert jobs.isEmpty() && !result.isDone();
input.complete(41);
assert jobs.size() == 1 && !result.isDone();
jobs.removeFirst().run();
assert result.join() == 42 && jobs.isEmpty();

var failed = new CompletableFuture<Integer>();
var skipped = failed.thenApplyAsync(value -> value + 1, manual);
failed.completeExceptionally(new IllegalStateException("offline"));
assert skipped.isCompletedExceptionally() && jobs.isEmpty();
```

`ArrayDeque` подходит для однопоточного теста, где и завершение, и ручной запуск происходят из `main`.

</details>

## 37–45. Сервисные сценарии

### 37. Вернуть первый успешный ответ

Напиши `firstSuccess` для списка future одного типа. Ошибка быстрой ветки не мешает медленной победить. При полном отказе сохрани все причины в исходном порядке. Определи ошибку для пустого списка. Проверь успешный `null`, две ошибки в обратном порядке и почти одновременные завершения.

<details>
<summary>Решение</summary>

```java
static <T> CompletionStage<T> firstSuccess(List<CompletableFuture<T>> input) {
    var sources = List.copyOf(input);
    if (sources.isEmpty()) {
        return failedStage(new IllegalArgumentException("No sources"));
    }

    var result = new CompletableFuture<T>();
    var remaining = new AtomicInteger(sources.size());
    var errors = new Throwable[sources.size()];
    for (int i = 0; i < sources.size(); i++) {
        int index = i;
        sources.get(i).whenComplete((value, error) -> {
            if (error == null) {
                result.complete(value);
            } else {
                errors[index] = unwrap(error);
                if (remaining.decrementAndGet() == 0) {
                    var unavailable = new IllegalStateException("All sources failed");
                    for (Throwable cause : errors) {
                        unavailable.addSuppressed(cause);
                    }
                    result.completeExceptionally(unavailable);
                }
            }
        });
    }
    return result.minimalCompletionStage();
}
```

Для полного отказа каждый обработчик записывает свою причину перед атомарным уменьшением счётчика. Последний видит предыдущие записи. При успехе результат фиксирует первый успешный вызов `complete`. Остальные источники сохраняют свой жизненный цикл. Используй `unwrap` из задачи 23.

</details>

### 38. Вернуть ошибку, пока вторая ветка ещё работает

Напиши `failFastAll`, который ждёт все успехи, но завершится сразу после первой ошибки. Незавершённые входы при этом не меняются. Проверь раннюю ошибку, общий успех и пустой список.

<details>
<summary>Решение</summary>

```java
static CompletionStage<Void> failFastAll(List<CompletableFuture<?>> input) {
    var sources = List.copyOf(input);
    var result = new CompletableFuture<Void>();
    for (var source : sources) {
        source.whenComplete((value, error) -> {
            if (error != null) {
                result.completeExceptionally(error);
            }
        });
    }
    allOf(sources.toArray(CompletableFuture<?>[]::new)).thenRun(() -> result.complete(null));
    return result.minimalCompletionStage();
}
```

`allOf` здесь отвечает только за общий успех. В тесте намеренно оставь одну ветку незавершённой и проверь ошибку результата до её завершения.

</details>

### 39. Объединить одновременные запросы с одним ключом

Напиши загрузчик, который запускает один внешний вызов для одновременных запросов одного ключа. Разные ключи загружаются независимо. После успеха или ошибки следующий запрос начинает новую загрузку. Проверь готовый результат от загрузчика, синхронное исключение и таймаут только у одного подписчика.

<details>
<summary>Решение</summary>

```java
static <T> CompletionStage<T> invoke(Supplier<? extends CompletionStage<T>> operation) {
    try {
        return Objects.requireNonNull(operation.get());
    } catch (RuntimeException error) {
        return failedFuture(error);
    }
}

static final class SharedLoads<K, T> {
    private final ConcurrentMap<K, CompletableFuture<T>> inFlight = new ConcurrentHashMap<>();
    private final Function<K, CompletionStage<T>> fetch;

    SharedLoads(Function<K, CompletionStage<T>> fetch) {
        this.fetch = fetch;
    }

    CompletionStage<T> load(K key) {
        var mine = new CompletableFuture<T>();
        var existing = inFlight.putIfAbsent(key, mine);
        if (existing != null) {
            return existing.minimalCompletionStage();
        }

        invoke(() -> fetch.apply(key)).whenComplete((value, error) -> {
            inFlight.remove(key, mine);
            if (error == null) {
                mine.complete(value);
            } else {
                mine.completeExceptionally(error);
            }
        });
        return mine.minimalCompletionStage();
    }
}
```

Сначала публикуется заглушка, затем запускается загрузчик. Даже синхронное завершение находит запись. Удаление выполняется после окончания внешнего вызова и до оповещения подписчиков, поэтому продолжение может сразу начать новую загрузку. Для личного таймаута подписчик вызывает `load(key).toCompletableFuture().orTimeout(...)`.

</details>

### 40. Повторить только временную ошибку

Напиши повтор асинхронного запроса с максимум тремя попытками, включая первую. Повторяй только ошибки, которые принимает предикат. Перед повтором жди асинхронный сигнал задержки. Проверь успех со второй попытки, немедленный отказ при постоянной ошибке, третью ошибку как финальную и ошибку самого этапа задержки.

<details>
<summary>Решение</summary>

```java
static <T> CompletionStage<T> retry(
        Supplier<? extends CompletionStage<T>> request,
        Predicate<Throwable> retryable, Supplier<CompletionStage<Void>> pause) {
    return attempt(request, retryable, pause, 3);
}

static <T> CompletionStage<T> attempt(
        Supplier<? extends CompletionStage<T>> request,
        Predicate<Throwable> retryable, Supplier<CompletionStage<Void>> pause,
        int attemptsLeft) {
    return invoke(request).exceptionallyCompose(error -> {
        if (attemptsLeft <= 1 || !retryable.test(unwrap(error))) {
            return failedFuture(error);
        }
        return invoke(pause).thenCompose(ignored ->
                attempt(request, retryable, pause, attemptsLeft - 1));
    });
}
```

Используй `invoke` из задачи 39 и `unwrap` из задачи 23. В тесте дай каждой задержке свой незавершённый future. Счётчик вызовов остаётся прежним до разрешения задержки. Граница в три попытки также ограничивает глубину вызовов при синхронных ответах.

</details>

### 41. Ограничить активные обращения

Напиши обёртку с общим лимитом `2` для внешней зависимости. Третий одновременный вызов получает ошибку перегрузки сразу. Слот возвращается после завершения внешнего вызова с любым исходом, включая синхронный сбой запуска. Здесь future клиента означает, что фактическая операция завершилась. Клиентский таймаут на собственной копии слот не освобождает.

<details>
<summary>Решение</summary>

```java
static <T> CompletionStage<T> tryCall(
        Semaphore permits, Supplier<? extends CompletionStage<T>> externalCall) {
    if (!permits.tryAcquire()) {
        return failedStage(new RejectedExecutionException("Dependency is full"));
    }
    return invoke(externalCall)
            .whenComplete((value, error) -> permits.release())
            .toCompletableFuture().minimalCompletionStage();
}
```

Используй `invoke` из задачи 39 и передавай один `Semaphore(2)` всем запросам. Оставь два вызова открытыми и проверь отказ третьего. Дай копии первого результат по таймауту и снова проверь отказ. Когда внешний future действительно завершится, следующий вызов должен пройти.

</details>

### 42. Передать оставшееся время зависимой операции

В начале запроса есть монотонная отметка и бюджет `100` мс. Первая операция получает почти весь бюджет, а вторая стартует только после первой и получает остаток. С подставным временем проверь `100` мс и затем `30` мс. При истёкшем бюджете загрузчик вообще не вызывается. В этой задаче каждая зависимость сама соблюдает переданный ей таймаут.

<details>
<summary>Решение</summary>

```java
static <T> CompletionStage<T> callBefore(
        long deadlineNanos, LongSupplier now, LongFunction<CompletionStage<T>> call) {
    long remainingNanos = deadlineNanos - now.getAsLong();
    if (remainingNanos <= 0) {
        return failedStage(new TimeoutException("Request deadline exceeded"));
    }
    return invoke(() -> call.apply(remainingNanos));
}
```

В сервисе используй `System::nanoTime`. В тесте возьми `AtomicLong` с начальным значением `0` и рассчитай `deadline = now.get() + MILLISECONDS.toNanos(100)` один раз. Вызови `callBefore`, а внутри `thenCompose` повторно вызови его с тем же дедлайном. Перед ручным завершением первого вызова увеличь подставное время на `70` мс. При `100` мс второй вызов получает `TimeoutException` до входа в загрузчик. Используй `invoke` из задачи 39.

</details>

### 43. Обработать большой список небольшими волнами

Напиши метод, который выдаёт не больше `width` запросов одновременно. Для этой задачи запускай следующую волну после завершения всех элементов предыдущей. Собери по одному исходу на вход, сохрани порядок и продолжай после отдельных ошибок. Проверь `[A,B,C,D,E]` при ширине `2`, пустой вход и ширину `0`.

<details>
<summary>Решение</summary>

```java
static <K, T> CompletionStage<List<Outcome<T>>> fetchInWaves(
        List<K> input, int width, Function<K, CompletionStage<T>> fetch) {
    if (width <= 0) {
        return failedStage(new IllegalArgumentException("Width must be positive"));
    }
    var keys = List.copyOf(input);
    CompletableFuture<List<Outcome<T>>> result = completedFuture(new ArrayList<>());
    for (int start = 0; start < keys.size();) {
        int end = start + Math.min(width, keys.size() - start);
        var wave = keys.subList(start, end);
        result = result.thenCompose(outcomes -> {
            var requests = wave.stream()
                    .map(key -> invoke(() -> fetch.apply(key)).toCompletableFuture())
                    .toList();
            return settled(requests).thenApply(completed -> {
                outcomes.addAll(completed);
                return outcomes;
            });
        });
        start = end;
    }
    return result.thenApply(List::copyOf).minimalCompletionStage();
}
```

Используй `settled` из задачи 24 и `invoke` из задачи 39. Пока `A` не завершился, окончания `B` недостаточно для запуска `C` и `D`. Плюс волн — простой лимит. Минус — свободное место внутри текущей волны может простаивать.

</details>

### 44. Дать владельцу способ остановить работу

Адаптируй `Callable<T>` к паре из `CompletionStage<T>` и явной функции отмены. Используй исполнитель и задачу, которая реагирует на interrupt. Проверь нормальный результат, исключение, отклонение запуска и отмену до старта. Для уже запущенной задачи покажи отдельным сигналом, что она увидела прерывание.

<details>
<summary>Решение</summary>

```java
record Running<T>(CompletionStage<T> result, BooleanSupplier cancel) {}

static <T> Running<T> start(Executor executor, Callable<T> operation) {
    var result = new CompletableFuture<T>();
    var task = new FutureTask<T>(operation) {
        @Override
        protected void done() {
            try {
                result.complete(get());
            } catch (CancellationException error) {
                result.cancel(false);
            } catch (ExecutionException error) {
                result.completeExceptionally(error.getCause());
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                result.completeExceptionally(error);
            }
        }
    };
    try {
        executor.execute(task);
    } catch (RejectedExecutionException error) {
        result.completeExceptionally(error);
        return new Running<>(result.minimalCompletionStage(), () -> false);
    }
    return new Running<>(result.minimalCompletionStage(), () -> task.cancel(true));
}
```

`get()` вызывается внутри `done()`, когда `FutureTask` уже имеет исход. Отмена готовит ответ раньше, чем работа обязательно успеет выйти. Проверяй прерывание отдельным future или затвором из `Callable`. Для отмены до старта возьми ручной исполнитель из задачи 36 и запусти задание из очереди после отмены. Тело `Callable` вызваться не должно.

</details>

### 45. Итоговый проект. Собрать предложение для карточки товара

Напиши сервис с методом `CompletionStage<Offer> quote(String sku)`. Дай ему четыре подставных асинхронных клиента: каталог, цены и две реплики остатков. Все клиенты быстро возвращают управление, а тест сам завершает их future. Деньги храни в копейках. Успешные ответы клиентов содержат значения. `Offer` содержит название, цену, `OptionalInt` с остатком и предупреждение, если данные об остатке отсутствуют. Нулевой остаток считается успешным ответом.

#### Контракт

1. **Граф.** При старте параллельно запусти каталог и две реплики остатков. Когда приходит идентификатор товара из каталога, запроси цену по этому идентификатору. Цена и каталог обязательны. Их окончательная ошибка завершает запрос сразу, даже если остатки ещё ждут. Существующую ветку, которая уже завершилась, повторно не запускай.
2. **Остатки.** Возьми первый успешный ответ реплики. Отказ быстрой реплики оставляет шанс второй. Если обе отказали, верни карточку с пустым остатком и предупреждением `STOCK_UNAVAILABLE`. Если уже есть каталог и цена, а к дедлайну результата об остатках всё ещё нет, верни карточку с предупреждением `STOCK_TIMEOUT`. Если успешный остаток уже принят до дедлайна, сохрани его.
3. **Повторы и общий дедлайн.** Один бюджет `120` мс на весь запрос, начиная с входа в `quote`. Цену можно запросить ещё один раз при явно заданной временной ошибке, после задержки `20` мс. При каждом запуске передавай клиенту оставшееся время. Планировщик может запустить повтор с опозданием, поэтому перед второй попыткой снова проверь бюджет. Если к дедлайну нет каталога или цены, итог — `TimeoutException`. Значения, доставленные со времени дедлайна и позже, итог не меняют. Общий дедлайн должен сработать и тогда, когда зависимость так и не ответила.
4. **Перегрузка.** Ограничь до двух активных вызовов остатков суммарно по двум репликам и всем вызовам `quote` этого сервиса. Попытка запуска без слота сразу даёт ошибку ветки. У каждой начатой операции остатков раздели этап ответа и сигнал фактического завершения. Слот принадлежит операции до сигнала фактического завершения, в том числе после таймаута карточки. Если запуск бросил исключение, освободи слот сразу. Отдельный механизм остановки для этого задания не требуется.
5. **Границы.** Подставь монотонное время, планировщик и клиентов через конструктор. Синхронный сбой клиента превращается в ошибку его ветки. Если планировщик отклонил постановку дедлайна или повтора, запрос завершается с этой причиной. Отменяй оставшиеся задачи планировщика после завершения запроса, если они ещё не запустились. Для бизнес-цепочки используй композицию и разрешай гонки потокобезопасно. Возвращаемый этап позволяет подписываться на итог, сохраняя контроль над источником у сервиса. Запиши одно итоговое событие на запрос с исходом `ok`, `degraded`, `failed` или `timeout`.

#### Приёмка

Управляй временем и завершением future из теста. Чтобы смоделировать опоздание планировщика, умей продвинуть время и запустить задачи отдельно. Проверяй исход, причину ошибки, число вызовов и аргументы. Для настоящей гонки используй два потока, затвор и ограниченное ожидание. Добавь очистку ресурсов созданных исполнителей.

| Сценарий | Что проверить |
| --- | --- |
| Все ответы успешны | Обе реплики и каталог вызваны до ответа каталога. Цена вызвана после каталога с его ID. Карточка содержит цену и первый успешный остаток. |
| Быстрая реплика упала | Карточка получает поздний успешный остаток второй, включая значение `0`. |
| Обе реплики упали | Обязательные данные сохранены. Есть `STOCK_UNAVAILABLE`. |
| Каталог или цена упали | Ошибка обязательной ветки видна сразу. При ошибке каталога цена не стартует, при постоянной ошибке цены нет повтора. |
| Первая попытка цены временно упала | До задержки второй попытки нет. После неё новая попытка получает меньший бюджет. Следующая ошибка завершает запрос. |
| Повтор проснулся в момент дедлайна или позже | Цена повторно не запрашивается. Итог — `TimeoutException`. |
| В дедлайн ждут только остатки | Итог — карточка с `STOCK_TIMEOUT`. Поздний ответ не обновляет карточку. |
| В дедлайн нет обязательного ответа | Итог — `TimeoutException`. Поздний каталог не запускает цену. |
| Второй запрос пришёл при занятых слотах | Фактических вызовов остатков по-прежнему два. Первый клиентский таймаут или ранний ответ победителя сами не освобождают слот. После сигнала фактического окончания новый вызов занимает освобождённый слот. |
| Клиент бросил при запуске или планировщик отказал | Запрос получает конечный исход согласно роли ветки. После сбоя старта реплики её слот доступен снова. |
| Запрос завершился до таймера | Запланированные повтор и дедлайн отменены, насколько они ещё ожидают запуска. Личная отмена представления, полученного через `toCompletableFuture()`, оставляет другие подписки активными. |
| Таймер и ответ пытаются завершить запрос одновременно | Результат и итоговое событие появляются по одному разу. Отдельно проверь ответ непосредственно перед дедлайном и ответ в момент дедлайна. |

#### Как понять, что ты готов к собеседованию по теме

Реши задачу без просмотра предыдущих решений и прогони всю таблицу. Затем за пять минут объясни граф зависимостей, место выполнения продолжений, источник дедлайна и то, кто владеет каждым ресурсом. Покажи, как тест доказывает, что запрос завершился, пока внешняя работа ещё занимала слот. Наконец, измени одно условие на ходу, например сделай остатки обязательными, и допиши тест на новый исход.

Если код выдержал приёмку и ты можешь объяснить эти решения и ответить на [вопросы с разбором кода](../../../../../../../docs/theory/java/completable-future.md#разбор-кода), ты готов обсуждать `CompletableFuture` на Java-бэкенд-собеседовании. Для итоговой задачи эталон — контракт и проверяемые сценарии.
