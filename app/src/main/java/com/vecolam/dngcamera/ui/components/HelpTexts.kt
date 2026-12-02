package com.vecolam.dngcamera.ui.components

/**
 * Help for the settings: shown after tapping “?” next to a section, and in full in the guide (Settings in detail tab).
 * The settings themselves keep only short descriptions, so they don't add visual noise.
 */
internal object HelpTexts {
    const val LIMITS = "In auto, the shutter stays at or faster than the slowest shutter and ISO rises only up to Max auto ISO. Limits are per lens. Reset to clean Auto is in the preset menu (⋮)."
    const val PROFILES = "A named set of Max auto ISO and slowest shutter for every lens. Load, share or export it from the ⋮ menu."
    const val EXPOSURE_OFFSET = "Makes auto exposure brighter (+) or darker (−) on every lens, for a phone that meters too dark or too bright. EV in the viewfinder counts from this new zero. Manual ISO and S stay as set."
    const val TIMER = "The timer button next to the flash cycles OFF → custom → 2 s → 5 s → 10 s. This sets the custom time. It works with single shots, AEB, burst and focus bracketing."
    const val TIMELAPSE = "Each frame is a RAW DNG with locked exposure and focus. Recording stops at 95 % storage use."
    const val IDLE = "Without a touch for this long the screen dims, 30 s later the camera sleeps. Tap or press a volume button to wake it. Timelapse, the self-timer and running captures are never interrupted."
    const val SCREEN_ROTATION = "Auto turns the app with the phone. Portrait or Landscape keeps the screen layout fixed; Landscape still flips when you turn the phone upside down. Photos always get the right orientation from the motion sensor, whatever you choose."
    const val BRIGHTNESS = "Locked: the screen always uses this brightness. Unlocked: the minimum applies only in the dark, in bright light the automatic brightness takes over."
    const val LOW_LIGHT = "When the scene is too dark, a button in the viewfinder opens another camera app, for example its night mode."
    const val SHAKE = "A red icon in the viewfinder shows when the shutter is slower than is safe to hold by hand. Tap it to switch to the nearest preset with a safe time, or to full auto. The safe time comes from the focal length; lenses with optical stabilization get a longer one."
    const val EXPOSURE_WARNING = "The EV value turns red when the photo will be darker or brighter than the camera meters by more than this, for example because of preset limits. With the preview switch on, the viewfinder and the loupe show the photo as dark or bright as it will come out."
    const val VIGNETTING = "On: the phone brightens the dark corners in the viewfinder. Off: the viewfinder shows the corners as the sensor sees them, like the DNG. On most phones the DNG is saved without this correction either way; editors fix vignetting with a lens profile."
    const val BACKUP = "A full backup holds all settings, lenses, limits, presets and limit profiles. Import recognises backups and shared limit profiles. Lens calibrations are restored only on the same phone model."
    const val LENSES = "Tap a lens to rename it, change its sensor or remove it. Measure closest focus: turn the 1:1 ring to the nearest sharp point and enter the measured distance; manual focus then stops there. The setup is part of the full backup."
    const val EXPOSURE_PREVIEW = "How strongly the viewfinder darkens when the photo will be darker than the meter. 1.0× is physically exact; raise it if the photo comes out darker than the preview shows. Drag the slider to change it."

    /** Everything together for the guide. */
    val ALL = listOf(
        "Limits" to LIMITS,
        "Limit profiles" to PROFILES,
        "Exposure offset" to EXPOSURE_OFFSET,
        "Self-timer" to TIMER,
        "Timelapse" to TIMELAPSE,
        "Screen brightness" to BRIGHTNESS,
        "Screen rotation" to SCREEN_ROTATION,
        "Dim and sleep" to IDLE,
        "Shake warning" to SHAKE,
        "Exposure warning" to EXPOSURE_WARNING,
        "Low-light shortcut" to LOW_LIGHT,
        "Vignetting correction" to VIGNETTING,
        "Backup" to BACKUP,
        "Lenses" to LENSES,
        "Exposure preview" to EXPOSURE_PREVIEW
    )
}
