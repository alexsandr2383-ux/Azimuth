# Азимут — памятка для новой сессии

Состояние на конец 2026-12-04 (0.6.0). Хроника — `PROGRESS.md`, аудит — `AUDIT.md`.

## Версия и артефакты

- Версия: **0.6.0**, versionCode 19, единый источник — `AppInfo.kt`.
- Репозиторий: https://github.com/alexsandr2383-ux/Azimuth, ветка `main`.
- Релизы 0.5.4 … **0.6.0**; в 0.6.0 впервые собран **AAB** (`bundleRelease`).
- Готовые файлы релиза — в `dist/` (gitignore): APK, `Azimuth-0.6.0.msi`, `Azimuth-0.6.0.exe`,
  `Azimuth-0.6.0-windows-portable.zip`, `composeApp/build/outputs/bundle/release/*.aab`.
- Подпись APK неизменна: SHA-256 `b372bcde…ffa7`.
- Тесты: **177**, 0 падений (`:composeApp:desktopTest`). Android-юнит-тестов по-прежнему нет.

## Сборка

```powershell
$env:GRADLE_USER_HOME='D:\1_My_Project\Azimut_2\.gradle-home'
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
cd D:\1_My_Project\Azimut_2
.\gradlew.bat :composeApp:desktopTest --console=plain
.\gradlew.bat :composeApp:assembleDebug
.\gradlew.bat :composeApp:assembleRelease
.\gradlew.bat :composeApp:bundleRelease            # AAB для Google Play
.\gradlew.bat :composeApp:createDistributable
.\gradlew.bat :composeApp:packageExe :composeApp:packageMsi   # WiX Gradle скачивает сам
```

## Телефон

- KingKong Star, `KKS230714002554`, Android 15, стоит debug 0.5.9 (0.6.0 ещё не ставили).
- Подключён по **Wi-Fi**: `adb connect 192.168.0.103:5555` (USB тоже работал).
- Данные: `/sdcard/Android/data/ru.azimut.app/files/NavData/`.
- На телефоне **7310 точек**, из них **2330 тайников**, 4762 POI Краснодарского края и Адыгеи.

## Что сделано в 0.6.0

- **Тайник — эмблема geocaching.su** (решение владельца): четырёхцветное кольцо, оранжевый диск,
  тёмный флажок; `drawGeocacheEmblem` в обоих `PlatformMap.*`. Остальные маркеры — одноцветные
  глифы с белым кантом (без подложки).
- **Google Play, кодовая часть**: `MANAGE_EXTERNAL_STORAGE` удалён, поиск по чужим папкам — через
  SAF-папки, выбранные пользователем (persistable grant, `content://` во всех `PlatformFiles.*`).
- **Автобэкап `points.json`**: 3 последние версии в `backups/points-<epochMs>.json`.
- **Погода на 3 дня** (плюс почасовой на 24 ч).
- **iOS-таргеты убраны** из `build.gradle.kts`.
- **Документация** обновлена: `README.md`, `INSTRUKCIYA.md` (разделы 11л, 11м, настройки,
  «Что нового в 0.6.0»), `AZIMUT-DEV.md` (новые модули, SAF-правило, changelog), справка в приложении.
- **Порядок в `D:\1_My_Project`**: 329 временных файлов удалены; нужное перенесено в проект —
  `tools/ps/` (`_shot/_click/_drag/_paste/_ui`), `.poi/` (POI-GPX, `.obf`, скриншоты проверки),
  `dist/` (артефакты), `phone-import/` (бэкап NavData, дамп треков, `points-final-backup.json`).

## Что осталось (по приоритету)

1. **Google Play, публикация**: карточка приложения, политика конфиденциальности, загрузка AAB,
   заявление о разрешениях (ACCESS_BACKGROUND_LOCATION требует отдельного обоснования —
   проверьте перед отправкой), проверка на внутреннем треке.
2. **Подписи на карте** (имя/описание при зуме) — MapLibre 0.0.3 ломается; нужен оверлей в Compose
   либо разбор `glyphs`.
3. **Тесты и качество**: Compose UI-тестов нет, ktlint/detekt нет, `MapScreen` ~2000 строк,
   `SettingsScreen` ~1500.
4. **Полевые проверки**: 8-часовая запись, восстановление автосейва, реальный тайл Copernicus,
   LAN-синк телефон ↔ ПК, установка MSI/EXE на чистую машину, SAF-поиск на телефоне (0.6.0).
5. **Десктоп-паритет**: датчики компаса/барометра (аппаратно нет на ПК), «Поделиться» через
   буфер, камера только выбором файла.

## Правила

- Перед массовой заменой `points.json`/`settings.json` — бэкап в `NavData/backups`
  (в 0.6.0 автоматизировано: `PointsBackup` держит 3 версии).
- Не трогать `хлам/`, `keystore.properties`, `local.properties`; не коммитить APK и бэкапы
  (`dist/`, `phone-import/`, `.poi/` — в `.gitignore`).
- Релиз: версия в `AppInfo.kt` → тесты → `assembleRelease`/`bundleRelease` → проверить подпись
  → тег `vX.Y.Z` → `gh release create` с APK, MSI, EXE и portable ZIP.
- Файлы править только в UTF-8 (`write`/`edit`); PowerShell `Get-Content` без `-Encoding UTF8`
  уже ломал кириллицу.
- `adb shell input text` не принимает кириллицу — для проверок на телефоне использовать латиницу.
- **Не складывать рабочий мусор в `D:\1_My_Project`**: только каталоги проектов. Временные
  скриншоты/дампы — в `Azimut_2\.poi/`, артефакты — в `Azimut_2\dist/`, бэкапы с телефона —
  в `Azimut_2\phone-import/`.

## Полезные инструменты

- `tools/ps/_shot.ps1` — снимок окна (по умолчанию пишет в `.poi/desktop.png`),
  `_click.ps1`, `_drag.ps1`, `_paste.ps1`, `_ui.ps1` (uiautomator-дампы и тапы по тексту).
  Если окно не выходит на передний план — снимать через `PrintWindow` (см. историю в PROGRESS).
- `tools/obf2gpx.py` — POI из `.obf` в GPX (Python, без зависимостей), `tools/OBF2GPX.md`.
- `tools/azimut_bot.py` — DEM/POI/mbtiles.
