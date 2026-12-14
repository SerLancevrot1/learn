# Java-бэкенд: теория, практика и собеседования

Это учебный проект по Java-бэкенду. Здесь можно разобраться в механизмах от коллекций и транзакций до очередей и эксплуатации, проверить их в лабораторных и потренироваться объяснять решения на собеседовании.

| Что хочешь сделать | Куда идти |
| --- | --- |
| Спланировать подготовку к Java Tech Lead | [План на 8–12 недель](docs/theory/study-guide/java-tech-lead-plan.md) |
| Подготовиться к вопросам о команде | [Конспекты по руководству людьми](docs/theory/people-leadership/README.md) · [15 вопросов для интервью](docs/interview/people-leadership/README.md) |
| Пройти пробное интервью по инциденту | [45 минут, разбор и шкала](docs/interview/data/refund-incident.md) · [Сверка возвратов без Docker](docs/labs/payments/refund-reconciliation.md) |
| Проверить себя на практике | [Ситуационные задачи по всем направлениям](docs/interview/scenarios/README.md) |
| Увидеть оставшиеся пробелы в теории | [Что уже закрыто и что углублять дальше](docs/theory/study-guide/coverage-and-gaps.md) |
| Углубить любой раздел | [Маршрут по всем 12 разделам: время и критерии готовности](docs/theory/study-guide/advanced-study-guide.md) |
| Разобрать тему | [Конспекты по разделам](docs/theory/README.md) |
| Найти конспект книги | [Книжные конспекты](books/README.md) |
| Выбрать задачу для system design | [Кейсы проектирования](docs/theory/architecture/cases/README.md) · [Ход интервью на 45 минут](docs/interview/architecture/system-design-practice.md) |
| Выбрать микросервисный паттерн и проверить отказ | [Каталог паттернов](docs/theory/architecture/patterns/README.md) · [Практикум без Docker](docs/labs/resilience/README.md) |
| Научиться пользоваться Git и понимать кнопки IDEA | [Теория](docs/theory/engineering/git/README.md) · [Лабораторные](docs/labs/git/README.md) · [30 вопросов с ответами](docs/interview/git/README.md) |
| Подключить технологию в Java-проект | Гайды для начинающих по [MongoDB](docs/theory/data/mongodb/README.md#гайд-для-начинающих), [Data Lake](docs/theory/data/data-lake/README.md#гайд-для-начинающих), [Redis](docs/theory/data/redis/README.md#гайд-для-начинающих) и [Camunda](docs/theory/workflows/camunda/README.md#гайд-для-начинающих) |
| Посмотреть, как сервисы общаются по gRPC | [Теория и вопросы](docs/theory/architecture/grpc/README.md) · [Два Java-сервиса без Docker](docs/labs/grpc/README.md) |
| Запустить пример или стенд | [Лабораторные и практикумы](docs/labs/README.md) |
| Порешать задачи на Java | [Коллекции](src/main/java/ru/learn/collections/README.md) · [Stream API](src/main/java/ru/learn/stream/api/README.md) · [CompletableFuture](src/main/java/ru/learn/cuncurrent/async/README.md) · [Дженерики](src/main/java/ru/learn/generic/README.md) · [Многопоточность](src/main/java/ru/learn/cuncurrent/README.md) |
| Разобрать реактивный сервис на уровне Tech Lead | [Границы WebFlux: пул, отмена, backpressure](docs/theory/spring/reactor/README.md) · [Самостоятельный практикум Reactor](reactor-demo/README.md) |
| Пройти пробное интервью Tech Lead | [Четыре сессии по 45 минут и бланк оценки](docs/interview/mock/README.md) |
| Подготовиться к интервью | [Тренажёр и 800 вопросов](INTERVIEW.md) · [Вопросы и задачи по темам](docs/interview/README.md) |
| Подготовиться к повторному интервью на Java Tech Lead | [20 занятий на четыре недели · 40 часов](docs/interview/tech-lead/README.md#расписание-на-четыре-недели) |

**Для первого запуска хватит JDK 17.** Начни с [миграции возврата](docs/labs/payments/refund-schema-rollout.md) или [проверок деревьев](docs/theory/algorithms/practice/README.md#как-запустить-тесты-деревьев). Docker с Compose нужен для практики с настоящими внешними сервисами. Команды примеров приведены для PowerShell. [Общий запуск лабораторных](LABS.md#запуск).

[Итоговая проверка проекта, ссылок и стендов](docs/audit/README.md#итоговая-приёмка-маршрута-java-tech-lead).
