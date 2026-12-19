// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Froehlich Media
// https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#resolveKey

package helium314.keyboard.keyboard.touch

import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import com.android.inputmethod.keyboard.ProximityInfo
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyDetector
import helium314.keyboard.keyboard.PointerTracker
import helium314.keyboard.keyboard.internal.DrawingProxy
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.TimerProxy
import helium314.keyboard.latin.R
import org.mockito.Mockito
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.TouchPositionCorrection
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import helium314.keyboard.latin.utils.prefs
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Point 35 (b): the touch model wired into the main keyboard's key detection and its record at ACTION_DOWN. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowInputMethodManager2::class,
    ShadowProximityInfoForTouch::class,
])
class TouchResolverTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private lateinit var keyboard: Keyboard
    private lateinit var plain: KeyDetector
    private lateinit var main: KeyDetector

    @Before fun setUp() {
        TouchResolver.model = null
        TouchResolver.lastBackspaceActivationAtMs = 0L
        SystemClock.setCurrentTimeMillis(1_000_000L)
        val built = buildKeyboard()
        keyboard = built
        plain = KeyDetector().apply { setKeyboard(built, 0f, 0f) }
        main = KeyDetector().apply { setUsesTouchModel(true); setKeyboard(built, 0f, 0f) }
    }

    @After fun tearDown() {
        TouchResolver.model = null
        TouchResolver.lastBackspaceActivationAtMs = 0L
    }

    private fun key(c: Char): Key = keyboard.sortedKeys.first { it.code == c.code }
    private fun cx(key: Key) = key.x + key.width / 2f
    private fun cy(key: Key) = key.y + key.height / 2f

    private fun assertSameAsPlain() {
        for (k in keyboard.sortedKeys) {
            val x = k.x + k.width / 2
            val y = k.y + k.height / 2
            assertEquals(plain.detectHitKey(x, y), main.detectHitKey(x, y))
        }
        for (x in 0 until keyboard.mOccupiedWidth step 7) {
            for (y in 0 until keyboard.mOccupiedHeight step 5) {
                assertEquals(plain.detectHitKey(x, y), main.detectHitKey(x, y), "at $x,$y")
            }
        }
    }

    @Test fun `model off resolves as plain geometry`() {
        assertSameAsPlain()
    }

    @Test fun `model with under 20 taps resolves as plain geometry`() {
        val g = key('g')
        val model = OffsetModel()
        repeat(19) { model.record(TouchResolver.id(g), cx(g), cy(g), cx(g) + g.width * 0.3f, cy(g), 0f, g.width / 2f, g.height / 2f) }
        TouchResolver.model = model
        assertSameAsPlain()
    }

    @Test fun `ids are c char, t label, else the code`() {
        assertEquals("c:g", TouchResolver.id(key('g')))
        assertEquals(Constants.CODE_SPACE.toString().let { "c: " }, TouchResolver.id(key(' ')))
    }

    private fun learnG(): Key {
        val model = OffsetModel()
        // 300 taps per letter key (the anchor and the robust weights make the mean slow: 40 taps reach 2 px), 30 % of the half-width right of its centre, with the spread of a real thumb
        for (k in keyboard.sortedKeys.filter { it.code >= 'a'.code && it.code <= 'z'.code }) {
            repeat(300) {
                val dx = k.width / 2f * (0.3f + (it % 5 - 2) * 0.1f)
                val dy = k.height / 2f * (it % 3 - 1) * 0.2f
                model.record(TouchResolver.id(k), cx(k), cy(k), cx(k) + dx, cy(k) + dy, 0f, k.width / 2f, k.height / 2f)
            }
        }
        TouchResolver.model = model
        return key('g')
    }

    @Test fun `after a run of taps right of g a tap on the border resolves to g`() {
        val g = learnG()
        val h = key('h')
        val y = g.y + g.height / 2
        // the first pixel right of g's centre that plain geometry gives to the neighbour: its border
        val x = (g.x + g.width / 2..h.x + h.width / 2).first { plain.detectHitKey(it, y) == h }
        assertEquals(h, plain.detectHitKey(x, y))
        val model = TouchResolver.model!!
        assertEquals(g, main.detectHitKey(x, y), "g=${model.statFor("c:g")} spread=${model.spreadFor("c:g")} h=${model.statFor("c:h")} x=$x y=$y")
        TouchResolver.model = null
        assertEquals(h, main.detectHitKey(x, y))
    }

    @Test fun `a tap inside the space bar stays space whatever was learned`() {
        learnG()
        val space = key(' ')
        for (dy in listOf(space.y + 1, space.y + space.height / 2, space.y + space.height - 1)) {
            assertEquals(space, main.detectHitKey(space.x + space.width / 2, dy))
        }
    }

    private fun settingsValues(inputType: Int = InputType.TYPE_CLASS_TEXT): SettingsValues {
        val editorInfo = EditorInfo().apply { this.inputType = inputType }
        return SettingsValues(latinIME, latinIME.prefs(), latinIME.resources, InputAttributes(editorInfo, false, latinIME.packageName))
    }

    private fun tapAtG(sv: SettingsValues): Pair<OffsetModel, Long> {
        val model = OffsetModel()
        TouchResolver.model = model
        val g = key('g')
        // the tracker's statics, as MainKeyboardView sets them
        val attrs = latinIME.obtainStyledAttributes(null, R.styleable.MainKeyboardView, R.attr.mainKeyboardViewStyle, R.style.MainKeyboardView)
        PointerTracker.init(attrs, Mockito.mock(TimerProxy::class.java), Mockito.mock(DrawingProxy::class.java))
        val tracker = PointerTracker.getPointerTracker(0)
        PointerTracker.setKeyDetector(main)
        tracker.beginPress(g, g.x + g.width / 2, g.y + g.height / 2, 0.1f, TouchResolver.learningAllowed(sv))
        return model to model.totalSamples
    }

    @Test fun `an ordinary field records`() {
        latinIME.prefs().edit { clear() }
        val (_, samples) = tapAtG(settingsValues())
        assertEquals(1L, samples)
    }

    @Test fun `a password field records nothing`() {
        latinIME.prefs().edit { clear() }
        val sv = settingsValues(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertFalse(TouchResolver.learningAllowed(sv))
        assertEquals(0L, tapAtG(sv).second)
    }

    @Test fun `incognito records nothing`() {
        latinIME.prefs().edit { clear(); putBoolean(Settings.PREF_ALWAYS_INCOGNITO_MODE, true) }
        val sv = settingsValues()
        assertFalse(TouchResolver.learningAllowed(sv))
        assertEquals(0L, tapAtG(sv).second)
    }

    @Test fun `the preference off records nothing`() {
        latinIME.prefs().edit { clear(); putBoolean(Settings.PREF_TOUCH_LEARNING, false) }
        val sv = settingsValues()
        assertFalse(TouchResolver.learningAllowed(sv))
        assertEquals(0L, tapAtG(sv).second)
    }

    @Test fun `a glide unrecords its down tap`() {
        latinIME.prefs().edit { clear() }
        val g = key('g')
        val (model, samples) = tapAtG(settingsValues())
        assertEquals(1L, samples)
        assertNotNull(model.statFor(TouchResolver.id(g)))
        PointerTracker.getPointerTracker(0).unrecord()
        assertEquals(0L, model.totalSamples)
        // a second unrecord is a no-op on the sentinel
        PointerTracker.getPointerTracker(0).unrecord()
        assertEquals(0L, model.totalSamples)
    }

    @Test fun `a tap in the bottom band of c is ambiguous and not recorded`() {
        val c = key('c')
        val model = OffsetModel()
        TouchResolver.model = model
        val weight = TouchResolver.record(keyboard, c, c.x + c.width / 2, c.y + c.height - 1, 0f, true)
        assertEquals(OffsetModel.NOT_RECORDED_WEIGHT, weight)
        assertNotEquals(1L, model.totalSamples)
    }

    // D-361 (point 53): the sticky Backspace, from AdaptKey's resolveKey and isWithinBackspaceStickyZone
    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#resolveKey
    // The set-up of tapAtG above (tracker statics, as MainKeyboardView sets them) with the switch loaded into Settings.
    private fun stickyReady(on: Boolean = true) {
        latinIME.prefs().edit { clear(); putBoolean(Settings.PREF_BACKSPACE_STICKY, on) }
        val sv = settingsValues()
        Settings.getInstance().loadSettings(latinIME, sv.mLocale, sv.mInputAttributes)
        val attrs = latinIME.obtainStyledAttributes(null, R.styleable.MainKeyboardView, R.attr.mainKeyboardViewStyle, R.style.MainKeyboardView)
        PointerTracker.init(attrs, Mockito.mock(TimerProxy::class.java), Mockito.mock(DrawingProxy::class.java))
        PointerTracker.setKeyDetector(main)
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#resolveKey
    // Robolectric's clock starts near 0, inside the 400 ms of an unset lastBackspaceActivationAtMs: the tests live later
    private fun clock(ms: Long) { SystemClock.setCurrentTimeMillis(2_000_000L + ms) }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#beginPress
    // A real ACTION_DOWN on Backspace, through the tracker's onDownEventInternal.
    private fun pressBackspace() {
        val d = keyboard.sortedKeys.first { it.code == KeyCode.DELETE }
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, cx(d), cy(d), 0)
        PointerTracker.getPointerTracker(0).processMotionEvent(down, main)
        down.recycle()
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#resolveKey
    private fun resolveAt(x: Float, y: Float): Key? = TouchResolver.resolveKey(keyboard, x.toInt(), y.toInt(), plain.detectHitKey(x.toInt(), y.toInt()))

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#isWithinBackspaceStickyZone
    // 20 % of M's width from its right edge, the side nearest Backspace.
    private fun nextToMRight(): Pair<Float, Float> { val m = key('m'); return m.x + m.width * 0.8f to cy(m) }

    private val backspace get() = keyboard.sortedKeys.first { it.code == KeyCode.DELETE }

    @Test fun `a re-tap near Backspace within 400 ms stays Backspace`() {
        stickyReady(); clock(10_000); pressBackspace(); clock(10_100)
        val (x, y) = nextToMRight()
        assertEquals(backspace, resolveAt(x, y))
    }

    @Test fun `the top of the key below Backspace stays Backspace`() {
        stickyReady(); clock(10_000); pressBackspace(); clock(10_100)
        val b = backspace
        val below = keyboard.sortedKeys.filter { it.y >= b.y + b.height && it.x < b.x + b.width && it.x + it.width > b.x }.minByOrNull { it.y }
        assertNotNull(below)
        assertEquals(b, resolveAt(cx(below), below.y + below.height * 0.2f))
    }

    @Test fun `401 ms after the press the tap is M`() {
        stickyReady(); clock(10_000); pressBackspace(); clock(10_401)
        val (x, y) = nextToMRight()
        assertEquals(key('m'), resolveAt(x, y))
    }

    @Test fun `a tap on the far side of M is M`() {
        stickyReady(); clock(10_000); pressBackspace(); clock(10_100)
        val m = key('m')
        assertEquals(m, resolveAt(m.x + m.width * 0.2f, cy(m)))
    }

    @Test fun `the switch off keeps M`() {
        stickyReady(on = false); clock(10_000); pressBackspace(); clock(10_100)
        val (x, y) = nextToMRight()
        assertEquals(key('m'), resolveAt(x, y))
    }

    @Test fun `a tap inside space stays space`() {
        stickyReady(); clock(10_000); pressBackspace(); clock(10_100)
        val s = key(' ')
        assertEquals(s, resolveAt(cx(s), cy(s)))
    }

    @Test fun `a repeat of Backspace re-arms the zone`() {
        stickyReady(); clock(10_000); pressBackspace()
        clock(10_350); PointerTracker.getPointerTracker(0).onKeyRepeat(KeyCode.DELETE, 1)
        clock(10_700)
        val (x, y) = nextToMRight()
        assertEquals(backspace, resolveAt(x, y))
    }

    @Test fun `the zone works with no model and under the warm-up`() {
        stickyReady(); TouchResolver.model = null; clock(10_000); pressBackspace(); clock(10_100)
        val (x, y) = nextToMRight()
        assertEquals(backspace, resolveAt(x, y))
        TouchResolver.model = OffsetModel()
        assertEquals(backspace, resolveAt(x, y))
    }

    private fun buildKeyboard(): Keyboard {
        val subtype = SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(Locale.ENGLISH, "qwerty", true)
        val layoutParams = KeyboardLayoutSet.Params()
        KeyboardLayoutSet.Params::class.java.getDeclaredField("editorInfo").apply { isAccessible = true }.set(layoutParams, EditorInfo())
        KeyboardLayoutSet.Params::class.java.getDeclaredField("subtype").apply { isAccessible = true }.set(layoutParams, RichInputMethodSubtype.get(subtype))
        KeyboardLayoutSet.Params::class.java.getDeclaredField("keyboardWidth").apply { isAccessible = true }.setInt(layoutParams, 500)
        KeyboardLayoutSet.Params::class.java.getDeclaredField("keyboardHeight").apply { isAccessible = true }.setInt(layoutParams, 300)
        val builder = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE))
        builder.load(KeyboardId(KeyboardElement.ALPHABET, layoutParams))
        return builder.build()
    }
}

@Implements(ProximityInfo::class)
class ShadowProximityInfoForTouch {
    @Implementation
    fun createNativeProximityInfo(tpc: TouchPositionCorrection): Long = 0
}
