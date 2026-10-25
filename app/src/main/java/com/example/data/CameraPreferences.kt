package com.example.data

import android.content.Context
import android.content.SharedPreferences

class CameraPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("pure_raw_camera_prefs", Context.MODE_PRIVATE)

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

    // --- JSON Konfiguračné Profily Limitov ---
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
            android.util.Log.e("CameraPreferences", "Chyba načítania JSON profilov", e)
            emptyList()
        }
    }

    fun saveProfile(profile: LimitsProfile) {
        val currentProfiles = getProfiles().toMutableList()
        currentProfiles.removeAll { it.name.equals(profile.name, ignoreCase = true) }
        currentProfiles.add(0, profile)
        persistProfiles(currentProfiles)
        setActiveProfileName(profile.name)
    }

    fun profileNameExists(name: String, exceptName: String? = null): Boolean =
        getProfiles().any {
            it.name.equals(name.trim(), ignoreCase = true) &&
                (exceptName == null || !it.name.equals(exceptName, ignoreCase = true))
        }

    /** Voľný názov v tvare „Názov (2)“, „Názov (3)“… pre uloženie ako nový profil. */
    fun nextFreeProfileName(baseName: String): String {
        val base = baseName.trim()
        if (!profileNameExists(base)) return base
        var i = 2
        while (profileNameExists("$base ($i)")) i++
        return "$base ($i)"
    }

    /**
     * Upraví existujúci profil (názov aj limity) na pôvodnom mieste v zozname.
     * Vráti false, ak profil neexistuje alebo nový názov už patrí inému profilu.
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

    /** Nahradí celú knižnicu profilov limitov (obnova zo zálohy). */
    fun replaceAllProfiles(profiles: List<LimitsProfile>) {
        persistProfiles(profiles)
    }

    // --- Profily aplikácie (všetky nastavenia) ---
    fun getAppProfiles(): List<AppProfile> {
        val jsonStr = prefs.getString(SettingsBackup.KEY_APP_PROFILES, null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(jsonStr)
            (0 until arr.length()).map { SettingsBackup.appProfileFromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            android.util.Log.e("CameraPreferences", "Chyba načítania profilov aplikácie", e)
            emptyList()
        }
    }

    private fun persistAppProfiles(profiles: List<AppProfile>) {
        val arr = org.json.JSONArray(profiles.map { SettingsBackup.appProfileToJson(it) })
        prefs.edit().putString(SettingsBackup.KEY_APP_PROFILES, arr.toString()).commit()
    }

    fun replaceAllAppProfiles(profiles: List<AppProfile>) = persistAppProfiles(profiles)

    fun getActiveAppProfileName(): String? = prefs.getString(SettingsBackup.KEY_ACTIVE_APP_PROFILE, null)

    fun setActiveAppProfileName(name: String?) {
        val editor = prefs.edit()
        if (name != null) editor.putString(SettingsBackup.KEY_ACTIVE_APP_PROFILE, name)
        else editor.remove(SettingsBackup.KEY_ACTIVE_APP_PROFILE)
        editor.commit()
    }

    fun appProfileNameExists(name: String, exceptName: String? = null): Boolean =
        getAppProfiles().any {
            it.name.equals(name.trim(), ignoreCase = true) &&
                (exceptName == null || !it.name.equals(exceptName, ignoreCase = true))
        }

    fun nextFreeAppProfileName(baseName: String): String {
        val base = baseName.trim()
        if (!appProfileNameExists(base)) return base
        var i = 2
        while (appProfileNameExists("$base ($i)")) i++
        return "$base ($i)"
    }

    /** Uloží profil aplikácie; existujúci profil s rovnakým názvom (bez ohľadu na veľkosť písmen) nahradí na jeho mieste. */
    fun saveAppProfile(profile: AppProfile) {
        val list = getAppProfiles().toMutableList()
        val index = list.indexOfFirst { it.name.equals(profile.name, ignoreCase = true) }
        if (index >= 0) list[index] = profile else list.add(0, profile)
        persistAppProfiles(list)
    }

    fun renameAppProfile(oldName: String, newName: String): Boolean {
        val list = getAppProfiles().toMutableList()
        val index = list.indexOfFirst { it.name.equals(oldName, ignoreCase = true) }
        if (index < 0 || appProfileNameExists(newName, exceptName = oldName)) return false
        list[index] = list[index].copy(name = newName.trim())
        persistAppProfiles(list)
        if (getActiveAppProfileName().equals(oldName, ignoreCase = true)) setActiveAppProfileName(newName.trim())
        return true
    }

    fun deleteAppProfile(name: String) {
        persistAppProfiles(getAppProfiles().filterNot { it.name.equals(name, ignoreCase = true) })
        if (getActiveAppProfileName().equals(name, ignoreCase = true)) setActiveAppProfileName(null)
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

    // --- Skratka na inú kameru pri silnej podexpozícii ---
    fun isUnderExposureShortcutEnabled(): Boolean = prefs.getBoolean("underexp_shortcut_enabled", true)
    fun setUnderExposureShortcutEnabled(enabled: Boolean) = prefs.edit().putBoolean("underexp_shortcut_enabled", enabled).apply()

    fun getUnderExposureEvThreshold(): Float = prefs.getFloat("underexp_ev_threshold", -2.5f)
    fun setUnderExposureEvThreshold(threshold: Float) = prefs.edit().putFloat("underexp_ev_threshold", threshold).apply()

    fun getUnderExposureDelaySeconds(): Int = prefs.getInt("underexp_delay_seconds", 2).coerceIn(1, 5)
    fun setUnderExposureDelaySeconds(seconds: Int) = prefs.edit().putInt("underexp_delay_seconds", seconds.coerceIn(1, 5)).apply()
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
