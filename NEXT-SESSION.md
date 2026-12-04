# Азимут — памятка для следующей сессии

Состояние на 2026-12-04, конец сессии. Подробная хроника — в `PROGRESS.md`,
исторический аудит — в `AUDIT.md`.

## Где что

- Проект: `D:\1_My_Project\Azimut_2` (KMP + Compose, Android + Windows desktop; iOS нет).
- Версия: **0.5.5**, versionCode 14, единый источник — `AppInfo.kt`.
- Репозиторий: https://github.com/alexsandr2383-ux/Azimuth, ветка `main`.
- Релизы: v0.5.1 … **v0.5.5** (последний: https://github.com/alexsandr2383-ux/Azimuth/releases/tag/v0.5.5).
- Инструменты: `tools/azimut_bot.py` (DEM/POI/mbtiles), **`tools/obf2gpx.py`** (POI из карт OsmAnd, см. `tools/OBF2GPX.md`).
- Архив неиспользуемого: `хлам/` — **не читать и не сканировать** без явной ссылки.
- Старая копия `D:\Azimut-Dev` и `D:\Azimut` — не трогать, работаем только в `Azimut_2`.

## Сборка и тесты

```powershell
$env:GRADLE_USER_HOME='D:\1_My_Project\Azimut_2\.gradle-home'
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
cd D:\1_My_Project\Azimut_2
.\gradlew.bat :composeApp:desktopTest --console=plain      # 143 теста, ~30 с
.\gradlew.bat :composeApp:assembleDebug                    # APK debug
.\gradlew.bat :composeApp:assembleRelease                  # подписанный APK
```
JDK 21 обязателен (`jpackage` в Android Studio JBR отсутствует). Кириллица в
`C:\Users\...\.gradle` ломает тестовый воркер — поэтому отдельный `.gradle-home`.

## Телефон

- Устройство: KingKong Star, серийник `KKS230714002554`, Android 15 (targetSdk 35).
- Данные: `/sdcard/Android/data/ru.azimut.app/files/NavData/`.
- Подключение по USB работает; по Wi-Fi: один раз `adb -s KKS230714002554 tcpip 5555`,
  затем `adb connect <ip>:5555` (IP смотреть в `ip -f inet addr show wlan0`).
  На момент записи телефон к adb не подключён.
- На телефоне стоит **debug 0.5.4**; release-APK поверх debug не ставится
  (разные подписи) — нужна переустановка с бэкапом `NavData`.
- Проверка после установки: `adb -s ... logcat -d -s AndroidRuntime:E` (падать не должно).

## Что сделано в последних сессиях

1. **0.5.3** — фиксы аудита: DEM (`GDAL_NODATA` ASCII, sentinel-высоты, predictor 2),
   световой день (−0.833° вместо калибровки по горизонту), синк (проверка содержимого,
   baseline после успеха, валидация путей, MKCOL и namespace WebDAV), автосейв чанками.
2. **0.5.4** — импорт: `.wpt` (windows-1251), `.osf` (архив OsmAnd), «Поделиться → Азимут»,
   наборы импорта (`Waypoint.source`, фильтр в «Точках»), типы `cache`/`competition`
   с иконками, раздел «На карте» (POI/треки), сохранение показа треков, тап по карте
   открывает карточку места, эндуро больше не едет по тротуарам, справка про OsmAnd.
3. **0.5.5** — фиксы ревью: лимит 12 треков при «показать все», «скрыть все» сбрасывает
   ведомый трек, переключатели журнала персистятся, удаление трека чистит набор,
   импорт помечает файл только при успехе, список журнала обновляется сразу,
   «Поделиться» (имя, мультивыбор, 64 МБ, temp-файл), `.osf` — только GPX до 32 МБ,
   автоскан `.osf`/`.mbtiles` по размеру, Overpass: 5 зеркал, EMPTY/busy различаются.
4. **Инструмент ПК**: `tools/obf2gpx.py` — POI из `.obf` OsmAnd в GPX. Проверено на
   `Russia_adygeya_asia.obf`: 15 528 точек, категории раскладываются по типам Азимута.

## Что осталось (по приоритету)

**P1 — требует устройства/проверки:**
- Виджет записи на Android 12+: `startForegroundService` из broadcast падает
  (`RecordingWidgetProvider.kt:52`), нужен запуск через активити/уведомление и FINE-локация.
- `MANAGE_EXTERNAL_STORAGE` — блокер Google Play (нужен SAF или debug-вариант).
- Проверить на телефоне: «Поделиться → Азимут» (0.5.5), переключатели «На карте»,
  сохранение показа треков после перезапуска, импорт `.osf`/`.wpt`, «POI этой области»
  при живом Overpass.
- Полевые проверки из аудита: 8-часовая запись, восстановление автосейва, реальный
  тайл Copernicus, LAN-синк Android ↔ Windows.

**Хвосты ревью (мелкие, но реальные):**
- `MainActivity.recreate()` после шаринга: заменить на сигнал «пересканировать»
  (двойная инициализация App, ломается экран следования).
- `WptReader.kt:40` — id без источника: точки из двух файлов с одинаковыми координатами
  затирают друг друга.
- `PointsIO` при импорте `.osf` через «Точки» теряет треки (импортировать оба или предупредить).
- `reloadData` (App.kt) не чистит `shownTrackIds`; `onHideAllTracks` не сбрасывает
  `following` в некоторых путях.

**План после 1.0:**
- R8/`shrinkResources` (APK 53 МБ), разрез `MapScreen` (≈1900 строк) и `SettingsScreen`
  (≈1400), Android-тесты (сейчас 0, только desktopTest), ktlint/detekt в CI.
- Подписи на карте (имя/описание при зуме): два подхода ломали слой маркеров на
  MapLibre 0.0.3 — нужен разбор `glyphs` или оверлей в Compose.
- Погода на 2–3 дня, экспериментальные участки Сусанина, синк через облако/QR/SSID.

## Данные и артефакты

- `D:\1_My_Project\azimut-poi-adygea.gpx` — 15 528 POI Адыгеи (для импорта).
- Для Краснодарского края нужен `Russia_krasnodar_asia.obf` с телефона:
  `python tools\obf2gpx.py <файл> -o azimut-poi-krasnodar.gpx --bbox 43.4,36.6,46.7,41.6`.
- Бэкап удалённых тестовых точек: `D:\1_My_Project\_points_final_backup.json`.
- Release-APK: `D:\1_My_Project\Azimuth-0.5.5.apk` (и предыдущие версии рядом).

## Правила

- Не трогать `хлам/`, `keystore.properties`, `local.properties`; не коммитить APK и бэкапы.
- Release делать только с зелёными тестами: версия в `AppInfo.kt` → тесты → `assembleRelease`
  → проверить подпись (`b372bcde…ffa7`) → тег `vX.Y.Z` → `gh release create`.
- Правки исходников только через UTF-8 (PowerShell `Get-Content` без `-Encoding UTF8`
  ломает кириллицу — уже случалось).

## Десктоп: состояние на 2026-12-04

**Готово:** экран «Инструменты» (`≡ → Приложение → Инструменты`, только Windows) —
пакетный импорт папки (прогресс/отмена/отчёт об ошибках), экспорт точек в
GPX/CSV/GeoJSON/KML, массовый экспорт треков в папку, импорт `.mbtiles` и
конвертация `.sqlitedb`/`.gpkg`, **POI из карты OsmAnd `.obf`** (до 400 самых
заметных на категорию, с разбивкой). Читатель `.obf` — `core/import/ObfReader.kt`
(сверен с Python-эталоном: 15 531 точка Адыгеи, 124 613 Краснодара).
Автоскан десктопа больше не трогает собственную `NavData`.

**Сборка десктопа:** `.\gradlew.bat :composeApp:createDistributable` →
`composeApp\build\compose\binaries\main\app\Azimuth\Azimuth.exe`; установщики —
`packageExe`/`packageMsi` (MSI требует WiX). Данные: `%USERPROFILE%\Documents\Azimut\NavData`.

**Разрывы десктопа с Android (следующие шаги):**
1. Датчики: компас/барометр/спутники — `PlatformHeading/Barometer` пустые (P2).
2. Запись в фоне: держится только пока жив процесс (иконка в трее помогает) (P2).
3. Жест вращения карты и компас — сейчас только «по курсу» программно (P2).
4. Геокодинг/поиск по названию — есть только координаты и локальные имена (P3).
5. «Поделиться» — через буфер, камеры нет (P3).
6. Сборка установщиков MSI/EXE из 0.5.5 (артефакты старых версий лежат в `D:\Azimut\dist`).

**Хвосты Android из отладки:** выбросы высоты в карточке трека (набор −84 м),
жёсткие цвета меню карты в тёмной теме, обрезанное имя трека в нижней панели,
`PhoneScan` импортирует собственные экспорты из Download, сдвиг заголовка «Точки».
