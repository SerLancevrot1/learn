# Как SDIA пришёл к этой архитектуре

[Маршрут по проектам](README.md) · [Решения и код](payment-platform.md#карта-решений-и-кода) · [Проверки](verification.md)

Медленный провайдер одновременно держит HTTP-запрос и задерживает бизнес-процесс. Смена транспорта уменьшает первое ожидание, но не ускоряет ответ провайдера.

*Что считать улучшением?* **Сравни метрику того обещания, которое поменялось**, и отдельно проверь, что принятый платёж не потерялся.

У архитектурного решения три слоя. Исторический замер показывает проблему на той версии системы. ADR описывает варианты и выбранный компромисс. Текущий код и проверки показывают, что из решения действительно работает.

## Хронология

Хронология показывает, какое ограничение обнаружили на каждом шаге и какую часть системы пришлось изменить. По ней удобно выбрать момент для повторного эксперимента.

| Этап | Что было сделано | Чем это подтверждается |
| --- | --- | --- |
| Исходный монолит | HTTP провайдера выполнялся внутри транзакции. При замедлении провайдера общие ресурсы checkout удерживались дольше. Проводки и доставку было сложно разбирать при пропущенных или повторных ответах. | [Разбор исходного кода](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module1/analysis.md) · [Условия и результаты нагрузки](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module1/baseline.md) |
| Модуль 1 | Установлены границы Billing, Notifications и Reporting внутри Java-приложения. Это позволило зафиксировать зависимости и место записи ещё до физического выделения сервисов. | [Карта контекстов](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module1/context-map.md) · [Результаты сравнимого LOAD-01](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module1/baseline.md#L68) |
| Модуль 2 | Отдельные приложения, схемы/роли, OpenBPM для маршрута платежа, outbox/RabbitMQ и отчётная проекция. Возврат, резерв и компенсация остались в Billing. | [Состав модуля](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/README-module-2.md) · [Карта транзакций](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/transactions.md) · [Протокол работоспособности и отказов](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md) |

## 1. Медленный провайдер и долгий HTTP-приём

На старом стенде в `LOAD-03` при задержке провайдера 3 секунды p95 ответа был около 14,42 с, ошибки — около 62%, пул Hikari достигал 10/10 соединений, ожидание — 40 запросов. Замер согласуется с исходным вызовом провайдера внутри транзакции. Модуль 2 перенёс сетевой вызов в долговечный worker, но `POST` всё ещё ждёт подтверждения записи Billing. Бюджет приёма теперь включает доставку команды и ответа, а итог денег зависит ещё от worker и провайдера.

```mermaid
flowchart LR
    A["Синхронный checkout"] --> B["Транзакция держит JDBC<br/>во время HTTP"]
    B --> C["Пул занят, очередь растёт"]
    D["Асинхронный checkout"] --> E["Короткие транзакции<br/>и внешняя задача"]
    E --> F["Отдельные ожидания<br/>приём, завершение, отчёт"]
```

**Варианты из запроса.** Вынести HTTP между двумя короткими транзакциями можно и без BPMN, но нужно явно хранить промежуточное состояние и возможность восстановления. PostgreSQL-job или кодовый state machine экономят инфраструктуру для простого линейного пути. BPMN оправдан, когда отдельные ожидания, сообщения, таймеры, прерывания и история помогают сопровождать процесс. Возврат в этом проекте показывает первую сторону выбора: SQL-задание и проверяемые переходы без новой диаграммы.

[Замеры](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module1/baseline.md#L30) · [Первоначальный ADR](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/01-call-provider.md) · [Выбор оркестратора](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/04-saga-orchestrator.md) · [ChargeWorker](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-openbpm/src/main/java/com/sdia/openbpm/ChargeWorker.java#L66) · [Теория нагрузочного эксперимента](../../../operations/load-testing/experiment-design.md#sdia-как-задержка-провайдера-заняла-пул-postgresql)

## 2. Один владелец денег и разные способы координации

Billing проверяет допустимость статуса и фиксирует суммы с проводками в одной базе. OpenBPM может находиться на шаге ожидания, когда деньги у провайдера уже изменились. Именно по этой причине команда `payment.complete` ждёт `payment.completed`, а gateway читает `billingStatus`. Подтверждённый успех не откатывается из-за позднего отказа. При возврате нужный инвариант локален, поэтому блокировка строки родительского платежа, `@Version` у баланса и ключ ledger эффективнее распределённой блокировки между сервисами.

Для модульного этапа достаточно правил зависимостей в коде и запрета чужих SQL-запросов. После физического разделения перенос таблиц и ролей проверяет владение даже при ошибке в Java. Отдельные схемы сами по себе не разъединяют PostgreSQL по CPU, диску и отказам. Чтобы оценить изоляцию, надо проверить и права, и фактические ресурсы при нагрузке.

[Выбор сервисов](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/03-service-extraction.md) · [Модель состояний](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/states.md#L85) · [SQL-владение](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/postgres/module2.sql) · [Ограничения кода](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/test/java/com/sdia/payments/TableOwnershipTest.java) · [Теория границ](../../design/domain-boundaries.md) · [Теория транзакций](../../../data/postgresql/transactions.md)

## 3. Надёжная доставка не сводится к выбору брокера

RabbitMQ подходит при доставке задач и подтверждений конкретным получателям. Outbox сохраняет намерение рядом с бизнес-состоянием, когда общей транзакции с брокером нет. Inbox и ключ эффекта ограничивают последствия повторов. Если потребуется немного других гарантий, точкой обсуждения станут конкретные требования: строгий порядок по операции, replay для нового потребителя, максимальный возраст ожидания, объём истории и скорость догоняющей обработки.

На этом стенде publisher ждёт подтверждения по одной записи в транзакции. Это легко проследить в коде. У долгого confirm есть цена в соединениях и задержке. После исключения проход прекращается, поэтому повторяемая ошибка у первой строки может задержать последующие. При другом объёме сравни batching, lease-публикацию или CDC, сохраняя тот же смысл идентификатора сообщения.

[ADR доставки](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/05-message-delivery.md#L11) · [Relay](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-messaging/src/main/java/com/sdia/messaging/Outbox.java#L69) · [Теория доставки](../../../messaging/event-delivery/README.md) · [Kafka для сравнения](../../../messaging/kafka/README.md)

## 4. Проекция может отставать и заново строиться

В модуле 1 запросы отчёта читали модель владельца. В модуле 2 Reporting получает версии снимков и хранит полные события отдельно. Это даёт свой путь чтения и возможность пересборки, но появляются лаг, дубли, правила порядка и время переключения. `position` отвечает за прогресс применения, `version` — за актуальность доменной записи, `event_id` — за повтор доставки. Во время пересборки клиент получает явный `503`; ручная проверка должна включать события, пришедшие после промежуточного снимка.

Позиция приёма и синхронизация в `Projection` сейчас вычисляются внутри экземпляра приложения. При масштабировании входящих потребителей несколькими JVM потребуется согласовать порядок/распределение позиций и переключение поколения. Проверка текущей пересборки сама по себе не гарантирует такой режим.

[Выбор хранилища](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/adr/06-read-model-storage.md) · [Срез и переключение](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/Projection.java#L215) · [Инкрементальная позиция](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/src/main/java/com/sdia/payments/reporting/internal/service/Projection.java#L79) · [Теория производных данных](../../../data/storage-design/derived-views.md)

## 5. Безопасная смена владельца

Выделение Billing, OpenBPM, Notifications и Reporting меняет владельца данных и фоновой работы, а не только URL. Незавершённый платёж на старом writer может уже иметь внешний результат; новый обработчик не может решить «запускаем заново», просто увидев старый `PROCESSING`.

В закреплённом V2 старые `CREATED/PROCESSING` платежи без управления сагой становятся `MANUAL_REVIEW`, старые `PENDING` возвраты — `UNKNOWN`. Существующие денежные записи дают начальные ключи CAPTURE/REFUND для нового журнала. Так история не превращается в «новая команда, эффект ещё не применён». В учебном сценарии предполагается остановленный старый writer; скрипт подтверждает режим удержания, дожидается исходных снимков и событий, сравнивает наборы данных и снимает удержание **только** при отдельном выборе Release. Это проверка выделенного учебного проекта, не производственный миграционный инструмент.

*Что будет, если после выпуска новый обработчик принял платёж, а мы вернули старый образ?* Старый writer может снова активироваться, не знать ключ нового денежного эффекта или не понимать новое промежуточное состояние. Поэтому есть разные обратные пути:

- **До разрешения новой записи:** старый путь можно вернуть только если он всё ещё достоверно владеет всеми нужными данными и никто из новых путей не принял авторитетную запись или внешнюю команду. Уточни, где буферизовались callback.
- **После первой новой записи или внешнего вызова:** сначала заморозить конкурирующие writer и сверить новые эффекты. Либо есть заранее проверенный перенос обратно, либо готовится forward fix. Старый снимок сам по себе не откатывает внешние списания.

Для перехода без простоя понадобились бы границы snapshot/CDC, догон по отдельным источникам, обратимое переключение маршрута и протокол единственного writer. Отдельно выбирай, какую доступность сохранить: отчёт можно задержать, но новая денежная команда не должна попасть двум владельцам. [Практическая матрица открытия записи](payment-platform.md#что-проверить-перед-открытием-записи-после-миграции).

[Процедура переноса](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/module2-migration.ps1) · [Миграция статусов](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/resources/db/migration/V2__module2.sql#L30) · [Схемы и роли](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/postgres/module2.sql) · [Теория переключения](../../design/service-extraction.md).

## Что брать за исходные данные при следующем эксперименте

Для следующего опыта зафиксируй исходную версию, данные и ожидаемый результат. Их нужно сопоставить с изменением, которое проверяешь.

- Старый k6 helper в `load/k6/lib/common.js` ждёт `201/502` и не подставляет обязательный заголовок `Idempotency-Key` в общий вызов создания платежа. Для сравнения с модулем 2 адаптируй генератор под `202`, отдельный ключ на намерение и GET до фактического исхода. Сам исторический замер хранится с исходными условиями. [Старый helper](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/load/k6/lib/common.js#L54) · [Текущий smoke](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/scripts/smoke.ps1)
- Ручную Postman-коллекцию сверяй с текущими контроллерами. В файле остался пункт `/admin/reset`, которого нет в текущем `AdminController`. Пример возврата содержит ключ в теле, а действующий `RefundController` требует заголовок `Idempotency-Key`. Для прохода через актуальные endpoints бери smoke и проверяй `Location`. [Коллекция](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-reporting/postman-full-api.collection.json) · [Текущий возврат](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/sdia-billing/src/main/java/com/sdia/payments/billing/internal/controller/RefundController.java#L25)
- Конфигурации Grafana, Prometheus, Loki и Tempo есть в репозитории. Текущий основной Compose запускает бизнес-приложения, зависимости и симулятор. Наличие файлов наблюдаемости само по себе не запускает эти компоненты. Начни с маршрутов `/health/{service}`, `/metrics/{service}` и логов, а перед проверкой сквозного трейса проверь, какой контур сборки реально поднят. [Compose](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/docker-compose.yml) · [Прокси метрик](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/infra/nginx/default.conf.template#L58) · [Теория наблюдаемости](../../../operations/observability/README.md)
- Проведённая приёмка подтверждает сценарии корректности, перенос и восстановление на указанных стендах. Порог производительности нового checkout, политика длительной недоступности и сроки хранения требуют отдельных замеров и решения. Сначала определи SLI приёма, денег, доставки и свежести отчёта. [Объём приёмки](https://gitlab.proselyte.net/sdia-golf/sdia-golf-Maxim_s4/-/blob/f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e/docs/module2/failure-checks.md#L113) · [НФТ](../../design/non-functional-requirements.md)
