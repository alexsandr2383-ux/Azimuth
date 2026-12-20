> **Архив (2026-12-07).** Устарело: указаны `Azimut_2`, ветка `feature/ai-assistant` и релиз 0.9.2.
> Актуальная памятка для новой сессии — `NEXT-SESSION.md` в корне репозитория.

Продолжаем проект «Азимут» (Kotlin Multiplatform: Android + Windows).

## Где что
- Код: `D:\1_My_Project\Azimut_2`, рабочая ветка **`feature/ai-assistant`** (`main` не тронут),
  репозиторий https://github.com/alexsandr2383-ux/Azimuth
- Памятка состояния: `NEXT-SESSION.md` (читать первым), хроника — `PROGRESS.md`, аудит — `AUDIT-2026-12-05.md`
- Сборка:
  ```powershell
  $env:GRADLE_USER_HOME='D:\1_My_Project\Azimut_2\.gradle-home'
  $env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
  cd D:\1_My_Project\Azimut_2
  ```
  модули: `:composeApp` (KMP-библиотека + десктоп), `:androidApp` (манифест/res/служба/подпись/R8).
  Стек: Kotlin 2.3.21, AGP 9.5.3, Gradle 9.9.3, Compose MP 1.12.2, SDK 37.
  Проверки: `:composeApp:desktopTest :androidApp:testDebugUnitTest :composeApp:ktlintCheck :composeApp:detekt :androidApp:ktlintCheck :androidApp:detekt`
- Телефон: Android 15, `adb connect 192.168.0.103:5555`; debug ставится `:androidApp:assembleDebug` + `adb install -r`
- ПК-приложение: `D:\Azimut\app\Azimuth` — обновляется так: `:composeApp:createDistributable`, затем
  robocopy `composeApp\build\compose\binaries\main\app\Azimuth` → `D:\Azimut\app\Azimuth`
- Релизы: `dist/` (gitignore), подпись `b372bcde…ffa7`; последний релиз — `v0.9.2`

## Состояние на 2026-12-07, 02:05
- Ветка `feature/ai-assistant` (запушена): ИИ-пилот (голосовые команды PTT, имена треков,
  советник маршрута), производительность карты/настроек, нативные подписи и кластеры точек.
  `main` — прежний 0.9.3, релизов из ветки не было.
- Тесты: 255 desktop + 4 Android, `ktlintCheck`, `detekt`, `assembleDebug` — зелёные.
- Телефон: одно приложение `ru.azimut.app` с полным NavData (2.4 ГБ, 7310 точек, 30 треков),
  разрешения заново выданы; главный поток после правок ~20% CPU (было ~90%).
- Главный поток больше не рисует подписи: точки кластеризует MapLibre, названия и числа кластеров —
  нативные `text-field` с глифами из `androidApp/src/main/assets/fonts/Azimut/`.

## Ближайшие задачи (по порядку)
1. Визуально проверить на телефоне: круги-кластеры с числом на дальнем зуме, иконки с названиями
   при приближении, тап по кластеру приближает.
2. Голос в поле: «поставь точку», «покажи станица Смоленская», «построй маршрут до …», «сколько до …»;
   при отсутствии офлайн-пакета поставить его в настройках Android.
3. Советник: ключ YandexGPT в «Настройки → ИИ/Советник», кнопка «Советник» на карточке маршрута,
   кнопка «Спросить у ассистента».
4. Решить: мержить ветку в `main` (без релиза) или продолжать в ней.
5. Отложенное: коридор Сусанина (`SUSANIN-CHECK.md`), фото Wikimedia в городе.

## Правила
- Токен-экономно: короткие ответы, без лишних прогонов.
- Каждое изменение — с проверками и коммитом в `main` (+push); поведение пользователя не менять
  без согласования.
- Структура меню (добавление, удаление, переименование пунктов) меняется **только с явного
  разрешения пользователя**; самовольно ничего в меню не добавлять и не убирать.
- Не трогать `TZ-RUST.md` в корне проекта; не коммитить `dist/`, `phone-import/`, `.poi/`,
  `keystore.properties`.
- Скриншоты делать **только на ПК**; на телефон не класть файлы, временные — сразу удалять
  (и после проверок закрывать `Azimuth.exe` на ПК).
- Google Play не публикуем; приложение личное.
- Перед рискованными правками читать `NEXT-SESSION.md` и `PROGRESS.md`.

## Как начать
Прочитай `NEXT-SESSION.md` (там состояние ветки, коммиты и проверки), затем последние разделы
`PROGRESS.md`, проверь `git status`, `git branch --show-current` и `git log -5`. Дальше — задача 1
из списка выше, если не скажу иначе.
