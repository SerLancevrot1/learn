# Практикум Git: когда нельзя доказать, какой коммит первый плохой

[Практика Git](README.md) · [Приёмка изменения](../../theory/engineering/technical-leadership/change-evidence.md)

**20 минут.** Новый импорт отдаёт неполный файл. Знаешь, что старый релиз хорош, а новый плох. Одна промежуточная версия не запускается обычным тестом. Если её пометить как плохую, владелец получит ложный результат.

Ниже PowerShell. Команды создают *новый временный репозиторий* и не меняют Learn, глобальный Git-конфиг или общую историю. Для запуска используется тот же PowerShell, из которого выполняешь команду.

```powershell
$lab = Join-Path ([IO.Path]::GetTempPath()) ("learn-bisect-" + [guid]::NewGuid())
$repo = Join-Path $lab 'repo'
$probe = Join-Path $lab 'probe.ps1'
New-Item -ItemType Directory -Path $repo | Out-Null
$ps = (Get-Process -Id $PID).Path

git -C $repo init
git -C $repo config user.name 'Learn'
git -C $repo config user.email 'learn@example.invalid'

function Add-Fixture($name, $outcome, $fixtureMode) {
    Set-Content -LiteralPath (Join-Path $repo 'outcome.txt') -Value $outcome
    Set-Content -LiteralPath (Join-Path $repo 'mode.txt') -Value $fixtureMode
    git -C $repo add -- outcome.txt mode.txt
    git -C $repo commit -m $name
    git -C $repo tag $name
}
Add-Fixture old-good expected v1
Add-Fixture unknown-to-v1 expected v2
Add-Fixture first-bad truncated v1
Add-Fixture latest-bad truncated v3

@'
if ((Get-Content -LiteralPath 'mode.txt') -eq 'v2') { exit 125 }
if ((Get-Content -LiteralPath 'outcome.txt') -eq 'expected') { exit 0 }
exit 1
'@ | Set-Content -LiteralPath $probe

git -C $repo bisect start latest-bad old-good
git -C $repo bisect run $ps -NoProfile -File $probe
git -C $repo bisect reset
```

**Предскажи результат.** Самый ранний доказанный плохой коммит — `first-bad`. Но без проверки `unknown-to-v1` обоих кандидатов нужно оставить. Git напишет, что первый плохой может быть одним из пропущенных или проверенных соседей. Это честный предел эксперимента, не сбой поиска.

Второй заход: убери только строку с `exit 125` из файла `$probe`, будто добавил поддержку формата v2. Повтори три команды `bisect`. Теперь `unknown-to-v1` проходит, а поиск однозначно находит `first-bad`. Проверь через `git -C $repo show first-bad -- outcome.txt`. После работы можно удалить созданную лабораторную папку вручную.

***Проверка уровня Tech Lead:*** прежде чем отвечать «это сломал такой-то коммит», объясни, что тест воспроизводит тот же дефект на сопоставимых версиях. Если проблема зависит от образа, данных или флага, одна история Git может не быть достаточной.

Источник: [Git: bisect run и выход 125](https://git-scm.com/docs/git-bisect).
