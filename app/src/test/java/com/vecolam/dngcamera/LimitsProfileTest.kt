package com.vecolam.dngcamera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.vecolam.dngcamera.data.CameraPreferences
import com.vecolam.dngcamera.data.LensLimitItem
import com.vecolam.dngcamera.data.LimitsProfile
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
class LimitsProfileTest {

    private lateinit var prefs: CameraPreferences

    private fun profile(name: String, iso: Int, shutterNs: Long = 0L) = LimitsProfile(
        name = name,
        timestamp = 1_000L,
        limits = mapOf(
            "cam_0_wide_1x" to LensLimitItem("cam_0_wide_1x", iso, shutterNs),
            "cam_52_tele_3x" to LensLimitItem("cam_52_tele_3x", iso * 2, shutterNs)
        )
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(com.vecolam.dngcamera.data.SettingsBackup.PREFS_LIMITS, Context.MODE_PRIVATE).edit().clear().commit()
        prefs = CameraPreferences(context)
    }

    @Test
    fun profileSurvivesJsonRoundTrip() {
        prefs.saveProfile(profile("Night", 800, 66_666_666L))

        val loaded = prefs.getProfiles().single()
        assertEquals("Night", loaded.name)
        assertEquals(800, loaded.limits["cam_0_wide_1x"]?.maxAutoIso)
        assertEquals(1600, loaded.limits["cam_52_tele_3x"]?.maxAutoIso)
        assertEquals(66_666_666L, loaded.limits["cam_52_tele_3x"]?.antiBlurMinShutterNs)
    }

    @Test
    fun nameCheckIgnoresCase() {
        prefs.saveProfile(profile("Night", 800))

        assertTrue(prefs.profileNameExists("night"))
        assertTrue(prefs.profileNameExists("  NIGHT "))
        assertFalse(prefs.profileNameExists("Street"))
        assertFalse(prefs.profileNameExists("Night", exceptName = "Night"))
    }

    @Test
    fun nextFreeNameAddsNumber() {
        assertEquals("Night", prefs.nextFreeProfileName("Night"))
        prefs.saveProfile(profile("Night", 800))
        assertEquals("Night (2)", prefs.nextFreeProfileName("Night"))
        prefs.saveProfile(profile("Night (2)", 400))
        assertEquals("Night (3)", prefs.nextFreeProfileName("Night"))
    }

    @Test
    fun updateRenamesInPlaceAndKeepsActive() {
        prefs.saveProfile(profile("Street", 400))
        prefs.saveProfile(profile("Night", 800)) // the last saved one is active and first in the list
        assertEquals("Night", prefs.getActiveProfileName())

        val ok = prefs.updateProfile("Night", profile("Night tripod", 100))

        assertTrue(ok)
        assertEquals(listOf("Night tripod", "Street"), prefs.getProfiles().map { it.name })
        assertEquals(100, prefs.getProfiles().first().limits["cam_0_wide_1x"]?.maxAutoIso)
        assertEquals("Night tripod", prefs.getActiveProfileName())
    }

    @Test
    fun updateRejectsNameOfAnotherProfile() {
        prefs.saveProfile(profile("Street", 400))
        prefs.saveProfile(profile("Night", 800))

        val ok = prefs.updateProfile("Night", profile("street", 100))

        assertFalse(ok)
        assertEquals(800, prefs.getProfiles().first { it.name == "Night" }.limits["cam_0_wide_1x"]?.maxAutoIso)
        assertEquals(400, prefs.getProfiles().first { it.name == "Street" }.limits["cam_0_wide_1x"]?.maxAutoIso)
    }

    @Test
    fun updateMissingProfileFails() {
        assertFalse(prefs.updateProfile("Ghost", profile("Ghost", 100)))
    }

    @Test
    fun savingUnderAnExistingNameOverwritesInPlace() {
        // "Save current limits here" in the profile menu: same name, new limits, same place in the list
        prefs.saveProfile(profile("Day", 200))
        prefs.saveProfile(profile("Night", 800))
        prefs.saveProfile(profile("Street", 400))
        prefs.setActiveProfileName("Street")

        prefs.saveProfile(profile("night", 1600))

        val profiles = prefs.getProfiles()
        assertEquals(listOf("Street", "night", "Day"), profiles.map { it.name })
        assertEquals(1600, profiles[1].limits["cam_0_wide_1x"]?.maxAutoIso)
        assertEquals("night", prefs.getActiveProfileName())
    }
}
