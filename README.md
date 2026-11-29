# DNG Camera

An Android camera app that saves every photo as a single-frame RAW image (DNG) straight from the sensor. There's no HDR stacking, no AI processing and no JPEG, just the data you can develop yourself in Lightroom, Snapseed, RawTherapee or darktable.

Photos are saved to `DCIM/DNG Camera`.

> **Beta.** DNG Camera works well on the phones it was tested on (see [Tested phones](#tested-phones)), but Android phones differ a lot in what their cameras allow. If something doesn't work on yours, please [tell us which phone it is](../../issues/new/choose). Reports that it works are welcome too.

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

## Tested phones

| Phone | Android | Notes |
|---|---|---|
| Samsung Galaxy S23 | 17 | All features. Telephoto through the main camera (see [Samsung phones](#samsung-phones)). |
| HONOR 400 Lite | 16 | Ultra-wide and main camera. |
| Huawei P30 | 10 | Ultra-wide and telephoto. The main camera doesn't provide RAW to other apps. |

Your phone isn't listed? Try it and [send a phone report](../../issues/new/choose).

## Known limitations

- Some phones give RAW images only to their own camera app. DNG Camera then shows a notice instead of the viewfinder.
- RAW files are large and need a RAW editor. Some gallery apps show only a small preview of a DNG.
- The viewfinder can show how dark or bright the photo will come out, but only approximately. In the 1:1 loupe this works on Android 13 and newer.
- Focus distances are only as accurate as the data the phone reports. Calibrating each lens in *Settings > Lenses* makes them more precise.
- Not tested on tablets and foldable phones.

## Install

Download the APK from [Releases](../../releases) and open it on your phone. Android asks you to allow installing apps from that source. The app installs as `com.vecolam.dngcamera`.

Beta versions are marked as *pre-release* on GitHub. Updates install over the previous version and keep your settings.

### Verify the APK

Every release is signed with the same key. To check that an APK really comes from this project, compare its signing certificate with this SHA-256 fingerprint:

```
F6:D8:68:52:2D:97:95:06:58:A3:EE:B3:FF:35:2E:5E:CF:67:B7:ED:40:77:5F:7C:E5:8D:EE:0D:83:AE:96:57
```

Package name: `com.vecolam.dngcamera`. On a phone you can use [AppVerifier](https://github.com/soupslurpr/AppVerifier); on a computer with the Android SDK, run `apksigner verify --print-certs dngcamera-X.Y.Z.apk`.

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

- **Bugs and phone reports:** [Issues](../../issues/new/choose). Please include your phone model and Android version. A diagnostic log from *Settings > General > Logs* helps a lot.
- **Questions and ideas:** [Discussions](../../discussions).
