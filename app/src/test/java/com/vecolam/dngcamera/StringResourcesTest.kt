package com.vecolam.dngcamera

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * A string whose name matches one in a library (e.g. Compose's state_on) silently takes the library's translation
 * on a phone in another language. Until the app has its own translations, every text must stay English in any locale.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StringResourcesTest {

    @Test
    fun noAppStringIsOverriddenByALibraryTranslation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ids = R.string::class.java.fields.map { it.name to it.getInt(null) }
        // Locales the app does not ship: there every text must stay English
        val shipped = com.vecolam.dngcamera.data.AppLanguage.SUPPORTED.map { it.first }
        val translatedLocales = listOf("sk", "cs", "de", "fr", "es", "it", "pl", "hu", "pt", "ja").filter { it !in shipped }
        val problems = mutableListOf<String>()
        for (tag in translatedLocales) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val localized = context.createConfigurationContext(config).resources
            for ((name, id) in ids) {
                if (localized.getString(id) != context.resources.getString(id)) problems += "$tag: $name"
            }
        }
        assertTrue("Strings taken over by a library translation (rename them): $problems", problems.isEmpty())
    }
}
