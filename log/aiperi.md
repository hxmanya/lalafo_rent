# Журнал: Айпери

<!-- Новые записи добавлять сюда, сверху. Шаблон — log/README.md -->

### 16.12 21:20 — объявления и брони в базе
- Сделано: объявления, закрытые даты и брони хранятся в PostgreSQL и переживают перезапуск Render. mvn test 17/17.
- Файлы: backend/ (entity/, repository/, persistence/, StayService)
- Нужно от других: API не менялось. Render подключён как Public Git Repository — после пуша в main нужно жать Manual Deploy.


### 16.12 20:37 — кабинеты гостя и хозяина
- Сделано: один аккаунт на всё. Бронь только со входом (имя/телефон из аккаунта), GET /api/me/bookings. Хозяин = кто добавил объявление: POST/GET /api/host/listings, GET /api/host/bookings; /api/host/** только для своих объявлений (403 для чужих). 14 демо-объявлений у демо-хозяина host@demo.lalafo. mvn test 16/16.
- Файлы: backend/
- Нужно от других: Аману — /api/bookings/**, /api/me/** и /api/host/** теперь с заголовком Authorization: Bearer <token>; ответ 401 → показать форму входа. Телефон при регистрации: +996XXXXXXXXX.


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

