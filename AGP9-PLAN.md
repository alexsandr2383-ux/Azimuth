> **Статус: выполнено в 0.9.0.** Приложение разделено на :composeApp (KMP-библиотека) и :androidApp (оболочка); временные обходы AGP 9 убраны, Compose 1.12.2, AGP 9.5.3, Gradle 9.9.3, SDK 37. Ниже — исходный план, оставлен как история решения.

# План миграции на AGP 9 (+ Compose MP 1.13, SDK 37)

Состояние на 2026-12-05: 0.7.2, Kotlin 2.3.21, Compose MP 1.10.3, AGP 8.13.2, Gradle 8.14.3,
MapLibre 13.8.0, compileSdk/targetSdk 36. Один модуль `:composeApp` применяет и
`org.jetbrains.kotlin.multiplatform`, и `com.android.application`. AGP 9 такую комбинацию
не поддерживает, Compose MP 1.12+ требует AAR-метаданные с compileSdk 37. Поэтому потолок
сейчас — Compose 1.10.3 / SDK 36.

## Целевая структура

```
:shared          KMP-библиотека: commonMain, jvmMain, androidMain, desktopMain
                 + com.android.kotlin.multiplatform.library (AGP 9)
:androidApp      com.android.application, kotlin.android
                 манифест, иконки, ресурсы темы, applicationId, signing, R8
:desktopApp      (опционально) или оставить desktop-приложение в :shared как сейчас
```

Ключевой момент: `MainActivity`, сервисы, виджет и `res/` Android сейчас лежат в
`androidMain` KMP-модуля. Для варианта «app-модуль только оболочка» их можно оставить в
`:shared` (библиотека с Android-таргетом умеет содержать активити и ресурсы), а в `:androidApp`
держать только манифест, `applicationId`, signing и R8 — это минимальный по объёму вариант.

## Шаги

1. Ветка `agp9`, отдельный worktree. Main не трогать.
2. Вынести Android-приложение в `:androidApp`:
   - `settings.gradle.kts`: `include(":androidApp")`;
   - `:androidApp/build.gradle.kts`: `com.android.application`, `kotlin.android`, `namespace`,
     `applicationId ru.azimut.app`, signing из `keystore.properties`/env, `R8` + `proguardFiles`
     (`composeApp/proguard-rules.pro` → общий файл), зависимости `implementation(project(":shared"))`;
   - перенести `AndroidManifest.xml`, `res/`, `assets/`, `src/androidMain/AndroidManifest.xml`
     ссылки; `MainActivity` и сервисы остаются в `:shared/androidMain`, если библиотека их примет,
     иначе перенести вместе с манифестом.
3. `:shared`: заменить `com.android.application` на `com.android.kotlin.multiplatform.library`
   (AGP 9) + `com.android.library`-совместимая конфигурация; `desktop` target остаётся.
4. Поднять Gradle до 9.x (нужен AGP 9), затем AGP 9.5.3 и Compose MP 1.13.0,
   compileSdk/targetSdk 37 (платформа android-37; проверить наличие build-tools 37).
5. Проверки: `desktopTest`, `testDebugUnitTest`, `ktlintCheck`, `detekt`, `assembleDebug`,
   `assembleRelease` (R8, keep-rules), `bundleRelease`; APK запускается на телефоне,
   debug и release на одном ключе.
6. Обновить CI (`assembleRelease`, AAB, mapping уже есть), доки и `NEXT-SESSION.md`.

## Риски и что проверить

- `com.android.kotlin.multiplatform.library` + Compose resources/`compose.desktop` в одном модуле:
  официальная поддержка есть, но порядок плагинов и `androidLibrary {}` DSL надо сверить с
  документацией AGP 9.
- R8 keep-rules должны попасть в app-модуль (consumer-rules из `:shared` работают не для всех
  библиотек — MapLibre/BRouter/sqlite оставить явными).
- Compose MP 1.13 подтягивает androidx, требующие compileSdk 37 — SDK-платформа должна стоять
  в CI (сейчас AGP скачивает её сам).
- `desktopJar`/`sharedAssets` (профили BRouter) должны остаться в `:shared` и попадать в оба
  артефакта.
- Откат: ветка `agp9` не мержится, пока все проверки и запуск на телефоне не пройдены.

## Что уже готово к миграции

- `jvmMain` с общим JVM-кодом — меньше платформенных actual'ов.
- Debug и release на одном ключе — проверка release-сборки без стирания данных.
- CI собирает release и AAB, есть mapping.
