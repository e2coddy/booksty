# Booksty 3.3.5 — полный проект Android Studio с Gradle Wrapper

**Gradle Wrapper 9.3.1 уже включён в архив:** `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` и `gradle-wrapper.properties`. Отдельный SETUP не нужен. При первом запуске Gradle автоматически скачает дистрибутив и зависимости, если их ещё нет в кеше.

Распакуй архив и открой корневую папку проекта в Android Studio. Для сборки debug APK на Windows можно запустить `BUILD-BOOKSTY-APK.cmd`. Подробнее: `INSTALL-3.3.5.md`, `BUILD-BOOKSTY-IN-ANDROID-STUDIO.md`, `CHANGELOG-3.3.5.md`.

Сборка APK в этой среде не подтверждена; это исходный проект, а не APK. Разделы ниже относятся к предыдущим версиям.

# Booksty 3.3.4 — иллюстрации и оформление FB2

Полный проект Android для установки напрямую поверх предыдущих версий с **той же подписью APK**.

- Встроенные иллюстрации FB2, заголовки, курсив, жирный текст, эпиграфы и разделители глав.
- Иллюстрации в обоих режимах (страницы / вертикальная лента), монохромное отображение в E-Ink-теме.
- Позиция и история чтения/XP сохраняются за счёт неизменных текстовых смещений.
- Подробности: `CHANGELOG-3.3.4.md`, установка: `INSTALL-3.3.4.md`.
- Пример FB2 с картинками: `tests/fixtures/Booksty-FB2-illustrations-test.fb2`.
- Для Windows: `SETUP-GRADLE-WRAPPER.cmd` и `BUILD-BOOKSTY-APK.cmd` (официальный Gradle 9.3.1, проверка SHA-256).

---

# Актуальный выпуск: Booksty 3.3.3 (Android)

Полный проект для Android Studio. Изменено расположение номера страницы в FB2-читалке: по центру внизу, без процентов и дублирования сверху. Переключатель номера страницы остаётся в `Aa`. Открывай **`INSTALL-3.3.3.md`** или **`BUILD-BOOKSTY-IN-ANDROID-STUDIO.md`** для установки. Для Windows включён проверяющий Gradle Wrapper скрипт `SETUP-GRADLE-WRAPPER.cmd`. APK в архиве нет.

---

# Booksty 3.3.2 — обновление Android

Новые изменения: `CHANGELOG-3.3.2.md`. Установка: `INSTALL-3.3.2.md`. Это полный проект для Android Studio, APK не собран.

---

# Booksty 3.3.1 complete Android source

See `INSTALL-3.3.1.md` for direct installation, media permissions and migration steps.

# CURRENT RELEASE: Booksty 3.3.0 - one-step Android update

See `INSTALL-3.3.0.md` and `CHANGELOG-3.3.0.md`. Includes 3.2.0 + 3.2.1 reader features.

---

# ВАЖНО: актуальный выпуск Booksty 3.2.1 (Android: 3.2.0 + 3.2.1)

Добавлена FB2-читалка с автоматическим учётом прогресса на главном экране и XP без таймера.
Подробности: `ONE_STEP_INSTALL.md`, `CHANGELOG-3.2.0.md` и `CHANGELOG-3.2.1.md`. Установка 3.2.0 перед 3.2.1 не нужна.
Старые сведения ниже сохранены для истории версий.

---

# Booksty 3.1.4 — исправление перетаскивания между далёкими полками

Подробные изменения: `CHANGELOG-3.1.4.md`. Предыдущие исправления отображения обложек и корешков друзей из 3.1.3 сохранены.

# Booksty 2.0.2 — исправление синхронизации

**Для уже обновлённого до 2.0 Supabase новый SQL не требуется.** Установите APK поверх текущего приложения с прежней подписью. Обновите функцию `booksty-cloud` из `supabase/functions/booksty-cloud/index.ts` и Web 2.0.2. Не удаляйте локальную библиотеку и не запускайте старые миграции повторно.

См. `CHANGELOG-2.0.2.md`. Ниже сохранена документация предыдущих версий для справки.

---

# Booksty 1.7.8 — компактная библиотека

Компактные карточки и всплывающий просмотр книги в библиотеке и избранном. См. CHANGELOG-1.7.8.md. SQL и миграции не требуются.

# Booksty 1.7.7 — Reading time estimates

Без таймера время оценивается по страницам: бумага 30 стр./ч, телефон и ридер 60 стр./ч. Фактическая длительность сохранённой сессии имеет приоритет. Новых SQL или миграций Room нет. См. CHANGELOG-1.7.7.md.

# Booksty 1.7.6 — Unified themes + Google Books

Combines 1.7.5 theme fixes with the server-backed search from 1.7.3. Both catalogs are enabled by default, Russian is the default search language. Google Books requires a signed-in Booksty user, Open Library does not. No Google API key is stored in the Android project or APK. Existing Room schema, application ID, signing configuration and universal ABI settings are unchanged; versionCode 20.

For an already configured Supabase project (SQL 07, GOOGLE_BOOKS_API_KEY, deployed booksty-google-books with legacy JWT verification off), no further server changes are required. Build and install using the same signing key; see ANDROID-14-BUILD.md. Test search with both catalogs, Google only while signed in, and Open Library while signed out. See CHANGELOG-1.7.6.md. Historical notes below describe earlier versions, not current configuration.

## Build

Import the project into the existing AI Studio / Android Studio build environment. The configured Gradle version is 9.3.1; install Android SDK 36.1 and use the original signing configuration/key. Build a standalone release APK, not an emulator-specific export. No Gemini API key is needed for Booksty features. Preserve existing signing credentials. See ANDROID-14-BUILD.md and verify the APK with tools/check_apk_abi.py. The ZIP contains source, not an APK. The original export lacked the Gradle wrapper; the 3.3.5 full-wrapper package now includes the official launchers and JAR.

Google Books requires server update 07 and the Edge Function as described above. Do not re-run server setup if already completed. Existing data is retained by the unchanged database schema. Make a backup and install over the existing app without uninstalling it.

The following sections document historical versions and may describe limitations superseded by later releases.

## Pet collection (native Android)
14 stages, maximum 30000 XP. Original lavender dragon plus ten additional species. Choose an uncollected egg after reaching stage 14; archive the previous name/species, reset pet XP and accessories, retain page ledger. Excess XP at the cap is not carried over. Collection is included in backup. New hatched species currently use emoji placeholders; web prototype is unchanged.

Five additional accessories unlock at 17500, 20000, 23000, 26000 and 30000 XP.

## Android: виджеты питомца
Три варианта 2×2, 3×3, 4×2 доступны в меню виджетов лаунчера. Настройки каждого экземпляра открываются по надписи «Настройки». Цвет фона и текста задаётся HEX; прозрачный фон доступен отдельной кнопкой. Изображение строится теми же DrawScope-функциями, что и экран питомца. После сохранения питомца в Room отправляется обновление виджетов. Сборка APK и проверка на устройстве не выполнялись.

### Мини-питомец 1 × 1
Прозрачный виджет без текста, с текущим питомцем и аксессуарами. Нажатие открывает питомца. Обновляется вместе с остальными виджетами.

## Social demo
Open Profile > Friends. Demo profiles and actions are local only; no real accounts, delivery or server. Reactions, demo friends, gift/recommendation history and marathon settings use separate SharedPreferences. Gifts are catalog previews, not equippable inventory. Rankings use lifetime totals; marathon uses local net page progress, not a reading-event ledger. Supabase integration must replace demo data with authenticated profiles, mutual friendship, RLS, transactional gifts, recommendations and dated reading events. Do not upload demo actions as real actions. Existing library and pet data are unchanged.

## Supabase integration (initial real-server build)
Uses HTTPS Auth and PostgREST with the project's public publishable key. Open Profile > Friends to sign in or register. Local progress is published automatically while the app is running. The Refresh button reloads social data from the server; it does not manually publish local progress. The local Room library is not replaced by server data. Use one account per local library; multi-device merge is not implemented. Password recovery/email verification require additional setup. Gift inventory is visible but gift artwork/equipping is not implemented. Marathon totals include only visible stats; server-authoritative totals and anti-cheat are pending. Session refresh token is stored in private preferences excluded from backup; encrypted storage is pending. No APK build or live two-account tests performed.

## 1.3
Room migration 1 -> 2 adds paperPages; zero means paper format. Electronic progress is stored in actual reader pages, statistics and XP use floor(progress * paperPages / pages). Corrections use signed deltas. Existing gift grants are imported from user_accessories automatically; notifications poll every 15 seconds while the app is open, and inbox read state is device-local. No additional server migration is required after 04-update. Gifts are automatically granted by the existing database trigger. Known limitations: XP corrections after switching pets or reaching the XP cap are not historically allocated; inbox read state is not shared between devices; accepted-friend events contribute to the inbox counter but have no individual card. Android build and device testing required.

## 1.4
- Paper: 3 XP/page; one electronic device: 1 XP/page; two devices: min(total)/device total.
- Daily entries and history in Pet screen. OK sets today's count; history supports downward correction and deletion. Historical rates retained.
- Room migration 2 to 3 preserves existing progress and XP. Existing electronic books default to phone; select reader in editor if appropriate. Old reading dates/device totals cannot be reconstructed.
- No Supabase schema changes. Android build not verified in this environment. Historical XP corrections across pet changes and XP cap remain limited. History stored locally and included in backups.

## Version 1.5 development preview
See [CHANGELOG-1.5.md](CHANGELOG-1.5.md) for changes and validation limitations.

## Версия 1.7

См. CHANGELOG-1.7.md (установка, новые функции, проверки и ограничения). Для облачных копий и новых рейтингов выполните Booksty-06-cloud.sql после предыдущих миграций. Сохраните старый ZIP до обновления. Для Android 14 проверьте ABI готового APK скриптом tools/check_apk_abi.py. Не удаляйте старую установку.

## Версия 1.7.1

Ввод текущей страницы вместо количества страниц за день во всех карточках, у питомца и в таймере. См. CHANGELOG-1.7.1.md. Дополнительный SQL не требуется после обновления 06.

## 1.8.0: Web live synchronization
Run `Booksty-08-live-sync.sql` in Supabase, install the signed Android update, and deploy Booksty Web 0.2. See `CHANGELOG-1.8.0.md` for limits and behavior. No manual backup is needed for routine synchronization.

## 1.8.1
See `CHANGELOG-1.8.1.md` for deployment order, new web library command types and limitations. Install migration 09 before use, and update the primary Android phone before submitting web book changes.

## 1.8.2 development build
See `CHANGELOG-1.8.2.md`. Do not deploy the intermediate build; migrations 08–10 are reserved for later coordinated testing.

## Booksty 2.0
Use the single cumulative migration and deployment instructions in the outer 2.0 release bundle. Older SQL files retained here are historical and must not be rerun individually. Cloud sync uses revision checks, and conflicting local/cloud snapshots are preserved before choosing a version. Android APK and real Supabase integration require verification before production deployment.

## Обновление Booksty 3.2.1 — прикрепление FB2 к уже читаемой книге

Открой «Мои книги» → выбери книгу со статусом «Читаю» → «Прикрепить FB2» → выбери файл. Если у книги есть прогресс, появится выбор «Продолжить с N%» или «С начала». Оба пути сохраняют предыдущие XP, прогресс и историю. При продолжении Booksty сопоставит процент книги с ближайшим текстовым фрагментом FB2. «С начала» не начислит повторный XP за уже учтённый отрезок.

Полная информация и ограничения — в `CHANGELOG-3.2.1.md`. Новых SQL-миграций нет. Для установки поверх старой Android-версии требуется прежний ключ подписи.
