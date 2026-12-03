# DevOps: контейнеры и Kubernetes

[Эксплуатация](README.md)

## На интервью

**Readiness** управляет доступом трафика, **liveness** — перезапуском, **startup** даёт приложению время запуститься.

**Практика.** В [Compose](../../../compose.yaml) найди адрес Kafka для клиента и параметры одноброкерного стенда. Сопоставь их с [репликацией и ISR](../messaging/kafka.md#42-acks-isr-и-mininsyncreplicas).

> Конспект-тренажёр для подготовки к собеседованиям.
> Параметры JVM в контейнере проверены на **OpenJDK 25** (cgroup v2). Манифесты Kubernetes проверены на корректность YAML. Docker и кластера в среде проверки не было: Dockerfile и команды `kubectl` приведены по документации и не запускались. Факты о версиях Kubernetes — по официальной документации, ссылки внутри.

## Как пользоваться файлом

Каждая тема устроена одинаково:

1. **Короткий ответ** — то, что нужно сказать устно за 30–60 секунд.
2. **Подробности** — под спойлером `<details>`: механизм, ограничения, примеры.
3. **Уточняющие вопросы** — то, что интервьюер спросит следом.
4. **Практика** — команды, манифест или сценарий отладки.

Отмечайте уверенность прямо в файле:

- `[ ]` — не знаю;
- `[~]` — отвечаю с подсказкой;
- `[x]` — объясняю сам, с примером.

Повторяйте прежде всего то, что отмечено `[ ]` и `[~]`.

---

## Содержание

0. [Быстрое повторение](#0-быстрое-повторение)
1. [Контейнеры и образы](#1-контейнеры-и-образы)
2. [Dockerfile](#2-dockerfile)
3. [Docker на практике](#3-docker-на-практике)
4. [Архитектура Kubernetes](#4-архитектура-kubernetes)
5. [Объекты Kubernetes](#5-объекты-kubernetes)
6. [Сеть: Service, Ingress, Gateway API](#6-сеть-service-ingress-gateway-api)
7. [Пробы и жизненный цикл пода](#7-пробы-и-жизненный-цикл-пода)
8. [Ресурсы, QoS и автомасштабирование](#8-ресурсы-qos-и-автомасштабирование)
9. [JVM в контейнере](#9-jvm-в-контейнере)
10. [Конфигурация и секреты](#10-конфигурация-и-секреты)
11. [Выкатка и CI/CD](#11-выкатка-и-cicd)
12. [Отладка: что сломалось](#12-отладка-что-сломалось)
13. [Пробное собеседование](#13-пробное-собеседование)
14. [Источники](#14-источники)
- [Приложение: полный манифест сервиса](#приложение-полный-манифест-сервиса)

---

## 0. Быстрое повторение

Ответьте вслух, не открывая разделы. Ответы — по ссылкам.

| Уверенность | Вопрос | Раздел |
|---|---|---|
| `[ ]` | Чем контейнер отличается от виртуальной машины? | [1](#1-контейнеры-и-образы) |
| `[ ]` | Что такое слой образа и почему важен порядок инструкций? | [2.2](#22-слои-и-кеш-сборки) |
| `[ ]` | `CMD` и `ENTRYPOINT` — в чём разница? | [2.1](#21-основные-инструкции) |
| `[ ]` | Чем `EXPOSE` отличается от `-p`? | [2.1](#21-основные-инструкции) |
| `[ ]` | Зачем multi-stage сборка? | [2.3](#23-образ-для-spring-boot) |
| `[ ]` | Почему процесс в контейнере не получает SIGTERM? | [3.2](#32-pid-1-и-сигналы) |
| `[ ]` | Из чего состоит control plane? | [4](#4-архитектура-kubernetes) |
| `[ ]` | Deployment, StatefulSet, DaemonSet — когда что? | [5](#5-объекты-kubernetes) |
| `[ ]` | Типы Service. Что такое headless Service? | [6.1](#61-service) |
| `[ ]` | Что случилось с ingress-nginx и что такое Gateway API? | [6.2](#62-ingress-и-gateway-api) |
| `[ ]` | Readiness, liveness, startup — в чём разница? | [7.1](#71-пробы) |
| `[ ]` | Как под корректно завершается? Зачем preStop? | [7.2](#72-завершение-пода) |
| `[ ]` | Requests и limits: что будет при превышении CPU и памяти? | [8.1](#81-requests-и-limits) |
| `[ ]` | Классы QoS? | [8.2](#82-классы-qos) |
| `[ ]` | Можно ли изменить ресурсы пода без пересоздания? | [8.4](#84-изменение-ресурсов-без-пересоздания) |
| `[ ]` | Сколько heap получит JVM в контейнере по умолчанию? | [9](#9-jvm-в-контейнере) |
| `[ ]` | Почему Secret — это не шифрование? | [10](#10-конфигурация-и-секреты) |
| `[ ]` | Под в `CrashLoopBackOff` — порядок действий? | [12](#12-отладка-что-сломалось) |

---

## 1. Контейнеры и образы

Checkout работает у разработчика, но после пересоздания контейнера исчезают результаты, которые он записывал в локальный каталог. *Что здесь было частью выпуска, а что частью живого процесса?* **Образ** состоит из слоёв файловой системы и метаданных запуска. **Контейнер** — конкретный процесс с поверхностью для записи, ресурсами и сетью. Пересоздание возвращает содержимое образа, а не изменённый файловый слой старого контейнера.

| Граница | Механизм | Что проверить |
| --- | --- | --- |
| Отдельная видимость процессов, сети и mounts | Linux namespaces; ядро используется совместно | PID, адрес/порт и на какой файловой системе лежат данные |
| Ограничение ресурса | cgroups | CPU throttling, потребление памяти, причина завершения |
| Упаковка версии | OCI-образ, его digest, конфигурация запуска | Какой именно образ дошёл до kubelet и что он должен запустить |
| Состояние после пересоздания | Внешнее хранилище или явно подключённый volume | Результат переживает замену экземпляра; volume сам по себе не бэкап |

У виртуальной машины своё гостевое ядро; контейнер разделяет ядро хоста. Kubernetes не обязан использовать Docker как runtime: kubelet работает через CRI, обычно с containerd или CRI-O. По рабочему сценарию установи, что относится к образу, внешней конфигурации и данным, прежде чем увеличивать число экземпляров. [Docker: что такое контейнер](https://docs.docker.com/get-started/docker-concepts/the-basics/what-is-a-container/) · [Kubernetes: container runtimes](https://kubernetes.io/docs/setup/production-environment/container-runtimes/).

---

## 2. Dockerfile

### 2.1. Основные инструкции

| Инструкция | Что делает |
|---|---|
| `FROM` | Базовый образ (не обязательно образ ОС: бывают `scratch`, distroless) |
| `WORKDIR` | Рабочий каталог для следующих инструкций |
| `COPY` / `ADD` | Копировать файлы в образ. `ADD` умеет распаковывать архивы и скачивать URL — обычно лучше `COPY` |
| `RUN` | Выполняется **при сборке**, создаёт слой |
| `ENV` | Переменная окружения в образе и контейнере |
| `ARG` | Переменная только для сборки (не попадает в окружение контейнера, но видна в истории образа) |
| `EXPOSE` | Документирует порт. Сам по себе **не публикует** его на хосте |
| `USER` | Пользователь для следующих инструкций и запуска |
| `HEALTHCHECK` | Проверка здоровья для Docker (Kubernetes её игнорирует, там свои пробы) |
| `ENTRYPOINT` | Основной исполняемый файл |
| `CMD` | Аргументы по умолчанию (или команда, если нет `ENTRYPOINT`) |

`[ ]` **CMD и ENTRYPOINT:** `ENTRYPOINT ["java", "-jar", "app.jar"]` + `CMD ["--server.port=8080"]` — при `docker run image --debug` заменится только `CMD`. Если указан только `CMD`, его целиком заменяют аргументы `docker run`.

**Exec-форма и shell-форма:** `CMD ["java", "-jar", "app.jar"]` (exec) запускает java как PID 1. `CMD java -jar app.jar` (shell) запускает `/bin/sh -c ...`, и PID 1 — оболочка, которая не передаёт сигналы приложению. См. [3.2](#32-pid-1-и-сигналы).

`[ ]` **EXPOSE и -p:** `EXPOSE` — метаданные образа. `docker run -p 8080:80` публикует порт 80 контейнера на порту 8080 хоста. Без `-p` порт не доступен через интерфейс хоста.

### 2.2. Слои и кеш сборки

`[ ]` **Короткий ответ:** каждая инструкция `RUN`, `COPY`, `ADD` создаёт слой. При пересборке Docker переиспользует слои из кеша до первой изменившейся инструкции; всё после неё пересобирается. Поэтому редко меняющееся (зависимости) копируют раньше часто меняющегося (исходный код).

```dockerfile
# Плохо: любое изменение кода сбрасывает кеш зависимостей
COPY . .
RUN ./mvnw package

# Хорошо: зависимости кешируются, пока не изменился pom.xml
COPY pom.xml .
RUN ./mvnw dependency:go-offline
COPY src ./src
RUN ./mvnw package -DskipTests
```

Удаление файла в следующем слое не уменьшает образ и **не убирает секрет**: он остаётся в предыдущем слое и извлекается через `docker history` или распаковку образа. Секреты на этапе сборки передают через `RUN --mount=type=secret`.

### 2.3. Образ для Spring Boot

`[ ]` **Короткий ответ:** multi-stage сборка: в первой стадии — JDK и Maven для компиляции, в финальной — только JRE и результат. Образ меньше, в нём нет компилятора и исходников, меньше поверхность атаки. Плюс: не-root пользователь, фиксированная версия базового образа, exec-форма запуска.

```dockerfile
# Стадия сборки
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline
COPY src ./src
RUN ./mvnw -q package -DskipTests \
 && java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination /extracted

# Финальная стадия
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 10001 app
# Слои от редко к часто меняющимся: зависимости, загрузчик, snapshot-зависимости, код
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
```

<details>
<summary>Чек-лист образа для продакшена</summary>

- Минимальная база (JRE вместо JDK, distroless), фиксированный тег или digest вместо `latest`.
- Не-root пользователь (`USER`), в Kubernetes дополнительно `runAsNonRoot: true`.
- Секреты не в образе и не в `ENV`/`ARG`.
- `.dockerignore`: исключить `.git`, `target`, локальные конфиги.
- Сканирование уязвимостей (Trivy, Grype) в CI.
- Exec-форма `ENTRYPOINT`, корректная обработка SIGTERM.
- Альтернативы Dockerfile для Java: Jib, Cloud Native Buildpacks (`./mvnw spring-boot:build-image`).

</details>

---

## 3. Docker на практике

### 3.1. Основные команды

```bash
docker build -t orders:1.4.2 .                     # собрать образ
docker run --rm -d --name orders -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=dev --memory=1g orders:1.4.2
docker ps                                          # запущенные контейнеры
docker logs -f orders                              # логи (stdout/stderr)
docker exec -it orders sh                          # оболочка внутри (если она есть в образе)
docker inspect orders                              # конфигурация, сеть, тома
docker stats                                       # потребление CPU и памяти
docker history orders:1.4.2                        # слои образа
docker compose up -d                               # поднять сервисы из compose.yaml
```

**Docker Compose** — описание нескольких сервисов (приложение, БД, Redis) в одном файле для локальной разработки и простых окружений. Сервисы видят друг друга по имени в общей сети. `depends_on` с `condition: service_healthy` ждёт проверки здоровья зависимости, а не просто её запуска.

### 3.2. PID 1 и сигналы

После `docker stop` один экземпляр checkout успел завершить длинный запрос, другой исчез ровно на дедлайне. *Процесс Java вообще получил сигнал?* Stop адресован основному процессу контейнера; обычно сначала идёт SIGTERM или настроенный `STOPSIGNAL`, затем SIGKILL по истечении времени. Docker для Linux по умолчанию использует 10 с, если не переопределено; Kubernetes даёт общий срок Pod, обычно 30 с. Это не тайм-аут одного HTTP-запроса. [Docker: container stop](https://docs.docker.com/reference/cli/docker/container/stop/) · [Жизненный цикл Pod](https://kubernetes.io/docs/concepts/workloads/pods/pod-lifecycle/).

JSON exec-форма `ENTRYPOINT ["java", "-jar", "app.jar"]` запускает Java без промежуточного shell. Если нужен скрипт, у последнего шага используй `exec java …`; просто `java …` оставит shell основным процессом и может не передать сигнал. Init-процесс (`--init`, tini) помогает переправлять сигналы и убирать завершившихся детей, не отменяя проверку реального пути остановки.

**Ворота CI:** запусти образ с тестовым длинным запросом, инициируй штатную остановку, сравни отметки начала/конца и итог операции. Критерий — сигнал дошёл, новые запросы отклоняются согласно контракту, начатый завершился или безопасно переисполняется, принудительного kill нет. Если образ не запускается в текущей среде, статически проверь `ENTRYPOINT` и сроки; не выдавай это за проверку завершения.

---

## 4. Архитектура Kubernetes

После `kubectl apply` checkout не обновился. *Как перестать искать неисправность во всём кластере сразу?* Найди первую незавершившуюся причинную связь. **Control plane** согласует желаемое состояние; приложение в контейнере и data plane обслуживают запросы отдельно.

| Шаг и компонент | Признак пройденного шага | Какой сбой ищем, если нет |
| --- | --- | --- |
| API server → etcd | Deployment/его новая генерация приняты; запрос прошёл аутентификацию, авторизацию, admission и валидацию | Права, admission, доступность API server/etcd |
| Deployment controller → ReplicaSet → Pod | Созданы объекты нужной ревизии | Ошибка шаблона, квота, статус контроллера |
| Scheduler → узел | У Pod задан `nodeName`, событие `Scheduled` | `FailedScheduling`: requests, quota, affinity, taints, PVC |
| kubelet → CRI → процесс | Образ запущен через containerd/CRI-O, пробы исполняются | Image pull, runtime, конфигурация, завершение процесса |
| Service/EndpointSlice → data plane | У подходящего по selector endpoint состояние ready; сетевой путь проверен | Соответствие портов, сети CNI, kube-proxy или эквивалента, ingress/TLS |

`cloud-controller-manager` связан с облачными ресурсами (например, балансировщиком), когда архитектура кластера его использует. CNI обеспечивает сеть Pod и может реализовывать NetworkPolicy. **etcd хранит состояние API, не данные приложения.** Отказ его большинства может остановить обновления и восстановительные действия, хотя часть уже установленных data-plane маршрутов продолжает работать. Не утверждай, что UI `Running` подтвердил доступность checkout; завершай проверкой по клиентскому пути. [Компоненты Kubernetes](https://kubernetes.io/docs/concepts/overview/components/) · [EndpointSlices](https://kubernetes.io/docs/concepts/services-networking/endpoint-slices/).

---

## 5. Объекты Kubernetes

`[ ]` **Короткий ответ:** Pod — минимальная единица (один или несколько контейнеров с общей сетью и томами). Поды почти никогда не создают вручную: ими управляют контроллеры — Deployment для stateless-сервисов, StatefulSet для сервисов со стабильной идентичностью, DaemonSet — по поду на узел, Job/CronJob — для разовых и периодических задач.

| Объект | Назначение |
|---|---|
| **Namespace** | Логическая область: имена, квоты, права. Не сетевая изоляция сама по себе |
| **Pod** | Контейнеры с общим сетевым пространством (`localhost`) и томами |
| **ReplicaSet** | Поддерживает заданное число подов. Обычно создаётся Deployment-ом |
| **Deployment** | Stateless-приложение: число реплик, rolling update, откат |
| **StatefulSet** | Стабильные имена (`db-0`, `db-1`), упорядоченный запуск, свой PVC на под. Сам не делает данные отказоустойчивыми — репликацию обеспечивает приложение |
| **DaemonSet** | Под на каждом (или выбранном) узле: сборщики логов и метрик, CNI |
| **Job** | Довести число успешных завершений до заданного |
| **CronJob** | Job по расписанию. Возможны пропуски и повторы — обработчик должен быть идемпотентным; `concurrencyPolicy: Forbid` запрещает параллельные запуски |
| **Service** | Стабильный адрес и DNS-имя для группы подов |
| **Ingress / Gateway API** | HTTP(S)-маршрутизация извне |
| **ConfigMap / Secret** | Конфигурация и секретные данные |
| **PersistentVolumeClaim** | Запрос на постоянное хранилище |
| **ServiceAccount** | Учётная запись для процессов в подах (доступ к API, облачные роли) |
| **HorizontalPodAutoscaler** | Число реплик по метрикам |
| **PodDisruptionBudget** | Сколько подов можно одновременно выключить при плановых операциях (обновление узлов) |
| **NetworkPolicy** | Правила сетевого доступа между подами. Работает, только если CNI их поддерживает |
| **LimitRange** | Значения ресурсов по умолчанию, минимум и максимум для контейнеров в namespace |
| **ResourceQuota** | Суммарный лимит ресурсов и объектов на namespace |

### 5.1. Нативные sidecar-контейнеры

`[ ]` **Короткий ответ:** sidecar объявляется в `initContainers` с `restartPolicy: Always`. Он стартует до основных контейнеров, работает всё время жизни пода и останавливается **после** основного контейнера. Функция стабильна с Kubernetes 1.33 ([Kubernetes: Sidecar Containers](https://kubernetes.io/docs/concepts/workloads/pods/sidecar-containers/)).

```yaml
spec:
  initContainers:
    - name: log-shipper
      image: example/log-shipper:2.1
      restartPolicy: Always        # это делает init-контейнер sidecar-ом
  containers:
    - name: app
      image: example/app:1.0
```

Раньше sidecar был обычным контейнером, и возникали проблемы: Job не завершался, потому что sidecar продолжал работать; при остановке sidecar-прокси умирал раньше приложения и обрывал запросы. Нативный sidecar решает обе: в Job он не мешает завершению, а при остановке kubelet ждёт полной остановки основного контейнера и только затем завершает sidecar-ы в обратном порядке ([Kubernetes: Sidecar Containers](https://kubernetes.io/docs/concepts/workloads/pods/sidecar-containers/)).

---

## 6. Сеть: Service, Ingress, Gateway API

### 6.1. Service

`[ ]` **Короткий ответ:** поды смертны, их адреса меняются. Service даёт стабильный виртуальный адрес и DNS-имя (`orders.shop.svc.cluster.local`) и распределяет трафик по подам, выбранным по меткам (selector). В балансировку попадают только поды, прошедшие readiness-пробу.

| Тип | Доступен | Когда |
|---|---|---|
| `ClusterIP` (по умолчанию) | Только внутри кластера | Взаимодействие сервисов |
| `NodePort` | `IP-узла:порт` (30000–32767) | Тесты, свои балансировщики |
| `LoadBalancer` | Внешний балансировщик облака | Публичный TCP/UDP-сервис |
| `ExternalName` | DNS CNAME на внешнее имя | Внешняя БД под внутренним именем |
| Headless (`clusterIP: None`) | DNS возвращает адреса подов напрямую | StatefulSet, клиентская балансировка, кластеры БД |

**Уточнение интервьюера:** «gRPC-клиент держит одно соединение с Service — нагрузка ложится на один под. Почему?» — ClusterIP балансирует на уровне TCP-соединений (L4). Одно долгоживущее HTTP/2-соединение = один под. Решения: headless Service и клиентская балансировка, L7-прокси (service mesh), периодическое переподключение.

### 6.2. Ingress и Gateway API

`[ ]` **Короткий ответ:** Ingress описывает HTTP(S)-маршруты (хост, путь → Service), а применяет их Ingress Controller — без контроллера объект ничего не делает. Gateway API — современная замена Ingress: разделяет роли (инфраструктура описывает `Gateway`, команды приложений — `HTTPRoute`), поддерживает разделение трафика по весам, заголовки, gRPC, TCP. Самый популярный контроллер ingress-nginx выведен из поддержки в марте 2026 года.

<details>
<summary>Что именно случилось с ingress-nginx</summary>

Kubernetes SIG Network и Security Response Committee объявили: после марта 2026 года не будет выпусков, исправлений ошибок и уязвимостей; репозитории станут только для чтения. Существующие установки продолжат работать, образы и Helm-чарты останутся доступными. Рекомендация — мигрировать на Gateway API или другой Ingress-контроллер ([Kubernetes Blog](https://kubernetes.io/blog/2025/11/11/ingress-nginx-retirement/)).

Важно не путать: выведен из поддержки **контроллер** ingress-nginx, а не API `Ingress`. Также это не NGINX Ingress Controller от F5/NGINX — это другой продукт.

</details>

<details>
<summary>Маршрут в Gateway API</summary>

```yaml
apiVersion: gateway.networking.k8s.io/v1
kind: HTTPRoute
metadata:
  name: orders
spec:
  parentRefs:
    - name: public-gateway          # Gateway описывает команда платформы
  hostnames: ["shop.example.com"]
  rules:
    - matches:
        - path: { type: PathPrefix, value: /api/orders }
      backendRefs:
        - name: orders
          port: 80
```

Канареечная выкатка — два `backendRefs` с полем `weight` (например, 90 и 10).

</details>

### 6.3. NetworkPolicy

По умолчанию все поды могут общаться со всеми. NetworkPolicy ограничивает входящий и исходящий трафик по меткам подов, namespace и портам. Обычная практика — политика «запретить всё» на namespace и явные разрешения. Без поддержки в CNI (Calico, Cilium) политики молча не действуют.

---

## 7. Пробы и жизненный цикл пода

### 7.1. Пробы

Выпускаем checkout с долгим прогревом. В течение минуты приложение нельзя нагружать, но ещё рано его перезапускать. После запуска возможен хронический deadlock, который устраняется рестартом. *Нужны ли для этого три разных решения?*

| Проба | Кто использует сигнал | Что решаем |
| --- | --- | --- |
| Startup | kubelet | Достаточно времени на инициализацию; до успеха readiness и liveness не выполняются |
| Readiness | kubelet и работа с endpoint | Способен ли экземпляр принять полезный трафик сейчас; провал не перезапускает контейнер |
| Liveness | kubelet | Устранит ли перезапуск устойчивый локальный сбой; провал может закончиться рестартом |

**Не связывай liveness с общей БД.** Недоступная БД не чинится перезапуском всех checkout. Для readiness по общей зависимости реши, существует ли полезный частичный ответ: пометив неготовыми все экземпляры, полностью снимешь обычный маршрут Service. В Boot 3.4 Actuator предоставляет readiness/liveness при Kubernetes; если management порт отдельный, его жизнь не доказывает, что основной HTTP-port принимает запросы. Проверь при необходимости probes на том же серверном порту. [Kubernetes: probes](https://kubernetes.io/docs/concepts/workloads/pods/probes/) · [Spring Boot 3.4: health groups](https://docs.spring.io/spring-boot/3.4/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes).

### 7.2. Завершение пода

При удалении Pod начинается grace period и параллельно меняется состояние EndpointSlice. `preStop` входит в общий бюджет. Он исполняется перед stop signal, если настроен; изменения маршрута и удаление Pod не образуют атомарный переход. Старый keep-alive или кэш балансировщика могут ещё доставить работу в завершающийся экземпляр. После срока незавершившиеся процессы принудительно остановятся.

*Что произойдёт с принятой оплатой между снятием readiness и SIGKILL?* Разложи время на распространение endpoint, `preStop`, завершение HTTP и фонового consumer, закрытие соединений и запас. Spring Boot 3.4 по умолчанию выполняет graceful shutdown встроенного web server, но фаза имеет собственный `spring.lifecycle.timeout-per-shutdown-phase`; прикладная очередь и подтверждение Kafka требуют отдельного поведения. **Доказательство — подтверждённая операция либо безопасный повтор, а не отсутствие ошибки в журнале.** [Spring Boot 3.4: graceful shutdown](https://docs.spring.io/spring-boot/3.4/reference/web/graceful-shutdown.html) · [Kubernetes: termination](https://kubernetes.io/docs/concepts/workloads/pods/pod-termination/).

Для практики сверь [события и EndpointSlice при плохой readiness](../../labs/kubernetes-rollout.md); упражнение проверяет продвижение/откат, не измеряет время drain реального балансировщика. Для проверки shutdown нужен отдельный длинный запрос и фактический маршрутизатор; план есть в [разборе раскатки](kubernetes-rollouts.md#что-происходит-с-существующими-соединениями).

---

## 8. Ресурсы, QoS и автомасштабирование

### 8.1. Requests и limits

Новый checkout завис Pending, хотя узлы показывают мало CPU. Scheduler сравнивает **requests** с allocatable и уже обещанными запросами. Мгновенно свободный CPU не позволяет ему игнорировать занятый бюджет размещения. После запуска request влияет на распределение CPU в конкуренции и на часть решений по памяти, а limit задаёт применяемый механизм ограничения.

| Ресурс | Что не перепутать | Проверка |
| --- | --- | --- |
| CPU (`500m` = 0,5 ядра) | Request участвует в размещении и относительной доле CPU; limit ограничивает использование, при исчерпании возможен throttling | Events scheduler, CPU usage, throttling и p99 на сопоставимом входе |
| Память (`768Mi`) | Request учитывается при размещении; limit применяется реактивно, потребление сверх него может закончиться остановкой процесса | Причина завершения, cgroup, heap и native memory; равенство request и limit не защищает от OOM |

### 8.2. Классы QoS

Для обычной конфигурации на уровне контейнеров: **Guaranteed** — CPU/memory request и limit заданы и равны в каждом контейнере; **BestEffort** — ни одного запроса/лимита CPU/memory; **Burstable** — остальное. Если в версии кластера используются Pod-level resources, проверь условия класса отдельно. При pressure kubelet не ранжирует Pod просто по строке QoS: учитывает, вышло ли потребление за request, Priority и объём использования относительно request. `OOMKilled` внутри лимита контейнера и эвикт из-за pressure узла — разные гипотезы; различай контейнерные и node events. [Requests и limits](https://kubernetes.io/docs/concepts/configuration/manage-resources-containers/) · [Node-pressure eviction](https://kubernetes.io/docs/concepts/scheduling-eviction/node-pressure-eviction/) · [QoS](https://kubernetes.io/docs/concepts/workloads/pods/pod-qos/).

### 8.3. Автомасштабирование

- **HPA** меняет число реплик по метрикам (CPU, память, пользовательские). Utilization считается **от requests**, поэтому без requests HPA по CPU не работает. Масштабирование не мгновенное (сбор метрик, запуск подов, прогрев JVM) — не заменяет ограничение входящей нагрузки.
- **VPA** рекомендует или меняет requests и limits.
- **Cluster Autoscaler / Karpenter** добавляет узлы, когда поды не помещаются.
- **KEDA** — масштабирование по внешним событиям (длина очереди, лаг Kafka), в том числе до нуля.

### 8.4. Изменение ресурсов без пересоздания

`[ ]` **Короткий ответ:** с Kubernetes 1.35 изменение CPU и памяти работающего пода «на месте» (In-Place Pod Resize) — стабильная функция. Запрос делается через подресурс `resize`, часто без перезапуска контейнера ([Kubernetes Blog](https://kubernetes.io/blog/2025/12/19/kubernetes-v1-35-in-place-pod-resize-ga/)).

Ограничения по документации: менять можно только CPU и память; уменьшение лимита памяти допускается, только если текущее потребление ниже нового лимита (проверка без гарантии); не работает со swap и статическими менеджерами CPU и памяти. Для Java важно: JVM не умеет менять память без перезапуска — heap задаётся при старте ([Kubernetes Blog](https://kubernetes.io/blog/2025/12/19/kubernetes-v1-35-in-place-pod-resize-ga/)).

---

## 9. JVM в контейнере

При лимите 1 ГиБ checkout был убит контейнером, хотя heap оставался далеко от `-Xmx`. *Какой бюджет исчерпался?* Операционная система учитывает не только heap. Приложение тратит память на стеки, metaspace, JIT, direct buffers и native libraries; категория cgroup включает также память вне учёта NMT. Зафиксируй лимит, фактическое потребление после прогрева и во время пика, запас и профиль native. Не копируй универсальный процент heap для всех сервисов.

Для конкретного JDK проверь `java -XshowSettings:system -version`, `PrintFlagsFinal`, параметры запуска и видимую CPU/memory в той же среде. При расчёте памяти различай явный `-Xmx` и эргономику, `MaxRAMPercentage` и правила для малых объёмов. [Java launcher: параметры VM](https://docs.oracle.com/en/java/javase/21/docs/specs/man/java.html). При изменении cgroup не предполагай, что JVM пересчитала все значения, заданные при старте.

<details>
<summary>Результат запуска на OpenJDK 25</summary>

```text
$ java -XX:+PrintFlagsFinal -version | grep -E 'MaxRAMPercentage|InitialRAMPercentage|UseContainerSupport'
   double InitialRAMPercentage = 1.562500
   double MaxRAMPercentage     = 25.000000
   bool   UseContainerSupport  = true

$ java -XshowSettings:system -version
Operating System Metrics:
    Provider: cgroupv2
    Effective CPU Count: 2
    Memory Limit: 7.65G
```

При лимите 1 ГиБ и настройках по умолчанию heap будет около 256 МиБ.

</details>

| Симптом | Причина | Что делать |
|---|---|---|
| `OOMKilled`, но в логах нет `OutOfMemoryError` | Процесс остановлен снаружи; heap мог участвовать, но не исчерпывает бюджет | Сверить events/cgroup, heap и NMT (`-XX:NativeMemoryTracking=summary`, `jcmd VM.native_memory`); учитывать, что NMT отслеживает не все выделения |
| `java.lang.OutOfMemoryError: Java heap space` | Heap мал или утечка | Увеличить heap или искать утечку (heap dump) |
| Высокий p99 при низком среднем CPU | Троттлинг по CPU limit | Метрика `container_cpu_cfs_throttled_periods_total`, поднять или убрать CPU limit |
| Медленный старт | JIT-прогрев, мало CPU при старте | Startup-проба, AppCDS/AOT-кеш, больше CPU request |

Доступное процессу число CPU влияет на значения по умолчанию для пулов и GC. Проверь фактический JDK, cgroup, `Runtime.availableProcessors()` и выбранный сборщик по настройкам/логам. Одного значения CPU limit недостаточно, чтобы во всех конфигурациях предсказать выбор GC.

---

## 10. Конфигурация и секреты

Checkout поменял пароль БД, ConfigMap и Secret уже видны в API, но новые подключения продолжают использовать прежнюю конфигурацию. *Как пройти от ресурса Kubernetes до реального соединения?* Kubernetes, приложение и пул имеют отдельные состояния. Проверяй значение по версии/идентификатору и свежему соединению, не выводя пароль в лог или командный вывод.

| Как подано значение | Когда потребитель увидит изменение | Ворота перехода |
| --- | --- | --- |
| `env` / `envFrom` | Новые контейнеры при запуске | У нужной ревизии обновилась конфигурация, старые экземпляры выведены безопасно |
| Обычный проецируемый volume | Файл обновится с задержкой | Процесс действительно перечитал файл; открытые соединения не маскируют проблему |
| Монтирование через `subPath` | Автоматическое обновление не приходит | Нужен rollout или иной механизм |
| Версионированный immutable объект | После перевода шаблона на новую ссылку | Версию можно сопоставить с rollout и безопасным откатом |

**ConfigMap не содержит секреты; Kubernetes Secret — контейнер данных, а не шифрование.** Base64 кодирует байты, не скрывает их. Шифруй Secret в etcd по политике и сузь RBAC, включая `list/watch` и возможность создавать workload в namespace. Только нужный контейнер должен получать материал; не храни значения в CI-логах, Git, output манифеста или образе. При ротации сначала проверь совместимость credentials и свежие соединения, затем выведи старый секрет, если не нужно немедленное закрытие из-за компрометации. [Kubernetes Secrets](https://kubernetes.io/docs/concepts/configuration/secret/) · [Шифрование данных API](https://kubernetes.io/docs/tasks/administer-cluster/encrypt-data/).

---

## 11. Выкатка и CI/CD

Pipeline checkout успешен. *Можно ли сказать, что выпущенный образ соответствует проверенному и пользователи получают результат?* Build, формальная пригодность, изменение в кластере и бизнес-исход подтверждаются разными доказательствами.

| Этап | Что проверить до продвижения |
| --- | --- |
| CI сборка | Известный source revision, тесты, воспроизводимые зависимости; собранный образ идентифицирован digest |
| Проверка артефакта | Процедура оценки зависимостей/образа и исключений, smoke именно этого образа, проверка карты конфигурации |
| Доставка | Тот же digest в целевом manifest; выбранные probes/ресурсы валидны; видны история и состояние reconciliation |
| Допуск трафика | Согласованные условия по версии, доле ошибок, p99 и подтверждённым завершениям; сравнимая выборка |
| Закрытие выпуска | Подтверждена сверка данных, осталось окно безопасного отката, задокументирован владелец решения |

В GitOps контроллер сравнивает Git и кластер. Ручной `kubectl rollout undo` может быть отменён следующим reconciliation, если декларация всё ещё указывает на плохую версию. В аварии согласуй обратимое действие и обнови источник desired state; после него проверь живую ревизию и SLO. Не пересобирай образ для продвижения в другое окружение. [Docker: рекомендации по сборке](https://docs.docker.com/build/building/best-practices/) · [Kubernetes: Deployment](https://kubernetes.io/docs/concepts/workloads/controllers/deployment/).

```bash
kubectl rollout status deployment/orders
kubectl rollout history deployment/orders
kubectl rollout undo deployment/orders
kubectl rollout restart deployment/orders
```

Команды предназначены для согласованного тестового окружения; перед действием установи контекст/namespace. `status` относится к раскатке шаблона, не к подтверждению бизнес-операции. `maxUnavailable: 0` ограничивает действия Deployment, но не гарантирует неизменную мощность при отказе узла, прогреве или проблеме зависимостей. Раздел [релиза и HPA](kubernetes-rollouts.md) показывает, как подтвердить ёмкость.

### Выпуск с изменением контрактов и данных

Команда checkout подготовила новый образ и несовместимое поле заказа. Перед продвижением утверждай не «релиз v2», а конкретные **образ, конфигурацию, схему и протокол событий**. В CI собери артефакт один раз для проверок и продвижения, зафиксируй digest: tag может быть передвинут, тогда один и тот же шаблон не гарантирует тот же образ. Укажи способ узнать реальный `imageID`, ревизию и настройки экземпляра при инциденте. [Идентификация образов Kubernetes](https://kubernetes.io/docs/concepts/containers/images/).

| Стратегия | Как пользоваться | Какой рубеж не должна пересекать без проверки |
| --- | --- | --- |
| Rolling | Постепенно меняет экземпляры, не задаёт точную долю запросов | v1 и v2 одновременно читают/пишут совместимые данные, есть запас мощности |
| Blue-green | Вход переводится на вторую среду | Проверь общую БД, единственность владельца worker и возможность вернуться без потери новых данных |
| Canary | Маршрутизатор задаёт ограниченный поток новой версии | Есть репрезентативная выборка по версиям, время созревания операций и правило остановки |

Расширяющую миграцию проведи до новых записей. Измерь backfill и совместимость записей обоих форматов, затем переведи читателей и только позже удали прежний контракт. Проверка отката состоит из трёх действий: переключить вход, вернуть подходящий template и обработать уже принятые команды. Последнее не делает Kubernetes. Для длинного порядка действий запиши runbook: сигнал → владелец → обратимое действие → критерий завершения и сверки. [Расширение схемы и backfill](../data/postgresql/schema-migrations.md) · [Числовой пример rollout/HPA](kubernetes-rollouts.md).

---

## 12. Отладка: что сломалось

`[ ]` **Короткий ответ:** порядок: `kubectl get pods` (статус) → `kubectl describe pod` (события внизу) → `kubectl logs` (и `--previous` для упавшего контейнера) → метрики и `kubectl exec` / `kubectl debug`.

| Статус | Значит | Где смотреть |
|---|---|---|
| `Pending` | Не все контейнеры готовы к запуску; pod может ещё ждать узел или образ | `describe` → Events: ресурсы, taints, PVC, загрузка образа |
| `ImagePullBackOff` / `ErrImagePull` | Kubelet не получил образ | Имя и тег, доступ к реестру, `imagePullSecrets` |
| `CrashLoopBackOff` | Контейнер неоднократно завершался; kubelet откладывает новый перезапуск | `logs --previous`, причина из `lastState.terminated`, события startup/liveness |
| `OOMKilled` | Процесс завершила система из-за памяти; код 137 сам по себе говорит только о `SIGKILL` | Причина завершения, лимит контейнера, память узла и JVM, [9](#9-jvm-в-контейнере) |
| `Running`, но `0/1 Ready` | Процесс стартовал, но pod не готов | События `describe`, пробы, зависимости, прогрев |
| `Ready`, трафик не доходит | Разорван один из участков пути до приложения | EndpointSlice, selector, `targetPort`, сетевые правила, ingress |

*Почему `Running`, `CrashLoopBackOff` и `OOMKilled` нельзя трактовать как значения одного поля?* Сравни фазу pod, текущее состояние контейнера и причину его предыдущего завершения. [`Pod` lifecycle](https://kubernetes.io/docs/concepts/workloads/pods/pod-lifecycle/) · [Практикум с неисправной readiness](../../labs/kubernetes-rollout.md)

```bash
kubectl get pods -n shop -o wide
kubectl describe pod orders-7d9f8-abc12 -n shop
kubectl logs orders-7d9f8-abc12 -n shop --previous
kubectl get events -n shop --sort-by=.lastTimestamp
kubectl top pod -n shop                                   # нужен metrics-server
kubectl debug -it orders-7d9f8-abc12 --image=busybox --target=app   # временный контейнер для отладки
kubectl port-forward svc/orders 8080:80 -n shop
```

Коды выхода: `137` = 128 + 9 (SIGKILL, часто OOM), `143` = 128 + 15 (SIGTERM), `1` — ошибка приложения.

---

## 13. Пробное собеседование

Сначала ответьте вслух, потом откройте ответ.

<details>
<summary>1. После каждой выкатки пользователи получают ошибки 502 в течение нескольких секунд. Почему?</summary>

Варианты: нет readiness-пробы — новые поды получают трафик до готовности; приложение не обрабатывает SIGTERM (shell-форма запуска) — старые поды обрывают запросы; балансировщик ещё шлёт трафик в завершающийся под — нужна пауза в preStop; `maxUnavailable` слишком велик. Проверить каждое: пробы, `ENTRYPOINT`, корректное завершение в приложении, preStop, параметры стратегии.

</details>

<details>
<summary>2. Под с Java-сервисом раз в несколько часов получает OOMKilled, но heap заполнен на 60%. Что происходит?</summary>

Лимит контейнера превышает вся память процесса, а не heap: metaspace, стеки потоков (особенно если потоков тысячи), direct-буферы (Netty), JIT, GC. Включить Native Memory Tracking и сравнить с лимитом; уменьшить `MaxRAMPercentage`; ограничить `MaxDirectMemorySize`, число потоков; проверить утечки native-памяти.

</details>

<details>
<summary>3. Когда liveness-проба должна проверять базу данных?</summary>

Почти никогда. Если БД недоступна, перезапуск приложения её не починит, а одновременный перезапуск всех подов создаст шквал подключений при восстановлении. Зависимость можно отражать в readiness (если без неё под действительно бесполезен), но и тут осторожно: если все поды станут неготовыми, сервис полностью недоступен, хотя мог бы отдавать деградированные ответы.

</details>

<details>
<summary>4. Как развернуть PostgreSQL в Kubernetes? Хватит ли StatefulSet?</summary>

StatefulSet даёт стабильные имена и свой том на под, но не репликацию, failover, бэкапы и обновления. Для этого — оператор (CloudNativePG, Zalando Postgres Operator) или управляемая БД вне кластера. Нужны также PodDisruptionBudget, anti-affinity по узлам и зонам, проверенное восстановление из бэкапа.

</details>

<details>
<summary>5. Разработчик положил пароль в ENV в Dockerfile, а потом удалил строку. Проблема решена?</summary>

Нет, если образ уже собирался и публиковался: значение есть в слоях и в `docker history` старых образов. Нужно сменить пароль, удалить старые образы из реестра, передавать секреты в рантайме (Secret, менеджер секретов), а при сборке — через `RUN --mount=type=secret`.

</details>

<details>
<summary>6. HPA настроен на 70% CPU, но реплик не добавляется. Почему?</summary>

Проверить: заданы ли CPU requests (utilization считается от них); работает ли metrics-server (`kubectl top`); не достигнут ли `maxReplicas`; помещаются ли новые поды в кластер (Pending); не упирается ли нагрузка в БД, а не в CPU пода — тогда добавление реплик не поможет.

</details>

---

## 14. Источники

- [Kubernetes Blog: Ingress NGINX Retirement](https://kubernetes.io/blog/2025/11/11/ingress-nginx-retirement/)
- [Kubernetes Blog: Kubernetes 1.35 — In-Place Pod Resize Graduates to Stable](https://kubernetes.io/blog/2025/12/19/kubernetes-v1-35-in-place-pod-resize-ga/)
- [Kubernetes: Sidecar Containers](https://kubernetes.io/docs/concepts/workloads/pods/sidecar-containers/)
- [Kubernetes: Pod Lifecycle](https://kubernetes.io/docs/concepts/workloads/pods/pod-lifecycle/)
- [Kubernetes: Resource Management for Pods and Containers](https://kubernetes.io/docs/concepts/configuration/manage-resources-containers/)

---

## Приложение: полный манифест сервиса

Deployment с пробами, ресурсами и корректным завершением, Service, HPA, PodDisruptionBudget и маршрут Gateway API. Проверен на корректность YAML.

<details>
<summary>k8s.yaml</summary>

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: orders
spec:
  replicas: 3
  selector:
    matchLabels: { app: orders }
  strategy:
    type: RollingUpdate
    rollingUpdate: { maxUnavailable: 0, maxSurge: 1 }
  template:
    metadata:
      labels: { app: orders }
    spec:
      terminationGracePeriodSeconds: 30
      securityContext:
        runAsNonRoot: true
      containers:
        - name: app
          image: registry.example.com/orders:1.4.2
          ports:
            - containerPort: 8080
          env:
            - name: JAVA_TOOL_OPTIONS
              value: "-XX:MaxRAMPercentage=75"
          envFrom:
            - configMapRef: { name: orders-config }
            - secretRef: { name: orders-secrets }
          resources:
            requests: { cpu: "500m", memory: "768Mi" }
            limits: { memory: "768Mi" }
          startupProbe:
            httpGet: { path: /actuator/health/liveness, port: 8080 }
            periodSeconds: 5
            failureThreshold: 30
          livenessProbe:
            httpGet: { path: /actuator/health/liveness, port: 8080 }
            periodSeconds: 10
            failureThreshold: 3
          readinessProbe:
            httpGet: { path: /actuator/health/readiness, port: 8080 }
            periodSeconds: 5
            failureThreshold: 3
          lifecycle:
            preStop:
              exec: { command: ["sh", "-c", "sleep 5"] }
---
apiVersion: v1
kind: Service
metadata:
  name: orders
spec:
  selector: { app: orders }
  ports:
    - port: 80
      targetPort: 8080
---
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: orders
spec:
  scaleTargetRef: { apiVersion: apps/v1, kind: Deployment, name: orders }
  minReplicas: 3
  maxReplicas: 10
  metrics:
    - type: Resource
      resource:
        name: cpu
        target: { type: Utilization, averageUtilization: 70 }
---
apiVersion: policy/v1
kind: PodDisruptionBudget
metadata:
  name: orders
spec:
  minAvailable: 2
  selector:
    matchLabels: { app: orders }
---
apiVersion: gateway.networking.k8s.io/v1
kind: HTTPRoute
metadata:
  name: orders
spec:
  parentRefs:
    - name: public-gateway
  hostnames: ["shop.example.com"]
  rules:
    - matches:
        - path: { type: PathPrefix, value: /api/orders }
      backendRefs:
        - name: orders
          port: 80
```

Решения в манифесте:

- `limits` только для памяти: CPU limit не задан, чтобы избежать троттлинга; requests нужны планировщику и HPA.
- Startup-проба даёт до 150 секунд (30 × 5 с) на старт JVM, liveness при этом не мешает.
- `preStop` с паузой 5 секунд — чтобы балансировщики успели исключить под до SIGTERM. Требует `sh` в образе; для образов без оболочки — пауза в самом приложении при завершении.
- `maxUnavailable: 0` и PDB с `minAvailable: 2` — мощность не падает ни при выкатке, ни при обслуживании узлов.

</details>
