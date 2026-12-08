# Spring и JPA

[Все конспекты](../README.md)

После обновления сервис отвечает ошибкой на отмену платежа, но статус в базе уже изменился. *Что проверишь первым: контроллер, Spring proxy, flush или commit?* Выбери маршрут по месту, где могла нарушиться гарантия.

| Если есть 15 минут | Как проверить себя |
| --- | --- |
| [Proxy и транзакция](framework/README.md#4-aop-и-proxy) → [разбор цепочек](transactions/README.md) | Нарисуй два вызова: через другой bean и через `this`. Предскажи, что видно из новой транзакции после ошибки. |
| [JPA](persistence/README.md#flush-commit-и-пакетная-запись) → [практика плана загрузки](../../interview/tech-lead/README.md#jpa-и-план-загрузки) | Различи flush и commit; назови число запросов и SQL для списка заказов с позициями. |
| [Диагностика Boot](boot/README.md#разбор-отсутствующего-клиента) → [MVC и тесты](web/README.md) | Объясни, как проверить причину отсутствия bean и каким тестом отличить ошибку входа от ошибки бизнес-операции. |

**Граница темы:** Spring выбирает, где открывать транзакцию. Что параллельные транзакции видят и блокируют, определяет [PostgreSQL](../data/postgresql/transactions.md).

### Разборы для Tech Lead

| Что нужно решить | Что предъявить на ревью |
| --- | --- |
| [Аудит и перегруженный JDBC-пул](transactions/README.md#как-выбрать-границу-аудита-и-безопасно-выкатить-решение) | Отличи ожидание Hikari от lock wait, выбери границу для аудита попытки и результата, назови безопасный rollback. |
| [Миграция суммы возврата](../../labs/payments/refund-schema-rollout.md) | Предскажи устаревшее чтение при старом writer, проверь rollback двух представлений и outbox, назови безопасную фазу отката. |
| [Страница с большим графом объектов](persistence/README.md#страница-заказов-и-их-позиции) | Покажи запрос и контракт снимка; сравни SQL-строки и p95, а не только число запросов. |
| [Асинхронный API](web/README.md#проверь-поведение-которое-изменится-при-сбое) и [fault-тест](testing/README.md#как-устроить-управляемый-fault-тест) | Опиши, что означает приём команды, как проверить потерю ответа и почему откат кода не отзывает эффект. |
| [Гонка после invalidation](cache/README.md#commit-invalidation-и-гонка-старого-чтения) | По временной шкале объясни, как после успешного commit в кеш вернулась старая версия; выбери и проверь допустимый контракт. |
| [Бюджет WebFlux](reactor/README.md#партия-заказов-и-ограничение-параллельности) | Посчитай лимиты запроса, экземпляра и кластера. Определи метрики и условия остановки выкладки. |

## Контейнер и конфигурация

| Тема | Где читать |
| --- | --- |
| Контейнер, DI, AOP, self-invocation, @Transactional, @Async и Spring Boot | [Spring Framework](framework/README.md) |
| Стартеры, условия автоконфигурации, properties, профили и диагностика | [Запуск Spring Boot](boot/README.md) |

## Транзакции, сохранение и кеши

| Тема | Где читать |
| --- | --- |
| Вложенные вызовы, savepoints, события после commit, несколько ресурсов и повторы | [Границы транзакций Spring](transactions/README.md) |
| Состояния сущности, dirty checking, flush, связи, версии и N+1 | [JPA и Hibernate](persistence/README.md) |
| Connection, autocommit, параметры, батчи и потоковые выборки | [JDBC и PostgreSQL](persistence/jdbc-access.md) |
| Hibernate L1/L2, query cache, внешние записи и проверка свежести | [Согласованность кешей Hibernate](persistence/hibernate-cache-consistency.md) |
| Кеш-аннотации методов, invalidation после commit и гонка старого чтения | [Spring Cache](cache/README.md) |

## HTTP, фоновые задачи и тесты

| Тема | Где читать |
| --- | --- |
| Путь запроса, валидация, обработка ошибок, MockMvc и интеграционные тесты | [Spring MVC и HTTP-тесты](web/README.md) |
| RestClient, HTTP Interface, OpenFeign и границы повторов | [HTTP-клиенты Spring](web/http-client-contracts.md) |
| Event loop, backpressure, отмена, Context и реактивные транзакции | [Reactor и WebFlux](reactor/README.md) |
| Scheduled, CronJob, пропущенные запуски и долговечная обработка | [Фоновые задачи и расписание](scheduling/README.md) |
| Конкурентные тесты, контрольные точки отказа и проверка бизнес-инвариантов | [Тестирование инвариантов](testing/README.md) |

**Практика:** [прокси и откат](../../labs/spring-and-postgresql/README.md#spring-прокси-и-откат) · [JPA и план загрузки](../../interview/tech-lead/README.md#jpa-и-план-загрузки)

**Собеседование:** [Spring, JPA и тестирование](../../interview/spring/basics.md) · [Продвинутые вопросы по Spring](../../interview/spring/advanced.md)
