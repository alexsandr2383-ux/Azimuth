# Азимут — памятка для новой сессии

Состояние на 2026-12-07, 15:35. Хроника — `PROGRESS.md`, аудит — `AUDIT-2026-12-07.md`.

## Где работаем

- `D:\1_My_Project\Azimut_2`, ветка `feature/ai-assistant` **смержена в `main`** fast-forward,
  последний коммит `a230f5c` (без релиза и тега; версия 0.9.3).
- Репозиторий: https://github.com/alexsandr2383-ux/Azimuth
- Телефон: USB `KKS230714002554`; Wi-Fi `192.168.0.103:5555` работает не всегда.

## Что сделано в последних заходах

- **Карта / POI**: синие кластерные круги удалены совсем. Точки: z8–12 — мелкие иконки, с z12 —
  полные, подписи с z13; ниже z8 точек нет. Переключатель «Точки POI» скрывает слои.
- **Вершины OSM** (`natural=peak`): отдельный слой с коричневым треугольником и подписью,
  виден с z11.4 (порог настраивается). У безымянных — только высота (`2854 м`), у именованных —
  `Фишт / 2854 м`. Шрифт 6.6 (на 40% меньше). Данные — Overpass по региону, кеш
  `NavData/peaks/peaks-<ts>.json`, источники: openstreetmap.fr, osm.ch, de, kumi, coffee, ru.
- **Для разработчиков** (Меню → Приложение): плашка зума на 3 с, координаты центра, показ вершин,
  ползунок «скрывать вершины ниже z» 8–14 с шагом 0.2. Всё в `settings.json`.
- **Ландшафт**: верхний кластер в коротком окне — горизонтальный ряд, «Слои»/«Поиск» не
  перекрываются рейлом; проверено на телефоне.
- **R8**: старт/карта/слои/наложение/REC/настройки/ИИ, DEM-хиллшейд и маркер позиции проверены.
- **P3-хвосты**: причины геокодера, i18n советника, уникальные имена треков, нет `!!` в
  `commonMain`, CI-путь release-APK и `mapping.txt`, `android.builder.sdkDownload`.
- Тесты: `264 desktop + 4 Android` (добавлены `PeaksTest`, миграция ключа, битые бэкапы,
  уникальность имён); ktlint/detekt/assembleDebug/Release/createDistributable — зелёные.

## Что ещё не закрыто (по приоритету)

1. **Синк больших файлов > 32 МБ** — сейчас пропускаются с ошибкой (без OOM). Стриминг требует
   переделки `RemoteStorage`/`PlatformHttp` (SAF, WebDAV, LAN) и тестового стенда.
2. **CI на GitHub Actions** не прогнан после правок (release-APK, mapping, sdkDownload);
   lockfiles/`verification-metadata` не добавлены.
3. **R8: маршрут BRouter и синк** на релизе не гонялись — нет сегментов для района/сервера.
4. **`materialIconsExtended`** помечен deprecated; замена = перерисовка набора иконок.
5. **Покрытие тестами**: SAF, `TrackingService`, виджет, WebDAV/LAN, слои MapLibre — без тестов.
6. **Вершины**: первая загрузка требует сети; Overpass-зеркала нестабильны, ретрая/индикатора в UI
   нет; кеш не обновляется, пока регион покрыт. Можно добавить кнопку «обновить вершины».
7. **«Время» в карточке трека «—»** — у GPX нет отметок времени точек (данные, не код).

## Внешние пункты (за пользователем)

- Ключ YandexGPT + folder ID: Настройки → ИИ/Советник (хранится в `SecretStore`, не в settings.json).
- Голос в поле: PTT-микрофон, фразы «поставь точку», «покажи …», «построй маршрут до …»,
  «сколько до …»; при отсутствии сети — офлайн-пакет распознавания.
- Обучение фразам: Меню → Приложение → Обучение голосовых команд.
- Полевые проверки: Сусанин (`SUSANIN-CHECK.md`), фото Wikimedia в городе.

## Телефон сейчас

- Установлен release-APK `a230f5c`; данные сохранены (7310 точек, 30 треков).
- Камера: Фишт, z12.2; вершины включены, порог 11.4; зум-плашка включена; POI включены.
- Пользователь скрыл кнопку «Слои» в «Кнопки на экране» — не возвращать без просьбы.
- Настройки: `hideSystemButtons=true`, трёхкнопочная навигация.

## Сборка и проверка

```powershell
$env:GRADLE_USER_HOME='D:\1_My_Project\Azimut_2\.gradle-home'
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
cd D:\1_My_Project\Azimut_2
.\gradlew.bat --console=plain :composeApp:ktlintCheck :androidApp:ktlintCheck `
  :composeApp:detekt :androidApp:detekt :composeApp:desktopTest :androidApp:testDebugUnitTest `
  :androidApp:assembleDebug :androidApp:assembleRelease
adb -s KKS230714002554 install -r androidApp\build\outputs\apk\release\androidApp-release.apk
```

- Логи: `/sdcard/Android/data/ru.azimut.app/files/NavData/logs/azimut.log`
  (`SPLASH:`, `VOICE:`, `AzimuthHttp:` для сети).
- QA: `PHONE-QA.md`, `python phone-qa.py` (`list`, `tap`, `snap`, `log`, `clean`); отчёт
  `build/phone-qa/report.md`.
- Диагностика: `adb shell "top -b -n 1 -H -p $(pidof ru.azimut.app)"`, `dumpsys meminfo`.
- ПК: `composeApp\build\compose\binaries\main\app\Azimuth\Azimuth.exe` (после проверок закрыть).

## Правила

- Структуру меню менять только с явного разрешения; «Для разработчиков» разрешён.
- Не трогать/не коммитить `TZ-RUST.md`; не коммитить `dist/`, `phone-import/`, `.poi/`,
  `keystore.properties`.
- Русские тексты — через `python`/`write`/`edit`, не через PowerShell here-strings (портит кодировку).
- Перед установкой APK закрывать старое приложение, иначе `createDistributable`/установка ругаются.
