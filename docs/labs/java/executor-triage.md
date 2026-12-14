# Практикум: почему executor занят при низком CPU

В этой лабораторной ты увидишь, как очередь задач заполняется при почти свободном CPU. По стеку потоков и результатам запуска проверь, что удерживает исполнителей.

[Теория: пулы и очередь](../../theory/java/concurrency/task-execution.md#82-threadpoolexecutor-и-очередь) · [Теория: диагностика JVM](../../theory/java/jvm/README.md#53-от-симптома-к-проверяемой-гипотезе)

**20–25 минут.** Нужны PowerShell и JDK 17 или 21. Работаем с отдельным Java-процессом: без Spring, Maven, Docker и изменений кода приложения.

Задержка запросов растёт, очередь пула заполнена, новые задачи отклоняются. При этом у процесса почти нет загрузки CPU. *Почему одновременно «все workers заняты» и «процессор свободен»?* Воспроизведи ситуацию, посмотри на стеки, а затем измени только одну вещь: освободи зависимость.

## 1. Запусти процесс в первом терминале

`JAVA_HOME` должен указывать на установленный полный JDK. Если переменная не задана или ведёт не к той версии, задай её в обоих терминалах: `$env:JAVA_HOME = 'C:\путь\к\jdk-21'` (замени путь). Проверь версию командой ниже.

```powershell
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
& $java -version
$lab = Join-Path ([IO.Path]::GetTempPath()) ('learn-executor-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $lab | Out-Null
$demo = Join-Path $lab 'ExecutorTriage.java'
@'
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

class ExecutorTriage {
    public static void main(String[] args) throws Exception {
        var running = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var ids = new AtomicInteger();
        var pool = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1),
            task -> new Thread(task, "triage-worker-" + ids.incrementAndGet()),
            new ThreadPoolExecutor.AbortPolicy());
        try {
            Runnable dependencyCall = () -> {
                running.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
            pool.execute(dependencyCall);
            pool.execute(dependencyCall);
            if (!running.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("workers did not start");
            }
            pool.execute(() -> System.out.println("third task finished"));
            try {
                pool.execute(() -> System.out.println("unexpected fourth task"));
                throw new IllegalStateException("fourth task was accepted");
            } catch (RejectedExecutionException expected) {
                System.out.println("fourth task rejected");
            }
            System.out.printf("PID=%d active=%d queued=%d completed=%d%n",
                ProcessHandle.current().pid(), pool.getActiveCount(), pool.getQueue().size(),
                pool.getCompletedTaskCount());
            System.out.println("Press Enter after collecting two dumps.");
            new BufferedReader(new InputStreamReader(System.in)).readLine();
        } finally {
            release.countDown();
            pool.shutdown();
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                pool.shutdownNow();
                throw new IllegalStateException("executor did not stop");
            }
        }
        System.out.printf("queued=%d completed=%d%n",
            pool.getQueue().size(), pool.getCompletedTaskCount());
    }
}
'@ | Set-Content -LiteralPath $demo -Encoding ascii
& $java $demo
```

Первые две операции занимают рабочих, пока защёлка имитирует ожидание зависимости. Третья помещается в очередь; четвёртая не помещается. До перехода во второй терминал заметь PID и предскажи, что покажет dump каждого worker.

```text
fourth task rejected
PID=12345 active=2 queued=1 completed=0
Press Enter after collecting two dumps.
```

## 2. Сними два thread dump во втором терминале

Подставь напечатанный PID вместо `12345`. Используй `jcmd` из того же JDK и запускай его от того же пользователя Windows.

```powershell
$jcmd = Join-Path $env:JAVA_HOME 'bin\jcmd.exe'
$demoPid = 12345
1..2 | ForEach-Object {
    & $jcmd $demoPid Thread.print -l |
        Select-String 'triage-worker-' -Context 0,10
    Start-Sleep -Seconds 1
}
```

В каждом снимке для `triage-worker-1` и `triage-worker-2` ищи **состояние `WAITING` и кадр `CountDownLatch.await`**. Если отфильтрованный вывод обрезал нужные кадры, сними вывод без фильтра и найди имена потоков. *Где третья задача?* У неё ещё нет рабочего потока и своего стека: она в очереди.

**Активный worker не обязательно выполняет инструкции на CPU.** Для пула он занят задачей, пока она не вернула управление. Два одинаковых снимка подтверждают устойчивое ожидание, но не измеряют нагрузку. Для реального инцидента сопоставь метрики очереди, занятости и отказов с системной метрикой CPU и трассами зависимостей за тот же интервал. `RUNNABLE` в dump тоже не доказывает высокий CPU: поток может быть в нативном I/O.

## 3. Проверь гипотезу и заверши

Вернись в первое окно и нажми Enter. Программа пропустит работы через защёлку, очередь опустеет и Java завершится. Ожидается:

```text
third task finished
queued=0 completed=3
```

Удали только временный исходник и пустую директорию, созданные упражнением:

```powershell
Remove-Item -LiteralPath $demo
Remove-Item -LiteralPath $lab
```

## Контрольные вопросы

По памяти восстанови цепочку от задержки запросов до занятого worker. Ответ должен объяснить, какое наблюдение отличает ожидание зависимости от нехватки CPU.

1. Как по трём числам `active=2 queued=1 completed=0` и двум dump отличить очередь перед пулом от ожидания внутри задачи?
2. Почему увеличение очереди само по себе не ускорило бы ни одну из уже принятых задач?
3. Какие признаки ты бы ожидал при CPU-bound работе вместо ожидания? Чем проверишь гипотезу, если одного состояния `RUNNABLE` недостаточно?
4. Как изменится путь четвёртого запроса при `CallerRunsPolicy`? Почему это опасно, если отправитель задач сам принимает HTTP-запросы?

[Документация `jcmd` в Java 17](https://docs.oracle.com/en/java/javase/17/docs/specs/man/jcmd.html) · [Руководство по `ThreadPoolExecutor`](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.html)

