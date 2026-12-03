# AGENTS.md — Zaycelov («Охотничий помощник»)

Руководство для разработчиков и AI-агентов по сборке, тестированию и сопровождению Android-приложения **«Охотничий помощник»** (`ru.zaycelov.app`).

## 1. Требования к окружению

- **OS**: Windows / macOS / Linux
- **JDK**: JDK 21+ (рекомендуется JetBrains Runtime из комплекта Android Studio)
- **Android SDK**: `ANDROID_HOME` или `sdk.dir` в `local.properties` (`minSdk = 26`, `targetSdk = 34`, `compileSdk = 37`)
- **Gradle Wrapper**: `./gradlew` (Linux/macOS) или `.\gradlew.bat` (Windows PowerShell/CMD), версия Gradle `9.5.0`

## 2. Команды сборки

```powershell
# Сборка отладочного APK (app/build/outputs/apk/debug/app-debug.apk)
.\gradlew.bat assembleDebug --console=plain

# Сборка релизного APK
.\gradlew.bat assembleRelease --console=plain

# Проверка статическим анализатором Android Lint
.\gradlew.bat lintDebug --console=plain
```

## 3. Команды тестирования

```powershell
# Запуск всех unit- и интеграционных тестов (HareBeddingProbabilityEngine, TerrainAnalyzer, OfflineFallback)
.\gradlew.bat testDebugUnitTest --console=plain

# Запуск только тестов ядра вероятности лёжки русака (4 погодных сценария + тактика угодий)
.\gradlew.bat testDebugUnitTest --tests "ru.zaycelov.app.domain.logic.HareBeddingProbabilityEngineTest" --console=plain

# Запуск интеграционного теста офлайн-режима и кеширования DEM при сдвиге слайдера 0–48 ч
.\gradlew.bat testDebugUnitTest --tests "ru.zaycelov.app.data.OfflineFallbackIntegrationTest" --console=plain

# Запуск тестов расчёта уклона, экспозиции (Horn 3x3) и TPI
.\gradlew.bat testDebugUnitTest --tests "ru.zaycelov.app.data.terrain.TerrainAnalyzerTest" --console=plain
```

## 4. Установка и запуск на эмуляторе / устройстве

```powershell
# Установка debug APK на запущенный эмулятор (например, API 34)
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Запуск главной Activity
adb shell am start -n ru.zaycelov.app/.MainActivity
```

## 5. Архитектурные ограничения и правила проекта

1. **Архитектура**: `MVVM + Repository` (`data/` → `domain/` → `ui/`).
2. **Детерминированная модель (`HareBeddingProbabilityEngine`)**:
   - Никаких тяжёлых on-device ML-моделей.
   - Все пороги вынесены в именованные константы `companion object`, а коэффициенты влияния управляются через `HeuristicWeights` (DataStore + экран настроек).
3. **Безопасность и приватность**:
   - Запрещено хардкодить ключи API в исходном коде или коммитить `local.properties`. Опциональный ключ `OPENTOPOGRAPHY_API_KEY` читается только из локального `local.properties`.
   - Разрешены только `INTERNET`, `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` (исключительно в foreground по нажатию кнопки центрирования карты; фоновый трекинг запрещён) и `REQUEST_INSTALL_PACKAGES` (исключительно для встроенного обновления APK приложения из официального GitHub Releases по нажатию кнопки пользователем).
   - Никаких рекламных, аналитических или трекинговых SDK.
