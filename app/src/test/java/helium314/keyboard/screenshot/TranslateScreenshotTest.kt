// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziOptions.CompareOptions
import com.github.takahirom.roborazzi.RoborazziOptions.RecordOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import helium314.keyboard.keyboard.translate.TranslateActivity
import android.text.InputType
import android.view.inputmethod.EditorInfo
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.ui.checkScreen
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * The Translate panel as it opens (empty field), drawn by TranslateActivity itself (the activity built and resumed by
 * Robolectric, its own Theme and Panel, no frame of ScreenshotBase around it): on the phone and the tablet by day and
 * by night, with Glass effects off, right to left, at 200 % text and 360 dp wide, then on a phone on its side
 * (`translate_landscape`, under 480 dp high: the compact branch of Panel). No Language service is installed on the JVM:
 * the panel shows what it shows then. The set-up is HeliBoard's InputTest, as KeyboardScreenshotTest takes it:
 * https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
 * not ported: InputTest's typing helpers (the panel is drawn as it opens), ScreenshotBase's captureMultiDevice (its
 * frame sets the content of its own activity; here the activity under test sets its own content, so the variants are
 * looped again below with the same qualifiers and names).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], shadows = [
    ShadowInputMethodService::class,
    ShadowLooper::class,
    ShadowBinaryDictionaryUtils::class,
])
class TranslateScreenshotTest : ScreenshotBase() {

    private lateinit var latinIME: LatinIME

    // The keyboard is always up under the panel: LatinIME set up as KeyboardScreenshotTest's @Before and makeInputView do
    // (InputTest's init: onCreateInputView, then reloadMainKeyboard), a text field started as its startField does, so
    // KeyboardSwitcher.resetKeyboardStateToAlphabet in TranslateActivity.onCreate finds its service.
    // https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Before
    fun ime() {
        latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        KeyboardIconsSet.needsReload = true
        KeyboardIconsSet.instance.loadIcons(latinIME)
        val switcher = KeyboardSwitcher.getInstance()
        switcher.setThemeNeedsReload()
        val view = switcher.onCreateInputView(latinIME, true)
        latinIME.updateSuggestionStripView(view)
        switcher.reloadMainKeyboard()
        switcher.setBackgroundGatheringIndicator(false, false, false)
        val inputType = InputType.TYPE_CLASS_TEXT
        ShadowInputMethodService.currentInputType = inputType
        ShadowInputMethodService.currentImeOptions = 0
        val ei = EditorInfo()
        ei.inputType = inputType
        latinIME.mHandler.onStartInput(ei, false)
        latinIME.mHandler.onStartInputView(ei, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @After
    fun reset() = ShadowInputMethodService.reset()

    // As ScreenshotBase's defaultRoborazziOptions: pixel-perfect matching, PNGs at half size
    private val options = RoborazziOptions(
        compareOptions = CompareOptions(changeThreshold = 0f),
        recordOptions = RecordOptions(resizeScale = 0.5),
    )

    @Test
    fun translate() {
        DefaultTestDevices.entries.forEach { device ->
            listOf(false, true).forEach { dark ->
                panel("translate_${device.description}_${if (dark) "dark" else "light"}", device.spec, dark = dark)
            }
        }
        val phone = DefaultTestDevices.PHONE
        listOf(false, true).forEach { dark ->
            panel("translate_plain_${phone.description}_${if (dark) "dark" else "light"}", phone.spec, dark = dark, plain = true)
        }
        panel("translate_rtl_${phone.description}_light", phone.spec, language = "ar-ldrtl")
        panel("translate_edge_font200", "spec:width=411,height=914,dpi=420", fontScale = 2f)
        panel("translate_edge_narrow", "spec:width=360,height=760,dpi=320")
    }

    @Test
    fun translateLandscape() {
        val phoneOnItsSide = "spec:width=800,height=360,dpi=420"
        listOf(false, true).forEach { dark ->
            panel("translate_landscape_phone_${if (dark) "dark" else "light"}", phoneOnItsSide, dark = dark, land = true)
        }
    }

    // One picture: the qualifiers set from the spec as captureForDevice does ("+night" by night), the activity built and
    // resumed, the looper run until the panel has settled, the whole screen taken, the activity closed and the
    // qualifiers put back.
    private fun panel(
        name: String,
        spec: String,
        dark: Boolean = false,
        plain: Boolean = false,
        language: String? = null,
        fontScale: Float = 1f,
        land: Boolean = false,
    ) {
        val (width, height, dpi) = specs(spec)
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            RuntimeEnvironment.setQualifiers(
                (language?.let { "$it-" } ?: "") + "w${width}dp-h${height}dp" + (if (land) "-land" else "") + "-${dpi}dpi"
            )
            if (dark) RuntimeEnvironment.setQualifiers("+night")
            if (fontScale != 1f) RuntimeEnvironment.setFontScale(fontScale)
            glassOff(plain)
            val controller = Robolectric.buildActivity(TranslateActivity::class.java).setup()
            try {
                ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
                ShadowLooper.idleMainLooper()
                captureScreenRoboImage("src/test/screenshots/$name.png", roborazziOptions = options)
                // Now in Android's captureForDevice checks what each picture shows: the kit's checks, right after it.
                // https://raw.githubusercontent.com/android/nowinandroid/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureForDevice
                checkScreen("src/test/screenshots/$name.png")
            } finally {
                controller.pause().stop().destroy()
            }
        } finally {
            glassOff(false)
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    private fun specs(spec: String): Triple<Int, Int, Int> {
        val values = spec.substringAfter("spec:").split(",").map { it.split("=") }.associate { it[0] to it[1] }
        return Triple(values["width"]!!.toInt(), values["height"]!!.toInt(), values["dpi"]!!.toInt())
    }
}
