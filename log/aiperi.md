# Журнал: Айпери

<!-- Новые записи добавлять сюда, сверху. Шаблон — log/README.md -->

### 16.12 20:05 — деплой бэка на Render
- Сделано: бэк задеплоен с PostgreSQL на Render, /api/health отвечает, регистрация и вход работают.
- Нужно от других: Аману — API_BASE = https://lalafo-backend.onrender.com (бесплатный Render засыпает через 15 мин: перед демо открыть /api/health).


### 16.12 19:35 — авторизация в main
- Сделано: /api/auth/register, /api/auth/login (email или телефон), /api/auth/me (Bearer JWT). Старое API открыто без входа. mvn test 13/13.
- База: без DB_URL — временная H2 в памяти (аккаунты стираются при перезапуске). Для постоянной — PostgreSQL на Render: DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET.
- Нужно от других: Аману — формы входа/регистрации, токен слать в заголовке Authorization: Bearer <token>.


### 16.12 19:25 — перенесла backend из старого репо
- Сделано: backend v2 (данные в памяти) в main, mvn test 7/7. Авторизация JWT+PostgreSQL — в ветке aiperi/auth, доделываю.
- Файлы: backend/


### 16.12 19:20 — подключилась к репо
- Сделано: настроила git, первый коммит

