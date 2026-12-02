# Change plan: fix the loupe orientation and manual focus (DMF)

## Problem summary
1. **Rotated loupe image in landscape**: The original `90°` rotation turned the image upside down; rotating the other way (`270°`) puts it upright.
2. **Focus through the loupe not working and autofocus staying on**:
   - `lockFocusForManualDmf()` and `adjustManualFocusDistance()` called `setPhysicalCameraKey` for `CONTROL_AF_TRIGGER`, `CONTROL_AF_MODE` and `LENS_FOCUS_DISTANCE`. Physical cameras don't support AF keys as physical keys and threw `IllegalArgumentException`, so the code ended in the `catch` block and the `CONTROL_AF_MODE_OFF` request with `session.setRepeatingRequest` never reached the sensor.
   - `lockFocusForManualDmf()` sent `session.capture(CANCEL)`, and when `lastFocusDistance` was `null` no initial `LENS_FOCUS_DISTANCE` was set, so autofocus was not properly replaced by a fixed value.

## Steps

1. **CameraScreen.kt**:
   - Change the loupe crop rotation in landscape from `90f` to `270f` (`postRotate(270f)`).

2. **Camera2RawController.kt**:
   - In `lockFocusForManualDmf()`:
     - Remove `session.capture(CANCEL)` and the unsupported `setPhysicalCameraKey` calls for AF keys.
     - Guarantee an initial diopter value: if `lastFocusDistance == null`, take the middle of the sensor range via `getMaxFocusDistance()`.
     - Set `CONTROL_AF_MODE = CONTROL_AF_MODE_OFF`, `CONTROL_AF_TRIGGER = IDLE` directly in `builder`, clear `CONTROL_AF_REGIONS` and write `LENS_FOCUS_DISTANCE`.
     - Apply via `session.setRepeatingRequest()`.
   - In `adjustManualFocusDistance()`:
     - Remove `setPhysicalCameraKey` for AF keys and send the manual `LENS_FOCUS_DISTANCE` shift and `CONTROL_AF_MODE_OFF` directly through the main builder.
   - In `takePhoto()`:
     - Remove the unsupported `setPhysicalCameraKey` for `CONTROL_AF_MODE` and `LENS_FOCUS_DISTANCE`.

3. **Compilation**:
   - Verify the project build with the `compile_applet` tool.
