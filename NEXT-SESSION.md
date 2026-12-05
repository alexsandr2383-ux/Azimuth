# Азимут — памятка для новой сессии

Состояние на 2026-12-06, 00:00 (HEAD `9a3e600`). Хроника — `PROGRESS.md`,
аудит — `AUDIT-2026-12-05.md`.

## Версия и состояние

- Последний релиз: **0.9.2** (versionCode 27), tag `v0.9.2`, ассеты на GitHub.
- В `main` накопились **нерелизные** изменения: слой уклонов, стрелка/зум на десктопе,
  корзина с мультивыбором, одно меню «Журнал», отдельный экран «Планирование маршрута»,
  «Поделиться» (текст + фото, плашка на ПК), самовосстановление индекса треков,
  три спутниковых источника, ночная карта CARTO, OpenSeaMap, файловый лог на ПК,
  DEM/OSM в загрузке района и починка Overpass.
- Версия в коде: `AppInfo.kt` = 0.9.2/27. Для релиза поднять до 0.9.3/28.
- Стек: Kotlin 2.3.21, AGP 9.5.3, Gradle 9.9.3, Compose MP 1.12.2, compileSdk 37 (+minor 1 у app).
- Тесты: **211 desktop + 4 Android**, 0 падений; ktlint/detekt зелёные.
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

Артефакты 0.9.2 — в `dist/` (gitignore). ПК-приложение обновляется так: `createDistributable`,
затем robocopy `composeApp\build\compose\binaries\main\app\Azimuth` → `D:\Azimut\app\Azimuth`
(перед копированием закрыть запущенный `Azimuth.exe`, иначе robocopy/сборка падают).

## Где что установлено (2026-12-06, 00:00, HEAD `9a3e600`)

- **Телефон**: debug 0.9.2, `adb install -r` после последней правки слоёв (≈23:05).
- **ПК**: `D:\Azimut\app\Azimuth` обновлён там же, приложение запущено. Старая копия —
  `D:\Azimut\app\Azimuth-old`.

## Телефон

- KingKong Star, Android 15, Wi-Fi adb: `adb connect 192.168.0.103:5555`.
- Логи ПК: `Documents\Azimut\NavData\logs\azimut.log` (ротация `azimut.log.1`, 2 МБ).
- DEM на ПК: `N44E038.tif` и `N44E039.tif` (GLO-30, читаются корректно); на телефоне
  DEM надо скачивать заново — старый `.hgt` мог быть скачан битым.
- Скриншоты — только на ПК; на телефон файлы не класть.

## Что незакрыто (по важности)

1. **Цвета уклонов на устройстве.** Открыть на телефоне именно **записанный трек** из журнала
   (планы рисуются линией маршрута и в палитру не входят). Если линия цветная — закрыть вопрос;
   если нет — красить планы/маршруты по `<ele>`.
2. **«Выйти отсюда» → ближайшая дорога**: нужен офлайн-поиск ближайшего road-сегмента
   (MapLibre `queryRenderedFeatures` на Android + аналог на десктопе); «Без троп» уже есть.
3. **Фото точек из интернета**: Wikimedia Commons (гео-поиск, без ключа) → скачивание в
   `NavData/photos` с автором/лицензией; затем третья галочка «Фото точек» в загрузке
   района/полосы. Космоснимки/JS-API — **закрыто** (нет apikey, JS-ключ плитку не пускает).
4. **Зоны OSM** зависят от серверов: `maps.mail.ru` первый и рабочий, но отдаёт 504 под
   нагрузкой; `overpass-api.de` — 502, `kumi`/`private.coffee` — HTML-ошибка со статусом 200,
   `osm.ch` — пустая база. Код уже различает эти случаи и делает 3 прохода; если снова пусто —
   смотреть, что отвечают зеркала.
5. Полевые проверки: маршрут BRouter, DEM-импорт, синк на release; 8-часовая запись.

## Ближайшие шаги

- Проверить на телефоне: записанный трек (цвета), «Планирование маршрута», Sentinel-2,
  ночную карту, «Поделиться» с фото.
- Затем — ближайшая дорога в «Выйти отсюда».
- После проверок — релиз 0.9.3 (поднять `AppInfo`, пересобрать `dist/`, тег, gh release).
