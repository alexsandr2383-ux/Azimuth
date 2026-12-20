# Азимут (Azimuth)

![CI](https://github.com/alexsandr2383-ux/Azimuth/actions/workflows/ci.yml/badge.svg)

Офлайн-навигация для эндуро и мотопутешествий. Приложение работает без интернета: карты,
рельеф, запись треков, маршруты по дорогам и тропам — всё из локальных данных `NavData/`.

Платформы: **Android** (основная, фоновая запись через foreground service) и **Windows/десктоп**
(одна кодовая база Kotlin Multiplatform). Стек: Kotlin 2.x + Compose Multiplatform,
MapLibre (Android view + Desktop canvas), kotlinx.serialization, Gradle 9.9 / JDK 21.

## Скачать

Готовые сборки последней версии — в разделе [Releases](https://github.com/alexsandr2383-ux/Azimuth/releases/latest):

- **Android** — `Azimuth-<версия>.apk` (установка вручную, Android попросит разрешить установку из браузера).
- **Windows** — `Azimuth-<версия>.exe`, `Azimuth-<версия>.msi` или портативный `Azimuth-<версия>-windows-portable.zip`.

Данные и настройки хранятся в папке `NavData` и переносятся между устройствами и версиями.

## Возможности

- **Карты и слои** — базовая/спутниковая подложка, XYZ-источники по ссылке, импорт `.mbtiles`,
  скачивание областей для офлайн-просмотра, наложения с прозрачностью, рельеф-тени из DEM.
- **Запись треков** — пресеты точности (1/3/10 с), запись в фоне при заблокированном экране,
  продолжение трека после паузы, пропуск точек на остановках, автосохранение и восстановление
  после сбоя, барометр как запасной источник высоты (на устройствах с датчиком).
- **Ведение по треку** — предстартовый экран: реверс, петля, авто-цель (старт с ближайшей точки),
  порог отклонения; предупреждение «СХОД С МАРШРУТА» и «ТРОПА, не дорога» на маршруте.
- **Маршруты** — построение по дорогам/тропам под профиль транспорта (эндуро/пешеход),
  расчёт топлива («на сколько км хватит бака» с учётом трамплинов и резерва).
- **Коллекции** — журнал треков с плитками статистики и графиком высот, сравнение записи
  с маршрутом, экспорт GPX/PNG/PDF, корзина «Недавно удалённые».
- **Точки и POI** — свои точки с фото и голосовыми заметками, категории (вода, еда, топливо,
  медицина, ночлег, тайники…), POI из OpenStreetMap по выбранной области (Overpass + офлайн-кэш),
  офлайн-поиск по точкам и координатам, поиск по названию через Nominatim.
- **Маркеры без подложки** — единый набор глифов с белым кантом на Android и Windows: капля,
  домик, палатка, кружка, сумка, колонка, крест, звезда, автобус, эмблема geocaching.su, флажок.
- **Инструменты (Windows)** — пакетный импорт папки (gpx/kml/kmz/tcx/geojson/wpt/osf), экспорт
  точек в GPX/CSV/GeoJSON/KML, массовый экспорт треков, импорт `.mbtiles`, конвертация
  `.sqlitedb`/`.gpkg`, POI из карт OsmAnd `.obf`.
- **Справка и безопасность** — зоны запретов/ООПТ из OSM, расчёт светового дня с учётом
  рельефа, погода на 3 дня (Open-Meteo), компас-стрелка местоположения, резервные копии
  и синхронизация `NavData` по USB/Wi-Fi, автобэкап точек, встроенная офлайн-справка.

## Сборка

```bash
./gradlew :composeApp:desktopTest        # unit-тесты core (JVM)
./gradlew :composeApp:detekt :androidApp:detekt
./gradlew :androidApp:assembleDebug      # APK: androidApp/build/outputs/apk/debug/androidApp-debug.apk
./gradlew :androidApp:assembleRelease    # подписанный APK
./gradlew :androidApp:bundleRelease      # AAB для Google Play
./gradlew :composeApp:createDistributable :composeApp:packageMsi :composeApp:packageExe
```

- `composeApp/src/commonMain/core` — вся логика (роутинг, треки, DEM, POI) без зависимостей от UI.
- `composeApp/src/androidMain`, `composeApp/src/desktopMain` — платформенные реализации
  (GPS-сервис, MapLibre, хранилище, компас, барометр).
- CI: GitHub Actions — ktlint, detekt, desktopTest, Android-юнит-тесты и сборка APK на каждый push (см. `.github/workflows/ci.yml`).

## Данные (NavData)

Приложение хранит всё в папке `NavData` (на Android — `Android/data/ru.azimut.app/files/NavData/`):
треки, точки, карты, DEM, POI, фото, голосовые заметки, резервные копии. Папка переносима:
скопировав её, вы переносите все данные на другое устройство или на десктоп.

## Сторонние библиотеки и данные

- [MapLibre Android](https://github.com/maplibre/maplibre-native) — BSD-2-Clause
- [BRouter](https://github.com/abrensch/brouter) (jar `composeApp/libs/`) — MIT
- Compose Multiplatform, kotlinx.* — Apache-2.0
- sqlite-jdbc — Public Domain; jSerialComm — LGPL-2.1
- Материальные иконки — Apache-2.0

Данные:
- Карты и POI: © OpenStreetMap contributors (ODbL), тайлы Esri/HOT/CyclOSM/OpenTopoMap —
  по условиям соответствующих сервисов, атрибуция показывается на карте.
- Спутниковые снимки: Esri World Imagery (© Esri, Maxar, Earthstar Geographics).
- DEM: импортируется пользователем (SRTM/Copernicus), не распространяется с приложением.
- Google Maps/Google Satellite не используются (ограничения Google ToS).

## Обратная связь

- **Ошибка** — [Issues → «Сообщить об ошибке»](https://github.com/alexsandr2383-ux/Azimuth/issues/new/choose).
- **Вопрос или идея** — [Discussions](https://github.com/alexsandr2383-ux/Azimuth/discussions).
- **Telegram** — канал [@azimut_nav](https://t.me/azimut_nav), чат отчётов [https://t.me/+tFJrB0KicjxiOWIy](https://t.me/+tFJrB0KicjxiOWIy).
- **Без GitHub** — alexsandr23.83@mail.ru.

Подробнее: [FEEDBACK.md](FEEDBACK.md). Не публикуйте ключи, пароли и личные данные.

## Лицензия и атрибуция

- **Код** — [PolyForm Noncommercial 1.0.0](LICENSE).
- **Документация, тексты, схемы и оформление** — [CC BY-NC 4.0](LICENSE-DOCS).
- **Коммерческое использование кода, документации и материалов запрещено** без отдельного разрешения автора.
- «Идеи как таковые» авторским правом не охраняются; если развиваете похожую идею — просьба указать «Азимут» (подробнее в NOTICE).
- **NOTICE** — [NOTICE](NOTICE).

Если вы используете код, идеи, концепцию, тексты или материалы «Азимута» — укажите автора:
**Скляров Александр Михайлович, «Азимут» — https://github.com/alexsandr2383-ux/Azimuth**.

## Автор

Скляров Александр Михайлович — alexsandr23.83@mail.ru

Проект развивается для личного использования в поездках; «Режим Сусанина» и
экспериментальные маршруты с предохранителем — тоже внутри.
