package com.vecolam.dngcamera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.vecolam.dngcamera.data.CameraPreferences
import com.vecolam.dngcamera.data.FocusCalPoint
import com.vecolam.dngcamera.data.ImportedFile
import com.vecolam.dngcamera.data.LensConfig
import com.vecolam.dngcamera.data.LensEntry
import com.vecolam.dngcamera.data.LensLimitItem
import com.vecolam.dngcamera.data.LimitsProfile
import com.vecolam.dngcamera.data.SettingsBackup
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

        // Change everything, add a new key, then restore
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

        SettingsBackup.apply(context, snap)

        assertEquals(listOf("Night"), prefs.getProfiles().map { it.name })
    }

    @Test
    fun snapshotDoesNotContainProfileLibraries() {
        prefs.saveProfile(LimitsProfile("Night", 1L, emptyMap()))

        val text = SettingsBackup.snapshot(context).toString()

        assertFalse(text.contains(SettingsBackup.KEY_LIMITS_PROFILES))
    }

    @Test
    fun filesAreRecognisedByType() {
        val limits = LimitsProfile("Night", 5L, mapOf("cam_0_wide_1x" to LensLimitItem("cam_0_wide_1x", 400, 33_333_333L)))

        val l = SettingsBackup.parseFile(SettingsBackup.limitsProfileFile(limits))
        assertTrue(l is ImportedFile.LimitsProfileFile)
        assertEquals(400, (l as ImportedFile.LimitsProfileFile).profile.limits["cam_0_wide_1x"]?.maxAutoIso)

        val b = SettingsBackup.parseFile(SettingsBackup.backupFile(SettingsBackup.snapshot(context), listOf(limits)))
        assertTrue(b is ImportedFile.BackupFile)
        assertEquals(1, (b as ImportedFile.BackupFile).limitsProfiles.size)

        assertTrue(SettingsBackup.parseFile("{\"type\":\"something\"}") is ImportedFile.Invalid)
        assertTrue(SettingsBackup.parseFile("not json") is ImportedFile.Invalid)
    }

    @Test
    fun calibrationSurvivesJson() {
        val entry = LensEntry(
            "cam_52_tele_3x", "52", null, "3x", closeFocusCm = 10,
            distanceCalibration = listOf(FocusCalPoint(12.6f, 100f / 9.5f, slot = 0), FocusCalPoint(1.2f, 1f, slot = 2))
        )
        val back = LensConfig.fromJson(LensConfig.toJson(listOf(entry))).single()
        assertEquals(entry, back)
        val plain = LensEntry("cam_0_wide_1x", "0", null, "1x")
        assertEquals(plain, LensConfig.fromJson(LensConfig.toJson(listOf(plain))).single())
    }

    @Test
    fun legacyCalibrationPointsGetNumbers() {
        // Old points without a number: 9.5 cm matches the closest focus (point 1), 1 m point 3, 6 m point 4
        val points = listOf(FocusCalPoint(12.6f, 100f / 9.5f), FocusCalPoint(1.2f, 1f), FocusCalPoint(0.2f, 100f / 600f))
        val numbered = LensConfig.assignSlots(points, closeFocusCm = 10)
        assertEquals(listOf(0, 2, 3), numbered.map { it.slot })
        // Without a match to the closest focus (point 1 was skipped) 30 cm gets point 2
        assertEquals(listOf(1, 2), LensConfig.assignSlots(listOf(FocusCalPoint(3.3f, 100f / 31f), FocusCalPoint(1.2f, 1f)), 7).map { it.slot })
        // All four points, closest focus meanwhile changed to 7 cm: the order stays 1 to 4
        val four = listOf(500f, 10f, 100f, 30f).map { cm -> FocusCalPoint(100f / cm, 100f / cm) }
        assertEquals(listOf(10f, 30f, 100f, 500f), LensConfig.assignSlots(four, 7).sortedBy { it.slot }.map { 100f / it.realDpt })
    }

    @Test
    fun legacyPrefsMoveToNewNameOnce() {
        val legacy = context.getSharedPreferences(SettingsBackup.LEGACY_PREFS_LIMITS, Context.MODE_PRIVATE)
        legacy.edit().putInt("font_size_step", 1).putString("lens_config_json", "[]").commit()

        SettingsBackup.migrateLegacyPrefs(context)

        assertEquals(1, limitsPrefs().getInt("font_size_step", 0))
        assertEquals("[]", limitsPrefs().getString("lens_config_json", null))
        assertTrue(context.getSharedPreferences(SettingsBackup.LEGACY_PREFS_LIMITS, Context.MODE_PRIVATE).all.isEmpty())
    }

    @Test
    fun backupWithOldAppNameStillImports() {
        val old = """{"type":"pureraw.backup","version":1,"settings":{"pure_raw_camera_prefs":{"font_size_step":{"t":"i","v":1}}},"limitsProfiles":[]}"""
        val parsed = SettingsBackup.parseFile(old)
        assertTrue(parsed is ImportedFile.BackupFile)
        SettingsBackup.apply(context, (parsed as ImportedFile.BackupFile).settings)
        assertEquals(1, limitsPrefs().getInt("font_size_step", 0))
    }

    @Test
    fun backupRemembersPhoneModel() {
        val text = SettingsBackup.backupFile(SettingsBackup.snapshot(context), emptyList())
        val parsed = SettingsBackup.parseFile(text) as ImportedFile.BackupFile
        assertEquals(SettingsBackup.currentDevice, parsed.device)

        val old = """{"type":"dngcamera.backup","version":1,"settings":{},"limitsProfiles":[]}"""
        assertEquals(null, (SettingsBackup.parseFile(old) as ImportedFile.BackupFile).device)
    }
}
