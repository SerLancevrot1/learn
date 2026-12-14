# Практикум Kubernetes: Running, Ready и безопасный откат

[Теория раскатки](../../theory/operations/kubernetes/rollouts.md) · [Пробы Kubernetes](../../theory/operations/kubernetes/README.md#71-пробы) · [Лабораторные](../README.md)

**Время:** 25–35 минут. **Цель:** по состоянию Deployment, событиям pod и EndpointSlice объяснить, почему выкатка зависла, а клиенты продолжают получать ответы.

Перед началом нужен **локальный тестовый кластер** с Kubernetes, например Docker Desktop или minikube, и `kubectl`. Не запускай упражнение на рабочем или общем кластере. Все команды используют явно заданный контекст и отдельный namespace; переключать текущий контекст не нужно. Нужен доступ к образу Docker Hub `nginx:1.28-alpine`.

## 1. Получи стабильную исходную версию

Проверь, что выбрал локальный учебный контекст. Скопируй команды в **одно** окно PowerShell, чтобы дальнейшие шаги видели переменные `$ctx`, `$ns` и `$manifest`.

```powershell
kubectl config get-contexts
$ctx = Read-Host 'Имя только локального учебного контекста'
if ([string]::IsNullOrWhiteSpace($ctx)) { throw 'Нужен явный контекст' }
kubectl --context $ctx cluster-info
if ($LASTEXITCODE -ne 0) { throw 'Контекст недоступен' }

$ns = 'learn-rollout-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
kubectl --context $ctx create namespace $ns
if ($LASTEXITCODE -ne 0) { throw 'Учебный namespace не создан' }

$manifest = @'
apiVersion: apps/v1
kind: Deployment
metadata:
  name: rollout-demo
  labels:
    app: rollout-demo
spec:
  replicas: 2
  progressDeadlineSeconds: 30
  strategy:
    type: RollingUpdate
    rollingUpdate:
      maxSurge: 1
      maxUnavailable: 0
  selector:
    matchLabels:
      app: rollout-demo
  template:
    metadata:
      labels:
        app: rollout-demo
    spec:
      containers:
        - name: nginx
          image: nginx:1.28-alpine
          ports:
            - name: http
              containerPort: 80
          readinessProbe:
            httpGet:
              path: /
              port: http
            periodSeconds: 2
            failureThreshold: 2
---
apiVersion: v1
kind: Service
metadata:
  name: rollout-demo
spec:
  selector:
    app: rollout-demo
  ports:
    - name: http
      port: 80
      targetPort: http
'@
$manifest | kubectl --context $ctx -n $ns apply -f -
kubectl --context $ctx -n $ns rollout status deployment/rollout-demo --timeout=90s
kubectl --context $ctx -n $ns get pods -l app=rollout-demo
kubectl --context $ctx -n $ns get endpointslice -l kubernetes.io/service-name=rollout-demo -o yaml
kubectl --context $ctx -n $ns exec deploy/rollout-demo -- wget -qO- http://rollout-demo
```

Дождись двух pod с `READY 1/1` и ответа Nginx через Service. В EndpointSlice найди адреса двух pod с `conditions.ready: true`. Если первоначальная загрузка образа заняла больше 30 секунд и rollout отметил превышение дедлайна, сначала дождись готовых pod и повтори `rollout status`. Если события показывают `ImagePullBackOff`, проверь доступность образа: это не ошибка readiness.

## 2. Сломай только readiness следующей ревизии

Путь `/learn-not-ready` отсутствует в стандартном Nginx, поэтому HTTP-проверка получит 404. Поменяем только её, сохраняя селектор Service и порты.

```powershell
$manifest.Replace('path: /', 'path: /learn-not-ready') |
  kubectl --context $ctx -n $ns apply -f -

kubectl --context $ctx -n $ns get deployment,rs,pods -l app=rollout-demo
kubectl --context $ctx -n $ns get pods -l app=rollout-demo
kubectl --context $ctx -n $ns get events --field-selector reason=Unhealthy
kubectl --context $ctx -n $ns get endpointslice -l kubernetes.io/service-name=rollout-demo -o yaml
kubectl --context $ctx -n $ns rollout status deployment/rollout-demo --timeout=60s
kubectl --context $ctx -n $ns describe deployment rollout-demo
```

Ожидай pod новой ревизии со статусом `Running`, но `READY 0/1`. Если первая проверка пришлась на запуск, подожди несколько секунд и повтори. Найди событие `Readiness probe failed` со статусом 404 и `ready: false` у нового pod. Две старые копии должны оставаться готовыми при `maxUnavailable: 0` и обычной работе кластера. После дедлайна в условиях Deployment появится `ProgressDeadlineExceeded`.

*Что произошло бы, если бы система приняла `Running` за допуск трафика?* Сопоставь адреса pod в EndpointSlice с их состоянием и объясни, почему выпадение readiness нельзя лечить увеличением числа копий. После дедлайна Kubernetes **сообщает об остановке прогресса, но сам не откатывает** Deployment. [Стратегия и дедлайн Deployment](https://kubernetes.io/docs/concepts/workloads/controllers/deployment/#progress-deadline-seconds) · [Условия EndpointSlice](https://kubernetes.io/docs/concepts/services-networking/endpoint-slices/#conditions)

## 3. Откати шаблон и проверь путь клиента

Откат меняет шаблон Deployment, а клиенту нужен снова работающий маршрут. Проверь оба результата и дождись готовности реплик.

```powershell
kubectl --context $ctx -n $ns rollout history deployment/rollout-demo
kubectl --context $ctx -n $ns rollout undo deployment/rollout-demo --to-revision=1
kubectl --context $ctx -n $ns rollout status deployment/rollout-demo --timeout=90s
kubectl --context $ctx -n $ns get pods -l app=rollout-demo
kubectl --context $ctx -n $ns get endpointslice -l kubernetes.io/service-name=rollout-demo -o yaml
kubectl --context $ctx -n $ns exec deploy/rollout-demo -- wget -qO- http://rollout-demo
```

**Критерий:** Deployment завершился, два endpoint готовы и HTTP-запрос через Service снова успешен. В истории может появиться новый номер ревизии, указывающий на возвращённый шаблон. В реальном приложении отдельно проверь короткий пользовательский сценарий и совместимость данных: откат меняет pod template, но не отменяет записанное во внешнем хранилище.

Когда закончишь, удали **только** namespace, созданный в этом упражнении. Команды проверяют формат имени и просят подтвердить конкретную пару «контекст / namespace».

```powershell
if ($ns -notmatch '^learn-rollout-[0-9a-f]{8}$') { throw 'Это не учебный namespace' }
$check = Read-Host "Для удаления только учебного namespace в $ctx введи его имя: $ns"
if ($check -ceq $ns) { kubectl --context $ctx delete namespace $ns }
```
