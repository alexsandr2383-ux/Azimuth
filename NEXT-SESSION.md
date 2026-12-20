# Азимут — памятка для новой сессии

Состояние на 2026-12-11. Хроника — `PROGRESS.md`, аудит — `docs/archive/AUDIT-2026-12-07.md`,
полевой чек-лист — `../ПОЛЕВОЙ-ЧЕКЛИСТ-0.10.5.pdf`.

## Следующая проверка: автообновление

При следующем релизе (0.10.6+) обязательно проверить:

- [ ] На телефоне стоит предыдущая версия (например, 0.10.5).
- [ ] В `NavData/settings.json` очистить `lastUpdateCheckMs` (или поставить 0), перезапустить приложение.
- [ ] После выпуска новой версии появляется окно «Доступна версия …» со списком изменений.
- [ ] «Скачать» открывает APK именно новой версии, Android предлагает установку.
- [ ] «Позже» закрывает окно; повторный запуск в тот же день не показывает его снова.
- [ ] Без сети: проверка не падает, `lastUpdateCheckMs` не обновляется, следующий запуск пробует снова.
- [ ] Ручная «Проверить обновления» в «О приложении» работает независимо от суточного лимита.

## Где работаем

- Исходники: `D:\1_My_Project\Azimut\Source` (латиница — требование Android Gradle Plugin).
- Готовые сборки: `D:\1_My_Project\Azimut\Windows` и `...\Android`, ключ — `...\Keys`.
- Ветка `feature/ai-assistant` смержена в `main`; релиз **0.10.5** (versionCode 34), тег `v0.10.5`,
  подпись `b372bcde…ffa7`.
- Релиз `v0.10.5` опубликован на GitHub (5 ассетов, 11.12); SHA-256 локальных файлов в `Android\`
  и `Windows\` совпадают с ассетами — сверено 2026-12-20, обновлять релиз не требуется.
- Репозиторий: https://github.com/alexsandr2383-ux/Azimuth
- Телефон: USB `KKS230714002554`; установлена 0.10.5, данные целы; Wi-Fi `192.168.0.103:5555` работает не всегда.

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

Внутренних пунктов аудита не осталось:
- стриминг >32 МБ проверен тестами и на R8 (40 МБ вверх и вниз, `↑8 ↓0`, затем `↑1 ↓1`);
- CI на GitHub Actions зелёный (47852930930);
- R8-маршрут 2.0 км / 24 мин;
- `materialIconsExtended` заменён локальным набором из 58 иконок;
- `MapLayerBandsTest`, тесты службы/виджета/сети/больших файлов;
- кнопка «Обновить вершины», «нет в GPX», InfoRow, бэкап <15 мин.

Осталось только внешнее/полевое:
- ключ YandexGPT + folder ID и голос в поле (PTT, 4 фразы), обучение фразам;
- Сусанин и фото Wikimedia в городе.

## Внешние пункты (за пользователем)

- Ключ YandexGPT + folder ID: Настройки → ИИ/Советник (хранится в `SecretStore`, не в settings.json).
- Голос в поле: PTT-микрофон, фразы «поставь точку», «покажи …», «построй маршрут до …»,
  «сколько до …»; при отсутствии сети — офлайн-пакет распознавания.
- Обучение фразам: Меню → Приложение → Обучение голосовых команд.
- Полевые проверки: Сусанин (`SUSANIN-CHECK.md`), фото Wikimedia в городе.

## Телефон сейчас

- Последний установленный APK — `12911ed`; данные сохранены (7310 точек, 30 треков).
- Камера: Фишт, z12.2; вершины включены, порог 11.4; зум-плашка включена; POI включены.
- Пользователь скрыл кнопку «Слои» в «Кнопки на экране» — не возвращать без просьбы.
- Настройки: `hideSystemButtons=true`, трёхкнопочная навигация.
- Для ADB: USB `KKS230714002554` (отваливается) или беспроводная отладка; после USB один раз
  `adb tcpip 5555`, затем `adb connect 192.168.0.103:5555`.

## Сборка и проверка

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
cd D:\1_My_Project\Azimut\Source
.\gradlew.bat --console=plain :composeApp:ktlintCheck :androidApp:ktlintCheck `
  :composeApp:detekt :androidApp:detekt :composeApp:desktopTest :androidApp:testDebugUnitTest `
  :androidApp:assembleDebug :androidApp:assembleRelease
adb -s KKS230714002554 install -r androidApp\build\outputs\apk\release\androidApp-release.apk
```

> Отдельный `GRADLE_USER_HOME` больше не нужен: сборки от 11.12 шли с обычным
> `C:\Users\Александр\.gradle` (папка `Azimut_2\.gradle-home` удалена). Если воркер тестов снова
> упадёт с `GradleWorkerMain ClassNotFoundException` — задать `GRADLE_USER_HOME` на ASCII-путь.

- Логи: `/sdcard/Android/data/ru.azimut.app/files/NavData/logs/azimut.log`
  (`SPLASH:`, `VOICE:`, `AzimuthHttp:` для сети).
- QA: `PHONE-QA.md`, `python phone-qa.py` (`list`, `tap`, `snap`, `log`, `clean`); отчёт
  `build/phone-qa/report.md`.
- Диагностика: `adb shell "top -b -n 1 -H -p $(pidof ru.azimut.app)"`, `dumpsys meminfo`.
- ПК: `composeApp\build\compose\binaries\main\app\Azimuth\Azimuth.exe` (после проверок закрыть).

## Релиз (автоматически в CI)

1. Поднять `VERSION`/`VERSION_CODE` в `AppInfo.kt` (+ при желании обновить `INSTRUKCIYA.md`).
2. Заметки релиза — `docs/archive/RELEASE-<версия>.md` (если файла нет, GitHub сгенерирует из коммитов).
3. Коммит и тег: `git tag v<версия> && git push origin v<версия>`.
4. CI (`.github/workflows/ci.yml`): джобы `release-android` (APK/AAB), `release-windows`
   (EXE/MSI/portable zip), `release-publish` (GitHub Release + 5 ассетов). Ручной
   `workflow_dispatch` — сухой прогон сборки без публикации. Тег должен совпадать с `AppInfo.VERSION`.

## Правила

- Структуру меню менять только с явного разрешения; «Для разработчиков» разрешён.
- Не трогать/не коммитить `TZ-RUST.md`; не коммитить `dist/`, `phone-import/`, `.poi/`,
  `keystore.properties`.
- Русские тексты — через `python`/`write`/`edit`, не через PowerShell here-strings (портит кодировку).
- Перед установкой APK закрывать старое приложение, иначе `createDistributable`/установка ругаются.
