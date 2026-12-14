# Практикум gRPC на Java

[Теория](../../theory/architecture/grpc/README.md) · [Вопросы на собеседовании](../../theory/architecture/grpc/README.md#вопросы-на-собеседовании) · [Все лабораторные](../README.md)

Сервис заказов проверяет, хватит ли товара. Он принимает gRPC-вызов `CheckAvailability`, спрашивает склад методом `GetStock` и сравнивает остаток с количеством. Склад и заказы работают в отдельных JVM, а оба вызова идут по TCP через HTTP/2. Данные в памяти. Проверка доступности сама по себе не создаёт заказ и не резервирует товар.

```mermaid
sequenceDiagram
    participant Client as Учебный клиент
    participant Order as OrderService · 50052
    participant Stock as InventoryService · 50051
    Client->>Order: CheckAvailability(BOOK-1, 2)
    Order->>Stock: GetStock(BOOK-1)
    Stock-->>Order: available=7
    Order-->>Client: available=7, canFulfill=true
```

## 1. Собери и запусти

Нужен JDK 17 или новее. Для первой сборки нужен доступ к Maven Central. Команды выполняются из корня репозитория в PowerShell. Если Java есть только в IntelliJ IDEA, установи `JAVA_HOME` на каталог JDK в каждой вкладке. Для Bash используй `./mvnw`.

```powershell
.\mvnw.cmd -q -f grpc-demo/pom.xml clean compile
```

Открой две вкладки и дождись строки `listening` в каждой.

**Вкладка 1, склад**

```powershell
.\mvnw.cmd -q -f grpc-demo/pom.xml exec:java@inventory
```

**Вкладка 2, заказы**

```powershell
.\mvnw.cmd -q -f grpc-demo/pom.xml exec:java@order
```

Сервисы слушают только `127.0.0.1` и используют plaintext для локального опыта. Если порт занят, измени `PORT` в нужном сервере, останови процессы, пересобери модуль и обнови адрес в командах `grpcurl`. В конце останови оба процесса через **Ctrl+C**. Если Windows спросит `Terminate batch job (Y/N)?`, введи `Y`.

<details>
<summary>Maven обращается к недоступному корпоративному зеркалу</summary>

Если Maven Central доступен напрямую, передай этой сборке временный `settings.xml` без зеркала.

```powershell
$grpcSettings = Join-Path ([System.IO.Path]::GetTempPath()) 'learn-grpc-central-settings.xml'
'<settings xmlns="http://maven.apache.org/SETTINGS/1.2.0" />' |
    Set-Content -LiteralPath $grpcSettings -Encoding utf8
.\mvnw.cmd -s $grpcSettings -q -f grpc-demo/pom.xml clean compile
```

Задай `$grpcSettings` с тем же путём в остальных вкладках и добавь `-s $grpcSettings` перед `-f` во все команды Maven из практикума.

</details>

## 2. Проследи unary-вызов

**Вкладка 3, клиент**

```powershell
.\mvnw.cmd -q -f grpc-demo/pom.xml exec:java@client '-Dexec.args=check BOOK-1 2'
```

Ожидаемый результат:

```text
OK sku=BOOK-1 requested=2 available=7 canFulfill=true
```

Сопоставь логи. В заказах появится `Order.CheckAvailability -> Inventory.GetStock`, на складе — `Inventory.GetStock`. Значение `deadline` отображает остаток бюджета в момент записи лога.

| Что открыть | На что смотреть |
| --- | --- |
| [stock.proto](../../../grpc-demo/src/main/proto/stock.proto) | `service`, `rpc`, поля сообщений и их номера. |
| `grpc-demo/target/generated-sources/protobuf/` | После `compile` в папке `java` появятся классы сообщений, а в `grpc-java` — `OrderServiceGrpc` и `InventoryServiceGrpc`. |
| [LabClient.java](../../../grpc-demo/src/main/java/ru/learn/grpc/LabClient.java) | Клиент создаёт канал, строит сообщение и задаёт дедлайн на stub. |
| [OrderServer.java](../../../grpc-demo/src/main/java/ru/learn/grpc/OrderServer.java) | Один и тот же процесс принимает входящий RPC и делает исходящий. Поставь breakpoint перед `inventory.getStock(...)`. |
| [InventoryServer.java](../../../grpc-demo/src/main/java/ru/learn/grpc/InventoryServer.java) | Обработчик возвращает сообщение через `onNext` и завершает RPC через `onCompleted`. Ошибку передаёт через `onError`. |

Для отладки в IntelliJ IDEA подключи [pom.xml стенда](../../../grpc-demo/pom.xml) как Maven-проект. Останови процесс заказов из вкладки 2 и запусти `OrderServer.main` через Debug. Клиенту можно дать больше времени на breakpoint: `check BOOK-1 2 30000`.

## 3. Сравни бизнес-результат и сбои

Подставляй аргументы из таблицы в команду клиента. Перед каждым запуском предскажи статус и строки в логах.

| `exec.args` | Что увидишь | Где искать причину |
| --- | --- | --- |
| `check BOOK-1 8` | `OK`, `available=7`, `canFulfill=false` | Склад ответил, сервис заказов сравнил числа. |
| `check PEN-1 1` | `OK`, `available=0`, `canFulfill=false` | SKU существует, остаток равен нулю. |
| `check MISSING 2` | `NOT_FOUND` | Склад вернул статус, заказы передали его клиенту. |
| `check BOOK-1 0` | `INVALID_ARGUMENT` | Заказы отклонили количество до обращения к складу. |
| `check SLOW-1 1 800` | `DEADLINE_EXCEEDED` у клиента | Склад имитирует работу на 1800 мс. Когда запрос дошёл до склада, его лог покажет отмену. В заказах исходящий вызов может завершиться `DEADLINE_EXCEEDED` или `CANCELLED` в зависимости от того, какой сигнал пришёл первым. |
| `check SLOW-1 1 5000` | `OK`, `available=3`, `canFulfill=true` | С тем же SKU бюджета хватает. |
| `check BOOK-1 2` после остановки склада | `UNAVAILABLE` при недоступном порте склада | Заказы приняли запрос и попытались соединиться со складом. |

Последнее упражнение оставляет заказы запущенными. Запусти склад снова и через несколько секунд повтори `check BOOK-1 2`. Канал заказов переустановит соединение, и проверка снова вернёт `OK`.

## 4. Прочитай server stream

Здесь клиент подключается прямо к складу. Метод `WatchStock` принимает один запрос и возвращает три учебных снимка с паузой между ними.

```powershell
.\mvnw.cmd -q -f grpc-demo/pom.xml exec:java@client '-Dexec.args=watch BOOK-1'
```

```text
sku=BOOK-1 revision=1 available=7
sku=BOOK-1 revision=2 available=8
sku=BOOK-1 revision=3 available=9
OK stream completed
```

Добавь аргумент дедлайна `650` мс и проследи за финальным статусом. Число полученных снимков зависит от времени установления соединения. Даже когда клиент получил часть снимков, вызов может завершиться `DEADLINE_EXCEEDED`. Для долгоживущего потока отдельно спроектируй возобновление с ревизии и поведение медленного читателя.

## 5. Посмотри контракт и metadata через grpcurl

Этот шаг требует установленного `grpcurl`. Оба сервиса публикуют reflection, поэтому инструмент может узнать их методы и схемы. JSON на входе `grpcurl` используется для построения Protobuf-сообщения. [grpcurl](https://github.com/fullstorydev/grpcurl) · [Reflection в gRPC](https://grpc.io/docs/guides/reflection/)

```powershell
grpcurl -plaintext 127.0.0.1:50052 list
grpcurl -plaintext 127.0.0.1:50051 describe learn.grpc.v1.InventoryService
'{"sku":"BOOK-1","quantity":2}' |
    grpcurl -plaintext -v -d '@' 127.0.0.1:50052 learn.grpc.v1.OrderService/CheckAvailability
'{"sku":"MISSING","quantity":2}' |
    grpcurl -plaintext -v -d '@' 127.0.0.1:50052 learn.grpc.v1.OrderService/CheckAvailability
'{"sku":"BOOK-1"}' |
    grpcurl -plaintext -d '@' 127.0.0.1:50051 learn.grpc.v1.InventoryService/WatchStock
```

Сравни JSON ответа, заголовки и итог ошибки. `grpcurl` отображает декодированные сообщения и статус. Формат HTTP/2 описан в [спецификации транспорта](https://github.com/grpc/grpc/blob/master/doc/PROTOCOL-HTTP2.md).

## Самостоятельные задания

Измени по одному условию в вызове gRPC и предскажи, что увидит клиент. Сверяйся со статусом, дедлайном и данными, которые дошли до сервера.

1. Добавь `optional string warehouse = 4;` в `StockSnapshot`. Заполни его на складе, пересобери модуль и запроси `GetStock` через `grpcurl`. Затем убери заполнение поля и сравни результат `hasWarehouse()` для отсутствующего значения и явно заданной пустой строки.
2. Ограничь исходящий вызов заказа к складу через `inventory.withDeadlineAfter(300, TimeUnit.MILLISECONDS).getStock(...)`. Проверь `SLOW-1` с бюджетом клиента 5000 мс. Сравни длительность RPC и остаток бюджета в логах обоих сервисов.
3. Предложи способ возобновить `WatchStock` после обрыва. Отметь, что сервер должен хранить для запроса «после ревизии N» и что вернёт, если нужные ревизии уже удалены.
