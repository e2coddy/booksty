# Booksty 3.3.5 — Android Studio + Gradle Wrapper 9.3.1

В архиве полный проект и официальный Gradle Wrapper: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`. Отдельная установка Wrapper не нужна.

## Открытие в Android Studio
1. Распакуйте ZIP в новую папку (например, C:\Projects\Booksty-3.3.5).
2. Android Studio → File → Open → выберите распакованную папку, где лежат settings.gradle.kts и app.
3. Используйте Gradle Wrapper проекта и встроенный JDK Android Studio (JDK 17 или совместимый более новый). Проверьте SDK Android 36.1.
4. Дождитесь Gradle Sync. При первом запуске Gradle автоматически скачает дистрибутив 9.3.1 и зависимости; понадобится доступ к репозиториям.
5. Для тестовой сборки на Windows можно дважды нажать BUILD-BOOKSTY-APK.cmd. Скрипт проверит Wrapper и использует существующий корневой debug.keystore, если он присутствует, иначе стандартную отладочную подпись Android Studio; выведет журнал сборки.

Для обновления установленного приложения без потери данных используйте оригинальную подпись APK. Не удаляйте установленный Booksty ради установки debug-сборки.

## Проверка упаковки
- Версия приложения: 3.3.5, versionCode 44, applicationId без изменений.
- Wrapper JAR — официальный файл Gradle 9.3.1, SHA-256 b3a875ddc1f044746e1b1a55f645584505f4a10438c1afea9f15e92a7c42ec13.
- SHA-256 дистрибутива закреплён в gradle-wrapper.properties.
- Команда ./gradlew --version успешно запустила Gradle 9.3.1 на JDK 21.
- Полноценная сборка Android APK не подтверждена: Gradle в данной среде не смог загрузить плагин Android 9.1.1, Android SDK отсутствует.
- Удалён необязательный плагин автоматической загрузки JDK (Foojay); используется установленный JDK Android Studio.
- Дополнительных SQL изменений нет.
- Ошибка Android Studio AI о доступности региона не относится к Gradle.

## Исправление Java heap space
Лимит памяти Gradle увеличен до 4 ГБ, число рабочих процессов ограничено двумя. Распакуйте этот архив в новую пустую папку. Корневой gradle.properties лежит рядом с settings.gradle.kts и gradlew.bat, не внутри public и не внутри gradle/wrapper. Если на компьютере 16 ГБ ОЗУ или больше и ошибка сохраняется, можно увеличить -Xmx4g до -Xmx6g. APK не собран в этой среде.

## Исправление validateSigningDebug
Если в старом проекте имеется debug.keystore, скопируйте его из старого проекта в корень нового (рядом с gradlew.bat). Без него для debug будет автоматически использована стандартная подпись Android SDK (%USERPROFILE%\.android\debug.keystore). Не создавайте другой ключ для обновления уже установленной программы, если её подпись отличается. Конфигурация release и applicationId сохранены. APK в этой среде не собран.
