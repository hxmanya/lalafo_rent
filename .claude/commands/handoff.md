---
description: Кончаются токены/время — сохранить незаконченную работу и передать её другому
allowed-tools: Bash(git status:*), Bash(mvn:*), Bash(git diff:*), Bash(git add:*), Bash(git commit:*), Bash(git pull:*), Bash(git push:*), Bash(git log:*), Bash(git config:*), Bash(git switch:*), Bash(git checkout:*), Bash(date:*), Bash(cat:*), Read, Edit, Write
argument-hint: [кто подхватывает, например aman]
---

Работа **не закончена**, но её нужно сохранить и передать. Будь экономным: минимум чтения, без объяснений.

1. **Кто я и почта** — как в `/done` (шаги 1 и 3: `.git/log-name`, `git config user.email`, проверка на телефоны/имена/токены).
2. `git status --short` + `git diff --stat`. Код подробно не читай — только чтобы понять, где я остановился.
3. **Куда пушить:**
   - Нет изменений в `backend/` → в `main`, как обычно.
   - Есть `backend/` → `cd backend && mvn -q test`. Зелёный → `main`. Красный или не собирается → **ветка `handoff/<имя>`** (`git switch -c handoff/<имя>`), main не ломаем (Render деплоит из main).
   - То же для `frontend/`, если страница явно сломана (незакрытый код) — в ветку.
4. **Запись сверху в `log/<имя>.md`:**
   ```
   ### ДД.ММ ЧЧ:ММ — 🔴 HANDOFF: <задача>
   - Остановился на: <файл/функция, что сделано наполовину>
   - Осталось:
     - [ ] …
     - [ ] …
   - Подхватывает: <$ARGUMENTS или «кто свободен»>
   - Запуск/проверка: <команда, URL, что должно получиться>
   - Где код: main | ветка handoff/<имя> (mvn test падает: <одна строка ошибки>)
   ```
   Время по Бишкеку (UTC+6).
5. `git add <мои файлы> log/<имя>.md` (не `-A`) → `git commit -m "<папка>: WIP handoff — <задача>"` → `git pull --rebase` → `git push` (для ветки — `git push -u origin handoff/<имя>`).
   Если работа ушла в ветку — запись в лог всё равно должна попасть в `main`: вернись `git switch main`, перенеси туда только `log/<имя>.md`, закоммить и запушь.
6. Ответ одной строкой: куда запушено и текст, который отправить подхватывающему в чат.

## Для того, кто подхватывает
`/sync` покажет HANDOFF первым. Если код в ветке: `git fetch && git switch handoff/<имя>`, доделать, `mvn test`, потом слить в main (`git switch main && git merge handoff/<имя> && git push`) и в своём логе написать «HANDOFF <имя> закрыт».
