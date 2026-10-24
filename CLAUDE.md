# PureRAW Camera

Native Android app (Kotlin, Jetpack Compose, Camera2 API) that saves DNG RAW photos to `DCIM/RawCamera`. Generated in Google AI Studio, now developed locally.

## Working rules
- Talk to the user and write commit messages in Slovak.
- Work in stages: one stage → build → install on the phone → commit → stop for the user's check.
- Show a preview before changing UI sizes or layout.
- Don't change behaviour the user didn't ask about.

## Build and install
- `gradlew.bat assembleDebug` builds `app/build/outputs/apk/debug/app-debug.apk`.
- `Nahraj-do-telefonu.bat` (or `gradlew.bat installDebug`) installs it on a phone connected by USB or wireless debugging and launches it.
- Gradle 9.3.1 wrapper, AGP 9.1.1, JDK from Android Studio (`JAVA_HOME` = Studio `jbr`). `local.properties` points to `%LOCALAPPDATA%\Android\Sdk`.
- adb: `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe` (not on PATH).
- Unit tests: `gradlew.bat testDebugUnitTest` (Robolectric).

## Do not touch
- The `signingConfigs` and `signingConfig` lines in `app/build.gradle.kts` are required by AI Studio. The debug build is signed with `debug.keystore` in the project root (a copy of `~/.android/debug.keystore`).
- `applicationId = "com.samsung.android.ruler"` is intentional (left by AI Studio). Don't change it without asking: a new ID installs as a separate app.

## Debugging
- The app has its own diagnostic log (`CameraDiagnostics.kt`). For crashes use `adb logcat`.
