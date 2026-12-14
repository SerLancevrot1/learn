# SDIA и learn: маршрут по двум проектам

На одном платеже SDIA можно связать архитектурные решения с реализацией и лабораторными в Learn. Для проверки выбери исходники, состояние на стенде или отдельный тест.

[Кейсы проектирования](../README.md) · [Карта решений и кода SDIA](payment-platform.md#карта-решений-и-кода) · [Практикум по платежу](../../../../labs/sdia/README.md)

**Начни с одного UUID.** Сначала найди, какая система владеет нужным фактом. Затем открой строку кода, решающую следующий переход, и тест, который проверяет её при сбое. В `learn` можно изолированно повторить механизм. В SDIA видно, что меняется, когда таких механизмов несколько и они работают одновременно.

*Что можно пройти без доступа к GitLab курса?* Начни с локального кода Learn и [карты проверок](verification.md). Для каждого факта выпиши его владельца, действие при повторе и то, что тест подтверждает. **Отдельно отмечай, где механизм проверен на учебном примере, но его реализация в SDIA не сверена.**

## Три маршрута чтения

В зависимости от цели можно начать с архитектуры, кода или наблюдаемого результата на стенде.

| Сколько есть времени | Что пройти | Что должно стать понятным |
| --- | --- | --- |
| 20 минут | [Путь B1–B3 по коду](code-map.md#b1-приём-платежа) → [разбор одной операции](../../../../labs/sdia/README.md#2-пройди-один-платёж-по-таблицам) | Чем согласие HTTP, завершение BPMN и проводка отличаются по времени. |
| Один вечер | [Карта гарантий и проверок](verification.md) → отдельно прогнать учебные тесты кошелька → снова открыть outbox и логи Billing | Кто отвечает за повторы, что переживает падение и какой ID доказал эффект. |
| Несколько занятий | [От замера к архитектуре](evolution.md), полный маршрут по коду, затем [практикум и сценарии отказов](../../../../labs/sdia/README.md) | Как решения эволюционировали, где результат уже измерен и что предстоит проверять при переносе в другой проект. |

## Как использовать учебные приложения

Учебные приложения показывают разные части одной системы. Сопоставь вопрос о платеже с тем исходником или стендом, где можно проверить ответ.

| В learn | Аналог в SDIA | Что сравнить |
| --- | --- | --- |
| [Кошелёк: Outbox и Inbox](../../../../labs/spring-and-postgresql/README.md#кошелёк-outbox-kafka-и-inbox) · [WalletOutboxTest](../../../../../src/test/java/ru/learn/delivery/WalletOutboxTest.java) | [Outbox](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Outbox.java#L51) и [BillingCommands](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/BillingCommands.java#L31) | Общее окно после публикации до отметки. В SDIA есть дополнительный ключ денежной проводки. |
| [RabbitMQ: confirm, redrive и prefetch](../../../messaging/rabbitmq/recovery.md) · [RabbitMqLabIntegrationTest](../../../../../src/test/java/ru/learn/rabbitmq/RabbitMqLabIntegrationTest.java) | [Маршрутизация](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Messaging.java#L22) · [Подтверждение публикации](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Outbox.java#L84) | Успешный confirm при немаршрутизируемом сообщении. Лабораторная моделирует ручной ACK и собственный retry; SDIA применяет штатные слушатели Spring AMQP и свой outbox. |
| [Гонка обновления PostgreSQL](../../../data/postgresql/transactions.md#65-лабораторные-две-сессии) · [PostgresConcurrencyLabTest](../../../../../src/test/java/ru/learn/interview/PostgresConcurrencyLabTest.java) | [RefundService.accept()](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/RefundService.java#L47) и [версия Balance](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/entity/Balance.java#L18) | Блокировка родителя сериализует возвраты одного платежа. Версия защищает общий баланс мерчанта от конфликтов между транзакциями. |
| [Заказ в Camunda 8](../../../../labs/camunda/README.md) · [Тесты раннего сообщения и истечения job](../../../../../src/test/java/ru/learn/interview/CamundaLabIntegrationTest.java) | [BPMN платежа](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/resources/payment-saga.bpmn) и [корреляция через RuntimeService](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/SagaMessages.java#L38) | Общий рисунок ожидания и прерывания. У Zeebe другая модель API и буферизация сообщений; у SDIA внешняя задача выбирается через `ExternalTaskService`. |
| [JPA, JDBC и снимок в транзакции](../../../spring/transactions/README.md#снимок-через-jdbc-после-записи-в-jpa) · [ProxyTransactionLabTest](../../../../../src/test/java/ru/learn/interview/ProxyTransactionLabTest.java) | [OperationEvents.snapshot()](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/OperationEvents.java#L52) и [транзакционный вход Billing](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/BillingCommands.java#L29) | Где фактически открыта транзакция и почему flush перед JDBC не равен commit. |
| [Пересчитываемые производные данные](../../../data/storage-design/derived-views.md) · [OrderLakeIntegrationTest](../../../../../src/test/java/ru/learn/datalake/OrderLakeIntegrationTest.java) | [ClickHouse: диапазон и переключение таблиц](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/Projection.java#L215) | В обоих случаях видимая версия выбирается отдельно от подготовки. У учебного Data Lake и ClickHouse разные хранилища, формат и публикующий алгоритм. |
| [Перегрузка и измерения](../../../operations/load-testing/experiment-design.md#sdia-как-задержка-провайдера-заняла-пул-postgresql) · [Лабораторная наблюдаемости](../../../../labs/observability/README.md) | [Замеры модуля 1](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module1/baseline.md) · [протокол приёмки модуля 2](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md) | Отличай скорость HTTP-приёма, время денежного завершения, лаг проекции и скорость догоняющей обработки. |

## От Java-кода до запущенного сервиса

Для каждого компонента проследи связь между его ролью, исходным кодом и способом запуска. Это помогает перейти от диаграммы к проверяемому поведению.

| Что читаешь в learn | Как увидеть в SDIA | Вопрос для проверки |
| --- | --- | --- |
| [Доменные типы](../../../java/language/domain-types.md) и [денежные значения](../payment-system-design/README.md#инварианты) | `PaymentStatus.allowedNext()`, `MoneyUtil.normalize()`, входные `record` и контракты границ. [Статусы](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/api/PaymentStatus.java#L9) · [Округление](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/util/MoneyUtil.java#L11) | Какие правила заложены в типе, какие проверяет обработчик и где хранится точное значение? |
| [Java: конкурентное состояние](../../../java/concurrency/concurrent-state.md) | `Projection` использует локальные `synchronized` и `AtomicBoolean`, а Billing защищает строки и баланс средствами PostgreSQL. [Вход ClickHouse](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/Projection.java#L73) · [Блокировка владельца](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/PaymentService.java#L195) | Какая гарантия работает только в одной JVM, а какая сохраняется при двух экземплярах? |
| [JDBC](../../../spring/persistence/jdbc-access.md) и [Hibernate](../../../spring/persistence/README.md) | В операциях Billing соседствуют JPA-сущности, SQL для `FOR UPDATE` и `ON CONFLICT` и явный `flush` перед снимком. [Транзакция результата](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/PaymentService.java#L122) · [Снимок](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/service/OperationEvents.java#L52) | Как увидит изменение JDBC в той же транзакции и почему другие процессы ещё его не увидят? |
| [HTTP-клиенты и тайм-ауты](../../../java/http-clients/README.md) | Внешние операции используют `RestClient` и имеют разные дедлайны: запрос в API, charge у провайдера, lease внешней задачи и доставка вебхука. [Параметры Compose](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/docker-compose.yml#L24) · [Настройка клиента](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/ChargeWorker.java#L51) | Что станет доступно после истечения конкретного срока и где можно потерять только ответ? |
| [Maven](../../../java/maven/README.md) и [конфигурация Boot](../../../spring/boot/README.md) | Корневой reactor собирает несколько приложений и библиотеку `sdia-messaging`; Dockerfile пакует определённый модуль, Compose задаёт зависимости. [Родительский POM](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/pom.xml#L30) · [Сборка образа](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/Service.Dockerfile) | Почему Java-библиотека доставки не является отдельным процессом и где изменить настройку одного сервиса? |

## Похожие темы с другой реализацией

`learn` содержит примеры Kafka, Redis, MongoDB, Data Lake, Reactor, OAuth и Kubernetes. Они полезны для сравнения вариантов. В нынешнем платёжном стенде оркестрация на OpenBPM, очередь RabbitMQ, деньги в PostgreSQL, отчётность в ClickHouse, а HTTP-клиенты используют `RestClient`. Развёртывание из этого репозитория задано Docker Compose.

| Если интересует | Как сравнить с биллингом |
| --- | --- |
| Kafka и exactly-once | [Лабораторная Kafka](../../../../labs/kafka/README.md) позволяет увидеть replay и offset. У SDIA RabbitMQ и собственный `event_log` Reporting. Даже Kafka-транзакция не могла бы атомарно сделать внешнее списание и коммит PostgreSQL. |
| Redis и аренда, MongoDB и условная запись | [Redis](../../../data/redis/README.md) и [MongoDB](../../../data/mongodb/README.md) дают альтернативные механизмы. В Billing гонка сумм решена у одного владельца по строкам PostgreSQL. |
| Reactor и отказ зависимости | [Практика Reactor](../../../../../reactor-demo/README.md) показывает отмену, бюджет и лимит конкурентности. Здесь lease/outbox задают долговечность, а сетевой вызов выполняется блокирующим клиентом. |
| OAuth, TLS, Kubernetes | [Безопасность](../../../security/README.md) и [выкатка на Kubernetes](../../../operations/kubernetes/rollouts.md) — следующий уровень требований. В SDIA реально прослеживаются ключ мерчанта, право на конкретную запись, операторский доступ и опциональная проверка подписи колбэка. Проверять эти границы нужно по [контроллерам и конфигурации](code-map.md#входы-и-границы-доверия). |

## Книжные конспекты на одном примере

Платёжная система даёт общие примеры для нескольких книг. Сопоставь принцип с конкретным местом, где можно увидеть его действие и ограничения.

- После [конспекта о надёжности и производных данных](../../../../../books/designing-data-intensive-applications/README.md) возьми три значения одного события: `eventId`, `version` и `position`. В [коде Reporting](evolution.md#4-проекция-может-отставать-и-заново-строиться) видно, как они решают три разные задачи.
- После [«Чистого кода»](../../../../../books/clean-code/README.md) сравни метод приёма, денежный обработчик и фоновый воркер. Попробуй сформулировать для каждого одну ответственность и перечислить факты, которые подтверждает его тест. [Карта выполнения](code-map.md) · [Проверки](verification.md)
- После [«Чистой архитектуры»](../../../../../books/clean-architecture/README.md) проверь, где разделение закреплено не только пакетами Java, но и владельцами записи и ролями БД. [Хронология выделения](evolution.md#2-один-владелец-денег-и-разные-способы-координации)

### Что считать сданным разбором

Для одной операции приложи не набор скриншотов, а цепочку: статус входной команды → ожидание процесса → локальный commit Billing → запись денежного журнала → внешний факт → отдельная позиция отчёта. Рядом с каждым элементом подпиши, какую гипотезу он подтверждает и какого вывода из него делать нельзя. Если стенда нет, собери трейс из зафиксированного кода и отдельно укажи непроверенные runtime-утверждения.

**Контрольная развилка:** объясни, почему безопасно заново обработать то же сообщение при двух разных сценариях, «получатель откатился» и «получатель зафиксировал эффект, но подтверждение потерялось». Затем спланируй переход со старого writer: назови контрольные множества и шаг, после которого простой rollback перестаёт быть безопасным. [Сбои и результаты](verification.md#четыре-упражнения-с-ожидаемым-результатом) · [Удержание записи](payment-platform.md#что-проверить-перед-открытием-записи-после-миграции).

### Переход между версиями

Для ссылки из конспекта закрепляй коммит SDIA и строку реализации. При следующем изменении сверяй два источника: зафиксированную версию, которая объясняет решение, и текущую рабочую копию. В схеме из закреплённого коммита есть логика BPMN. Для визуального редактора используй локальный файл с раскладкой BPMN DI, если она добавлена в рабочую копию.

При переходе из учебного механизма к приложению открой источник решения по [карте ADR](payment-platform.md#карта-решений-и-кода). Ссылки на SDIA здесь ведут к зафиксированному коммиту. В локальном справочнике рядом с репозиторием можно открыть текущую рабочую копию и сравнить её с этой версией.
