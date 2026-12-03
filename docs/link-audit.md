# Аудит ссылок Learn

**Срез: 3 декабря 2026 года.** Этот отчёт фиксирует результат последнего прохода по рабочей копии. Он не означает, что каждая ссылка проверена под учётной записью или что содержание всех внешних страниц прочитано полностью.

## Результат

| Проверка | Результат |
| --- | --- |
| Markdown-файлы репозитория | 175, без этого отчёта |
| Локальные ссылки и переходы по заголовкам | **1974 проверено, 0 ошибок** |
| Внешние ссылки | 1139 вхождений, 772 уникальных URL с учётом фрагментов |
| Публичные страницы без учёта фрагмента | **563 из 590 открылись**, 27 исходных URL веб-инструмент не смог прочитать |
| GitLab курса | **140 из 140 целей подтверждены** в локальной Git-копии: 1 дерево коммита, 43 ссылки на целый файл и 96 ссылок на строки, всего 78 файлов |
| Обучающая платформа Proselyte | 7 уникальных адресов; первый урок требует входа |
| Локальный стенд | 1 адрес `127.0.0.1`; доступен только при запущенном стенде |

## Метод и границы

- Локальный обход сделан на Node.js по Markdown рабочей копии. Пропущены служебные или генерируемые каталоги `.git`, `.idea`, `.mvn`, `.proxyai`, `node_modules`, `target`, `output` и ограждённые блоки кода. Учтены обычные Markdown-ссылки, определения ссылок, изображения, HTML `href`/`src` и обычные угловые автоссылки.
- Для локальных адресов декодировались путь и фрагмент, сверялся точный регистр всех сегментов пути; Markdown-якоря проверялись по заголовкам (с учётом суффиксов при дублях) и явным HTML `id`/`name`. Сложная разметка, якоря внешних страниц, непривязанные определения и адреса внутри команд не означают сплошную проверку среды рендеринга.
- Для публичных URL одинаковые страницы объединялись без `#фрагмента`. Ответ с читаемым содержимым подтверждает доступность страницы, но не гарантирует, что произвольный фрагмент существует или что ссылка соответствует тезису. Для проблемных ссылок делалась точечная проверка содержания или поиск первоисточника. *Ошибка выдачи инструмента не равна HTTP 404.*
- Не заменяй закреплённые версии Spring/JDK произвольно на `latest`: сначала найди ту же версию у издателя. Первое занятие Proselyte открывает экран «Войдите в аккаунт, чтобы открыть занятие». Это подтверждает ограничение доступа, но не содержимое урока. Цели ссылок GitLab сверены без сети с локальными объектами коммита `f0e7ed2c3d06bbb6a0bc509f038ce4c5edb2080e`, принадлежность репозитория подтверждена `origin`. Для каждого файла проверен точный путь, для каждого `#L…` проверено, что номер или диапазон попадает в файл. Это не проверка удалённой авторизации, содержимого каждого урока или соответствия каждого пояснения конкретной строке.

## Подтверждённые находки

- Redis: старые `redis.io/blog/redis-8-ga.md` и `redis.io/docs/staging/dev/commands/delex/` заменяются на опубликованные `https://redis.io/blog/redis-8-ga/` и `https://redis.io/docs/latest/commands/delex/`.
- Kafka: общий адрес `https://kafka.apache.org/documentation/#semantics` ведёт не к разделу о гарантиях доставки. Проверенный раздел **Message Delivery Semantics** находится на странице `https://kafka.apache.org/44/design/design/`.
- Редиректы не считались ошибками: MongoDB `changeStreams/` перенаправляет на `changestreams/`; Kubernetes перенёс описание probes на `https://kubernetes.io/docs/concepts/workloads/pods/probes/`; у Grafana статья RED открывается на `https://grafana.com/blog/the-red-method-how-to-instrument-your-services/`.
- PostgreSQL 17: страницы `pg_stat_activity`, `pg_blocking_pids`, блокировки строк и `SELECT` открылись, нужные разделы найдены.

## Исходные адреса без успешного прямого открытия

Это список для повторной проверки, ***не список битых ссылок***. Например, точные страницы Debezium Outbox, Spring `tx-propagation` и MIT PDF дополнительно нашлись в индексе. Список привязан ко времени среза: после исправления исходный адрес может исчезнуть из конспекта.

### Java и сборка

- `https://openjdk.org/jeps/444`
- `https://algs4.cs.princeton.edu/code/edu/princeton/cs/algs4/Multiway.java.html`
- `https://openjdk.org/jeps/491`
- `https://openjdk.org/projects/jdk/25/`
- `https://openjdk.org/projects/jdk/24/`
- `https://github.com/openjdk/jmh/tree/master/jmh-samples/src/main/java/org/openjdk/jmh/samples`
- `https://openjdk.org/jeps/400`
- `https://repo.maven.apache.org/maven2/org/springframework/spring-context/maven-metadata.xml`

### Spring Framework 6.2

- `https://docs.spring.io/spring-framework/reference/6.2/web/webmvc/mvc-controller/ann-exceptionhandler.html`
- `https://docs.spring.io/spring-framework/reference/6.2/core/beans/dependencies/factory-autowire.html`
- `https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/programmatic.html`
- `https://docs.spring.io/spring-framework/reference/6.2/testing/testcontext-framework/tx.html`
- `https://docs.spring.io/spring-framework/reference/6.2/web/webflux/new-framework.html`
- `https://docs.spring.io/spring-framework/reference/6.2/web/webflux-webclient/client-builder.html`
- `https://docs.spring.io/spring-framework/reference/6.2/integration/scheduling.html`
- `https://docs.spring.io/spring/reference/6.2/data-access/transaction/declarative/annotations.html`
- `https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/declarative/tx-propagation.html`
- `https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/event.html`
- `https://docs.spring.io/spring-framework/reference/6.2/web/webmvc/mvc-servlet/sequence.html`
- `https://docs.spring.io/spring-framework/reference/6.2/web/webmvc/mvc-controller/ann-validation.html`
- `https://docs.spring.io/spring-framework/reference/6.2/web/webflux-webclient/client-exchange.html`
- `https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/declarative/tx-decl-explained.html`

### Архитектура и данные

- `https://debezium.io/documentation/reference/stable/transformations/outbox-event-router.html`
- `https://github.com/anelguel/designing-data-intensive-apps/blob/main/Chapter1.md`
- `https://ocw.mit.edu/courses/1-203j-logistical-and-transportation-planning-methods-fall-2006/a9235f5e4e0aee12a55778e5beaf0ddb_lec5.pdf`

### Инструменты и учебные материалы

- `https://www.youtube.com/watch?v=1tCfHLFnXSw`
- `https://github.com/github/spec-kit/blob/v1.4.2/docs/integrations/codex.md`


### Проверенные альтернативы

- ArrayDeque Java 25: `https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/ArrayDeque.html` вместо зеркала.
- Использование `@Transactional` именно в Spring 6.2: официальный адрес найден через поиск; прямое открытие веб-инструментом не удалось: `https://docs.spring.io/spring/reference/6.2/data-access/transaction/declarative/annotations.html`.
- Проверка восстановления копии: `https://docs.aws.amazon.com/wellarchitected/latest/framework/rel09-bp04.html` подтверждает тот же тезис.
- Для лекции MIT доступна карточка `https://ocw.mit.edu/courses/1-203j-logistical-and-transportation-planning-methods-fall-2006/resources/lec5/`. Для текста Пэта Хелланда, помимо журнальной версии ACM, доступен оригинал CIDR: `https://15799.courses.cs.cmu.edu/fall2013/static/papers/cidr07p15.pdf`.

## После переработки Tech Lead

**Срез после сохранения правок, 3 декабря 2026 года.** Показатели первого прохода выше оставлены как исторические.

- **Локальные цели:** 183 Markdown-файла, включая этот отчёт; 2036 ссылок на файлы и якоря. Не найдено отсутствующих путей, расхождений регистра или отсутствующих Markdown-якорей.
- **Внешние цели:** 1054 вхождения, 766 уникальных URL с фрагментами. Среди них 49 адресов, которых не было в предыдущем срезе. Открылись 44; остальные 5 исходных адресов не удалось прочитать напрямую. Это выборочная проверка *новых* целей, не повторная проверка всех внешних страниц или всех внешних якорей.
- **Уточнение по пяти адресам.** Проект jcstress подтверждён репозиторием OpenJDK, JEP 439 указан в документации JDK 21, запись Эми Эдмондсон найдена в каталоге Harvard, а содержание разделов Spring TestContext и propagation найдено в документации Spring Framework 6.2. Ошибка прямого открытия не доказывает, что ссылка ведёт на 404:
  - `https://openjdk.org/projects/code-tools/jcstress/`
  - `https://openjdk.org/jeps/439`
  - `https://dash.harvard.edu/entities/publication/13a7b031-0fdd-45ec-a7e0-2b80e2bc679f`
  - `https://docs.spring.io/spring/reference/6.2/testing/testcontext-framework/tx.html`
  - `https://docs.spring.io/spring/reference/6.2/data-access/transaction/declarative/tx-propagation.html`
- Наборы ссылок GitLab и Proselyte не изменились относительно первого прохода. Результат проверки закреплённого коммита сохраняется; страницу входа Proselyte не считаем проверкой уроков.

## Повторный проход: Redis, наблюдаемость и Kafka

- Переписаны основные тексты трёх глав. В наблюдаемости сохранено приложение с примерами проверки PromQL, в Kafka сохранено приложение с кодом отдельной лабораторной.
- Обход 183 Markdown-файлов: 86 затронутых локальных ссылок на эти главы и из них, включая переходы по заголовкам, проверены; ошибок нет. Это проверка обычных Markdown-ссылок в изменённой области, не новый полный аудит внешних ссылок.
- Два класса учебных тестов Kafka на JDK 17: 4 теста, 0 сбоев. Redis и стенд наблюдаемости повторно не запускались: Docker Engine недоступен.
- Переработка остальных глав не закрыта: в очереди на углублённый проход Spring/JPA, SQL/PostgreSQL, Kubernetes/CI/CD, TLS/OAuth, RabbitMQ/BPMN и алгоритмы. Это рабочий список разделов, а не утверждение, что в них не было предыдущих изменений.

## Повторный проход: Spring/JPA, SQL и PostgreSQL

- Ядро Spring Framework и JPA переписаны вокруг точек proxy, flush/commit, границ повторов и планов чтения; код прежней лаборатории Spring сохранён. SQL и PostgreSQL: добавлены производственные проверки планов, выкладки индекса, диагностики пула/блокировок и покрытия backfill.
- Новый [практикум миграции суммы возврата](labs/refund-schema-rollout.md) и четыре автотеста охватывают устаревшее чтение из заполненной колонки, атомарность двойной записи с outbox и конец окна отката. Запуск на Spring JDBC и H2; это не проверка MVCC или DDL PostgreSQL.
- Офлайн-прогон Maven на JDK 17: 74 теста в отчёте, **44 прошли, 30 пропущены**, ошибок нет. Пропущены стенды, которым нужны внешние сервисы. Нативный PostgreSQL и Docker Engine недоступны; блокировки PostgreSQL и создание индексов на живом стенде в этом проходе не запускались.

## Итоговая приёмка маршрута Java Tech Lead

**3 декабря 2026 года.** Этот раздел отражает завершённые итерации. Списки выше показывают промежуточные состояния и не являются очередью на сегодня.

### Что готово по всему оглавлению

Проверен охват всех 12 рубрик и трёх маршрутных файлов в `docs/theory` (всего 120 Markdown-файлов, включая оглавления, архив и образец Proselyte). Образец оставлен как отдельный курс; в нём уточнялись ссылки, а не переписывались лекции. Основная теория заканчивается вопросом, практической проверкой или ссылкой на неё; справочные приложения и карты кода сохранены там, где они нужны для практики. [План по неделям](theory/preparation-scenario.md) прошёл контроль часов: 12 строк по 20 часов, 160 часов основы и 80 часов углубления.

| Блок | Что теперь можно проверить |
| --- | --- |
| Java и алгоритмы | Границы потоков и памяти, тест нехватки ресурсов, ручная трассировка дерева и пять новых тестов обходов, глубины и BST |
| Spring/JPA, SQL и PostgreSQL | Что переживёт исключение и commit; очередь Hikari, блокировка и план; совместимость схемы на двух версиях и граница отката |
| Данные и кеши | Старая цена после инвалидации, безопасный индекс MongoDB, полнота проекции, конкурирующая публикация снимка Data Lake |
| Messaging и процессы | Порядок и offset Kafka, смена типа очереди RabbitMQ, неизвестный результат внешнего вызова, Camunda 7 → 8 и миграция живого процесса |
| Архитектура | Бюджет мощности с surge/потерей зоны, перенос шарда и право записи, сессии чата, гонка авторизации/отзыва, резервы, дедупликация уведомлений и видимость коротких ссылок после создания |
| Эксплуатация и безопасность | От образа до rollout, различие readiness и liveness, ротация ключей и границы доверия, наблюдаемый пользовательский исход |
| Инженерная работа и руководство людьми | Контроль Git/терминала и приёмка изменения, 14 вопросов с учебными ответами, делегирование, обратная связь, инцидент и 30-минутная репетиция |

### Что проверено

- **JDK 17 и JDK 21:** полный офлайн-прогон одинаков на обеих версиях: **49 прошли, 30 пропущены**, ошибок нет. Включены 4 новых теста миграции и 5 тестов алгоритмов.
- **Стенды:** все 6 Compose-конфигураций разобраны командой `docker compose config --quiet`. Docker Engine не был доступен, к Kubernetes-кластеру не подключались. Это не подтверждает запуск настоящего PostgreSQL, брокеров, TLS-стенда или живой rollout. Где практикум намеренно показывает ошибку учебного кода, отрицательные примеры оставлены и помечены отдельно от зелёного Maven-прогона.
- **Внутренние ссылки:** в 184 Markdown-файлах проверено 1 877 переходов по файлам и заголовкам, включая регистр путей. Ошибок не найдено.
- **Публичные ссылки:** контрольный GET по 633 уникальным страницам без фрагментов, без закрытых GitLab, Proselyte и localhost. С первого запроса 626 вернули HTTP 200 (включая допустимые редиректы), пять вернули 403, один 429 и один не успел ответить. Три цели открылись при отдельной проверке, четыре заменены на доступные первоисточники. Отдельно перед этим прогоном исправлены 22 вхождения ссылок Spring на 14 подтверждённых страниц документации: сайт для ветки 6.2 возвращал 404, ссылки ведут на исходные статьи Spring Framework `v6.2.3` с сохранением нужного раздела. HTTP-проверка не подтверждает все внешние HTML-якоря и содержимое закрытых страниц.
- **Закрытые источники:** 140 ссылок GitLab сверены с закреплённым учебным коммитом; доступ к сайту по аккаунту не проверялся. Первый проверенный урок Proselyte перенаправляет на вход; проверка материала закрытых уроков не заявляется.
- **Git:** `git diff --check` прошёл. Подготовленные изменения в индексе не трогались; коммитов и push не было.
