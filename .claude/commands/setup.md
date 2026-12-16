---
description: Первая настройка для новичка — вход в GitHub, почта, первый коммит и проверка, что он засчитан
allowed-tools: Bash(git:*), Bash(gh auth status:*), Bash(gh api:*), Bash(gh --version:*), Bash(date:*), Read, Edit, Write
---

Человек может впервые видеть GitHub. Объясняй **простыми словами, по одному шагу**, после каждого шага — короткое «✅ готово». Пароли и коды человек вводит **сам**, ты их не спрашиваешь и не пишешь в файлы.

## 1. Инструменты
- `git --version`, `gh --version`. Чего нет — скажи, как поставить, и жди:
  - Windows: `winget install --id Git.Git -e` и `winget install --id GitHub.cli -e` (потом закрыть и открыть терминал/Claude Code заново).
  - macOS: `brew install git gh`. Linux: через пакетный менеджер.

## 2. Вход в GitHub
- `gh auth status`. Если не вошёл — попроси человека **самого** выполнить в терминале `gh auth login` (GitHub.com → HTTPS → Login with a web browser), ввести код в браузере, потом написать «готово». Затем `gh auth setup-git`.
- `gh api user --jq '.login + " " + (.id|tostring)'` — запомни login и id.

## 3. Приглашение в репо
- `gh api user/repository_invitations --jq '.[] | "\(.id) \(.repository.full_name)"'`.
- Есть приглашение в наш репо — спроси «принять?» и `gh api -X PATCH user/repository_invitations/<id>`.
- Нет и push потом не проходит — скажи написать Аману: «добавь <login> в Collaborators».

## 4. Имя и почта для коммитов (самое важное)
В папке репо:
- `git config user.name "<Имя по-русски или латиницей>"` (спроси, как подписываться).
- `git config user.email "<id>+<login>@users.noreply.github.com"` — это служебная почта GitHub: коммит **точно** засчитается этому аккаунту, а настоящая почта не светится в публичном репо.
- Объясни одной фразой, зачем это.

## 5. Кто я в команде
Спроси: Абдурахийм / Айпери / Аман / Айсулуу / Муслима → запиши `abdurakhiim|aiperi|aman|aisuluu|muslima` в `.git/log-name`. Скажи, какая у него папка (таблица в `CONTRIBUTING.md`, раздел 2).

## 6. Первый коммит
- `git pull --rebase`.
- Сверху в `log/<имя>.md` (под заголовком) запись: `### ДД.ММ ЧЧ:ММ — подключился к репо` + `- Сделано: настроил git, первый коммит`. Время — Бишкек (`TZ=Asia/Bishkek date '+%d.%m %H:%M'`).
- `git add log/<имя>.md` → `git commit -m "log: <имя> подключился"` → `git push`.

## 7. Проверка, что коммит засчитан
- `gh api repos/{owner}/{repo}/commits/$(git rev-parse HEAD) --jq '.author.login'` (owner/repo — из `git remote get-url origin`).
- Совпадает с login → «✅ Коммит засчитан тебе». `null` или чужой — почта не та: вернись к шагу 4, исправь, и сделай `git commit --amend --reset-author --no-edit` + `git push --force-with-lease` **только если это твой последний коммит и после него никто не пушил**; иначе просто следующий коммит будет правильным.

## 8. Что дальше (коротко, 4 строки)
- Начало работы — `/sync`.
- Закончил кусок (каждые 30–40 мин) — `/done`: я сам сохраню, запишу в лог и загружу на GitHub.
- Кончаются токены — `/handoff <кто подхватит>`.
- Работаешь только в своей папке. Ничего не понятно — просто напиши мне словами, что хочешь загрузить.
