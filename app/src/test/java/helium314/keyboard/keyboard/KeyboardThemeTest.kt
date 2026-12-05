// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.UPSTREAM_VERSION_CODE
import helium314.keyboard.latin.checkVersionUpgrade
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Source: the styles as KeyboardTheme.getKeyboardTheme groups them (Rounded with Glass on the Rounded base)
// https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/keyboard/KeyboardTheme.kt#getKeyboardTheme
// and the upgrade step of a stored value, run as the ladder runs (checkVersionUpgrade, onUpgrade)
// https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt#onUpgrade
// set up as this app's AppUpgradeTest (Robolectric, ApplicationProvider, the prefs cleared before each test).
// Keyboard: Glass effects on (Glass) and off (Rounded) keep our layout; HeliBoard's Material and Holo keep theirs and
// become Rounded at the next update, so no install stays in a layout the settings no longer offer.
@RunWith(RobolectricTestRunner::class)
class KeyboardThemeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.prefs()

    @BeforeTest fun clearPrefs() {
        prefs.edit().clear().commit()
    }

    @Test fun `Glass and Rounded are our layout, Material and Holo are HeliBoard's`() {
        assertTrue(KeyboardTheme.isOwnLayout(KeyboardTheme.STYLE_GLASS))
        assertTrue(KeyboardTheme.isOwnLayout(KeyboardTheme.STYLE_ROUNDED))
        assertFalse(KeyboardTheme.isOwnLayout(KeyboardTheme.STYLE_MATERIAL))
        assertFalse(KeyboardTheme.isOwnLayout(KeyboardTheme.STYLE_HOLO))
        assertFalse(KeyboardTheme.isOwnLayout(""))
    }

    @Test fun `every style the settings still write is our layout`() {
        // the default (Glass) and the switch's off value (Rounded)
        assertTrue(KeyboardTheme.isOwnLayout(Defaults.PREF_THEME_STYLE))
        assertTrue(KeyboardTheme.STYLES.filter { KeyboardTheme.isOwnLayout(it) }.containsAll(listOf(KeyboardTheme.STYLE_GLASS, KeyboardTheme.STYLE_ROUNDED)))
    }

    private fun updateFrom(style: String, colors: String? = null) {
        prefs.edit()
            .putInt(Settings.PREF_VERSION_CODE, BuildConfig.VERSION_CODE - 1) // an install of ours, one update back
            .putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
            .putString(Settings.PREF_THEME_STYLE, style)
            .also { if (colors != null) it.putString(Settings.PREF_THEME_COLORS, colors).putString(Settings.PREF_THEME_COLORS_NIGHT, colors) }
            .commit()
        checkVersionUpgrade(context)
    }

    @Test fun `a stored Material style becomes Rounded at the update`() {
        updateFrom(KeyboardTheme.STYLE_MATERIAL, KeyboardTheme.THEME_DARK)
        assertEquals(KeyboardTheme.STYLE_ROUNDED, prefs.getString(Settings.PREF_THEME_STYLE, null))
        assertEquals(KeyboardTheme.THEME_DARK, prefs.getString(Settings.PREF_THEME_COLORS, null)) // other colours stay
    }

    @Test fun `a stored Holo style becomes Rounded and drops the Holo white colours`() {
        updateFrom(KeyboardTheme.STYLE_HOLO, KeyboardTheme.THEME_HOLO_WHITE)
        assertEquals(KeyboardTheme.STYLE_ROUNDED, prefs.getString(Settings.PREF_THEME_STYLE, null))
        assertFalse(prefs.contains(Settings.PREF_THEME_COLORS))
        assertFalse(prefs.contains(Settings.PREF_THEME_COLORS_NIGHT))
    }

    @Test fun `Glass and Rounded are kept as they are`() {
        updateFrom(KeyboardTheme.STYLE_GLASS)
        assertEquals(KeyboardTheme.STYLE_GLASS, prefs.getString(Settings.PREF_THEME_STYLE, null))
        clearPrefs()
        updateFrom(KeyboardTheme.STYLE_ROUNDED)
        assertEquals(KeyboardTheme.STYLE_ROUNDED, prefs.getString(Settings.PREF_THEME_STYLE, null))
    }

    @Test fun `a fresh install stores no style`() {
        checkVersionUpgrade(context)
        assertFalse(prefs.contains(Settings.PREF_THEME_STYLE))
    }
}
