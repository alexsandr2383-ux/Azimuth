# Азимут / Azimuth — документация разработчика (v0.10.5)

Всё, что нужно для продолжения работы. Пользовательская инструкция — `INSTRUKCIYA.md` (обновляется вместе с кодом).

## Сборка и тесты

```
# JDK: C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot  (JAVA_HOME)
.\gradlew.bat compileKotlinDesktop compileDebugKotlinAndroid   # быстрая проверка
.\gradlew.bat assembleDebug                                     # APK: composeApp\build\outputs\apk\debug\
.\gradlew.bat assembleRelease                                   # подписанный APK (keystore.properties)
.\gradlew.bat bundleRelease                                     # AAB: composeApp\build\outputs\bundle\release\
.\gradlew.bat createDistributable                               # Desktop: composeApp\build\compose\binaries\main\app\Azimuth\Azimuth.exe
.\gradlew.bat packageExe packageMsi                             # установщики (WiX Gradle скачивает сам)
.\gradlew.bat desktopTest                                       # unit-тесты (271)
.\gradlew.bat testDebugUnitTest                                  # Android-юнит-тесты (JVM)
.\gradlew.bat ktlintCheck detekt                                 # стиль и статический анализ
.\gradlew.bat bundleRelease                                      # AAB (R8 + shrink, keep-rules в composeApp/proguard-rules.pro)
```

**Примечание о `GRADLE_USER_HOME`:** сборки от 11.12 шли с обычным `C:\Users\Александр\.gradle`.
Если воркер тестов упадёт с `GradleWorkerMain ClassNotFoundException` — задать `GRADLE_USER_HOME`
на ASCII-путь (например, `D:\gradle-home`): отдельной папки `Azimut_2\.gradle-home` больше нет.

**Установка на телефон (USB, adb):**
```
C:\Users\Александр\AppData\Local\Android\Sdk\platform-tools\adb.exe install -r composeApp\build\outputs\apk\debug\composeApp-debug.apk
```

**INSTRUKCIYA.docx/pdf** регенерируются из md:
```
pandoc INSTRUKCIYA.md -o INSTRUKCIYA.docx --from gfm --toc --toc-depth=2
powershell: Word COM → SaveAs(..., 17)   # xelatex/pandoc-pdf на машине нет
```
Ярлык на рабочем столе (`Azimut.lnk`) указывает на exe из `composeApp\build\compose\binaries\main\app\Azimuth\`.

## Стек (обновлено 2026-12-04)

Kotlin **2.3.21**, Compose Multiplatform **1.13.0**, AGP **9.5.3**, Gradle **9.9.3**, MapLibre **13.8.0**,
coroutines 1.10.2, serialization 1.9.0, kotlinx-datetime 0.7.1 (`Instant`/`Clock` — из `kotlin.time`),
compileSdk **37.1** / targetSdk 37, minSdk 26. JDK 21. Более новый Compose (1.12+) требует AGP 9 и SDK 37 —
отложено; MapLibre 13 работает без изменений в коде.

## Стиль и статический анализ

- ktlint (плагин 12.3.0, движок **1.5.0** — версия задана явно: дефолтный 1.0.1 не парсит Kotlin 2.1) + .editorconfig; форматирование — `.gradlew.bat :composeApp:ktlintFormat`. Отключены: line length, import-ordering, value-argument/parameter-comment, discouraged-comment-location (+ зависимый if-else-wrapping), function/property-naming (Compose-имена).
- detekt 1.23.8, конфиг `config/detekt.yml`: правила сложности выключены до разбора `MapScreen`; включены potential-bugs/performance/style (без MaxLineLength/MagicNumber).
- Перед коммитом: `ktlintCheck detekt desktopTest`.

## Версионирование и релиз
1. `composeApp/src/commonMain/kotlin/ru/azimut/app/AppInfo.kt` — `VERSION` / `VERSION_CODE` (единственный источник; его читают build.gradle.kts и UI).
2. `INSTRUKCIYA.md` — шапка/«Что нового» (затем pandoc + Word COM, по желанию).
3. Заметки релиза — `docs/archive/RELEASE-<версия>.md` (попадут в тело GitHub Release).
4. Коммит, тег `v<версия>`, `git push origin v<версия>` — CI соберёт APK/AAB/EXE/MSI/portable zip и опубликует GitHub Release (`.github/workflows/ci.yml`, джобы `release-*`). `workflow_dispatch` — сухой прогон сборки без публикации.

## Структура кода (composeApp/src)

**commonMain** — вся логика; платформенное только через expect/actual.

| Пакет | Что там |
|---|---|
| `core/dem/` | DEM-подсистема: `DemTile`(грид+билинейка), `HgtReader`(SRTM .hgt 1201/3601), `GeoTiffReader`(несжатые strip/tile Int16/UInt16/Float32, WGS84; сжатые/проекции — отказ через BadFormat), `DemStore`(кэш 8 тайлов, `hasTileFor`), `DemImport`(импорт+коперник-загрузка с докачкой Range), `DemShade`(хиллшейд 384², кэш 6), `TrackElevation`(профиль/набор/сброс, порог сглаживания 3 м, секции уклона ≥15 м), `SusaninWatch`(закат/тупиковая долина, 1 раз за эпизод), `DataNeeds`+`DataFetcher`(**единый принцип «Загрузить?»**) |
| `core/astro/` | `SunTimes`(восход/закат NOAA-простой), `SolarPosition`(**NOAA γ-алгоритм**, точность ~0.1°/1 мин; переписывать только с тестами!), `TerrainDaylight`(`buildHorizon` полный круг, самокалибровка offset — плоский DEM не должен сдвигать время), `TimeUtil` |
| `core/protected/` | `ProtectedAreas`(GeoJSON FC Polygon/MultiPolygon, holes, bbox-индекс, хранение NavData/protected/*.json), `ProtectedGeometry`(ray-casting, пересечение сегментов), `ProtectedWatch`(1 аларм/зону/эпизод, сброс при выходе из всех зон), `OverpassZones`(зоны из OSM через публичный Overpass API, ways→полигоны, relations не собираются) |
| `core/import/` | `TrackImport`(GPX/KML/KMZ/TCX/GeoJSON), `PointsIO`(точки GPX/KML/KMZ/CSV/GeoJSON + экспорт), `ZipKml`(KMZ→KML), `ZipKmlWriter`(KML→KMZ), `TrackImportDetect` |
| `core/sync/` | `SyncEngine`(манифест путь/размер/mtime/хеш-мелких; «новее побеждает», tie ±500 мс, конфликт-копии, никогда не удаляет, backups//*.tmp исключены), `WebDavStorage`, `LanHttpStorage`+`LanSyncService`(desktop-сервер на JDK HttpServer, токен, путь-guard), `LocalFolderStorage`(desktop java.nio zip-slip-guard / Android SAF), `SecretStore`(Android Keystore AES-GCM / Windows AES+ключ в Документы\Azimut\azimut.key — DPAPI из JVM недоступен) |
| `core/export/` | `TrackPrecheckEngine`, `TrackSheet`+`TrackImageRenderer`(desktop AWT / Android Canvas; кириллица — платформенным рендером), `PdfWriter`(свой, FlateDecode RGB + ASCII-футер), `Deflate` |
| `core/compare/` | `TrackCompare` — сравнение записанного трека с планом: боковое отклонение (avg/max/доля >50 м), дистанция, время (`Track.plannedTimeSeconds`), высоты через `TrackElevation`; считать на Dispatchers.Default |
| `core/fuel/` | `FuelRange` — трамплины-топливо: остаток хода на полном баке, точки «резерв»/«сухой бак» на линии маршрута; настройки `fuelTankLiters/fuelConsumptionL100/fuelReserveLiters` (0 = выкл); считать на Dispatchers.Default |
| `core/map/` | `MapStyles`, `UserMaps`(.mbtiles), `TileDb`(.sqlitedb/.gpkg→.mbtiles, gpkg y-flip по спеке; sqlitedb-зеркальность лечится маркером `<имя>.flip` в import/), `UserXyz`(XYZ-карты по URL-шаблону) |
| `core/model/` | модели; `Geo.parseCoordPair` (DD/DMS/кириллические СЮВЗ/запятые); Waypoint.favorite; Track.fordCount |
| `ui/screens/` | `MapScreen` (~2200 строк — сердце; при росте выносить блоки; окно маршрута → `MapRouteDialog.kt`, контекст-меню карты → `MapContextMenu.kt`, диалоги экрана → `MapScreenDialogs.kt`), `PointsScreen`(фильтры/поиск/импорт/экспорт/избранное), `JournalScreen`(проверка+PNG/PDF), `SettingsScreen` (~914 строк; секции карт/записи/точек/ООПТ/интерфейса на месте, погода → `SettingsWeatherSection.kt`, рельеф → `SettingsTerrainSection.kt`, данные/синк → `SettingsDataSection.kt`), `SosScreen` — **удалён**, координаты в диалоге точки |
| `ui/components/Files.kt` | `rememberTrackFilePicker`(мульти-формат), `rememberBytesSaver`, `rememberFolderPicker`(desktop JFileChooser / Android SAF+persistable) |
| `ui/components/AppBottomNav.kt` | нижняя панель «Карта|Точки|Журнал|Ещё» (ширина < 600 dp; «Ещё» — ModalBottomSheet) |
| `ui/components/Photos.kt` | фото-пайплайн; `rememberPhotoCapture` возвращает (имя, EXIF-geo) — геотеги точек |
| `core/model/TrackSimplify.kt` | Дуглас–Пекер (1,5 м) для рендера обеих платформ; generic `simplifyPoints` + `simplifyTrack`/`simplifyGeoLine` |
| `core/model/ExifGeo.kt` | pure EXIF GPS-парсер JPEG (desktop не имеет платформенного) |
| `core/storage/Backup.kt` | `pruneBackups(keep)` — ретеншн; настройка `backupKeep` (default 20) |
| `core/storage/PointsBackup.kt` (в `Stores.kt`) | автобэкап `points.json`: прежняя версия → `backups/points-<epochMs>.json` при каждом реальном изменении, хранятся 3 (`PointsBackup.KEEP`); `prune()` — чистая функция под тестом |
| `core/storage/PhoneScan.kt` | поиск файлов по папкам, выбранным пользователем; дедуп по пути+размеру, состояние в `phone-scan.json` |
| `core/import/ObfReader.kt` | читатель карт OsmAnd `.obf` → POI (сверен с Python-эталоном `tools/obf2gpx.py`) |
| `core/geocode/Geocoder.kt` | поиск по названию через Nominatim (OSM), кэш ответов |
| `core/weather/Weather.kt` | Open-Meteo: текущая, 24 ч почасово, 3 дня посуточно (`WeatherStore.DAYS`) |
| `ui/screens/ToolsScreen.kt` | Windows-экран «Инструменты»: пакетный импорт папки, экспорт точек/треков, конвертация карт, POI из `.obf` |
| `ui/map/PlatformMap.*.kt` | маркеры: `poiGlyphPaths`(desktop)/`poiGlyph`(Android) рисуют глифы кодом; тайник — отдельная эмблема geocaching.su (`drawGeocacheEmblem`), единственное исключение из одноцветного стиля |
| `ui/components/Share.kt` | системный шэринг (Android ACTION_SEND / desktop clipboard) |

**Модули:** `:composeApp` — KMP-библиотека (commonMain → jvmMain → androidMain/desktopMain) и Compose Desktop; `:androidApp` — манифест, res/assets, MainActivity, TrackingService, виджет, подпись и R8. Библиотека запускает службу через `ServiceHost` и вызывает `setAzimutContent()`. Всё, что использует только java.* (Backup, ZipKml, ZipKmlWriter, SegmentDownloader, PlatformText, тело RouteEngine в RouteEngineJvm), живёт в jvmMain один раз — не копировать в оба actual'а. Android-юнит-тесты — src/androidUnitTest (:composeApp:testDebugUnitTest).

**Правила, которые нельзя ломать:**
- тр() на каждый пользовательский текст (ru/en); строки, используемые в onClick/launch-колбэках, **хоистить** наверх composable (tr — @Composable).
- IO — Dispatchers.IO/Default; запись трека никогда не блокируется; тяжёлое (парсинг зон/DEM/сериализация GPX) — не в композиции и не на main.
- Запись трека: `TrackPoint.segStart` = первая точка после паузы/рестарта/разрыва GPS (> max(30 с, 10 интервалов)); в GPX это новый `<trkseg>`, дистанция «моста» не считается, на карте (запись) мост — пунктир. Сервис держит PARTIAL_WAKE_LOCK и один раз просит исключение из экономии батареи. Высота: на Android 14+ — MSL (`mslOrNull`), ниже — эллипсоид.
- Новые поля моделей — только с default (JSON-миграция бесплатная).
- Хранилище на Android — без `MANAGE_EXTERNAL_STORAGE` (запрещено политикой Play): чужие папки читаются только через SAF-дерево, выбранное пользователем; `PlatformFiles.externalName/externalSize/readExternalFile/copyExternalToNavData` принимают и `content://`, и обычные пути. `ScanFolderPicker.request` привязывается к `OpenDocumentTree` в `MainActivity`.
- Иконки маркеров рисуются кодом, без ассетов: правка одного глифа — сразу в двух файлах (`PlatformMap.desktop.kt` и `PlatformMap.android.kt`), стиль — белый кант + цветной глиф, без круглой подложки.
- Новые папки NavData — добавить в `PlatformFiles.ensureDirs()` (оба actual) и в zip-бэкап.
- offline-first: сеть только по явному действию или подтверждению «Загрузить?».
- После любого изменения NavData — `dataVersion++` (App.kt) или локальный reload (MapScreen) — DEM-кэш/слои обновляются мгновенно.
- Данные «нет» = честно «нет данных», не «всё безопасно».
- DEM-имена — SW-угол с паддингом: `N47E041` = [47..48]N×[41..42]E (SRTM/Copernicus); `DemIndex.tileOf/tileBounds/HgtReader` держать согласованными (регресс-тест DemLookupTest).
- SyncEngine: baseline-манифест (`SyncEntry.remoteModifiedAt/remoteSize`) обязателен для решения «эхо или правка»; конфликт = правки обеих сторон с прошлого синка.

## Данные и сервисы
- NavData: `maps/ tracks/ dem/ photos/ voice/ backups/ import/ protected/ export/ xyz/ routing/segments4 profiles2`.
- Автоимпорт из `import/` на старте (gpx kml kmz tcx geojson json mbtiles sqlitedb gpkg hgt tif tiff), исключение `autoscan.json`.
- Источники: Copernicus GLO-30/90 (S3, без токена), Overpass API (overpass-api.de), Open-Meteo (текущая + 24 ч + 3 дня), Nominatim (поиск по названию). Никаких выдуманных URL.
- Текущая версия — в `AppInfo.kt` (см. «Версионирование»). Desktop `packageVersion` синхронизирован с `AppInfo`.

## Что нового в 0.5.6–0.6.1 (для разработчика)
- Подписи точек: `poiLabelText` (commonMain, отсекает теги/`node/…`), desktop — `drawText` в общем Canvas, Android — Compose `Canvas` поверх `AndroidView` с пересчётом по `cameraTick` (camera idle). Коллизии — список занятых `Rect`.
- Маркеры POI переписаны на рисованные кодом глифы без подложки (0.5.8–0.5.9): белый кант, тень, 12 типов; тайник — эмблема geocaching.su. Миграции настроек v3/v4 включают скрытые ранее типы (еда/АЗС/транспорт/магазин).
- Экран «Инструменты» (Windows): пакетный импорт папки, экспорт GPX/CSV/GeoJSON/KML, массовый экспорт треков, `.mbtiles`/`.sqlitedb`/`.gpkg`, POI из `.obf` (`core/import/ObfReader.kt`, эталон — `tools/obf2gpx.py`).
- Поиск по названию через Nominatim (`core/geocode/Geocoder.kt`), блок в шторке поиска.
- `MANAGE_EXTERNAL_STORAGE` убран ради Google Play: сканирование — только по SAF-папкам, выбранным пользователем (`ScanFolderPicker` + `PlatformFiles.scanExternalFiles`).
- Автобэкап `points.json` (3 копии) и погода на 3 дня.
- iOS-таргеты удалены из `build.gradle.kts` (владелец сказал: iOS не нужен).

## Известные ограничения
- Векторные .mbtiles — отказ; броды только из OSM-роутинга; SMB нет; PIN-шифрование бэкапов нет.
- Хиллшейд: первый рендер тайла ~100 мс (кэш далее).
- LAN-синк: канал не шифрован (токен 12 симв., path-guard по canonical containment) — для домашней сети.
- Overpass: relations → только внешние контуры; 429/504 → «сервер перегружен».
- desktopTest: обычно работает с обычным `GRADLE_USER_HOME`; если воркер падает — см. примечание о `GRADLE_USER_HOME` выше.
- Android: чужие папки видны только после выбора SAF-папки; «все файлы» не запрашиваются (требование Play).
- На карте нет подписей точек — только маркеры.
- Окно маршрута/контекст-меню вынесены из `MapScreen.kt` (~2030 строк) в `MapRouteDialog.kt`/`MapContextMenu.kt`; дальнейшие кандидаты — `AddPointDialog`, карточки/панели.

## Дорожная карта (обсуждено с заказчиком)
1. **P5 iOS** — только при наличии Mac; архитектура готова (expect/actual изолированы).
2. **Нижняя навигационная панель** — сделана в 0.3.4 (ширина < 600 dp; выпадающее меню карты сохранено).
3. Идеи на потом: кластеры POI на Android, поиск АЗС для трамплинов-топлива (нужен офлайн-источник данных).
4. Тесты: синк/DEM/ретеншн/ДП/EXIF/TileDb-битые/трек-сравнение/топливо/автобэкап покрыты; Compose UI-тесты появились (`MapScreenDialogsTest`, `ToolsScreenTest`, `compose.uiTest`); дальше — правила навигации и экранные сценарии. Android-юнит-тесты (`src/androidUnitTest`, 4 теста) запускаются в CI (`testDebugUnitTest`).
5. **Форматы координат (ввод/импорт точек)** — сейчас только десятичные градусы (DD). Нужны автоопределение и/или выбор формата при импорте и ручном вводе (файлы организаторов/геокэшинг, сотни точек): DDM (N 55° 12.345'), DMS, варианты разделителей/колонок CSV и т.п.; уточнить по реальному файлу.
6. **Подключение карт «как в AlpineQuest»** — уточнить сценарий (URL-шаблоны {s}/TMS {-y}/quadkey, WMS/WMTS, импорт каталогов/описаний провайдеров, пакетная загрузка области для пользовательских XYZ и др.); сейчас: XYZ {z}/{x}/{y} + растровый MBTiles (импорт .sqlitedb/.gpkg).


