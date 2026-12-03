# VarHandle: что именно публикует флаг

[Java](README.md) · [Многопоточность и JMM](concurrency.md) · [Общее состояние](concurrent-state.md)

Один поток положил результат в ячейку, а другой ждёт флага «готово». Операция состоит из двух обращений к памяти. Даже если чтение флага атомарно, ещё нужно доказать, **почему читатель после флага увидит данные**. У `VarHandle` это два разных вопроса: какое значение можно прочитать и какой порядок гарантирует режим доступа.

| Режим | Что обещает |
| --- | --- |
| **Plain:** `get`, `set` | Обычное обращение без межпоточной гарантии порядка. Битовая атомарность гарантирована для ссылок и примитивов до 32 бит; для plain `long/double` контракт в общем случае слабее. |
| **Opaque:** `getOpaque`, `setOpaque` | Битовая атомарность и согласованный порядок обращений к самой переменной. Не публикует запись в другое поле. |
| **Release / acquire:** `setRelease`, `getAcquire` | Если acquire прочитал значение от соответствующей release-записи, предыдущие действия писателя упорядочены перед последующими действиями читателя. Само слово acquire у чтения не означает, что оно увидело нужную публикацию. |
| **Volatile:** `setVolatile`, `getVolatile` | Эффекты release/acquire плюс общий порядок volatile-доступов. Этого всё равно недостаточно, чтобы последовательность «прочитал, прибавил, записал» стала неделимой. |

Смотри **режим у каждого обращения**, а не только модификатор поля: обычный `VarHandle.get` использует plain-режим даже для поля, объявленного `volatile`. Для простых случаев бери volatile, атомик или lock; переход к VarHandle обоснуй конкретным протоколом и измерениями. [Контракт VarHandle в Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/invoke/VarHandle.html)

## Почему пример работает

`payload = 42 → setRelease(ready, true) → getAcquire(ready) == true → чтение payload`. В этом примере один писатель, флаг изначально false, единственная запись true означает именно эту публикацию. Для повторно используемой ячейки флаг true сам по себе не доказывает, какое поколение прочитал потребитель. Понадобится другой протокол: номер версии, неизменяемый снимок или явная передача владения. Не меняй payload после публикации без отдельной синхронизации.

```java
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.concurrent.TimeUnit;

public class PublicationDemo {
    static final class Slot {
        int payload;
        boolean ready;
    }

    static final VarHandle READY;
    static {
        try {
            READY = MethodHandles.lookup()
                    .findVarHandle(Slot.class, "ready", boolean.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static void main(String[] args) throws InterruptedException {
        Slot slot = new Slot();
        Thread writer = new Thread(() -> {
            slot.payload = 42;
            READY.setRelease(slot, true);
        });
        writer.start();

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!(boolean) READY.getAcquire(slot)) {
            if (System.nanoTime() - deadline >= 0) {
                throw new AssertionError("writer made no observed progress before timeout");
            }
            Thread.onSpinWait();
        }
        int observed = slot.payload; // read before join; join is not the publication path
        writer.join();
        if (observed != 42) {
            throw new AssertionError("expected 42, observed " + observed);
        }
        System.out.println("published payload: " + observed);
    }
}
```

Сохрани блок как `PublicationDemo.java` и выполни `java PublicationDemo.java` на Java 17 и 21. В проверочном запуске на Java 17 и 21 получено `published payload: 42`. Чтение стоит **до join**: иначе успешный результат мог бы объясняться гарантией `join`, а не выбранным режимом. Таймаут ограничивает опыт, но не обещает планирование потока за пять секунд.

### Упражнение и контрольный ответ

За 15 минут объясни, что изменится, если заменить оба доступа к флагу на opaque. Даже если миллион запусков на твоей JVM вернёт 42, публикация payload больше не следует из контракта. **Гонку нельзя признать безопасной по отсутствию наблюдаемого сбоя.** Для оценки допустимых исходов подходит stress/litmus-проверка, а доказательство требуемой гарантии ищут в JMM и контракте режима. Для прогресса без активного ожидания выбери, например, `BlockingQueue`, `CompletableFuture` или lock/condition в зависимости от протокола.

Если вместо флага нужен CAS, уточни **какую операцию** используешь: `compareAndSet` возвращает факт замены, `compareAndExchange` возвращает наблюдавшееся значение, а weak-варианты могут ложно вернуть false. У `compareAndExchangeAcquire` чтение acquire и запись plain; у `compareAndExchangeRelease` чтение plain и успешная запись release. Это разные контракты даже при одинаковом типе возвращаемого значения. Не подменяй ими друг друга без разбора пути успеха и отказа.

**Переходи дальше**, когда можешь объяснить, какую запись наблюдает читатель, почему payload читается после неё и что изменится при втором писателе.
