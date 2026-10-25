package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppProfile
import com.example.data.CameraPreferences
import com.example.data.ImportedFile
import com.example.data.LensLimitItem
import com.example.data.LimitsProfile
import com.example.data.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsBackupTest {

    private lateinit var context: Context
    private lateinit var prefs: CameraPreferences

    private fun settings() = context.getSharedPreferences(SettingsBackup.PREFS_SETTINGS, Context.MODE_PRIVATE)
    private fun limitsPrefs() = context.getSharedPreferences(SettingsBackup.PREFS_LIMITS, Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        settings().edit().clear().commit()
        limitsPrefs().edit().clear().commit()
        prefs = CameraPreferences(context)
    }

    @Test
    fun snapshotRestoresAllValueTypes() {
        settings().edit()
            .putBoolean("haptics_controls", false)
            .putInt("timer_duration", 12)
            .putFloat("bracketing_ev", 1.5f)
            .putString("slot_1", "{\"name\":\"Night\"}")
            .commit()
        limitsPrefs().edit()
            .putInt("max_auto_iso_cam_52_tele_3x", 800)
            .putLong("anti_blur_min_shutter_cam_52_tele_3x", 66_666_666L)
            .putStringSet("hidden_camera_ids", setOf("cam_1_selfie"))
            .commit()

        val snap = SettingsBackup.snapshot(context)

        // Zmeniť všetko, pridať nový kľúč, potom obnoviť
        settings().edit().putBoolean("haptics_controls", true).putInt("timer_duration", 3).putInt("extra_key", 1).commit()
        limitsPrefs().edit().putInt("max_auto_iso_cam_52_tele_3x", 100).commit()
        SettingsBackup.apply(context, snap)

        assertFalse(settings().getBoolean("haptics_controls", true))
        assertEquals(12, settings().getInt("timer_duration", 0))
        assertEquals(1.5f, settings().getFloat("bracketing_ev", 0f))
        assertEquals("{\"name\":\"Night\"}", settings().getString("slot_1", null))
        assertFalse(settings().contains("extra_key"))
        assertEquals(800, limitsPrefs().getInt("max_auto_iso_cam_52_tele_3x", 0))
        assertEquals(66_666_666L, limitsPrefs().getLong("anti_blur_min_shutter_cam_52_tele_3x", 0L))
        assertEquals(setOf("cam_1_selfie"), limitsPrefs().getStringSet("hidden_camera_ids", emptySet()))
    }

    @Test
    fun applyingSnapshotKeepsProfileLibraries() {
        val snap = SettingsBackup.snapshot(context)
        prefs.saveProfile(LimitsProfile("Night", 1L, mapOf("k" to LensLimitItem("k", 800, 0L))))
        prefs.saveAppProfile(AppProfile("Street", 1L, "{}"))

        SettingsBackup.apply(context, snap)

        assertEquals(listOf("Night"), prefs.getProfiles().map { it.name })
        assertEquals(listOf("Street"), prefs.getAppProfiles().map { it.name })
    }

    @Test
    fun snapshotDoesNotContainProfileLibraries() {
        prefs.saveProfile(LimitsProfile("Night", 1L, emptyMap()))
        prefs.saveAppProfile(AppProfile("Street", 1L, "{}"))

        val text = SettingsBackup.snapshot(context).toString()

        assertFalse(text.contains(SettingsBackup.KEY_LIMITS_PROFILES))
        assertFalse(text.contains(SettingsBackup.KEY_APP_PROFILES))
    }

    @Test
    fun filesAreRecognisedByType() {
        val limits = LimitsProfile("Night", 5L, mapOf("cam_0_wide_1x" to LensLimitItem("cam_0_wide_1x", 400, 33_333_333L)))
        val app = AppProfile("Street", 6L, SettingsBackup.snapshot(context).toString())

        val l = SettingsBackup.parseFile(SettingsBackup.limitsProfileFile(limits))
        assertTrue(l is ImportedFile.LimitsProfileFile)
        assertEquals(400, (l as ImportedFile.LimitsProfileFile).profile.limits["cam_0_wide_1x"]?.maxAutoIso)

        val a = SettingsBackup.parseFile(SettingsBackup.appProfileFile(app))
        assertTrue(a is ImportedFile.AppProfileFile)
        assertEquals("Street", (a as ImportedFile.AppProfileFile).profile.name)

        val b = SettingsBackup.parseFile(SettingsBackup.backupFile(SettingsBackup.snapshot(context), listOf(limits), listOf(app)))
        assertTrue(b is ImportedFile.BackupFile)
        assertEquals(1, (b as ImportedFile.BackupFile).limitsProfiles.size)
        assertEquals(1, b.appProfiles.size)

        assertTrue(SettingsBackup.parseFile("{\"type\":\"something\"}") is ImportedFile.Invalid)
        assertTrue(SettingsBackup.parseFile("not json") is ImportedFile.Invalid)
    }

    @Test
    fun appProfileRenameRejectsDuplicates() {
        prefs.saveAppProfile(AppProfile("Street", 1L, "{}"))
        prefs.saveAppProfile(AppProfile("Night", 2L, "{}"))

        assertFalse(prefs.renameAppProfile("Night", "street"))
        assertTrue(prefs.renameAppProfile("Night", "Tripod"))
        assertEquals(setOf("Street", "Tripod"), prefs.getAppProfiles().map { it.name }.toSet())
        assertEquals("Tripod (2)", prefs.nextFreeAppProfileName("Tripod"))
        prefs.saveAppProfile(AppProfile("Tripod (2)", 3L, "{}"))
        assertEquals("Tripod (3)", prefs.nextFreeAppProfileName("Tripod"))
    }
}
