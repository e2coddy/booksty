# Разработка Booksty

## Android

Стек исходников: Kotlin 2.4.21 (Compose plugin), Android Gradle Plugin 9.1.1, Gradle 9.3.1, Jetpack Compose Material 3, Room, Moshi, coroutines, Coil, CameraX, OCR Tesseract4Android, ML Kit barcode scanning. Версии заданы в gradle/libs.versions.toml и app/build.gradle.kts. compileSdk 36.1, targetSdk 36, minSdk 24, универсальные ABI (ARM64/ARMv7/x86_64/x86). Gradle Wrapper включает официальный JAR, контрольную сумму дистрибутива и скрипты; дистрибутив и зависимости скачиваются при первом запуске. JDK — встроенный Android Studio или совместимый JDK, Wrapper проверялся с JDK 21. Не изменять applicationId при обновлении существующего приложения.

### Где код (от android/app/src/main/java/com/example/)

| Файл/путь | Ответственность |
|---|---|
| MainActivity.kt, ui/BooknestApp.kt | старт, навигация, основные экраны |
| ui/viewmodel/BooknestViewModel.kt | состояние системы, действия, координация облачной синхронизации, чтение |
| data/repository/BooknestRepository.kt | транзакции с книгами, чтением, XP, питомцами, импорт/объединение облачных снимков |
| data/local/BooknestDatabase.kt | Room booknest.db, версия 4, миграции 1→2→3→4. Не использовать destructive migration. |
| data/local/BookEntity.kt, AppStateEntity.kt | локальные таблицы books и app_state; вычисляемый прогресс через общий объём чтения и историю |
| data/local/ReadingHistory.kt, ReadingInsights.kt | форматы событий, статистика, таймер |
| data/model/PetModels.kt, PetXpLedger.kt, PetMood.kt | питомцы, стадии, экипировка, расчёт XP и эмоции |
| data/model/CloudRecordMerge.kt, CloudSyncPlan.kt | слияние, выбор действий при разных revision/digest |
| data/local/BackupManager.kt, CloudDocument.kt, data/model/BackupModels.kt | формат резервной копии и V3 JSON, совместимость со старыми ZIP |
| data/local/CoverStorageManager.kt, CloudCoverCache.kt | локальные и облачные файлы обложек |
| data/remote/BookstyApi.kt, SecureSessionStore.kt | Supabase REST, RPC, Auth, сессия, загрузка/копирование фотографий |
| data/remote/BookCatalog.kt, OpenLibrary.kt, CatalogModels.kt | поиск по названию/ISBN; Open Library и поддержка Google Books |
| ui/screens/LibraryScreen.kt, PhysicalBookcase.kt, BookSpineSizing.kt, ShelfEdgeScroll.kt | полки, книги, единая геометрия, drag&drop и автопрокрутка |
| ui/components/BookEditorDialog.kt, BookDetailsDialog.kt, BookPhotoScanner.kt, BookCropMath.kt | редактирование, прикрепление FB2, фотографии и кадрирование, OCR/штрихкод |
| ui/screens/Fb2ReaderDialog.kt, Fb2InkLayer.kt | читалка, настройки, горизонтальные/вертикальные листания, ползунок, оглавление, рукописный слой |
| data/reader/Fb2ReaderData.kt, Fb2Paging.kt, Fb2InkStore.kt | FB2/.fb2.zip, парсинг иллюстраций и форматирования, пагинация, текстовые якоря, оглавление, high-water защита XP |
| ui/screens/SocialScreen.kt, ProfileScreen.kt, CloudBackupPanel.kt | друзья, приватность, копирование книг, вход и облачные копии |
| ui/screens/PetScreen.kt, PetWorldPanel.kt, ui/components/PetFace.kt, DragonArtwork.kt, MythicalArtwork.kt | питомцы, домик, анимации и аксессуары |
| ui/screens/StatsScreen.kt, ReadingDiaryPanel.kt, ReadingInsightsPanel.kt, ReadingRewards.kt | статистика, дневник, награды |
| ui/theme/ | цветовые темы, шрифты/палитра |
| widget/ | нативные виджеты питомца и текущей книги |
| app/src/main/res и assets | иконки, Android assets, языковые данные OCR, ресурсы |
| app/src/test, tests/, tools/ | JUnit, JVM smoke tests и тестовые FB2, скрипт проверки ABI APK |

### Сборка

1. Распаковать в новую папку без наложения на старые версии. Открыть в Android Studio **android/**, рядом должны лежать settings.gradle.kts, gradle.properties, gradlew.bat, app/.
2. Проверить SDK Android 36.1 и Gradle JDK в IDE. Дождаться Gradle Sync.
3. В меню Build → Generate Bundle(s) / APK(s) → Generate APK(s) (названия зависят от IDE), или в Windows запустить android/BUILD-BOOKSTY-APK.cmd. Альтернатива в терминале из android/: `.\gradlew.bat :app:assembleDebug`.
4. Debug APK ожидается в app/build/outputs/apk/debug/app-debug.apk. В исходниках последней версии, если корневой debug.keystore имеется, используется он, иначе стандартный debug ключ Android SDK. Секретный ключ не включён в архив. Для обновления уже установленной программы APK должен быть подписан той же подписью. Скопируй оригинальный debug.keystore, если старое приложение установлено с ним, или собери release с исходным release-ключом. Не удалять приложение при несовпадении подписи.
5. Если OutOfMemoryError: корневой gradle.properties уже содержит heap 4g, work max 2, parallel=false. При 16+ ГБ RAM можно увеличить heap после диагностики. Не путать с gradle/wrapper/gradle-wrapper.properties.
6. Model query failed / Detected location: RU относится к ИИ Gemini, не к Gradle. Для компиляции не нужен чат ИИ. Смотри Build Output или BOOKSTY-BUILD-LOG.txt.
7. Проверить package ID, versionCode, ABI и подпись перед установкой. Полноценная сборка 3.3.5 не подтверждена; это не рабочий APK. Нельзя считать каждый Kotlin/Compose сценарий проверенным только по успешному запуску Gradle.

## Веб-сайт

Это обычный статический сайт без Node bundler. В `web/`:
- index.html — разметка, точка входа; style.css — оформление, полки и темы; icon.png — иконка; _headers — настройки Cloudflare Pages.
- app.js — маршрутизация вкладок, Auth, обработчики и облачная синхронизация, состояние проекта.
- cloud-rpc.js — запись и квитанции операций, загрузка обложек.
- library.js — каталог, карточки/редактор, поиск книг.
- model.js — статусы, форматы, прогресс, модели и история.
- experience.js — питомец, экипировка, цели, статистика и дневник.
- social.js — друзья/марафоны/настройки приватности.
- friend-shelves.js, friend-cover-store.js — разрешённые фото друга.
- shelves.js, shelf-view.js, shelf-auto-scroll.js, spine-store.js, photo-crop.js — физические полки, перетаскивание, корешки и кадрирование.
- zip.js — старый транспорт/импорт резервных копий.

Локальный просмотр: из web/ выполнить `python -m http.server 8000`, открыть http://localhost:8000. При этом Edge Function может отвергать CORS с localhost (production Origin закреплён); не ослаблять защиту для production. Для теста сетевых функций используй отдельное тестовое окружение с согласованным CORS/Auth, без записи в действующую базу. Для публикации на Cloudflare Pages: Direct Upload содержимого web/ (index.html в корне, без README при публикации) в существующий проект; сначала Preview/тестовая копия. Не создавать другой сайт только для обновления. Проверять, что версии импортов ?v= обновлены после изменений, и сбросить кеш страницы.

Web 3.1.5 не содержит встроенную Android-читалку/виджеты. Полное функциональное соответствие нужно реализовывать отдельно. Текущий код не менять ради «паритета» без согласованных требований.

## Правила развития

- Хранить Android, Web, backend в одном приватном репозитории с раздельными папками. Версии и миграции фиксировать Git-коммитом.
- Не удалять старые SQL из истории, не изменять уже применённые миграции; новую миграцию писать новым файлом, проверять на копии Supabase.
- Сохранить UUID и model DTO; не писать прямой UPDATE агрегатов XP/страниц без учёта истории, ревизий, квитанций и конфликтов.
- Форматы чтения: paper / phone / reader. Бумага — 3 XP/страницу; электронное устройство — 1 XP на страницу нормализованного электронного издания с меньшим объёмом, при двух устройствах коэффициент min(total) / total. Окончательная формула/бонусы — BookEntity, ReadingHistory, PetXpLedger, серверные booksty_web_* и тесты. Нельзя менять коэффициент в одном клиенте, оставив другой прежним.
- Эволюция питомца: 14 стадий, верхний порог 30000 XP, коллекция, выбор нового яйца; подтверждать детали по PetModels и серверным функциям, а не только по этой памятке.
- FB2: текущее чтение должно засчитывать новый диапазон; переходы вперёд через slider/оглавление засчитываются, повторное открытие и возврат назад не должны давать XP повторно. История и high-water должны сохраняться.
- Не допускать публичного открытия Storage ради отображения картинок. Копирование фото друга только с отдельным согласием.
- Не использовать production для экспериментов с SQL; тестировать на двух отдельных пользователях и двух устройствах.

## Чек-лист перед релизом

1. Gradle sync, assembleDebug, unit tests; проверка реального Android 14 и ARM64.
2. Обновление поверх прежнего APK с исходным ключом и сохранение локальных данных.
3. FB2 текст/иллюстрации, верх/низ, нумерация, настройка, быстрый переход, оглавление, повторный переход без XP, поворот и изменение шрифта, рукописные заметки.
4. Бумага/телефон/ридер, переходы по страницам, коррекция, завершение книги, смена питомца, история/статистика.
5. Android→Web и Web→Android с выключенным телефоном; параллельные изменения двух устройств, retry команды, конфликт без потерь.
6. Реальные корешки/обложки, фото/кадрирование/сканирование, перетаскивание на полку вне видимой области.
7. Два аккаунта: собственные изображения, просмотр полок только с разрешением, копирование только с отдельным согласием и независимое хранение, восстановление на новом телефоне.
8. Проверить отказ 401/403 для неправильного аккаунта, старые backup и новые, не потерять историю XP.
9. Web JS, доступ к RPC, ошибка Storage/повтор загрузки, темная/светлая темы, мобильный экран. Не публиковать пока проверки не пройдены.
