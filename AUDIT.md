# Аудит «Азимут» — 2026-12-03

Объект: `D:\1_My_Project\Azimut_2`, HEAD `ce0956d`, версия 0.5.1 (versionCode 10), ветка `main` (+5 незапушенных коммитов, 1 untracked — `.tmp/`).
Релиз опубликован: **v0.5.1**, коммит `77365cd` (21.11.2026), APK 55.9 MB, release-подпись, сертификат `b372bcde…ffa7` — https://github.com/alexsandr2383-ux/Azimuth/releases/tag/v0.5.1. Локальная копия **новее опубликованного на 5 коммитов** (22–29.11), но версия не поднята и коммиты не запушены.
Требования: `D:\Azimut\промт_Азимут.txt`. Предыдущий аудит: `prompt_azimuth_audit.json` (2026-11-15, 0.4.1, F-01…F-20).
Метод: 4 параллельных агента (код/качество, GIS, матрица требований, сборка) + личная перепроверка ключевых P1 по коду.

## 1. Сборка и тесты (свежий прогон, этот аудит)

| Шаг | Результат |
|---|---|
| `desktopTest` | **BUILD SUCCESSFUL**, 1 м 28 с, 27 сьютов / **104 теста, 0 failures, 0 errors, 0 skipped** |
| `assembleDebug` | **BUILD SUCCESSFUL**, 1 м 46 с, `composeApp/build/outputs/apk/debug/composeApp-debug.apk` — 59.6 MB |
| Release APK | 53.3 MB (22.11.2026), `isMinifyEnabled = false` |
| Опубликовано на GitHub | v0.5.1 = `77365cd` (21.11), APK 55.9 MB; локально — 5 коммитов поверх, версия всё ещё 0.5.1 |
| Окружение | JDK 21.0.13.1 Temurin, Gradle 8.11.1, `GRADLE_USER_HOME=D:\1_My_Project\Azimut_2\.gradle-home` |

Дефект «Process 'Gradle Test Executor' finished with non-zero exit value 1», зафиксированный в PROGRESS.md, **не воспроизвёлся** — тесты проходят чисто.
Записывать на `D:` можно только с расширенными правами (песочница DSH по умолчанию — workspace-write): и сборка, и правки требуют `danger-full-access`.

Объём кода: 25 851 LOC Kotlin, 197 файлов (common 104 / android 35 / desktop 32 / test 26). .git — 3.1 MB.

## 2. Вердикты по прошлому аудиту (F-01…F-20)

| ID | Вердикт | Комментарий |
|---|---|---|
| F-01 remote/CI | опровергнуто | origin — публичный GitHub, CI есть; но 5 коммитов не запушены |
| F-02 cleartext HTTP | частично | `network_security_config.xml` есть, cleartext разрешён глобально (нужен LAN) — риск остаётся |
| F-03 iosMain пуст | подтверждено | каталога `iosMain` нет вовсе, при этом About/AZIMUT-DEV заявляют iOS 15 |
| F-04 версии рассинхронизированы | частично | `AppInfo.kt` — единственный источник; опубликован v0.5.1 (`77365cd`), локально +5 коммитов **без смены версии** |
| F-05 версия в трёх UI-файлах | опровергнуто | берётся из `AppInfo` |
| F-06 god-objects | подтверждено | хуже: `MapScreen` 1 composable = 1886 строк, `SettingsScreen` 1372, `JournalScreen` 748, `App.kt` 642 |
| F-07 тесты только desktop | подтверждено | 104 desktop, **0 Android-тестов** (`androidUnitTest`/`androidTest` нет), CI без release-ветки |
| F-08 .git 533 MB | опровергнуто | 3.1 MB; 1320 loose-объектов, pack отсутствует — `git gc` |
| F-09 сборка привязана к машине | частично | tmpdir убран из gradle.properties, CI на Linux зелёный; `GRADLE_USER_HOME` всё ещё нужен из-за кириллицы в профиле |
| F-10 нет signingConfig/minify | частично | подпись есть (keystore.properties + env в CI, секретов в git нет); R8/shrinkResources выключены |
| F-11 SecretStore ключ рядом с данными | не проверялось | без изменений по коду не оценивал |
| F-12 docs регенерируются вручную | не проверялось | — |
| F-13 TODO/`!!`/runBlocking | подтверждено | 92 TODO/FIXME, 40 `!!`, 11 `runBlocking` (было 89/48/9) |
| F-14 кириллица/mojibake | частично | файлы в UTF-8 корректны, но регресс уже случался (`e5b6110`, «?» в UI); PowerShell-вывод кодировку искажает |
| F-15 нет линтера | подтверждено | ни ktlint, ни detekt, ни coverage |
| F-16 docs ≠ код | подтверждено | 5 расхождений, см. §4 |
| F-17 ru/en справка расходятся | подтверждено | ru-справка отрицает SOS-панель, en — обещает её |
| F-18 O(N×M) сравнение треков | не проверялось | тест `TrackCompareTest` есть |
| F-19 FuelRange reserve на вершинах | не проверялось | тест `FuelRangeTest` есть |
| F-20 две рабочие копии | подтверждено | живы `D:\Azimut-Dev` и `D:\Azimut` |

## 3. Findings

### P0 — до следующего релиза

Нет находок уровня «немедленная потеря данных у пользователя». Ближе всего к P0 — блок 1–2 (неверный DEM) и 3 (синк теряет файлы): испорченные высоты уходят в трек, анализ, световой день и PDF.

### P1 — обязательно в 1.0

1. **Световой день: самокалибровка гасит рельеф.** `core/astro/TerrainDaylight.kt:171` — `offset = elev_nom − horizon(az_nom)` вычитает высоту хребта ровно в азимуте события, поэтому ровный хребет в секторе восхода/заката **не сдвигает время**, а локальный хребет в азимуте восхода работает «наоборот» (порог становится `horizon − offset`). Правильно: `offset` = только рефракция (−0.83°), сравнение `elev > horizon(az)` абсолютное; `SEARCH_WINDOW_MIN` уже 120, это ок. Проверено лично.
2. **DEM: `nodata` GeoTIFF не читается.** `core/dem/GeoTiffReader.kt:147` берёт тег 42113 через `firstDouble`, который понимает только DOUBLE(12), а GDAL пишет ASCII → всегда fallback −32768, тогда как у Copernicus/GDAL −32767/−9999; `DemTile.kt:43` сравнивает точно → пустоты превращаются в высоту −32767 м. Нужен ASCII-парсер и нормализация (−32767/−32768/255/NaN). Проверено лично.
3. **DEM: TIFF-predictor 2/3 декодируются неверно.** `GeoTiffReader.kt:213-241` — для 16 бит байты складываются без переноса разряда, для predictor 3 порядок «дельта → де-интерливинг» перевёрнут → пилообразные скачки высот ~256 м. Тестов нет.
4. **Синк: файл не синхронизируется никогда при равном размере.** `core/sync/SyncEngine.kt:107-115` — size совпал, hash разный (или hash пуст для файлов >512 КБ), mtime в пределах 500 мс → ни upload, ни download, ни конфликт. Плюс хеш — `String.hashCode()` только для ≤512 КБ.
5. **Синк: манифест сохраняется после неудачной передачи.** `SyncEngine.kt:210` — `saveManifest` безусловно, `write` может вернуть false → следующая попытка считает «не менялось».
6. **Синк: WebDAV без MKCOL и без проверки canonical-пути.** `WebDavStorage.kt:56-62` (PUT на свежий корень → 409) и `SyncEngine.kt:180` + `PlatformFiles.android.kt:46-48` — path traversal на приёме remote-листинга (в LAN-сервере проверка есть, в клиенте нет).
7. **WebDAV Basic-auth по cleartext.** `WebDavStorage.kt:24-29` + `res/xml/network_security_config.xml:5` — пароль уходит открытым текстом в любой сети.
8. **Автосейв трека O(N²).** `TrackRecorder.kt:195-197` + `Stores.kt:205-208` — полный GPX перезаписывается каждые 5 точек: на 10-часовом треке это ~5 МБ каждые 5 с → износ флеша и фризы. Нужен append-лог (.ndjson) со сборкой GPX на остановке.
9. **Android: старт записи из виджета на 12+ падает.** `widget/RecordingWidgetProvider.kt:52` — `startForegroundService` из broadcast → `ForegroundServiceStartNotAllowedException` (не перехвачено); вдобавок виджет пускает с COARSE, а `TrackingService.kt:147-153` молча `stopSelf` без FINE.
10. **`MANAGE_EXTERNAL_STORAGE`** (`AndroidManifest.xml:16`) нужен только для `phoneScan` (по умолчанию false) — Google Play отклонит без обоснования.
11. **Эндуро едет по тротуарам.** `assets/routing/enduro.brf:31,69` + `RouteAnalysis.kt:65` — footway/pedestrian/cycleway получают лишь штраф 1.6 вместо запрета; требование и юридическое предупреждение «ТРОПА» теряют смысл.
12. **God-objects и дублирование.** `MapScreen` 1886 строк, `SettingsScreen` 1372, `App.kt` 642; `RouteEngine` две копии по 113 строк (assets vs classpath), 4 actual-файла байт-в-байт (~181 LOC), третий загрузчик сегментов с другими таймаутами/UA и без `.tmp`-атомарности (`AreaDownload.desktop.kt:239-274`).
13. **Нет Android-тестов; terrain-тест фиктивен.** `AstroTest.kt:76-87` проверяет только `assertNotNull`, то есть ошибку P1-1 он пропускает.
14. **Пять коммитов исправлений не опубликованы, версия не поднята.** `main` = `77365cd` (v0.5.1) + 5 коммитов от 22–29.11: пустая запись без точек (`faf1352`), разрывы журнальных треков и кадрирование (`fc27d87`), побитые строки UI, потоковый импорт GPX/KML/TCX (`593b2f6`). У пользователей 0.5.1 этих фиксов нет, `versionName`/`versionCode` те же (0.5.1/10) — отличить сборки невозможно. Нужно: поднять версию (0.5.2/11), `git push`, тег `v0.5.2`, release-APK. (S)

### P2

- Hillshade: масштаб X завышен в 1/cos(lat) — `DemShade.kt:78-79` (делит на широтный `cellMeters`, `metersPerDegLon` вычислен и не используется) → ×1.41 на 45°, ×2 на 60°.
- Кэш hillshade игнорирует `hillshadeOpacity` (`DemShade.kt:40-42`, `MapScreen.kt:867-877`) — ползунок после первого рендера не действует.
- Профиль высот смешивает DEM и GPS-высоту в одном ряду (`TrackElevation.kt:42`) — фиктивные ±50 м набора; `maxGrade` практически всегда null (окно `dx≥15 м` при интервале 1 с).
- `poiAutoLoad=true` (дефолт) шлёт bbox в Overpass после сохранения области (`Models.kt:146`, `MapScreen.kt:936`) — расходится с заявлением «никакой телеметрии».
- Пустые `catch (_: Exception) {}` вокруг GPS-апдейтов (`TrackingService.kt:163,169`) — запись стартует, точек нет, ошибки нет.
- `runCatching` без логов на записи settings/points/index/trash (`Stores.kt:43,52,147,166`) — молчаливая потеря настроек.
- LAN-синк на Android — заглушка (`LanSyncService.android.kt:4`), но присутствует в UI; USB-синк = копирование папки; облако = только WebDAV (нет Drive/iCloud/Dropbox), нет QR и доверенных SSID.
- Overpass для ООПТ тянет только `way` (`OverpassZones.kt:30-35`) — крупные multipolygon-relations не попадают в слой.
- WebDAV-листинг привязан к префиксу `D:` (`WebDavStorage.kt:87-105`); `hasTileFor` не узнаёт Copernicus-имена (`DemTile.kt:129-134`); WebP-тайлы определяются как PNG (`TileDb.desktop.kt:120`).
- Полярный день: состояние считается по полуденной деклинации, события — по 6/18 ч (`SunTimes.kt:46-50` vs 66-88) — возможно `NORMAL` с null-событиями.
- Тяжёлая работа в composition на desktop: DEM→ImageBitmap в `remember` (`PlatformMap.desktop.kt:212-213`), `gradeBuckets` без remember (`JournalScreen.kt:487,878`), `knownMissing` без TTL, загрузка тайлов в обход `volunteerServerLimit`.
- Погода: `forecast_days=1` (`Weather.kt:49-57`) — сутки вместо требуемых 2–3.
- R8/shrinkResources выключены; debug APK 59.6 MB; CI без ktlint/detekt/coverage и без `assembleRelease` на PR.

### P3

- `absPath!!`/`connection!!` (NPE-риск), User-Agent с личным e-mail и версией 0.1 (`PlatformMap.desktop.kt:1727`, `PlatformHttp.desktop.kt:28`), Kotlin 2.1.0 / Compose MP 1.7.3, 92 TODO, `git gc` (1320 loose), 5 коммитов не запушены.

## 4. Соответствие требованиям (крупные блоки)

| Блок | Статус | Доказательство |
|---|---|---|
| Карты/слои (mbtiles, спутник, прозрачность, кэш) | частично | `MapLayersSheet.kt:99-107`, `MbTiles.kt:31`; `.sqlitedb/.gpkg` — отдельной кнопкой/автосканом, не в пикере |
| Импорт/автообнаружение | частично | `AutoScan.kt:31`, `PhoneScan.kt`, `TrackImport.kt:24`; нет единого списка с группировкой/фильтрами/хеш-дублями, нет импорта по ссылке/QR, нет `.osm.pbf/.map/.img` |
| Ориентация/компас | частично | `MapScreen.kt:199` — только course/north, режима «по компасу телефона» нет; склонение и сглаживание есть |
| DEM / рельеф / световой день | сделано, но некорректно | `TerrainDaylight.kt`, `DemSources.kt`; ошибки P1-1…P1-3 |
| Роутинг, профили, «ТРОПА» | сделано | `RouteModels.kt:92-124`, `MapRouteDialog.kt:383`; эндуро-фильтр мягкий (P1-11) |
| Запись трека в фоне | частично | `TrackingService.kt`, автосейв; 8 ч при выключенном экране не проверялись, автосейв O(N²), виджет сломан на 12+ |
| Ведение по треку | сделано | `MapScreen.kt:634-663`, проверено на телефоне (PROGRESS.md:40) |
| «Режим Сусанина» | частично | `SusaninWatch.kt:42-117`, счётчик, флаг в GPX; нет экспериментальных участков (жёлтый пунктир «?») и предупреждения «удаление от троп» |
| Точки/база/Rally/SOS | частично | база и Rally есть (`MapScreen.kt:1266-1271`); **SOS-метки и экрана «координаты крупно» нет** |
| Погода офлайн | частично | `Weather.kt:49-57` — 1 сутки |
| Синхронизация USB/Wi-Fi/облако | частично | `SyncEngine.kt`, `WebDavStorage.kt`; Android LAN — заглушка, облако только WebDAV |
| Бэкап / PDF-экспорт | частично | `Backup.kt:12-22`, `JournalScreen.kt:143-186`; нет версии архива и легенды «экспериментальные участки» |
| Справка | частично | `HelpScreen.kt` — 16 разделов ru/en; нет поиска по справке, иллюстраций, «что нового» |
| Виджеты | не проверено на устройстве | `RecordingWidgetProvider.kt:36-52`, трей в `Main.kt` |
| Настройки-аккордеон | сделано | `SettingsScreen.kt:263-269`, `Models.kt:158` (состояние сохраняется) |
| i18n ru/en | сделано | `Lang.kt`; 3 хардкод-строки (`AboutScreen.kt:32,41`, `TrackingService.kt:122`) |
| «О приложении» с автором | сделано | `AboutScreen.kt:40-47`; заявлен iOS 15, которого нет |

Расхождения документации с кодом: SOS-кнопка в `INSTRUKCIYA.md:449-451`; ru/en-справка противоречат друг другу по SOS (`HelpScreen.kt:344` vs `:351`); README называет десктоп MapLibre (там свой AWT-рендерер); `.sqlitedb/.gpkg` «конвертируются при импорте» (`HelpScreen.kt:323`) — пикер их не принимает.

Сделано вопреки плану post_mvp: DEM+hillshade+световой день, «Режим Сусанина», слой ООПТ, PNG/PDF-экспорт, LAN/WebDAV-синк, zip-бэкапы, Android-виджет.

## 5. План

**P0 — 1–2 недели, до любого релиза**
1. DEM: ASCII-nodata + нормализация значений; 16-битный predictor 2/3 — `GeoTiffReader.kt:147,213-241`; тесты на Copernicus COG с пустотами. (M)
2. Световой день: `offset` = только рефракция, абсолютное сравнение с горизонтом; заменить фиктивный тест на «хребет в азимуте восхода сдвигает время на ожидаемые минуты». (S)
3. Синк: сравнение содержимого при равных размерах, baseline только для успешных передач, MKCOL, canonical-проверка remote-путей. (M)
4. Автосейв: append-лог + сборка GPX на остановке. (M)
5. Виджет/FGS: запуск через активити/уведомление, требовать FINE. (S)
6. `MANAGE_EXTERNAL_STORAGE` — только в debug-варианте либо SAF-only релиз. (S)
7. WebDAV: https обязательный либо domain-config с приватными подсетями. (S)
8. Тесты на все пункты выше (desktop + JVM-часть Android). (M)

**P1 — к 1.0**
9. Разрез `MapScreen`/`SettingsScreen`/`App.kt` на state-holder и подcomposable'ы. (L)
10. Один `RouteEngine`/`SegmentDownloader` на платформу, убрать байт-в-байт копии. (M)
11. Эндуро-профиль: costfactor 10000/исключение для footway/pedestrian/steps. (S)
12. `androidUnitTest` + CI: ktlint/detekt, `assembleRelease`, проверка release-ветки. (M)
13. R8 + shrinkResources, keep-rules. (S)
14. Требования-хвосты: SOS и «координаты крупно», погода 2–3 дня, QR/доверенные SSID/облако, экспериментальные участки Сусанина. (L)

**P2/P3** — пункты §3 по списку; приоритет: hillshade-масштаб и кэш opacity (видимая ложь на карте), приватность `poiAutoLoad`, молчаливые `runCatching`, документация.

## 6. Ограничения аудита

- Проверялись только desktop-тесты и сборка; поведение на устройстве (KingKong Star, `KKS230714002554`) не проверялось: 8-часовая запись, виджет, FGS на 12+, LAN-синк Android, полевая работа Сусанина.
- Не оценены F-11 (SecretStore), F-12 (генерация docs), F-18, F-19 — по коду не проверял.
- Разбор `aggregateMessages` BRouter (колонки, тег в 9-й) без исходников BRouter не верифицирован.
