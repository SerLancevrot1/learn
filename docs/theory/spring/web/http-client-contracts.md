# HTTP-клиенты Spring: один контракт, три способа вызова

[Spring](../README.md) · [Сетевые фазы Java](../../java/http-clients/README.md) · [HTTP и дедлайны](../../architecture/service-contracts/README.md#дедлайн-параллельные-вызовы-и-повтор)

Checkout запрашивает у Billing состояние возврата. После перехода с Feign на `@HttpExchange` тесты на 200 зелёные; в production 404 стал исключением, а по тайм-ауту неизвестно, дошла ли команда до Billing. *Что поменяли на самом деле?* Интерфейс сделал вызов короче, но default error handling, HTTP engine, тайм-ауты и retry живут ниже него. ***Сохраняй поведение на wire, а не только Java-сигнатуру.***

## Что выбрать

Выбор HTTP-клиента зависит от модели выполнения приложения и способа управлять соединениями. Сопоставь варианты по ожиданию, отмене и обработке результата.

| Инструмент | Когда подходит | Где остаётся работа |
| --- | --- | --- |
| **RestClient** (Spring 6.1+) | Синхронный клиент; в одном-двух вызовах удобно явно показать URI, заголовки и обработку статуса | Настрой request factory, сериализацию, лимиты соединений и обработку ошибок |
| **`@HttpExchange`** | Несколько вызовов образуют стабильный HTTP-контракт; нужен типизированный proxy | Это описание сервиса, не транспорт. `RestClientAdapter` делает вызов блокирующим; с WebClient можно выбрать реактивные возвращаемые типы и обработку |
| **Spring Cloud OpenFeign** | Уже есть `@FeignClient`, настройки по имени клиента, интеграция LoadBalancer и собственный `ErrorDecoder` | При миграции перенеси именно эти политики. Feign feature-complete; для новых Spring-проектов оцени HTTP Service Clients |
| **WebClient напрямую** | Длинный I/O-поток, неблокирующий pipeline, управление телом по сигналам | Не делай `block()` на event loop; управляй спросом и жизнью ответа |

Learn использует Java 17 и Boot 3.4.3 / Spring Framework 6.2.x; примеры ниже не требуют Spring Cloud. Для существующего OpenFeign проверь BOM релизной линии и compatibility; приведены ссылки на серию 4.2. В Spring Cloud OpenFeign дефолтный `Retryer.NEVER_RETRY` выключает повторы Feign; это не доказывает, что запрос не повторяют LoadBalancer, mesh или caller. [Spring 6.2: REST Clients](https://github.com/spring-projects/spring-framework/blob/v6.2.3/framework-docs/modules/ROOT/pages/integration/rest-clients.adoc) · [Boot 3.4: REST Clients](https://docs.spring.io/spring-boot/3.4/reference/io/rest-client.html) · [OpenFeign 4.2](https://docs.spring.io/spring-cloud-openfeign/reference/4.2/) · [`Retryer` и конфигурация OpenFeign](https://docs.spring.io/spring-cloud-openfeign/reference/spring-cloud-openfeign.html)

## Один контракт в коде

В приложении используй настроенный Boot `RestClient.Builder`, если он предоставлен контекстом. При сборке вручную явно выбери нужный request factory; смена зависимостей может поменять автоопределённый HTTP-клиент. Ниже минимальная форма **чтения** статуса, без реального адреса и секретов:

```java
record RefundStatus(String state) {}

@HttpExchange("/refunds")
interface BillingApi {
    @GetExchange("/{id}")
    RefundStatus status(@PathVariable("id") UUID id);
}

RestClient http = builder.baseUrl("http://billing.test").build();
BillingApi billing = HttpServiceProxyFactory
    .builderFor(RestClientAdapter.create(http))
    .build()
    .createClient(BillingApi.class);
```

Без интерфейса тот же вызов: `http.get().uri("/refunds/{id}", id).retrieve().body(RefundStatus.class)`. Стандартный `retrieve` сообщает исключение для 4xx/5xx. При явном `exchange` в RestClient обработчики статусов из `retrieve` не применяются: callback отвечает за статус и тело. Если по договору 404 означает «ещё не создан», преобразуй его в доменный результат выборочно; не превращай 403 или 503 в «объект отсутствует». Аналогично переноси Feign `ErrorDecoder`: между status mapper и бизнес-решением должна быть проверяемая граница.

## Что сохранится после потери ответа

При потере ответа клиент может не знать, дошла ли запись до сервиса. Проследи, какой идентификатор связывает первый вызов с повторной проверкой.

- **Бюджет.** Не смешивай ожидание соединения из пула, установление соединения и ожидание/чтение ответа. Точное поведение задаёт выбранная фабрика и HTTP engine. Общий дедлайн ограничивает все попытки; по исчерпании бюджета не открывай ещё одну.
- **Повтор.** GET состояния безопаснее повторить ограниченно, чем POST эффекта. При POST с неясным исходом сначала сверяй операцию или повторяй **тот же** идемпотентный ключ с теми же данными, если контракт провайдера это обещает. Тайм-аут клиента сам по себе не отменяет commit провайдера.
- **Наблюдаемость.** Проверяй шаблон URI, выбранный client bean, HTTP status, полный дедлайн и число попыток на логический вызов. Не логируй токены и тело команды без политики данных. [MVC: потерянная команда и повтор](README.md#потерянный-http-ответ-и-потерянная-команда-выглядят-одинаково) · [WebClient: владение телом ответа](../reactor/README.md#у-ответа-webclient-есть-владелец-даже-если-результат-тебе-не-нужен)

## Учебная проверка без реального платежа

На тестовом `RestClient.Builder` вызови `MockRestServiceServer.bindTo(builder).build()` **до** `builder.build()`. Задай ожидание GET `http://billing.test/refunds/{id}` с конкретным UUID. Успех возвращает JSON `{"state":"PENDING"}`; второе ожидание возвращает 404 и проверяет выбранный mapper, третье — 503, который не должен стать ложным «нет возврата». В конце вызови `server.verify()`. Этот mock проверяет HTTP-контракт клиента, а **не** сеть, пул или реальный retry транспортного уровня. Для задержки ответа используй локальный HTTP mock с настоящей фабрикой, задержав тело после установления соединения. Ничего не отправляй в реальный Billing. [Spring 6.2: MockRestServiceServer](https://docs.spring.io/spring-framework/docs/6.2.18/javadoc-api/org/springframework/test/web/client/MockRestServiceServer.html)

**Вопрос Tech Lead:** «Что докажет эквивалентность нового клиента?» **Ответ:** «Сверю wire-контракт и фазы ожидания на двух реализациях, отдельно — число вызовов при 503 и тайм-ауте. Для команды проверю один ключ и один эффект при потерянном ответе, а не просто результат 200».
