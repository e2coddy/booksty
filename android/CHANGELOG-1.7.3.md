# Booksty 1.7.3 — общий Google Books через Supabase

## Изменения
- Google Books использует POST /functions/v1/booksty-google-books с JWT текущего пользователя и публичным ключом Supabase.
- Google API-ключ хранится только в Edge Function Secrets (GOOGLE_BOOKS_API_KEY), не в APK. Поле ввода ключа и локальное хранилище удалены. При первом открытии поиска удаляется прежний локальный файл ключа, если он существует.
- Open Library работает без аккаунта, с прежними фильтрами и кэшем. Google Books работает после входа в Booksty. Ошибка одного источника не отменяет результаты другого. Поиск, объединение по ISBN, язык и обложки сохранены.
- Функция проверяет JWT через Supabase Auth, не доверяет идентификатору от клиента. SQL RPC доступен только service_role. Лимиты: 40 внешних запросов в сутки на пользователя и 800 на проект (UTC); резервируются атомарно до отправки запроса, включая неудачные обращения к Google. Кэш клиента действует 5 минут. Лимиты являются стартовой настройкой Booksty, а не гарантией квоты Google. Проверьте фактическую квоту в Google Cloud.
- Room, история чтения, API существующих социальных функций, minSdk и ABI не изменены. versionCode 17.

## Установка серверной части (один раз владельцем проекта)
1. Google Cloud Console: включите Books API, создайте API key. API restrictions -> Restrict key -> Books API. Application restrictions -> None для серверных запросов с переменных IP Edge Functions (Android restriction здесь не подходит). Ключ не отправляйте другим и не вставляйте в SQL. Если ранее был выпущен ключ для APK, отзовите его после перехода, когда он больше не нужен.
2. Supabase -> SQL Editor -> New query: выполните Booksty-07-google-books.sql. Скрипт добавляет только таблицу квот и RPC, не меняет книги или социальные данные.
3. Supabase -> Edge Functions -> Secrets: добавьте GOOGLE_BOOKS_API_KEY со значением ключа Google. SUPABASE_URL, ключи Supabase и привилегированный серверный ключ предоставляются платформой автоматически; не добавляйте service_role в APK.
4. Edge Functions -> Deploy a new function -> Via Editor: имя booksty-google-books. Замените весь index.ts на файл supabase/functions/booksty-google-books/index.ts и Deploy. Для этой функции отключите legacy Verify JWT (если настройка присутствует), поскольку в коде есть обязательная проверка реального пользовательского JWT через /auth/v1/user; это совместимо с новыми ключами подписи. Не отключайте авторизацию внутри функции. Остальные функции не меняйте. При CLI: из корня проекта `supabase functions deploy booksty-google-books --project-ref vcxaqzdijuuyyufyircq --no-verify-jwt` после входа в CLI.
5. Соберите универсальный APK из этого архива с прежним ключом подписи. Установите поверх старой версии. Войдите в Booksty, откройте Добавление книги -> Найти книгу, включите оба источника. Для проверки введите русское название и затем ISBN. Выйдите из аккаунта и убедитесь, что Open Library работает, а Google Books требует входа.

## Проверка
- 14 тестов функции с подменой сетевых сервисов (Node 22, `node --experimental-strip-types tools/test-google-books.mjs`). Проверены токен, квота, фильтры, ошибки, отсутствие утечки ключа в ответ и запрос к Google без токена Booksty.
- Kotlin PSI: 57 файлов, 0 синтаксических ошибок. Это не компиляция Android.
- SQL не исполнялся на реальном PostgreSQL/Supabase. Edge Function не развёрнута, реальный запрос к Google не выполнен. Android SDK и Gradle отсутствуют; APK не собран. Деплой, фактическая квота Google и проверка на телефоне остаются необходимыми.
- При отсутствии секретов или SQL функция возвращает ошибку, Open Library остаётся доступна. Лимиты считаются по UTC; Google может иметь другие границы суток и квоты. Таблица счётчиков сохраняет дневные агрегаты, не содержит запросов поиска.

Документация: https://supabase.com/docs/guides/functions/quickstart-dashboard ; https://supabase.com/docs/guides/functions/secrets ; https://supabase.com/docs/guides/functions/auth-headers ; https://developers.google.com/books/docs/v1/using ; https://docs.cloud.google.com/docs/authentication/api-keys-best-practices
