package com.vecolam.dngcamera.data

import android.content.Context
import android.content.SharedPreferences

class CameraPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(SettingsBackup.PREFS_LIMITS, Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LAST_CAMERA_ID = "last_selected_camera_id"
        private const val KEY_HIDDEN_CAMERA_IDS = "hidden_camera_ids"
        private const val KEY_CUSTOM_LABEL_PREFIX = "custom_label_"
        private const val KEY_MAX_AUTO_ISO = "max_auto_iso"
        private const val KEY_ANTI_BLUR_MIN_SHUTTER = "anti_blur_min_shutter"
        private const val KEY_LAST_MANUAL_ISO = "last_manual_iso"
        private const val KEY_LAST_MANUAL_EXPOSURE_TIME = "last_manual_exposure_time"
        private const val KEY_PROFILES_JSON = "limits_profiles_json"
        private const val KEY_ACTIVE_PROFILE_NAME = "active_profile_name"
    }

    fun getLastCameraId(): String? {
        return prefs.getString(KEY_LAST_CAMERA_ID, null)
    }

    fun setLastCameraId(cameraId: String) {
        prefs.edit().putString(KEY_LAST_CAMERA_ID, cameraId).apply()
    }

    fun getMaxAutoIso(lensKey: String): Int {
        return prefs.getInt("${KEY_MAX_AUTO_ISO}_$lensKey", 0)
    }

    fun setMaxAutoIso(lensKey: String, maxIso: Int) {
        prefs.edit().putInt("${KEY_MAX_AUTO_ISO}_$lensKey", maxIso).apply()
    }

    fun getAntiBlurMinShutterSpeed(lensKey: String): Long {
        return prefs.getLong("${KEY_ANTI_BLUR_MIN_SHUTTER}_$lensKey", 0L)
    }

    fun setAntiBlurMinShutterSpeed(lensKey: String, timeNs: Long) {
        prefs.edit().putLong("${KEY_ANTI_BLUR_MIN_SHUTTER}_$lensKey", timeNs).apply()
    }

    fun getLastManualIso(): Int? {
        return if (prefs.contains(KEY_LAST_MANUAL_ISO)) prefs.getInt(KEY_LAST_MANUAL_ISO, -1).takeIf { it > 0 } else null
    }

    fun setLastManualIso(iso: Int?) {
        val editor = prefs.edit()
        if (iso != null) {
            editor.putInt(KEY_LAST_MANUAL_ISO, iso)
        } else {
            editor.remove(KEY_LAST_MANUAL_ISO)
        }
        editor.apply()
    }

    fun getLastManualExposureTime(): Long? {
        return if (prefs.contains(KEY_LAST_MANUAL_EXPOSURE_TIME)) prefs.getLong(KEY_LAST_MANUAL_EXPOSURE_TIME, -1L).takeIf { it > 0L } else null
    }

    fun setLastManualExposureTime(timeNs: Long?) {
        val editor = prefs.edit()
        if (timeNs != null) {
            editor.putLong(KEY_LAST_MANUAL_EXPOSURE_TIME, timeNs)
        } else {
            editor.remove(KEY_LAST_MANUAL_EXPOSURE_TIME)
        }
        editor.apply()
    }

    fun getHiddenCameraIds(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_CAMERA_IDS, emptySet()) ?: emptySet()
    }

    fun setCameraHidden(cameraId: String, hidden: Boolean) {
        val current = getHiddenCameraIds().toMutableSet()
        if (hidden) {
            current.add(cameraId)
        } else {
            current.remove(cameraId)
        }
        prefs.edit().putStringSet(KEY_HIDDEN_CAMERA_IDS, current).apply()
    }

    fun getCustomLabel(cameraId: String): String? {
        return prefs.getString(KEY_CUSTOM_LABEL_PREFIX + cameraId, null)
    }

    fun setCustomLabel(cameraId: String, label: String) {
        prefs.edit().putString(KEY_CUSTOM_LABEL_PREFIX + cameraId, label).apply()
    }

    // --- Lens setup (Lenses tab) ---
    fun getLensEntries(): List<LensEntry>? {
        val json = prefs.getString("lens_config_json", null) ?: return null
        return try {
            LensConfig.fromJson(json).takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            android.util.Log.e("CameraPreferences", "Failed to load the lens setup", e)
            null
        }
    }

    fun setLensEntries(entries: List<LensEntry>) {
        prefs.edit().putString("lens_config_json", LensConfig.toJson(entries)).apply()
    }

    // --- JSON limit profiles ---
    fun getActiveProfileName(): String? {
        return prefs.getString(KEY_ACTIVE_PROFILE_NAME, null)
    }

    fun setActiveProfileName(name: String?) {
        val editor = prefs.edit()
        if (name != null) {
            editor.putString(KEY_ACTIVE_PROFILE_NAME, name)
        } else {
            editor.remove(KEY_ACTIVE_PROFILE_NAME)
        }
        editor.apply()
    }

    fun getProfiles(): List<LimitsProfile> {
        val jsonStr = prefs.getString(KEY_PROFILES_JSON, null) ?: return emptyList()
        return try {
            val jsonArray = org.json.JSONArray(jsonStr)
            (0 until jsonArray.length()).map { SettingsBackup.limitsProfileFromJson(jsonArray.getJSONObject(it)) }
        } catch (e: Exception) {
            android.util.Log.e("CameraPreferences", "Failed to load JSON profiles", e)
            emptyList()
        }
    }

    fun saveProfile(profile: LimitsProfile) {
        val currentProfiles = getProfiles().toMutableList()
        // Overwriting keeps the profile in its place in the list, a new one goes first
        val index = currentProfiles.indexOfFirst { it.name.equals(profile.name, ignoreCase = true) }
        currentProfiles.removeAll { it.name.equals(profile.name, ignoreCase = true) }
        currentProfiles.add(if (index >= 0) index else 0, profile)
        persistProfiles(currentProfiles)
        setActiveProfileName(profile.name)
    }

    fun profileNameExists(name: String, exceptName: String? = null): Boolean =
        getProfiles().any {
            it.name.equals(name.trim(), ignoreCase = true) &&
                (exceptName == null || !it.name.equals(exceptName, ignoreCase = true))
        }

    /** A free name like “Name (2)”, “Name (3)”… for saving as a new profile. */
    fun nextFreeProfileName(baseName: String): String {
        val base = baseName.trim()
        if (!profileNameExists(base)) return base
        var i = 2
        while (profileNameExists("$base ($i)")) i++
        return "$base ($i)"
    }

    /**
     * Updates an existing profile (name and limits) in its place in the list.
     * Returns false if the profile doesn't exist or the new name already belongs to another profile.
     */
    fun updateProfile(oldName: String, updated: LimitsProfile): Boolean {
        val profiles = getProfiles().toMutableList()
        val index = profiles.indexOfFirst { it.name.equals(oldName, ignoreCase = true) }
        if (index < 0) return false
        if (profileNameExists(updated.name, exceptName = oldName)) return false
        profiles[index] = updated
        persistProfiles(profiles)
        if (getActiveProfileName().equals(oldName, ignoreCase = true)) {
            setActiveProfileName(updated.name)
        }
        return true
    }

    fun deleteProfile(profileName: String) {
        val currentProfiles = getProfiles().toMutableList()
        currentProfiles.removeAll { it.name.equals(profileName, ignoreCase = true) }
        persistProfiles(currentProfiles)
        if (getActiveProfileName() == profileName) {
            setActiveProfileName(null)
        }
    }

    private fun persistProfiles(profiles: List<LimitsProfile>) {
        val jsonArray = org.json.JSONArray(profiles.map { SettingsBackup.limitsProfileToJson(it) })
        prefs.edit().putString(KEY_PROFILES_JSON, jsonArray.toString()).apply()
    }

    /** Replaces the whole limit profile library (restore from a backup). */
    fun replaceAllProfiles(profiles: List<LimitsProfile>) {
        persistProfiles(profiles)
    }

    /** Deletes data of removed app profiles (if any are left from testing). */
    fun removeLegacyAppProfiles() {
        prefs.edit().remove(SettingsBackup.KEY_APP_PROFILES).remove(SettingsBackup.KEY_ACTIVE_APP_PROFILE).apply()
    }


    fun resetAllLensLimits(lensKeys: List<String>) {
        val editor = prefs.edit()
        for (key in lensKeys) {
            editor.remove("${KEY_MAX_AUTO_ISO}_$key")
            editor.remove("${KEY_ANTI_BLUR_MIN_SHUTTER}_$key")
        }
        editor.remove("${KEY_MAX_AUTO_ISO}_default")
        editor.remove("${KEY_ANTI_BLUR_MIN_SHUTTER}_default")
        editor.remove(KEY_ACTIVE_PROFILE_NAME)
        editor.apply()
    }

    fun getTimelapseInterval(): Int = prefs.getInt("timelapse_interval", 3)
    fun setTimelapseInterval(seconds: Int) = prefs.edit().putInt("timelapse_interval", seconds).apply()
    fun getTimelapseDuration(): Int = prefs.getInt("timelapse_duration", 0)
    fun setTimelapseDuration(minutes: Int) = prefs.edit().putInt("timelapse_duration", minutes).apply()

    // --- Shortcut to another camera on strong underexposure ---
    fun isUnderExposureShortcutEnabled(): Boolean = prefs.getBoolean("underexp_shortcut_enabled", true)
    fun setUnderExposureShortcutEnabled(enabled: Boolean) = prefs.edit().putBoolean("underexp_shortcut_enabled", enabled).apply()

    fun getUnderExposureEvThreshold(): Float = prefs.getFloat("underexp_ev_threshold", -2.5f)
    fun setUnderExposureEvThreshold(threshold: Float) = prefs.edit().putFloat("underexp_ev_threshold", threshold).apply()

    fun getUnderExposureDelaySeconds(): Int = prefs.getInt("underexp_delay_seconds", 2).coerceIn(1, 5)
    fun setUnderExposureDelaySeconds(seconds: Int) = prefs.edit().putInt("underexp_delay_seconds", seconds.coerceIn(1, 5)).apply()

    // --- Exposure calibration (EV bias) and loupe (DMF) sensitivity ---
    fun getExposureCalibrationEv(): Float = prefs.getFloat("exposure_calibration_ev", 0.0f)
    fun setExposureCalibrationEv(ev: Float) = prefs.edit().putFloat("exposure_calibration_ev", ev).apply()

    fun getDmfSensitivity(): Float = prefs.getFloat("dmf_sensitivity", 1.0f)
    fun setDmfSensitivity(value: Float) = prefs.edit().putFloat("dmf_sensitivity", value).apply()
	// --- Test switches for hardware parameters ---
    fun isZslEnabled(): Boolean = prefs.getBoolean("test_zsl_enabled", false)
    fun setZslEnabled(enabled: Boolean) = prefs.edit().putBoolean("test_zsl_enabled", enabled).apply()

    fun isShadingModeOff(): Boolean = prefs.getBoolean("test_shading_off", true)
    fun setShadingModeOff(enabled: Boolean) = prefs.edit().putBoolean("test_shading_off", enabled).apply()

    fun isViewfinderBrightnessLocked(): Boolean = prefs.getBoolean("viewfinder_brightness_locked", true)
    fun setViewfinderBrightnessLocked(locked: Boolean) = prefs.edit().putBoolean("viewfinder_brightness_locked", locked).apply()

    fun getUnderExposureAutoIso(): Int = prefs.getInt("underexp_auto_iso", 400)
    fun setUnderExposureAutoIso(iso: Int) = prefs.edit().putInt("underexp_auto_iso", iso).apply()

    fun getViewfinderMinBrightness(): Float = prefs.getFloat("viewfinder_min_brightness", 0f)
    fun setViewfinderMinBrightness(value: Float) = prefs.edit().putFloat("viewfinder_min_brightness", value).apply()

    fun getIdleSleepSeconds(): Int = prefs.getInt("idle_sleep_seconds", 120)
    fun getFontSizeStep(): Int = prefs.getInt("font_size_step", 0)
    fun setFontSizeStep(value: Int) = prefs.edit().putInt("font_size_step", value).apply()
    /** Screen rotation: 0 = follows the phone, 1 = always portrait, 2 = always landscape. */
    fun getScreenRotation(): Int = prefs.getInt("screen_rotation", 0)
    fun setScreenRotation(value: Int) = prefs.edit().putInt("screen_rotation", value).apply()
    fun getExposureDisplay(): com.vecolam.dngcamera.camera.ExposureDisplaySettings = com.vecolam.dngcamera.camera.ExposureDisplaySettings(
        warningThresholdEv = prefs.getFloat("ev_warning_threshold", 1.0f).coerceIn(0.5f, 3.0f),
        simulateInViewfinder = prefs.getBoolean("exposure_simulation", false)
    )
    fun setExposureDisplay(value: com.vecolam.dngcamera.camera.ExposureDisplaySettings) = prefs.edit()
        .putFloat("ev_warning_threshold", value.warningThresholdEv)
        .putBoolean("exposure_simulation", value.simulateInViewfinder)
        .apply()
    fun getShakeWarning(): com.vecolam.dngcamera.camera.ShakeWarningSettings = com.vecolam.dngcamera.camera.ShakeWarningSettings(
        enabled = prefs.getBoolean("shake_warning_enabled", true),
        toleranceHalfStops = prefs.getInt("shake_warning_tolerance", 0).coerceIn(-2, 2),
        includeManual = prefs.getBoolean("shake_warning_manual", false)
    )
    fun setShakeWarning(value: com.vecolam.dngcamera.camera.ShakeWarningSettings) = prefs.edit()
        .putBoolean("shake_warning_enabled", value.enabled)
        .putInt("shake_warning_tolerance", value.toleranceHalfStops)
        .putBoolean("shake_warning_manual", value.includeManual)
        .apply()
    fun setIdleSleepSeconds(value: Int) = prefs.edit().putInt("idle_sleep_seconds", value).apply()
}

data class LensLimitItem(
    val lensKey: String,
    val maxAutoIso: Int = 0,
    val antiBlurMinShutterNs: Long = 0L
)

data class LimitsProfile(
    val name: String,
    val timestamp: Long = System.currentTimeMillis(),
    val limits: Map<String, LensLimitItem> = emptyMap()
)
