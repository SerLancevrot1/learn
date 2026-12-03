# Эксплуатация и наблюдаемость

[Все конспекты](../README.md)

*Что ты уже знаешь о симптоме?* Если сломалось после релиза, пройди путь от pod до клиента. Если замедлилась бизнес-операция, начни с пользовательского результата и сузь круг по метрикам и трассам. Если ещё выбираешь между версиями, заранее зафиксируй профиль нагрузки и критерии успеха.

| Тема | Где читать |
| --- | --- |
| Dockerfile, Kubernetes, пробы, лимиты, rollout, HPA и CI/CD | [DevOps](devops.md) |
| Rolling update, EndpointSlice, PDB, drain и пределы HPA | [Релизы и масштабирование Kubernetes](kubernetes-rollouts.md) |
| Метрики, PromQL, кардинальность, логи, трейсы, алерты и разбор инцидента | [Наблюдаемость](observability.md) |
| Хвост задержки, бизнес-эффекты, sampling и расход error budget | [Пошаговая диагностика инцидентов](incident-investigation.md) |
| Нагрузочные тесты HTTP API, VU, RPS, пороги и разбор результатов | [Практический гайд по k6](k6.md) |
| Open/closed load, dropped iterations, контроль данных и сравнение версий | [Проектирование нагрузочного теста](load-test-design.md) |

**Практика:** [Docker для начинающих](../../interview/tech-lead.md#как-запускать-стенды-в-docker) · [логи и метрики в стенде с Nginx](../../labs/observability/README.md)

**Собеседование:** [HTTP, безопасность и эксплуатация](../../interview/advanced/operations.md) · [наблюдаемость и Nginx](../../interview/tech-lead.md#observability-и-nginx)
