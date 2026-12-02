# DNG Camera (formerly PureRAW Camera)

Native Android app (Kotlin, Jetpack Compose, Camera2 API) that saves DNG RAW photos to `DCIM/DNG Camera`. Generated in Google AI Studio, now developed locally.

## Working rules
- Talk to the user in Slovak. Everything that goes to GitHub is in English: commit messages, code comments, script names and their output.
- Work in stages: one stage → build → install on the phone → commit → stop for the user's check.
- Show a preview before changing UI sizes or layout.
- Don't change behaviour the user didn't ask about.
- With every stage, add a short English line to `## [Unreleased]` in `CHANGELOG.md` (what changed for the user, not how).

## Versions and releases
- The version is set only by `versionName` (major.minor.patch) in `app/build.gradle.kts`; `versionCode` is computed from it (1.2.3 -> 10203).
- Only the neutral build (`com.vecolam.dngcamera`) is published. Release: raise `versionName`, rename `## [Unreleased]` in `CHANGELOG.md` to `## [x.y.z] - date`, commit, run `Release.bat` (signed release APK into `dist\`, tag `vx.y.z`, GitHub Release via `gh`). `Release.bat -BuildOnly` only builds. Never publish without the user's yes.
- Every published APK must be signed with `my-upload-key.jks`, otherwise users can't update.

## Build and install
- `gradlew.bat assembleDebug` builds `app/build/outputs/apk/debug/app-debug.apk`.
- `Install-to-phone.bat` builds the public app (`-PneutralId`) and installs it with `adb -s <serial> install -r` on every connected phone (USB or wireless debugging), then launches it. The Samsung-ID variant is no longer used.
- Gradle 9.3.1 wrapper, AGP 9.1.1, JDK from Android Studio (`JAVA_HOME` = Studio `jbr`). `local.properties` points to `%LOCALAPPDATA%\Android\Sdk`.
- adb: `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe` (not on PATH).
- Unit tests: `gradlew.bat testDebugUnitTest` (Robolectric).

## Do not touch
- The `signingConfigs` in `app/build.gradle.kts` are required by AI Studio. Locally, debug and release are both signed with `my-upload-key.jks`; its passwords are in `keystore.env`. Both files are outside git and must be backed up. Without `keystore.env` (AI Studio) debug falls back to `debug.keystore`.
- `applicationId = "com.samsung.android.ruler"` is intentional: Samsung only opens hidden sensors (e.g. ID 52) to allow-listed packages. Don't change it without asking: a new ID installs as a separate app and loses those sensors. `gradlew.bat installDebug -PneutralId` builds the public app `com.vecolam.dngcamera` ("DNG Camera"; the Samsung build is labelled "DNG Camera S"); on the S23 it still gets the tele as physical ID 6 via logical 0.
- No per-brand or per-model lens logic in code: sensors, labels and closest focus live in the lens config (`LensConfig.kt`, Settings > Lenses).

## Compose pitfalls
- A lambda used inside `pointerInput(Unit)` or `remember { movableContentOf { ... } }` keeps the values from the first composition. Use `rememberUpdatedState` or real keys. Both caused real bugs here (frozen preview, loupe focusing on the old point).

## Debugging
- The app has its own diagnostic log (`CameraDiagnostics.kt`). For crashes use `adb logcat`.
