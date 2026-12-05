# Азимут — памятка для новой сессии

Состояние на 2026-12-05, 21:25 (перед перезагрузкой ПК). Хроника — `PROGRESS.md`,
аудит — `AUDIT-2026-12-05.md`.

## Версия и состояние

- Последний релиз: **0.9.2** (versionCode 27), tag `v0.9.2`, ассеты на GitHub.
- Ветка `main` ушла вперёд: `14cbf7d` и новее — **нерелизные** изменения (slope overlay,
  стрелка и зум на десктопе, Robolectric-тесты, правки раскраски уклонов).
- Версия в коде: `AppInfo.kt` = 0.9.2/27. Для следующего релиза поднять до 0.9.3/28.
- Стек: Kotlin 2.3.21, AGP 9.5.3, Gradle 9.9.3, Compose MP 1.12.2, compileSdk 37 (+minor 1 у app).
- Модули: `:composeApp` — KMP-библиотека (common/jvm/android/desktop) и Compose Desktop;
  `:androidApp` — манифест, res, MainActivity, TrackingService, виджет, подпись, R8.
- Тесты: **203 desktop + 4 Android = 207**, 0 падений; ktlint/detekt зелёные.
- Подпись APK неизменна: SHA-256 `b372bcde…ffa7`.

## Сборка

```powershell
$env:GRADLE_USER_HOME='D:\1_My_Project\Azimut_2\.gradle-home'
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
cd D:\1_My_Project\Azimut_2
.\gradlew.bat :composeApp:desktopTest :androidApp:testDebugUnitTest
.\gradlew.bat :composeApp:ktlintCheck :composeApp:detekt :androidApp:ktlintCheck :androidApp:detekt
.\gradlew.bat :androidApp:assembleDebug :androidApp:assembleRelease :androidApp:bundleRelease
.\gradlew.bat :composeApp:createDistributable :composeApp:packageExe :composeApp:packageMsi
```

Артефакты 0.9.2 — в `dist/` (gitignore): APK 24,3 МБ, AAB 14,2 МБ, MSI/EXE/portable ZIP.

## Где что установлено (2026-12-05, 21:43, HEAD `3f3583e`)

- **Телефон**: debug 0.9.2, переустановлен в 21:41 вместе с защитой удаления треков.
- **ПК**: `D:\Azimut\app\Azimuth` обновлён в 21:41 (стрелка, индикатор зума, уменьшенные POI,
  защита удаления). Старая копия — `D:\Azimut\app\Azimuth-old`.

- `dist/Azimuth-0.9.2.*` пересобраны из текущего `main` (MSI/EXE/portable ZIP, 21:34).
- После будущего изменения кода: `assembleDebug` → `adb install -r`, и для ПК — `createDistributable`
  + скопировать `composeApp/build/compose/binaries/main/app/Azimuth` в `D:\Azimut\app\Azimuth`.

## Телефон

- KingKong Star, Android 15, Wi-Fi adb: `adb connect 192.168.0.103:5555`.
- Стоит **debug 0.9.2** с кодом до `d4ee585`; после перезагрузки пересобрать и поставить заново
  (`:androidApp:assembleDebug`), чтобы попала стрелка курса на десктопе/последние правки.
- DEM только один тайл — `N44E038` (Краснодарский край). В других районах раскраска уклонов
  возможна только по записанным высотам `<ele>`.
- Мои скриншоты и `ui.xml` с телефона удалены; снимать только на ПК.

## Что незакрыто (по важности)

1. **Цвета уклонов на устройстве.** Градиенты считаются (`track=6654 grades=6653`), слои по
   четырём корзинам создаются, но на телефоне линия трека/плана остаётся оранжевой. Открытый
   владельцем объект был **планом** (рисуется линией маршрута, палитра к нему не применяется).
   Нужно: проверить записанный трек из журнала на устройстве и решить — красить ли планы/маршруты.
2. **«Выйти отсюда» → ближайшая дорога**: сейчас цели только база/точка сбора/последняя точка
   трека. Нужен офлайн-поиск ближайшего road-сегмента (+ альтернатива «без троп» уже есть).
3. **Зоны запретов**: пункт «Данные района» работает, но скачивание зон вернуло пусто и без
   видимого сообщения — проверить на устройстве с сетью.
4. **Удаление трека** — проверено на реальных данных ПК (2026-12-05, вечер): «мёртвых» строк в
   индексе нет, корзина пополняется; код корректен. Попутно найден и исправлен другой баг: 5 `.gpx`
   не было в `tracks/index.json` и они не показывались в журнале; теперь `rebuildIfStale()` при
   старте досыпает такие файлы (`reconcileMissingFiles`), на ПК индекс восстановлен 37/37.
5. Полевые проверки: маршрут BRouter, DEM-импорт, синк на release; 8-часовая запись.

## Ближайшие шаги

- Пересобрать и поставить debug на телефон, открыть **записанный трек** (не план) из журнала,
  убедиться, что линия цветная; при необходимости — красить планы по `<ele>`.
- Затем ближайшая дорога в «Выйти отсюда».
- После проверки — релиз 0.9.3 (поднять `AppInfo`, тег, gh release).
