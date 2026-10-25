package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Pomenovaný profil aplikácie: snímka všetkých nastavení (bez zoznamov profilov). */
data class AppProfile(
    val name: String,
    val timestamp: Long = System.currentTimeMillis(),
    val settingsJson: String
)

/** Obsah súboru vybraného pri importe. */
sealed interface ImportedFile {
    data class LimitsProfileFile(val profile: LimitsProfile) : ImportedFile
    data class AppProfileFile(val profile: AppProfile) : ImportedFile
    data class BackupFile(
        val settings: JSONObject,
        val limitsProfiles: List<LimitsProfile>,
        val appProfiles: List<AppProfile>,
        val created: Long
    ) : ImportedFile
    data class Invalid(val reason: String) : ImportedFile
}

/**
 * Snímky nastavení, súbory profilov a kompletná záloha.
 * Nastavenia ležia v dvoch SharedPreferences súboroch; ukladajú sa všetky kľúče okrem zoznamov profilov.
 */
object SettingsBackup {
    const val PREFS_LIMITS = "pure_raw_camera_prefs"
    const val PREFS_SETTINGS = "camera_settings_prefs"
    private val PREF_FILES = listOf(PREFS_LIMITS, PREFS_SETTINGS)

    const val KEY_LIMITS_PROFILES = "limits_profiles_json"
    const val KEY_APP_PROFILES = "app_profiles_json"
    const val KEY_ACTIVE_APP_PROFILE = "active_app_profile_name"

    /** Kľúče, ktoré nie sú „nastavenie“, ale knižnica profilov – do snímky nepatria. */
    private val EXCLUDED_KEYS = setOf(KEY_LIMITS_PROFILES, KEY_APP_PROFILES, KEY_ACTIVE_APP_PROFILE)

    private const val TYPE_LIMITS_PROFILE = "pureraw.limitsProfile"
    private const val TYPE_APP_PROFILE = "pureraw.appProfile"
    private const val TYPE_BACKUP = "pureraw.backup"
    private const val FORMAT_VERSION = 1

    // ---------- Snímka nastavení ----------

    fun snapshot(context: Context): JSONObject {
        val root = JSONObject()
        for (file in PREF_FILES) {
            val obj = JSONObject()
            val all = context.getSharedPreferences(file, Context.MODE_PRIVATE).all
            for ((key, value) in all) {
                if (key in EXCLUDED_KEYS || value == null) continue
                val typed = JSONObject()
                when (value) {
                    is Boolean -> typed.put("t", "b").put("v", value)
                    is Int -> typed.put("t", "i").put("v", value)
                    is Long -> typed.put("t", "l").put("v", value)
                    is Float -> typed.put("t", "f").put("v", value.toDouble())
                    is String -> typed.put("t", "s").put("v", value)
                    is Set<*> -> typed.put("t", "ss").put("v", JSONArray(value.map { it.toString() }))
                    else -> continue
                }
                obj.put(key, typed)
            }
            root.put(file, obj)
        }
        return root
    }

    /** Nahradí všetky nastavenia snímkou. Knižnica profilov zostáva nedotknutá. */
    fun apply(context: Context, snapshot: JSONObject) {
        for (file in PREF_FILES) {
            val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            prefs.all.keys.filter { it !in EXCLUDED_KEYS }.forEach { editor.remove(it) }
            val obj = snapshot.optJSONObject(file)
            if (obj != null) {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key in EXCLUDED_KEYS) continue
                    val typed = obj.optJSONObject(key) ?: continue
                    when (typed.optString("t")) {
                        "b" -> editor.putBoolean(key, typed.optBoolean("v"))
                        "i" -> editor.putInt(key, typed.optInt("v"))
                        "l" -> editor.putLong(key, typed.optLong("v"))
                        "f" -> editor.putFloat(key, typed.optDouble("v").toFloat())
                        "s" -> editor.putString(key, typed.optString("v"))
                        "ss" -> {
                            val arr = typed.optJSONArray("v") ?: JSONArray()
                            editor.putStringSet(key, (0 until arr.length()).map { arr.getString(it) }.toSet())
                        }
                    }
                }
            }
            editor.commit()
        }
    }

    // ---------- Profily limitov ----------

    fun limitsProfileToJson(p: LimitsProfile): JSONObject {
        val obj = JSONObject()
        obj.put("name", p.name)
        obj.put("timestamp", p.timestamp)
        val limitsObj = JSONObject()
        for ((key, item) in p.limits) {
            limitsObj.put(
                key,
                JSONObject()
                    .put("maxAutoIso", item.maxAutoIso)
                    .put("antiBlurMinShutterNs", item.antiBlurMinShutterNs)
            )
        }
        obj.put("limits", limitsObj)
        return obj
    }

    fun limitsProfileFromJson(obj: JSONObject): LimitsProfile {
        val limitsMap = mutableMapOf<String, LensLimitItem>()
        obj.optJSONObject("limits")?.let { limitsObj ->
            val keys = limitsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val itemObj = limitsObj.getJSONObject(key)
                limitsMap[key] = LensLimitItem(
                    lensKey = key,
                    maxAutoIso = itemObj.optInt("maxAutoIso", 0),
                    antiBlurMinShutterNs = itemObj.optLong("antiBlurMinShutterNs", 0L)
                )
            }
        }
        return LimitsProfile(obj.getString("name"), obj.optLong("timestamp", System.currentTimeMillis()), limitsMap)
    }

    // ---------- Profily aplikácie ----------

    fun appProfileToJson(p: AppProfile): JSONObject = JSONObject()
        .put("name", p.name)
        .put("timestamp", p.timestamp)
        .put("settings", JSONObject(p.settingsJson))

    fun appProfileFromJson(obj: JSONObject): AppProfile = AppProfile(
        name = obj.getString("name"),
        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
        settingsJson = (obj.optJSONObject("settings") ?: JSONObject()).toString()
    )

    // ---------- Súbory ----------

    private fun header(type: String) = JSONObject()
        .put("type", type)
        .put("version", FORMAT_VERSION)
        .put("app", "PureRAW Camera")

    fun limitsProfileFile(p: LimitsProfile): String =
        header(TYPE_LIMITS_PROFILE).put("profile", limitsProfileToJson(p)).toString(2)

    fun appProfileFile(p: AppProfile): String =
        header(TYPE_APP_PROFILE).put("profile", appProfileToJson(p)).toString(2)

    fun backupFile(settings: JSONObject, limitsProfiles: List<LimitsProfile>, appProfiles: List<AppProfile>): String =
        header(TYPE_BACKUP)
            .put("created", System.currentTimeMillis())
            .put("settings", settings)
            .put("limitsProfiles", JSONArray(limitsProfiles.map { limitsProfileToJson(it) }))
            .put("appProfiles", JSONArray(appProfiles.map { appProfileToJson(it) }))
            .toString(2)

    fun parseFile(text: String): ImportedFile {
        return try {
            val root = JSONObject(text)
            when (root.optString("type")) {
                TYPE_LIMITS_PROFILE -> ImportedFile.LimitsProfileFile(limitsProfileFromJson(root.getJSONObject("profile")))
                TYPE_APP_PROFILE -> ImportedFile.AppProfileFile(appProfileFromJson(root.getJSONObject("profile")))
                TYPE_BACKUP -> {
                    val lp = root.optJSONArray("limitsProfiles") ?: JSONArray()
                    val ap = root.optJSONArray("appProfiles") ?: JSONArray()
                    ImportedFile.BackupFile(
                        settings = root.optJSONObject("settings") ?: JSONObject(),
                        limitsProfiles = (0 until lp.length()).map { limitsProfileFromJson(lp.getJSONObject(it)) },
                        appProfiles = (0 until ap.length()).map { appProfileFromJson(ap.getJSONObject(it)) },
                        created = root.optLong("created", 0L)
                    )
                }
                else -> ImportedFile.Invalid("This is not a PureRAW profile or backup file.")
            }
        } catch (e: Exception) {
            ImportedFile.Invalid("The file can't be read: ${e.message}")
        }
    }
}
