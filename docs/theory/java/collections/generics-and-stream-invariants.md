# Дженерики и Stream API: проверяем контракты от входа до результата

[Основы дженериков](../language/README.md#9-generics-и-pecs) · [Stream API](streams.md) · [Java](../README.md)

Сервис загружает метрики через общий реестр обработчиков, затем объединяет статистику по разделам. Система компилируется, но один handler падает при вызове, а после перехода на parallel среднее стало зависеть от разбиения. *Что объединяет эти сбои?* Оба контракта переехали за границу, где их не защищает простой тип возвращаемого значения. У handler надо доказать тип значения на входе. У агрегатора — доказать, что **частичные результаты объединяются в правильное целое**.

## Стирание, bridge и место, где действительно падает cast

Для `Handler<T>.handle(T)` со свободным `T` стирание даёт параметр `Object`; если у `T` есть несколько границ, используется стирание первой. `AmountHandler.handle(Integer)` и `Handler.handle(Object)` имеют разные JVM-дескрипторы. Компилятор может сгенерировать адаптер **bridge**: принять `Object`, привести к `Integer`, вызвать типизированный метод. Отладчик видит лишний кадр, а raw-вызов падает в адаптере до логики handler. `javap -c -p` покажет дескриптор и `checkcast`; reflection отмечает мост через `Method.isBridge()`.

*Значит, generic-типа вообще нигде нет?* Верифицируемые JVM дескрипторы стираются; декларативная информация может остаться в атрибуте `Signature` и быть доступной reflection. Это не означает, что отдельный объект `ArrayList` знает и проверяет каждый фактический тип элемента. `object instanceof List<?>` проверяет контейнер, но не `List<Amount>`. `Class<Amount>` годится для проверки одиночного значения; для вложенной структуры нужен внешний типовой дескриптор/формат и отдельная проверка элементов. В точке десериализации преврати внешние данные в типизированные, не разбрасывай unchecked casts по consumers. [JLS 17: erasure, reifiable и raw types](https://docs.oracle.com/javase/specs/jls/se17/html/jls-4.html#jls-4.6) · [JVMS 17: Signature](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.7.9).

### Две ловушки: инвариантность и heap pollution

Инвариантность определяет совместимость типов при компиляции. Heap pollution показывает, как её нарушение может проявиться позже при чтении элемента.

- `List<Integer>` нельзя передать как `List<Number>`: иначе через новую ссылку можно было бы положить `Double`. Для чтения — `List<? extends Number>`, для записи целых — `List<? super Integer>`. Если метод связывает вход и выход одним типом, введи параметр метода `T`, а не несвязанные `?`.
- У массива другая сделка: `String[]` можно присвоить `Object[]`, но запись `42` выбросит `ArrayStoreException`, потому что компонент известен на runtime. Raw-список допускает эту запись и может отложить ошибку до чтения как `String`. **Heap pollution** возникает, когда параметризованная переменная наблюдает значение, не соответствующее её типу.
- Varargs — массив. Для `List<String>...` компилятор не может положиться на проверку типа элементов памяти: не отдавай этот массив наружу, не записывай в него произвольный объект через wider alias. `@SafeVarargs` — обещание автора, а не исправление кода. Перед пометкой проверь чтение, мутацию и escape, включи `-Xlint:unchecked,varargs` на проверке границы. [JLS 17: переменные ссылочного типа и heap pollution](https://docs.oracle.com/javase/specs/jls/se17/html/jls-4.html#jls-4.12.2).

## От `reduce` к `Collector`: что умеет пережить разбиение

В отчёте две части: `[1, 1, 1]` и `[99]`. Средние 1 и 99. Их среднее 50, но истинное среднее 25,5. Потеряна **масса части**, поэтому слияние частичных результатов неравно последовательному вычислению. Вместо среднего публикуй пару `(sum, count)`, объединяй обе компоненты, вычисляй среднее только один раз на выходе. Пустая часть — `(0, 0)`; для действительно пустого ввода вместо деления на ноль выбери пустой результат или ошибку по контракту. Если `sum` может превышать long, заранее заяви проверяемую арифметику или широкий тип.

| Шаг `Collector` | Правило |
| --- | --- |
| `supplier` | Даёт новый накопитель, не экземпляр из общей переменной |
| `accumulator` | Включает один элемент, не изменяет источник |
| `combiner` | Объединение с пустым состоянием эквивалентно исходной части; перестановка скобок при том же encounter order не меняет результат |
| `finisher` | Переводит внутренний результат в обещанный, здесь immutable `Report` |
| `Characteristics` | Не ставь `CONCURRENT`, если в один накопитель нельзя одновременно писать; `IDENTITY_FINISH` только если finisher действительно тождественен |

**Быстрый тест:** сравни результат для одного списка и разных разбиений; не ограничивайся `stream().parallel()` на четырёх элементах. Отдельно проверь `merge(empty, a)`, `merge(a, empty)`, три неравные части и пустой ввод. `parallel` не значит конкурентная запись в один контейнер: без `CONCURRENT` реализация может изолировать mutable контейнеры разделов и слить позже. [Java 17: Collector](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/stream/Collector.html).

## Spliterator: почему один источник быстро делится, другой нет

Stream получает элементы от `Spliterator`, который может отдать часть через `trySplit()` или вернуть `null`, если делиться нечего. Массив или индексируемый диапазон удобно разрезать пополам; последовательный reader иногда проще буферизовать небольшими порциями, не обещая одинаковую работу каждому worker. **Больше workers не чинит плохое разбиение, большой перекос или общий I/O.** Если источник сообщает `ORDERED`, сохраняй требования encounter order; `forEach` в parallel не сохраняет его как `forEachOrdered`. `SIZED` — известный точный размер при оговорённых условиях; `SUBSIZED` означает, что разделённые spliterators тоже имеют корректные size characteristics. Не рекламируй свойства из оптимизма: реализация вправе использовать их при вычислении результата. [Java 17: Spliterator](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/Spliterator.html).

*Как понять, выгодно ли распараллелить в сервисе?* Для одинакового массива измерь стоимость одного элемента, влияние split/combine и хвост задержки соседней нагрузки. Отдельно проверь, что encounter order действительно нужен и изменение порядка не меняет tie-break. Для decimal arithmetic и округления сравни контрольный результат до и после: double-суммирование не ассоциативно математически на машинных значениях. [Параллельность и коллекторы](streams.md#когда-параллельность-помогает).

## Практика Java 17/21: адаптер и корректный отчёт

Сохрани в отдельной временной папке как `GenericPipelineProbe.java` и запусти `java GenericPipelineProbe.java`. Перед запуском предскажи, где возникает исключение raw-вызова и какое значение даст ошибочная агрегация. Bridge в примере создаёт стандартный javac этих JDK.

```java
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collector;

class GenericPipelineProbe {
    interface Handler<T> { String handle(T value); }
    static final class AmountHandler implements Handler<Integer> {
        public String handle(Integer amount) { return "amount=" + amount; }
    }

    record Report(long sum, long count) {}
    static final class Accumulator {
        long sum;
        long count;
        void add(Integer value) { sum += value; count++; }
        Accumulator merge(Accumulator right) {
            sum += right.sum;
            count += right.count;
            return this;
        }
        Report finish() { return new Report(sum, count); }
    }

    static Collector<Integer, Accumulator, Report> report() {
        return Collector.of(Accumulator::new, Accumulator::add,
                Accumulator::merge, Accumulator::finish);
    }

    @SuppressWarnings({"rawtypes", "unchecked"}) // только для демонстрации поломки
    static void crossUncheckedBoundary() {
        Handler unsafe = new AmountHandler();
        unsafe.handle("not an amount");
    }

    public static void main(String[] args) {
        long bridges = Arrays.stream(AmountHandler.class.getDeclaredMethods())
                .filter(Method::isBridge).count();
        if (bridges != 1) throw new AssertionError("bridge=" + bridges);
        try {
            crossUncheckedBoundary();
            throw new AssertionError("unchecked call should fail");
        } catch (ClassCastException expected) {
            System.out.println("raw call failed at bridge");
        }

        var data = List.of(1, 1, 1, 99);
        var sequential = data.stream().collect(report());
        var parallel = data.parallelStream().collect(report());
        var empty = List.<Integer>of().parallelStream().collect(report());
        if (!sequential.equals(new Report(102, 4))
                || !sequential.equals(parallel)
                || !empty.equals(new Report(0, 0))) {
            throw new AssertionError("collector contract violated");
        }
        double wrong = (1.0 + 99.0) / 2;  // среднее средних частей [1,1,1] и [99]
        double correct = (double) parallel.sum() / parallel.count();
        System.out.println("average of averages=" + wrong + ", correct=" + correct);
    }
}
```

```text
raw call failed at bridge
average of averages=50.0, correct=25.5
```

Для просмотра байткода скомпилируй в той же временной папке `javac --release 17 -encoding UTF-8 GenericPipelineProbe.java`, затем в PowerShell выполни `javap -c -p 'GenericPipelineProbe$AmountHandler'`. Не дублируй учебный raw-вызов в проекте. Следующий шаг: поменяй `Accumulator` на среднее без count и заставь маленький контрольный тест обнаружить ошибку с разбиением 3+1.

## Контрольные вопросы Tech Lead

На этих вопросах проверь, можешь ли ты выразить требования к входным типам и результату обработки без необоснованного приведения.

1. Как объявить модульный handler, чтобы тип не утекал через raw registry? Где проверять структуру вложенных данных и как сообщать отклонение?
2. Почему добавление более специфичного override может породить bridge? Как по стеку отличить ошибку внешнего типа от ошибки в handler?
3. Напиши контракт слияния двух частичных отчётов. Как доказать эквивалентность ради параллельного и распределённого выполнения? Какие типы проверок покажут переполнение и нарушение порядка?
4. Распараллеливание повысило throughput отчёта, но испортило p99 пользовательского пути. Какие показатели укажут на общий executor, медленное разбиение или непредсказуемые аллокации?
