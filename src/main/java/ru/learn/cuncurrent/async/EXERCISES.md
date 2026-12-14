# 45 задач по Java CompletableFuture

[Шпаргалка](README.md) · [Теория и вопросы](../../../../../../../docs/theory/java/concurrency/completable-future.md)

Для первых задач достаточно одного класса с методом `main`. Можешь взять каркас целиком или перенести импорты в свой класс. Открой первую задачу, вставь её заготовку и заполни строки с `TODO`. В каждой задаче есть проверка с ожидаемым выводом или результатом. Когда получишь этот результат, раскрой решение и сравни подходы.

```java
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

import static java.util.concurrent.CompletableFuture.*;
import static java.util.concurrent.TimeUnit.*;

public class FuturePractice {
    public static void main(String[] args) throws Exception {
        // Вставь сюда заготовку из задачи 01, затем заполни TODO.
    }
}
```

Фрагменты с объявлениями методов, например `static`, добавляй в класс рядом с `main`. Там, где заготовки для `main` уже нет, напиши внутри него вызов метода и повтори шаги из проверки. Условия можно проверять выводом в консоль. В скрытых решениях часто используется `assert`, для него включи `-ea` в VM options или замени его проверками JUnit 5. Все задания рассчитаны на Java 17.

Для проверки порядка используй незавершённые future, которые тест завершает вручную. Для проверок с реальными потоками ограничивай время ожидания и закрывай созданные пулы в `finally`. В коде сервиса оставляй ожидание `get` или `join` вызывающей стороне. После успешного барьера можно читать уже готовые значения через `join`.

[01–09. Основы](#0109-основы) · [10–18. Композиция](#1018-композиция) · [19–27. Ошибки и таймауты](#1927-ошибки-и-таймауты) · [28–36. Потоки и границы](#2836-потоки-и-границы) · [37–45. Сервисные сценарии](#3745-сервисные-сценарии)

## 01–09. Основы

Начни с одного результата и простого продолжения. Перед запуском проговори, в какой момент значение становится доступно следующему этапу.

### 01. Готовое значение

**Что написать.** Заполни одну строку, чтобы `result` уже содержал строку `"ready"`. Здесь ничего не вычисляется в другом потоке. Ищи метод для уже готового значения.

```java
CompletableFuture<String> result = null; // TODO
System.out.println(result.isDone());
System.out.println(result.join());
```

**Проверка.** Две строки вывода: `true`, затем `ready`.

<details>
<summary>Решение</summary>

```java
var result = CompletableFuture.completedFuture("ready");
System.out.println(result.isDone());
System.out.println(result.join());
```

</details>

### 02. Завершить вручную

**Что написать.** Допиши две строки в `main`. В первой передай `42` в метод `complete` у объекта `order`. Во второй передай `99` в тот же метод у того же `order`. Сохрани возвращённые `boolean` в `first` и `second`.

```java
var order = new CompletableFuture<Integer>();
System.out.println(order.isDone());

boolean first = false;  // TODO: попытка записать 42
boolean second = false; // TODO: попытка записать 99

System.out.println(first);
System.out.println(second);
System.out.println(order.join());
```

**Проверка.** Четыре строки вывода: `false`, `true`, `false`, `42`. Первая строка показывает состояние до записи. Следующие две показывают, удалась ли каждая попытка. Последняя показывает, какое число сохранилось.

В предыдущем задании future создавался уже готовым. Здесь `new CompletableFuture<>()` создаёт пустой результат, а значения в него записывает твой код.

<details>
<summary>Решение</summary>

```java
var order = new CompletableFuture<Integer>();
System.out.println(order.isDone());

boolean first = order.complete(42);
boolean second = order.complete(99);

System.out.println(first);
System.out.println(second);
System.out.println(order.join());
```

</details>

### 03. Прочитать готовую ошибку

**Что написать.** Создай уже упавший future из подготовленного исключения. Затем дважды прочитай один и тот же future: сначала через `join()`, потом через `get()`. Используй отдельный `try/catch` для каждого чтения и внутри каждого `catch` выведи тип пойманного исключения и сообщение его причины.

```java
var cause = new IllegalArgumentException("bad id");
CompletableFuture<Integer> failed = null; // TODO: создать из cause
// TODO: отдельно вызвать join() и get(); обработать обе ошибки
```

**Проверка.** Для `join()` получишь `CompletionException` с причиной `bad id`. Для `get()` — `ExecutionException` с той же причиной. Для `get()` оставь у `main` объявление `throws Exception`.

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

**Что написать.** Заполни строку с `result`. Нужно запустить вычисление на готовом исполнителе `worker`: внутри задачи посчитать длину строки `"inventory"` и присоединить имя текущего потока через `@`.

```java
var worker = Executors.newSingleThreadExecutor(
        job -> new Thread(job, "inventory-worker"));
try {
    CompletableFuture<String> result = null; // TODO: запустить вычисление на worker
    System.out.println(result.get(2, TimeUnit.SECONDS));
} finally {
    worker.shutdownNow();
}
```

**Проверка.** Вывод `9@inventory-worker`. Имя потока получи внутри передаваемой задачи через `Thread.currentThread().getName()`.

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

**Что написать.** Запусти асинхронное действие `sent.set(true)`. Действие только меняет флаг, поэтому его future имеет тип `Void`.

```java
var sent = new AtomicBoolean(false);
CompletableFuture<Void> result = null; // TODO: запустить действие
result.get(2, TimeUnit.SECONDS);
System.out.println(sent.get());
```

**Проверка.** После окончания действия выводится `true`. Пока действие не завершилось, читать флаг для проверки рано.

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

**Что написать.** Добавь к готовому `source` два последовательных `thenApply`. Первый удаляет пробелы по краям, второй считает длину уже очищенной строки.

```java
var source = CompletableFuture.completedFuture("  java  ");
CompletableFuture<Integer> length = null; // TODO: два преобразования
System.out.println(length.join());
```

**Проверка.** Вывод `4`. Здесь первый этап возвращает `String`, второй — `Integer`.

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

**Что написать.** Подпишись на `order`. При получении номера добавь в `events` строку вида `order:7`. К результату этой подписки добавь ещё один шаг, который добавляет `done`. Подписки подготовь до вызова `complete`.

```java
var order = new CompletableFuture<Integer>();
var events = new ArrayList<String>();
CompletableFuture<Void> done = null; // TODO: связать два действия
System.out.println(events);
order.complete(7);
done.join();
System.out.println(events);
```

**Проверка.** Первая строка `[]`, вторая `[order:7, done]`. Для первого действия нужен номер, для второго достаточно знать, что первое закончилось.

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

**Что написать.** Прочитай `value` без ожидания и выведи `"pending"`, если он ещё не готов. Затем заверши его успешным значением `null` и повтори ровно то же чтение.

```java
var value = new CompletableFuture<String>();
// TODO: вывести результат чтения с запасным значением "pending"
value.complete(null);
// TODO: повторить чтение с тем же запасным значением
```

**Проверка.** Первая строка `pending`, вторая `null`. Подсказка: `getNow` использует запасное значение, пока future открыт.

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

**Что написать.** Добавь к `source` преобразование, которое увеличивает `calls` и умножает число на два. После подписки заверши `source` подготовленной ошибкой и проверь состояние `mapped`.

```java
var source = new CompletableFuture<Integer>();
var calls = new AtomicInteger();
var failure = new IllegalStateException("missing");
CompletableFuture<Integer> mapped = null; // TODO: подписка с преобразованием
// TODO: завершить source ошибкой
System.out.println(calls.get());
System.out.println(mapped.isCompletedExceptionally());
```

**Проверка.** Вывод `0`, затем `true`. Вызови `mapped.join()` отдельно в `try/catch` и проверь, что причиной ошибки стал объект `failure`.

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

Задачи этой группы соединяют зависимые и независимые вычисления. По условию определи, какие этапы должны ждать друг друга и какие могут начаться одновременно.

### 10. Загрузить по ключу из предыдущего этапа

**Что написать.** На входе два управляемых future: один для ID, второй для имени. Свяжи `id` с загрузчиком `loadName` так, чтобы `result` представлял строку имени.

```java
var id = new CompletableFuture<Integer>();
var name = new CompletableFuture<String>();
var calls = new ArrayList<Integer>();
Function<Integer, CompletionStage<String>> loadName = userId -> {
    calls.add(userId);
    return name;
};
CompletableFuture<String> result = null; // TODO: вызвать загрузчик через продолжение
```

**Проверка.** Сразу после построения цепочки `calls` пуст, `result.isDone()` — `false`. После `id.complete(7)` в `calls` лежит `[7]`, а `result` ещё открыт. После `name.complete("Ada")` `result.join()` даёт `Ada`.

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
CompletableFuture<String> result = id.thenCompose(loadName);
assert calls.isEmpty();
id.complete(7);
assert calls.equals(List.of(7)) && !result.isDone();
name.complete("Ada");
assert result.join().equals("Ada");
```

</details>

### 11. Сложить две независимые цены

**Что написать.** Объедини два готовых к подписке, но ещё пустых future `goods` и `shipping` в `total`. Результат — сумма значений в копейках.

```java
var goods = new CompletableFuture<Integer>();
var shipping = new CompletableFuture<Integer>();
CompletableFuture<Integer> total = null; // TODO: объединить goods и shipping
```

**Проверка.** Вызови `shipping.complete(250)`. Сейчас `total.isDone()` даёт `false`. Затем вызови `goods.complete(1200)` и прочитай `1450`. Повтори с новой парой future в обратном порядке.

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

**Что написать.** Когда готовы обе строки, одним действием положи их конкатенацию в `events`. Вторым действием, которое ждёт окончания первого, добавь `"published"`.

```java
var first = new CompletableFuture<String>();
var second = new CompletableFuture<String>();
var events = new ArrayList<String>();
CompletableFuture<Void> published = null; // TODO: собрать цепочку действий
```

**Проверка.** После `second.complete("B")` список пуст. После `first.complete("A")` дождись `published` и получи `[AB, published]`. С новой парой входов заверши `first` ошибкой, а `second` успехом. В этом запуске `published` завершается ошибкой, список пуст.

<details>
<summary>Решение</summary>

```java
for (boolean success : List.of(true, false)) {
    var events = new ArrayList<String>();
    var first = new CompletableFuture<String>();
    var second = new CompletableFuture<String>();
    var saved = first.thenAcceptBoth(second, (a, b) -> events.add(a + b));
    var published = saved.thenRun(() -> events.add("published"));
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

Подписка на завершение `saved` гарантирует, что запись `published` произойдёт после записи `AB`.

</details>

### 13. Собрать типизированный список

**Что написать.** Реализуй статический метод рядом с `main`. Он принимает список уже созданных future, ждёт их общего завершения и собирает значения в порядке переданного списка.

```java
static <T> CompletableFuture<List<T>> sequence(List<CompletableFuture<T>> input) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Передай `[a, b, c]`. Вызови `c.complete(3)`, затем `a.complete(1)`. Итог ещё открыт. После `b.complete(2)` получи `[1, 2, 3]`. `sequence(List.of())` даёт пустой список. Отдельно заверши `a` ошибкой и убедись, что итог ждёт остальные входы и затем сообщает ошибку.

Подсказка: `allOf` сигнализирует о завершении, список значений собери отдельным продолжением.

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

**Что написать.** Объедини входы разных типов в один future. Он должен принять результат того входа, который завершится первым, даже если этот результат — ошибка.

```java
var text = new CompletableFuture<String>();
var number = new CompletableFuture<Integer>();
CompletableFuture<Object> winner = null; // TODO: запустить гонку исходов
```

**Проверка.** После `number.complete(7)` в `winner` лежит объект `Integer` со значением `7`, а `text` всё ещё открыт. С новой парой входов заверши первым `text` через `completeExceptionally`, затем `number` со значением `7`. Итог сохраняет первую ошибку.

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

**Что написать.** Подготовь две незавершённые строки `central` и `east`. Получи `CompletableFuture<Integer> length`, который вычислит длину первого пришедшего ответа. В этой задаче обе строки придут успешно.

```java
var central = new CompletableFuture<String>();
var east = new CompletableFuture<String>();
CompletableFuture<Integer> length = null; // TODO: преобразовать первый ответ
```

**Проверка.** Вызови `east.complete("east")`. `length.join()` даёт `4`, хотя `central` ещё открыт. Затем вызови `central.complete("central")`: итог остаётся `4`.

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

**Что написать.** Добавь две независимые подписки на пару источников. Первая должна положить первое полученное значение в `saved`. Вторая должна увеличить `count`, ей не нужна строка.

```java
var first = new CompletableFuture<String>();
var second = new CompletableFuture<String>();
var saved = new ArrayList<String>();
var count = new AtomicInteger();
CompletableFuture<Void> accepted = null;  // TODO: записать строку
CompletableFuture<Void> signalled = null; // TODO: увеличить счётчик
```

**Проверка.** Заверши `second` строкой `"backup"`, затем `first` строкой `"primary"`. После выполнения обеих подписок `saved` равен `[backup]`, `count` равен `1`. Порядок выполнения самих подписок свободный.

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

**Что написать.** Собери `total`. Для получения цены товара вызови `loadPrice` после того, как станет известен `sku`. Цена доставки `delivery` приходит отдельно. Сложи оба числа.

```java
var sku = new CompletableFuture<String>();
var price = new CompletableFuture<Integer>();
var delivery = new CompletableFuture<Integer>();
var requests = new ArrayList<String>();
Function<String, CompletableFuture<Integer>> loadPrice = product -> {
    requests.add(product);
    return price;
};
CompletableFuture<Integer> total = null; // TODO: связать три результата
```

**Проверка.** После `delivery.complete(150)` список `requests` ещё пуст. После `sku.complete("book")` список равен `[book]`, итог ещё открыт. После `price.complete(900)` итог равен `1050`.

<details>
<summary>Решение</summary>

```java
var sku = new CompletableFuture<String>();
var delivery = new CompletableFuture<Integer>();
var price = new CompletableFuture<Integer>();
var requests = new ArrayList<String>();
Function<String, CompletableFuture<Integer>> loadPrice = product -> {
    requests.add(product);
    return price;
};
var total = sku.thenCompose(loadPrice).thenCombine(delivery, Integer::sum);

delivery.complete(150);
assert requests.isEmpty();
sku.complete("book");
assert requests.equals(List.of("book")) && !total.isDone();
price.complete(900);
assert total.join() == 1050;
```

</details>

### 18. Запустить пакет запросов до ожидания

**Что написать.** Реализуй метод рядом с `main`. Внутри вызови `fetch` по одному разу на каждый элемент списка, включая одинаковые ключи. Загрузчик сразу отдаёт future. Для сборки используй `sequence` из задачи 13.

```java
static <K, T> CompletableFuture<List<T>> fetchMany(
        List<K> ids, Function<K, CompletableFuture<T>> fetch) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Передай `[3, 1, 3]` и загрузчик, который записывает ключ и выдаёт новый незавершённый future на каждый вызов. Сразу после `fetchMany` лог равен `[3, 1, 3]`. Заверши третий, первый и второй future значениями `"C"`, `"A"` и `"B"` соответственно. Итоговый список должен быть `[A, B, C]`.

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

Здесь источники могут завершиться ошибкой или задержаться. До запуска определи, какой этап получит ошибку и где должен появиться запасной результат.

### 19. Подставить запасное значение

**Что написать.** Реализуй функцию, которая берёт ответ сервиса рекомендаций. Если он успешен, верни тот же список. Если он падает, верни успешный пустой список.

```java
Function<CompletableFuture<List<String>>, CompletableFuture<List<String>>> read =
        source -> null; // TODO: обработать ошибку source
```

**Проверка.** `read.apply(completedFuture(List.of("book"))).join()` даёт `[book]`. `read.apply(failedFuture(new IllegalStateException("offline"))).join()` даёт `[]`.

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

**Что написать.** Заполни обработчик `observe`: он добавляет `"ok"`, если `error == null`, иначе `"error"`. Подключи его к каждому входу через `whenComplete` и сохрани возвращённые этапы для проверки.

```java
var events = new ArrayList<String>();
var offline = new IllegalStateException("offline");
var good = CompletableFuture.completedFuture("Ada");
var bad = CompletableFuture.<String>failedFuture(offline);
BiConsumer<String, Throwable> observe = (value, error) -> { /* TODO */ };
```

**Проверка.** Сначала подпишись на `good`, затем на `bad`. Итоги первого и второго этапов — `Ada` и исходная ошибка `offline`, а `events` равен `[ok, error]`. Затем на `good` добавь отдельное наблюдение, которое бросает `IllegalStateException("metrics unavailable")`. Его зависимый этап должен упасть с этой причиной.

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

**Что написать.** В одном `handle` преобразуй любой исход входного future в строковый статус. Проверь `error`, чтобы отличить ошибку от успеха с `null`.

```java
Function<CompletableFuture<String>, CompletableFuture<String>> status =
        source -> null; // TODO: вычислить статус внутри handle
```

| Как подать вход | Что вернуть |
| --- | --- |
| `completedFuture("Ada")` | `OK:Ada` |
| `completedFuture(null)` | `OK:null` |
| `failedFuture(new IllegalArgumentException())` | `ERROR:IllegalArgumentException` |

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

**Что написать.** Реализуй `withBackup`. Параметр `backup` — функция без аргументов. Её вызов запускает запасной запрос и возвращает его этап. Вызывай её только после ошибки `source`.

```java
static <T> CompletionStage<T> withBackup(
        CompletionStage<T> source, Supplier<CompletionStage<T>> backup) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** С готовым `source` со значением `"main"` результат равен `main`, вызовов `backup` — `0`. С упавшим `source` вызовов `backup` — `1`. Пока запасной future открыт, итог тоже открыт. Заверши запасной `"reserve"` и прочитай `reserve`. В отдельном запуске проверь, что ошибка запасного передаётся наружу.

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

**Что написать.** Реализуй два метода. `unwrap` снимает обёртки `CompletionException` и `ExecutionException`, пока у них есть причина. `cachedOnTimeout` вызывает `unwrap` при ошибке и подставляет `"cached"` только для `TimeoutException`. Все остальные исходы передаёт дальше.

```java
static Throwable unwrap(Throwable error) {
    throw new UnsupportedOperationException("TODO");
}

static CompletionStage<String> cachedOnTimeout(CompletionStage<String> source) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Прямой `TimeoutException` и `CompletionException(new TimeoutException())` дают `cached`. Для вложенных обёрток результат тот же. `IllegalArgumentException` и `CancellationException` остаются причинами исключительного завершения. Успех со значением `"fresh"` даёт `fresh`.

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

**Что написать.** Для каждого входного future создай этап, который возвращает одну запись `Outcome<T>` при любом исходе. У успешного результата `error == null`, даже если само значение `null`. Собери записи через `sequence` из задачи 13.

```java
record Outcome<T>(T value, Throwable error) {}

static <T> CompletableFuture<List<Outcome<T>>> settled(List<CompletableFuture<T>> sources) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Для `completedFuture("A")`, `failedFuture(ex)` и `completedFuture(null)` получи по порядку `Outcome("A", null)`, `Outcome(null, ex)` и `Outcome(null, null)`. Отмена одного входа даёт запись с `CancellationException`. Пустой вход даёт пустой список.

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

**Что написать.** Вызови `source.get(0, MILLISECONDS)` внутри `try/catch`. В `catch` для `TimeoutException` выведи `source.isDone()`. После `catch` заверши тот же `source` значением `7`.

```java
var source = new CompletableFuture<Integer>();
// TODO: попытаться прочитать результат за 0 мс, обработать TimeoutException
source.complete(7);
System.out.println(source.join());
```

**Проверка.** Вывод `false`, затем `7`. Таймаут здесь относится к одной попытке чтения.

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

**Что написать.** Установи на `source` `orTimeout` на 10 мс и сохрани возвращённый future в `timed`. Сравни ссылки через `==`. Прочитай ошибку с помощью `timed.get(2, SECONDS)` внутри `try/catch` и выведи тип причины из `ExecutionException`.

```java
var source = new CompletableFuture<String>();
CompletableFuture<String> timed = null; // TODO: установить таймаут
// TODO: сравнить timed и source, прочитать причину ошибки
System.out.println(source.complete("late"));
```

**Проверка.** Ссылки совпадают (`true`), причина — `TimeoutException`, поздняя запись возвращает `false`. Для сравнения вызови `orTimeout` у `completedFuture("ready")`: `join()` по-прежнему даёт `ready`.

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

**Что написать.** `shared` представляет загрузку для двоих клиентов. Передай каждому свою копию. На `impatient` поставь таймаут на 10 мс со значением `"cached"`. `patient` оставь ждать общий результат.

```java
var shared = new CompletableFuture<String>();
CompletableFuture<String> impatient = null; // TODO: отдельный таймаут
CompletableFuture<String> patient = null;   // TODO: дождаться shared
System.out.println(impatient.get(2, SECONDS));
System.out.println(shared.isDone());
shared.complete("fresh");
System.out.println(patient.join());
```

**Проверка.** Три строки вывода: `cached`, `false`, `fresh`.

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

В этих задачах важны место выполнения этапа и владение общим состоянием. Сравни поток источника с потоком продолжения и проверь границы ожидания.

### 28. Управлять местом выполнения продолжения

**Что написать.** Построй три короткие цепочки, которые возвращают имя потока, выполнившего продолжение. Одна использует `thenApply` на готовом входе. Вторая использует `thenApplyAsync` на готовом входе с явным `cpu`. Третья использует `thenApply` на открытом входе `pending`.

```java
var ready = completedFuture(1);
var pending = new CompletableFuture<Integer>();
var cpu = Executors.newSingleThreadExecutor(job -> new Thread(job, "cpu-worker"));
Function<Integer, String> threadName = value -> Thread.currentThread().getName();
try {
    // TODO: создай три цепочки и сохрани их отдельно.
    new Thread(() -> pending.complete(1), "client-callback").start();
    // TODO: выведи три результата через get(2, SECONDS).
} finally {
    cpu.shutdownNow();
}
```

**Проверка.** В обычном запуске из `main` результаты идут в порядке `main`, `cpu-worker`, `client-callback`. Третью цепочку зарегистрируй до запуска потока `client-callback`.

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

**Что написать.** Используй один исполнитель с одним рабочим потоком. Сделай две версии расчёта `40 + 2`.

```java
var worker = Executors.newSingleThreadExecutor();
try {
    // TODO: stuck — ожидание второй задачи внутри первой.
    // TODO: fixed — те же вычисления как два этапа.
} finally {
    worker.shutdownNow();
}
```

1. Внутри внешнего `supplyAsync` через ещё один `supplyAsync` поставь на тот же исполнитель задачу со значением `42`. Попытку `inner.get(20, MILLISECONDS)` сделай прямо внутри внешней задачи. Заверни проверяемые исключения в `CompletionException`. При `InterruptedException` восстанови флаг прерывания.
2. Запусти получение `40` на том же исполнителе. Присоедини асинхронный шаг прибавления `2` как продолжение цепочки. Внутри рабочего потока ничего не жди.

**Проверка.** Из `main` прочитай обе версии с таймаутом `2` секунды. Причина ошибки первой версии — `TimeoutException`; версия с продолжением даёт `42`. Используй `unwrap` из задачи 23, чтобы увидеть исходную причину.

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

**Что написать.** Оберни постановку `supplyAsync(operation, executor)` в метод `submit`. Когда `executor.execute` синхронно бросает `RejectedExecutionException`, верни готовый упавший future с этой ошибкой.

```java
static <T> CompletableFuture<T> submit(Supplier<T> operation, Executor executor) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** `submit(() -> 7, Runnable::run)` возвращает результат `7`. Для проверки отказа возьми `Executor rejecting = job -> { throw new RejectedExecutionException("full"); };`. Сам `submit` должен вернуть объект, из `join()` которого видна причина `RejectedExecutionException`.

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

**Что написать.** Запусти задачу на однопоточном исполнителе. Задача сигналит через `started`, ждёт `release` с таймаутом 5 секунд и записывает в `finished` результат ожидания. При прерывании записывает `false` и восстанавливает флаг прерывания. Снаружи дождись `started` не дольше 2 секунд, вызови `result.cancel(true)` и затем открой `release`.

```java
var started = new CountDownLatch(1);
var release = new CountDownLatch(1);
var finished = new CompletableFuture<Boolean>();
// TODO: запустить задачу и сохранить её future в result
// TODO: дождаться started, отменить result, проверить статус и открыть release
```

**Проверка.** `cancel(true)` даёт `true`, `result.isCancelled()` даёт `true`. Сам рабочий код после открытия `release` записывает `true` в `finished`. Это два разных сигнала. В `finally` открой `release` и останови исполнитель.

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

**Что написать.** `register` принимает callback, который ты предоставляешь. Создай future, передай callback в `register.accept(...)` и верни future. Когда позже вызовут callback, заверши future значением, если `error == null`, иначе ошибкой. Обработай `RuntimeException`, если его выбросит сам `register.accept(...)`.

```java
static <T> CompletableFuture<T> fromCallback(
        Consumer<BiConsumer<T, Throwable>> register) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Для `fromCallback(cb -> { cb.accept("A", null); cb.accept("B", null); })` итог — `A`. Для отложенного сценария сохрани `cb` в `AtomicReference`, выйди из `fromCallback`, убедись, что future открыт, и вызови `cb.accept(null, null)`. Теперь future успешно завершён с `null`. Если регистрация бросила исключение, вернувшийся future должен содержать эту ошибку.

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

**Что написать.** Предоставь внешнему коду представление `exposed`. Вызывающий получает из него `CompletableFuture` и может записать в этот объект свой результат. Связанный с сервером `source` должен остаться открытым.

```java
var source = new CompletableFuture<String>();
CompletionStage<String> exposed = null; // TODO: безопасное представление
var length = exposed.thenApply(String::length);
var client = exposed.toCompletableFuture();
client.complete("fake");
System.out.println(source.isDone());
source.complete("server");
System.out.println(length.toCompletableFuture().join());
```

**Проверка.** Вывод `false`, затем `6`. Для сравнения повтори с `exposed = source` на новом исходном future. Теперь строка `fake` попадает и в `source`.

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

**Что написать.** Заполни `delayed`: он должен передать работу исполнителю `worker` после задержки в 25 мс. Самой задаче поручено узнать имя текущего потока.

```java
var worker = Executors.newSingleThreadExecutor(job -> new Thread(job, "retry-worker"));
try {
    Executor delayed = null; // TODO: подготовить исполнителя с задержкой
    var result = supplyAsync(() -> Thread.currentThread().getName(), delayed);
    System.out.println(result.get(2, SECONDS));
} finally {
    worker.shutdownNow();
}
```

**Проверка.** Вывод `retry-worker`. Точную длительность задержки в миллисекундах сравнивать не нужно.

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

**Что написать.** Реализуй обёртку над `delegate`. При отправке задачи запомни значение `context` вызывающего потока. В обёрнутой задаче сначала запомни предыдущее значение рабочего потока, установи значение вызывающего, выполни задачу и восстанови прежнее состояние в `finally`. Значение `null` означает отсутствие контекста.

```java
static Executor withContext(Executor delegate, ThreadLocal<String> context) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** В `main` установи `r1`. На одном и том же однопоточном исполнителе выполни `supplyAsync(context::get, withContext(worker, context))` и обычный `supplyAsync(context::get, worker)`. Первый результат — `r1`, второй — `null`. Теперь обычной задачей запиши `old` в рабочий поток и повтори оба вызова. Результаты — `r1`, затем `old`.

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

**Что написать.** Используй `manual` как исполнитель для преобразования `value -> value + 1`. Этот исполнитель складывает команды в очередь, а ты вручную запускаешь их из `main`.

```java
var jobs = new ArrayDeque<Runnable>();
Executor manual = jobs::addLast;
var input = new CompletableFuture<Integer>();
CompletableFuture<Integer> result = null; // TODO: добавить продолжение на manual
```

**Проверка.** Сразу после построения цепочки задач в очереди `0`. После `input.complete(41)` задач `1`, а результат ещё не готов. Вызови `jobs.removeFirst().run()`: получи `42`, очередь снова пуста. С новым входом, который завершается ошибкой, задач в очереди всё время `0`, итог завершается ошибкой.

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

Здесь несколько асинхронных этапов собраны в операции сервиса. Сначала опиши, при каких результатах зависимостей сервис отвечает клиенту и что происходит с остальной работой.

### 37. Вернуть первый успешный ответ

**Что написать.** Реализуй `firstSuccess`. Подпишись на каждый вход. Первый успех завершает итог, даже если его значение `null`. При ошибке запомни причину. Если упали все входы, заверши итог с `IllegalStateException` и добавь причины в `getSuppressed()` в порядке входного списка. Пустой список даёт `IllegalArgumentException`.

```java
static <T> CompletionStage<T> firstSuccess(List<CompletableFuture<T>> input) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Для `[a, b]` заверши `a` ошибкой. Итог ещё ждёт `b`. Заверши `b` значением `"backup"` и прочитай `backup`. Повтори с `null` вместо строки. Для двух ошибок заверши сначала `b`, затем `a`. Массив причин всё равно должен идти в порядке `[ошибка a, ошибка b]`. После этого повтори гонку завершений в двух потоках и проверь, что наружу пришёл один исход.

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

**Что написать.** Реализуй `failFastAll`. Общий успех возможен только после завершения всех входов. Одного упавшего входа достаточно для немедленной ошибки результата. Сами входные future остаются под управлением вызывающего.

```java
static CompletionStage<Void> failFastAll(List<CompletableFuture<?>> input) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Для `[a, b]` урони `a` и оставь `b` открытым. Результат уже завершён ошибкой, `b.isDone()` — `false`. Для новой пары завершай оба входа успешно: итог появляется только после второго и содержит `null`. Для пустого списка итог сразу содержит `null`.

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

**Что написать.** Заполни `load`. При первом вызове с ключом начни загрузку через `fetch.apply(key)`. Пока она идёт, отдавай подписки на то же вычисление. После завершения освободи ключ. Если сам `fetch.apply(key)` бросил исключение, верни его через этап и тоже освободи ключ.

```java
static final class SharedLoads<K, T> {
    private final Function<K, CompletionStage<T>> fetch;

    SharedLoads(Function<K, CompletionStage<T>> fetch) {
        this.fetch = fetch;
    }

    CompletionStage<T> load(K key) {
        throw new UnsupportedOperationException("TODO");
    }
}
```

**Проверка.** Сделай подставной `fetch` со счётчиком и незавершёнными future. Запросы `load("A")`, `load("A")`, `load("B")` дают два внешних вызова. Перед завершением `A` установи `orTimeout` через `toCompletableFuture()` у первого подписчика. Второй всё ещё ждёт и получает результат `A`. Следующий `load("A")` начинает новую загрузку. Повтори для готового ответа от `fetch`, исключения при запуске и исключительного завершения его этапа.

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

**Что написать.** `request.get()` начинает одну попытку. Если она падает и `retryable` принимает её причину, вызови `pause.get()` и дождись успеха этого этапа. Затем начни новую попытку. Всего разрешено три попытки, включая первую. Если `pause` падает, эта ошибка становится итогом.

```java
static <T> CompletionStage<T> retry(
        Supplier<? extends CompletionStage<T>> request,
        Predicate<Throwable> retryable, Supplier<CompletionStage<Void>> pause) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Первая попытка сразу падает временной ошибкой, `pause` возвращает открытый `gate`. Пока `gate` открыт, вызовов `request` ровно `1`. После `gate.complete(null)` второй вызов даёт `42`. Отдельно проверь постоянную ошибку (одна попытка), три временные ошибки (итог — третья) и упавший `pause` (второй попытки нет).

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

**Что написать.** Попробуй без ожидания занять одно разрешение из `permits`. Если разрешений нет, верни этап с `RejectedExecutionException` и оставь `externalCall` невызванным. Иначе вызови `externalCall.get()` и освободи разрешение после завершения его этапа. Синхронный сбой запуска тоже освобождает разрешение.

```java
static <T> CompletionStage<T> tryCall(
        Semaphore permits, Supplier<? extends CompletionStage<T>> externalCall) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Передай один `Semaphore(2)` в три вызова. Оставь первые два внешних future открытыми. Третий получает ошибку, а до его поставщика дело не доходит. Поставь локальный таймаут на копию первого результата, полученную через `toCompletableFuture()`. Новый вызов всё ещё получает ошибку. Заверши первый внешний future, затем проверь, что следующий вызов принят.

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

**Что написать.** Реализуй `callBefore`. Вычти текущее время `now.getAsLong()` из `deadlineNanos`. Если остаток положительный, передай его в `call.apply(...)`. При нуле или отрицательном остатке верни этап с `TimeoutException`, оставив `call` невызванным.

```java
static <T> CompletionStage<T> callBefore(
        long deadlineNanos, LongSupplier now, LongFunction<CompletionStage<T>> call) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Возьми `AtomicLong now = new AtomicLong()` и один дедлайн `MILLISECONDS.toNanos(100)`. Первый вызов передаёт `100` мс и возвращает открытый future. В его `thenCompose` ещё раз вызови `callBefore` с тем же дедлайном. Перед завершением первого future установи `now` в `70` мс: второй вызов получает `30` мс. С новой цепочкой установи `now` в `100` мс: второй клиент не запускается.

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

**Что написать.** Раздели вход на последовательные группы по `width`. Запусти все запросы одной группы. Чтобы начать следующую, дождись любого исхода каждого запроса предыдущей. Собери записи в исходном порядке. Скопируй в этот же класс тип `Outcome` и метод `settled` из задачи 24, а также `sequence` из задачи 13, который нужен для `settled`.

```java
static <K, T> CompletionStage<List<Outcome<T>>> fetchInWaves(
        List<K> input, int width, Function<K, CompletionStage<T>> fetch) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** Для `[A, B, C, D, E]` при `width == 2` первым делом стартуют `A` и `B`. Урони `B`: новые запросы пока не стартуют. Заверши `A`: запускаются `C` и `D`. После их завершения стартует `E`. После `E` получаются пять исходов по входному порядку, среди них ошибка `B`. Пустой список даёт пустой результат, ширина `0` — `IllegalArgumentException`.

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

**Что написать.** Реализуй `start`. Передай `operation` исполнителю и верни `Running`. `result()` сообщает значение или причину ошибки. `cancel().getAsBoolean()` пытается отменить работу и возвращает, удалась ли попытка. Для уже работающего `Callable` функция отмены должна послать interrupt. Подсказка: используй `FutureTask`, его `done()` и `cancel(true)`.

```java
record Running<T>(CompletionStage<T> result, BooleanSupplier cancel) {}

static <T> Running<T> start(Executor executor, Callable<T> operation) {
    throw new UnsupportedOperationException("TODO");
}
```

**Проверка.** С `Runnable::run` результат `() -> 9` равен `9`, исключение из `Callable` приходит как причина ошибки. Отклоняющий исполнитель из задачи 30 даёт `RejectedExecutionException`. С ручным исполнителем из задачи 36 вызови `cancel` до извлечения задачи из очереди, затем выполни её: тело `Callable` не сработает. Для запущенного `Callable` используй затворы из задачи 31 и проверь отдельным сигналом, что работа получила `InterruptedException`.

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

**Что написать.** Создай класс `OfferService` с методом `CompletionStage<Offer> quote(String sku)`. Метод запускает подставные клиенты и возвращает future карточки. В тесте каждый клиент записывает аргументы и сразу возвращает незавершённый future. Ты сам завершаешь эти future и двигаешь часы. Реальная сеть для задачи не нужна.

**С чего начать.** Вынеси эти типы в тестовый класс или рядом с `OfferService`. Обе реплики имеют тип `StockClient`, но сервис получает два отдельных экземпляра. У `StockCall` ответ и освобождение ресурса проверяются отдельно.

```java
record Product(long id, String name) {}
record Offer(String name, long priceInKopecks, OptionalInt stock,
             Optional<StockWarning> warning) {}
enum StockWarning { STOCK_UNAVAILABLE, STOCK_TIMEOUT }

record StockCall(CompletionStage<Integer> answer, CompletionStage<Void> ended) {}

interface CatalogClient {
    CompletionStage<Product> find(String sku, long remainingNanos);
}

interface PriceClient {
    CompletionStage<Long> load(long productId, long remainingNanos);
}

interface StockClient {
    StockCall load(String sku, long remainingNanos);
}

interface Scheduler {
    // Возвращает действие для отмены запланированной задачи.
    Runnable schedule(long delayNanos, Runnable task);
}
```

**Первый прогон.** Вызови `quote("book")`. Сразу после вызова каталог и обе реплики получили `"book"`, цена ещё не запрошена. Заверши каталог через `new Product(7, "Java")`: загрузчик цены получает ID `7`. Заверши цену числом `149_000`, а одну реплику числом `3`. Итог должен быть `Offer("Java", 149_000, OptionalInt.of(3), Optional.empty())`.

**Порядок работы.** На каждом шаге добавляй проверки и сохраняй рабочими предыдущие.

1. Собери граф для первого прогона и проверь ошибку каталога.
2. Добавь выбор первой успешной реплики и запасной ответ, когда обе упали.
3. Введи общий дедлайн и подставное время. Проверь отдельно, что меняется при отсутствии цены и при отсутствии только остатков.
4. Добавь один повтор цены и проверь, что прошедший дедлайн блокирует его запуск.
5. Добавь общий лимит реплик, освобождение по `ended`, очистку запланированных задач и одно итоговое событие.

#### Контракт

Зафиксируй видимый результат для вызывающего кода в случаях успеха, ошибки и отмены. От этих условий зависит, какие проверки должен пройти пример.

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

Если код выдержал приёмку и ты можешь объяснить эти решения и ответить на [вопросы с разбором кода](../../../../../../../docs/theory/java/concurrency/completable-future.md#разбор-кода), ты готов обсуждать `CompletableFuture` на Java-бэкенд-собеседовании. Для итоговой задачи эталон — контракт и проверяемые сценарии.
