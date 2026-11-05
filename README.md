# DNG Camera

An Android camera app that saves every photo as a single-frame RAW image (DNG) straight from the sensor. There's no HDR stacking, no AI processing and no JPEG, just the data you can develop yourself in Lightroom, Snapseed, RawTherapee or darktable.

Photos are saved to `DCIM/DNG Camera`.

## Features

- **RAW only.** Each shot is one DNG frame with the phone's color calibration and lens metadata.
- **Exposure control.** Manual ISO and shutter speed, or auto with per-lens limits (highest auto ISO, slowest shutter). Six quick presets and named limit profiles switch the limits in one tap.
- **Focus.** Tap to focus, long-press to lock focus, exposure and white balance. A 1:1 loupe with a manual focus ring and a distance readout helps you check focus.
- **Lenses.** Every camera the phone lets apps open, including some hidden ones. You can set the closest focus distance and calibrate distances for each lens.
- **Capture modes.** Self-timer, burst, exposure bracketing (AEB), focus bracketing and timelapse.
- **Helpers.**
  - A shake warning when the shutter is too slow to hold by hand.
  - A shortcut to another camera app in very low light.
  - Screen dimming and camera sleep when idle.
- **Viewer.** Zoom to 100 % with a tap, swipe through recent shots and open a photo in your editor.
- **Settings.** Full backup and restore of all settings, and a larger text option.
- **Privacy.** The app has no internet permission, no ads and no tracking.

## Requirements

- Android 7.0 or newer.
- A phone that gives apps RAW images through the Camera2 API.

Not every phone does. Some allow RAW only in their own camera app. To check your phone, install a Camera2 info app such as *Camera2 API Probe* and look for `RAW` in the capabilities of a back camera. If no camera on the phone provides RAW, DNG Camera shows a notice instead of the viewfinder.

## Install

Download the APK from [Releases](../../releases) and open it on your phone. Android asks you to allow installing apps from that source. The app installs as `com.vecolam.dngcamera`.

## Samsung phones

Samsung opens some cameras only to apps with specific package names. One example is the separate telephoto sensor (ID 52) on the Galaxy S23. The APK in Releases doesn't get these hidden sensors. On the Galaxy S23 it still uses the telephoto, as physical camera 6 of the main camera.

The source can also build a version with the package name `com.samsung.android.ruler`, which Samsung allows to open the hidden sensors. That version isn't published. It can't be installed next to Samsung's own Quick Measure app, which uses the same package name.

## Build from source

You need Android Studio or the Android SDK with JDK 17 or newer.

```bash
./gradlew assembleDebug -PneutralId     # build used for Releases
./gradlew assembleDebug                 # Samsung package name
./gradlew testDebugUnitTest             # unit tests (Robolectric)
```

Builds are signed with `debug.keystore`, unless a `keystore.env` file with your own key passwords is present (see `app/build.gradle.kts`).

## How it was made

DNG Camera was designed and tested by Vecolam and written with the help of AI coding tools (Google AI Studio, Claude Code).

## License

© 2026 Vecolam. DNG Camera is free software under the [GNU General Public License v3.0](LICENSE). You can use, change and share it. Anyone who distributes a changed version must keep the author notice and publish their source code under the same license.

## Feedback

Please report bugs and ideas in [Issues](../../issues). A diagnostic log from *Settings > General > Logs* helps a lot.
