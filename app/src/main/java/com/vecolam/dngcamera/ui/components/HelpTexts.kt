package com.vecolam.dngcamera.ui.components

import androidx.annotation.StringRes
import com.vecolam.dngcamera.R

/**
 * String resource keys for contextual "?" help dialogs across Settings.
 */
internal object HelpTexts {
    @StringRes val LIMITS = R.string.help_limits
    @StringRes val PROFILES = R.string.help_profiles
    @StringRes val EXPOSURE_OFFSET = R.string.help_exposure_offset
    @StringRes val TIMER = R.string.help_timer
    @StringRes val TIMELAPSE = R.string.help_timelapse
    @StringRes val IDLE = R.string.help_idle
    @StringRes val SCREEN_ROTATION = R.string.help_screen_rotation
    @StringRes val BRIGHTNESS = R.string.help_brightness
    @StringRes val LOW_LIGHT = R.string.help_low_light
    @StringRes val SHAKE = R.string.help_shake
    @StringRes val EXPOSURE_WARNING = R.string.help_exposure_warning
    @StringRes val VIGNETTING = R.string.help_vignetting
    @StringRes val BACKUP = R.string.help_backup
    @StringRes val LENSES = R.string.help_lenses
    @StringRes val EXPOSURE_PREVIEW = R.string.help_exposure_preview

    /** Title and text of every help, for the "Settings in detail" card in the guide. */
    val ALL = listOf(
        R.string.help_limits_title to LIMITS,
        R.string.help_profiles_title to PROFILES,
        R.string.help_exposure_offset_title to EXPOSURE_OFFSET,
        R.string.help_timer_title to TIMER,
        R.string.help_timelapse_title to TIMELAPSE,
        R.string.help_brightness_title to BRIGHTNESS,
        R.string.help_screen_rotation_title to SCREEN_ROTATION,
        R.string.help_idle_title to IDLE,
        R.string.help_shake_title to SHAKE,
        R.string.help_exposure_warning_title to EXPOSURE_WARNING,
        R.string.help_low_light_title to LOW_LIGHT,
        R.string.help_vignetting_title to VIGNETTING,
        R.string.help_backup_title to BACKUP,
        R.string.help_lenses_title to LENSES,
        R.string.help_exposure_preview_title to EXPOSURE_PREVIEW
    )
}
