# Эксплуатация и наблюдаемость

Эксплуатация помогает выкладывать Java-сервис, измерять его работу и находить причины сбоев. Дальше разберём среду запуска, сигналы для расследования и проверку поведения под нагрузкой.

[Все конспекты](../README.md)

*Что ты уже знаешь о симптоме?* Если сломалось после релиза, пройди путь от pod до клиента. Если замедлилась бизнес-операция, начни с пользовательского результата и сузь круг по метрикам и трассам. Если ещё выбираешь между версиями, заранее зафиксируй профиль нагрузки и критерии успеха.

| Тема | Где читать |
| --- | --- |
| Dockerfile, Kubernetes, пробы, лимиты, rollout, HPA и CI/CD | [DevOps](kubernetes/README.md) |
| Rolling update, EndpointSlice, PDB, drain и пределы HPA | [Релизы и масштабирование Kubernetes](kubernetes/rollouts.md) |
| GitOps: desired/live/runtime, drift, порядок sync и обратимость | [GitOps и откат](kubernetes/gitops-reconciliation.md) |
| Kafka lag, возраст работы, KEDA и безопасный scale-down | [Масштабирование очереди](kubernetes/kafka-queue-scaling.md) |
| Метрики, PromQL, кардинальность, логи, трейсы, алерты и разбор инцидента | [Наблюдаемость](observability/README.md) |
| Сброс счётчиков, несовместимые бакеты, очереди Collector и ложное улучшение на нагрузке | [Можно ли доверять графику?](observability/telemetry-trust.md) |
| Хвост задержки, бизнес-эффекты, sampling и расход error budget | [Пошаговая диагностика инцидентов](observability/incident-investigation.md) |
| SLO завершения, зрелые когорты и когда снова открыть приём | [SLO долгой операции](observability/workflow-slo.md) |
| Нагрузочные тесты HTTP API, VU, RPS, пороги и разбор результатов | [Практический гайд по k6](load-testing/README.md) |
| Open/closed load, dropped iterations, контроль данных и сравнение версий | [Проектирование нагрузочного теста](load-testing/experiment-design.md) |

**Практика:** [Docker для начинающих](../../interview/tech-lead/README.md#как-запускать-стенды-в-docker) · [логи и метрики в стенде с Nginx](../../labs/observability/README.md) · [сломанная readiness и откат](../../labs/kubernetes/README.md)

**Собеседование:** [HTTP, безопасность и эксплуатация](../../interview/operations/advanced.md) · [наблюдаемость и Nginx](../../interview/tech-lead/README.md#observability-и-nginx)
