// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.content.edit
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziOptions.CompareOptions
import com.github.takahirom.roborazzi.RoborazziOptions.RecordOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.checkScreen
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.glass.glassGround
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.prefs
import org.junit.Rule
import org.robolectric.RuntimeEnvironment

/**
 * What the screenshot tests of Keyboard's pages share: a page drawn on a phone and a tablet, by day and by night, with
 * Settings' "Glass effects" off, right to left, at 200 % text and on a 360 dp phone, and compared pixel for pixel with
 * the pictures kept in src/test/screenshots (the variants of Modules' ui-rules.md, 18).
 * Ported from Now in Android's screenshot helper
 * https://github.com/android/nowinandroid/blob/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureMultiDevice
 * (captureMultiDevice over DefaultTestDevices, captureForDevice: the qualifiers set from the device's spec, the content
 * set on the activity, one picture each, DefaultRoborazziOptions), as the suite's apps take it.
 * The frame around the page is SettingsActivity's (Theme, then a Box painting the glass ground), rebuilt here; Theme
 * reads Glass effects from the preferences as it does in the app, so the `_plain` pictures set the preference first.
 * not ported: captureMultiTheme and generateDescription (Now in Android's Android theme and dynamic colour pairs: Keyboard
 * always takes the phone's Material You colours), DefaultTestDevices' FOLDABLE (none of the suite's variants), and
 * captureForDevice's checkRoboAccessibility (in app/src/test/java/helium314/keyboard/latin/ui/ScreenChecks.kt#checkScreen,
 * run by take after each picture).
 */
abstract class ScreenshotBase {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    // Now in Android's DefaultTestDevices, as the suite's phone and tablet (Frontr's, SMS's ScreenshotBase).
    enum class DefaultTestDevices(val description: String, val spec: String) {
        PHONE("phone", "spec:shape=Normal,width=411,height=914,unit=dp,dpi=420"),
        TABLET("tablet", "spec:shape=Normal,width=1280,height=800,unit=dp,dpi=320"),
    }

    // Now in Android's DefaultRoborazziOptions: pixel-perfect matching, PNGs at half size.
    private val defaultRoborazziOptions =
        RoborazziOptions(
            // Pixel-perfect matching
            compareOptions = CompareOptions(changeThreshold = 0f),
            // Reduce the size of the PNGs
            recordOptions = RecordOptions(resizeScale = 0.5),
        )

    private var pictures = 0

    /**
     * Every variant of one page: captureMultiDevice's phone and tablet by day and night, then the phone with Glass effects
     * off (`_plain`), right to left in Arabic (`_rtl`), at 200 % text and 360 dp wide (`_edge_font200`, `_edge_narrow`).
     * [interact] taps what the picture should show opened once the page has settled; [window] takes the whole screen with
     * its windows (a dialog, a popup); [held] stops the test clock for a page that never rests (a running mark), moved by
     * hand half a second.
     */
    protected fun captureMultiDevice(
        screenshotName: String,
        interact: () -> Unit = {},
        window: Boolean = false,
        held: Boolean = false,
        body: @Composable () -> Unit,
    ) {
        DefaultTestDevices.entries.forEach {
            listOf(false, true).forEach { dark ->
                captureForDevice(it.description, it.spec, screenshotName, dark = dark, interact = interact, window = window, held = held, body = body)
            }
        }
        val phone = DefaultTestDevices.PHONE
        listOf(false, true).forEach { dark ->
            captureForDevice(phone.description, phone.spec, screenshotName, variant = "_plain", dark = dark, plain = true,
                interact = interact, window = window, held = held, body = body)
        }
        captureForDevice(phone.description, phone.spec, screenshotName, variant = "_rtl", qualifiers = "ar-ldrtl",
            interact = interact, window = window, held = held, body = body)
        captureEdge(screenshotName, interact, window, held, body)
    }

    /**
     * As Now in Android's captureForDevice: the device's size set through Robolectric's qualifiers (with "+night" by night,
     * so the system's night agrees with the theme, and [qualifiers] before them: a language and its direction), the content
     * set on the activity again, then the picture, named `<screenshotName><variant>_<device>_<light|dark>.png`.
     */
    protected fun captureForDevice(
        deviceName: String,
        deviceSpec: String,
        screenshotName: String,
        variant: String = "",
        dark: Boolean = false,
        plain: Boolean = false,
        qualifiers: String? = null,
        interact: () -> Unit = {},
        window: Boolean = false,
        held: Boolean = false,
        body: @Composable () -> Unit,
    ) {
        val (width, height, dpi) = extractSpecs(deviceSpec)
        val saved = RuntimeEnvironment.getQualifiers()
        try {
            // Set qualifiers from specs
            RuntimeEnvironment.setQualifiers((qualifiers?.let { "$it-" } ?: "") + "w${width}dp-h${height}dp-${dpi}dpi")
            if (dark) RuntimeEnvironment.setQualifiers("+night")
            draw(plain, dark, held, body)
            interact()
            settle(held)
            val path = "src/test/screenshots/${screenshotName}${variant}_${deviceName}_${if (dark) "dark" else "light"}.png"
            take(path, window)
        } finally {
            glassOff(false)
            RuntimeEnvironment.setQualifiers(saved)
            localeChanged()
        }
    }

    // Edge pictures, phone and day only: the page at 200 % text and on a 360 dp phone. The font scale is set before the
    // content and put back after, as captureRoboImage does with its fontScale, and the device by qualifiers (Frontr's
    // and SMS's captureEdge).
    private fun captureEdge(name: String, interact: () -> Unit, window: Boolean, held: Boolean, body: @Composable () -> Unit) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            listOf(
                Triple("font200", "w411dp-h914dp-420dpi", 2f),
                Triple("narrow", "w360dp-h760dp-xhdpi", 1f)
            ).forEach { (edge, qualifiers, fontScale) ->
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
                draw(plain = false, dark = false, held = held, body = body)
                interact()
                settle(held)
                take("src/test/screenshots/${name}_edge_${edge}.png", window)
            }
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
            localeChanged()
        }
    }

    // A picture's qualifiers may change the system's language (the `_rtl` ones): HeliBoard's SystemBroadcastReceiver on
    // Android's ACTION_LOCALE_CHANGED (onReceive's branch: KeyboardLayoutSet.onSystemLocaleChanged), so no keyboard or
    // language name kept in the previous language is drawn again.
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/SystemBroadcastReceiver.java#L63-L66
    // not ported: onReceive's other branches (package replaced, boot completed: no picture installs or boots the app).
    private fun localeChanged() = KeyboardLayoutSet.onSystemLocaleChanged()

    // The frame of every picture: SettingsActivity's Theme and glass ground, and a key per picture so
    // the saved state of one (a section opened, a scroll) does not decide the next.
    protected fun draw(plain: Boolean, dark: Boolean, held: Boolean, body: @Composable () -> Unit) {
        glassOff(plain)
        localeChanged()
        val picture = pictures++
        compose.mainClock.autoAdvance = !held
        compose.activity.setContent {
            Theme(dark = dark) {
                key(picture) {
                    // SettingsActivity's root, propagateMinConstraints included
                    Box(Modifier.fillMaxSize().glassGround(LocalGlass.current, MaterialTheme.colorScheme.background), propagateMinConstraints = true) {
                        body()
                    }
                }
            }
        }
        settle(held)
    }

    /** Settings' Glass effects as the switch sets it: the style Rounded when off, the default (Glass) when on. */
    protected fun glassOff(off: Boolean) {
        val prefs = compose.activity.prefs()
        prefs.edit(commit = true) {
            if (off) putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED) else remove(Settings.PREF_THEME_STYLE)
            // the switch's own path (AppearanceScreen): Glass off also turns Key borders on
            if (off) putBoolean(Settings.PREF_THEME_KEY_BORDERS, true) else remove(Settings.PREF_THEME_KEY_BORDERS)
        }
    }

    protected fun settle(held: Boolean) {
        if (held) compose.mainClock.advanceTimeBy(500L) else compose.waitForIdle()
    }

    private fun take(path: String, window: Boolean) {
        if (window) captureScreenRoboImage(path, roborazziOptions = defaultRoborazziOptions)
        else compose.onRoot().captureRoboImage(path, roborazziOptions = defaultRoborazziOptions)
        // Now in Android's captureForDevice checks what each picture shows: here the kit's checks, right after the capture.
        // https://raw.githubusercontent.com/android/nowinandroid/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureForDevice
        checkScreen(path)
    }

    /**
     * Extracts some properties from the spec string. Note that this function is not exhaustive.
     */
    private fun extractSpecs(deviceSpec: String): TestDeviceSpecs {
        val specs = deviceSpec.substringAfter("spec:")
            .split(",").map { it.split("=") }.associate { it[0] to it[1] }
        val width = specs["width"]?.toInt() ?: 640
        val height = specs["height"]?.toInt() ?: 480
        val dpi = specs["dpi"]?.toInt() ?: 480
        return TestDeviceSpecs(width, height, dpi)
    }

    data class TestDeviceSpecs(val width: Int, val height: Int, val dpi: Int)
}
