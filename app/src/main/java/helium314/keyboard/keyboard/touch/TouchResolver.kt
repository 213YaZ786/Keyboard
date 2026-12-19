// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Froehlich Media
// https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#resolveKey

package helium314.keyboard.keyboard.touch

import android.graphics.RectF
import android.os.SystemClock
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import kotlin.math.abs

/**
 * The personal touch model of the main keyboard: resolves a tap to the key the user meant (T-03) and records
 * where taps land; the model is [OffsetModel], null means plain geometry.
 */
object TouchResolver {

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#BOTTOM_ROW_LETTERS
    // The bottom letter keys that sit directly above the space bar (T-05 ambiguity zone).
    private val BOTTOM_ROW_LETTERS = setOf('c', 'v', 'b', 'n', 'm', 'x')

    // D-133: caps how far these keys' own learned centre may drift downward (toward the space bar).
    private const val BOTTOM_ROW_DOWNWARD_OFFSET_FACTOR = 0.25

    // D-231: Enter and Backspace sit on top of each other.
    private const val ENTER_BACKSPACE_OFFSET_FACTOR = 0.25

    // D-233: `m` and Backspace sit beside each other.
    private const val M_BACKSPACE_OFFSET_FACTOR = 0.25

    // D-397: the generic cap for any char key with a genuine row above or below it.
    private const val GENERIC_VERTICAL_OFFSET_FACTOR = 0.3

    // D-649: the generic cap for any char key with a genuine key directly beside it.
    private const val GENERIC_HORIZONTAL_OFFSET_FACTOR = 0.3

    // D-656: the letters surface's non-char keys that join the seed set.
    private val SEEDED_FUNCTION_KEYS = listOf(KeyCode.SHIFT, KeyCode.DELETE, KeyCode.SYMBOL, KeyCode.EMOJI, Constants.CODE_ENTER)

    /** One laid-out key: its id, its rect in keyboard pixels and its candidate for [OffsetModel.resolve]. */
    private class Entry(val key: Key, val id: String, val rect: RectF) {
        var candidate: OffsetModel.Candidate? = null
    }

    /** The live geometry of one keyboard (AdaptKey's keyRects and surface). */
    private class Live(val keyboard: Keyboard, val entries: List<Entry>, val letters: Boolean)

    private var live: Live? = null
    private val ambiguityBands = AmbiguityBands()

    /** Personal offset model (T-03); when null the main keyboard resolves taps purely geometrically. */
    @JvmStatic
    var model: OffsetModel? = null
        set(value) {
            field = value
            installSeedAnchors()
        }

    /** D-649: the typing pattern the model's seed anchors are derived from. */
    @JvmStatic
    var typingPattern: TypingPattern = TypingPattern.UNKNOWN
        set(value) {
            field = value
            installSeedAnchors()
        }

    // not ported: CalibrationActivity's typing pattern page (point 52: only its reset is taken)
    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#lastBackspaceActivationAtMs
    // D-361: when Backspace was last pressed or repeated (PointerTracker.beginPress and onKeyRepeat).
    @JvmStatic
    var lastBackspaceActivationAtMs = 0L

    /** PointerTracker's press and repeat of Backspace: lastBackspaceActivationAtMs = SystemClock.uptimeMillis(). */
    @JvmStatic
    fun backspaceActivated() {
        lastBackspaceActivationAtMs = SystemClock.uptimeMillis()
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#backspaceStickyDelayMs
    private const val BACKSPACE_STICKY_DELAY_MS = 400L

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#BACKSPACE_STICKY_ZONE_FRACTION
    // D-361: how far the sticky zone reaches into an adjacent key's own near side.
    private const val BACKSPACE_STICKY_ZONE_FRACTION = 0.45f

    // not ported: extraSpaceAboveSpaceRowDp, extraSpaceBelowNumberRowDp in the tolerance (platform: HeliBoard's rows have no extra D-55 gaps, only the key's own gaps)

    /** A key whose code is a character (HeliBoard: from the space code up; below it are Enter and the function codes). */
    private fun isCharKey(key: Key): Boolean = key.code >= Constants.CODE_SPACE

    /** The key's character, lower case: a shifted layout carries upper case codes (platform: one keyboard per shift state). */
    private fun charOf(key: Key): Char = Character.toLowerCase(key.code).toChar()

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/Key.kt#id
    // "c:<char>" for a character key, "t:<label>" for a text key, else the key code.
    @JvmStatic
    fun id(key: Key): String {
        val code = key.code
        return when {
            isCharKey(key) -> "c:" + String(Character.toChars(Character.toLowerCase(code)))
            code == KeyCode.MULTIPLE_CODE_POINTS -> "t:" + key.label
            else -> code.toString()
        }
    }

    /** Whether this keyboard goes through the model: the letter, symbol and number pages, not emoji or clipboard. */
    private fun usable(keyboard: Keyboard): Boolean {
        val element = keyboard.mId.element
        return element.isAlphaOrSymbol || element.isNumberLayout
    }

    // D-59 (isHiddenKey): a reserved slot resolves to nothing, so it is inert.
    private fun isHiddenKey(key: Key): Boolean = key.isSpacer || key.code == KeyCode.NOT_SPECIFIED

    /** Builds the live rects of [keyboard] once, with each key's candidate and its four offset caps. */
    private fun liveFor(keyboard: Keyboard): Live {
        live?.let { if (it.keyboard === keyboard) return it }
        val entries = keyboard.sortedKeys
            .filter { !isHiddenKey(it) }
            .map { Entry(it, id(it), RectF(it.x.toFloat(), it.y.toFloat(), (it.x + it.width).toFloat(), (it.y + it.height).toFloat())) }
        val result = Live(keyboard, entries, keyboard.mId.element.isAlphabet)
        for (entry in entries) {
            val rect = entry.rect
            entry.candidate = OffsetModel.Candidate(
                entry.id, rect.centerX(), rect.centerY(), rect.width() / 2f, rect.height() / 2f,
                maxDownwardOffsetFactor = downwardOffsetFactorFor(result, entry),
                maxUpwardOffsetFactor = upwardOffsetFactorFor(result, entry),
                maxRightwardOffsetFactor = rightwardOffsetFactorFor(result, entry),
                maxLeftwardOffsetFactor = leftwardOffsetFactorFor(result, entry)
            )
        }
        live = result
        installSeedAnchors()
        return result
    }

    /** The main keyboard's detector announces its keyboard: the seed anchors follow the live geometry. */
    @JvmStatic
    fun attach(keyboard: Keyboard) {
        if (usable(keyboard)) liveFor(keyboard)
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#installSeedAnchors
    private fun installSeedAnchors() {
        val model = model ?: return
        val live = live ?: return
        if (live.letters) {
            model.installSeeds(typingPattern, seedGeometry(live), charKeyGeometry(live))
            model.fillMissingSeedStats(typingPattern, seedGeometry(live), charKeyGeometry(live))
        } else {
            model.installSeeds(typingPattern, charKeyGeometry(live))
        }
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#charKeyGeometry
    private fun charKeyGeometry(live: Live): List<OffsetModel.Candidate> {
        return live.entries
            .filter { isCharKey(it.key) }
            .map { OffsetModel.Candidate(it.id, it.rect.centerX(), it.rect.centerY(), it.rect.width() / 2f, it.rect.height() / 2f) }
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#seedGeometry
    private fun seedGeometry(live: Live): List<OffsetModel.Candidate> {
        return buildList {
            addAll(charKeyGeometry(live))
            for (code in SEEDED_FUNCTION_KEYS) {
                keyGeometryFor(live, code)?.let { add(it) }
            }
        }
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#seedGeometry
    // The reset's geometry (CalibrationActivity's keyboard.seedGeometry()): the live keyboard's, empty when none is attached.
    internal fun seedGeometry(): List<OffsetModel.Candidate> = live?.let { seedGeometry(it) } ?: emptyList()

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#charKeyGeometry
    // The reset's reference geometry (CalibrationActivity's keyboard.charKeyGeometry()), empty when no keyboard is attached.
    internal fun charKeyGeometry(): List<OffsetModel.Candidate> = live?.let { charKeyGeometry(it) } ?: emptyList()

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#keyGeometryFor
    private fun keyGeometryFor(live: Live, code: Int): OffsetModel.Candidate? {
        val entry = live.entries.firstOrNull { it.key.code == code } ?: return null
        val rect = entry.rect
        return OffsetModel.Candidate(entry.id, rect.centerX(), rect.centerY(), rect.width() / 2f, rect.height() / 2f)
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#bottomLetterBoxes
    private fun bottomLetterBoxes(live: Live): List<KeyBox> {
        return live.entries
            .filter { isCharKey(it.key) && charOf(it.key) in BOTTOM_ROW_LETTERS }
            .map { KeyBox(it.id, charOf(it.key), it.rect.left, it.rect.top, it.rect.right, it.rect.bottom) }
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#spaceBox
    private fun spaceBox(live: Live): KeyBox? {
        val entry = live.entries.firstOrNull { it.key.code == Constants.CODE_SPACE } ?: return null
        val rect = entry.rect
        return KeyBox(entry.id, null, rect.left, rect.top, rect.right, rect.bottom)
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#downwardOffsetFactorFor
    private fun downwardOffsetFactorFor(live: Live, entry: Entry): Double? {
        val key = entry.key
        if ((isCharKey(key) && charOf(key) in BOTTOM_ROW_LETTERS) || key.code == KeyCode.DELETE) {
            return if (key.code == KeyCode.DELETE) ENTER_BACKSPACE_OFFSET_FACTOR else BOTTOM_ROW_DOWNWARD_OFFSET_FACTOR
        }
        return genericVerticalOffsetFactorFor(live, entry) { hasRowBelow(live, entry) }
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#upwardOffsetFactorFor
    private fun upwardOffsetFactorFor(live: Live, entry: Entry): Double? {
        if (entry.key.code == Constants.CODE_ENTER) {
            return ENTER_BACKSPACE_OFFSET_FACTOR
        }
        return genericVerticalOffsetFactorFor(live, entry) { hasRowAbove(live, entry) }
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#genericVerticalOffsetFactorFor
    private fun genericVerticalOffsetFactorFor(live: Live, entry: Entry, hasNeighborRow: () -> Boolean): Double? {
        if (!live.letters || !isCharKey(entry.key)) {
            return null
        }
        return if (hasNeighborRow()) GENERIC_VERTICAL_OFFSET_FACTOR else null
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#rightwardOffsetFactorFor
    private fun rightwardOffsetFactorFor(live: Live, entry: Entry): Double? {
        if (isCharKey(entry.key) && charOf(entry.key) == 'm') {
            return M_BACKSPACE_OFFSET_FACTOR
        }
        return genericHorizontalOffsetFactorFor(live, entry, rightward = true)
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#leftwardOffsetFactorFor
    private fun leftwardOffsetFactorFor(live: Live, entry: Entry): Double? {
        if (entry.key.code == KeyCode.DELETE) {
            return M_BACKSPACE_OFFSET_FACTOR
        }
        return genericHorizontalOffsetFactorFor(live, entry, rightward = false)
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#genericHorizontalOffsetFactorFor
    private fun genericHorizontalOffsetFactorFor(live: Live, entry: Entry, rightward: Boolean): Double? {
        if (!live.letters || !isCharKey(entry.key)) {
            return null
        }
        return if (hasHorizontalNeighbor(live, entry, rightward)) GENERIC_HORIZONTAL_OFFSET_FACTOR else null
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#hasHorizontalNeighbor
    private fun hasHorizontalNeighbor(live: Live, entry: Entry, rightward: Boolean): Boolean {
        val rect = entry.rect
        val tolerance = entry.key.horizontalGap * 2f
        for (other in live.entries) {
            if (other === entry) {
                continue
            }
            val otherRect = other.rect
            val verticalOverlap = minOf(rect.bottom, otherRect.bottom) - maxOf(rect.top, otherRect.top)
            if (verticalOverlap <= rect.height() / 2f) {
                continue
            }
            val adjacent = if (rightward) {
                otherRect.left >= rect.right - tolerance && otherRect.left - rect.right <= tolerance
            } else {
                otherRect.right <= rect.left + tolerance && rect.left - otherRect.right <= tolerance
            }
            if (adjacent) {
                return true
            }
        }
        return false
    }

    // not ported: RowGeometry (in app/src/main/java/helium314/keyboard/keyboard/touch/TouchResolver.kt#hasVerticalNeighbor: the same live check on the vertical axis)
    // hasRowAbove and hasRowBelow derive from the live key rects as hasHorizontalNeighbor does on the other axis
    private fun hasRowAbove(live: Live, entry: Entry): Boolean = hasVerticalNeighbor(live, entry, below = false)

    private fun hasRowBelow(live: Live, entry: Entry): Boolean = hasVerticalNeighbor(live, entry, below = true)

    private fun hasVerticalNeighbor(live: Live, entry: Entry, below: Boolean): Boolean {
        val rect = entry.rect
        val tolerance = entry.key.verticalGap * 2f
        for (other in live.entries) {
            if (other === entry) {
                continue
            }
            val otherRect = other.rect
            val horizontalOverlap = minOf(rect.right, otherRect.right) - maxOf(rect.left, otherRect.left)
            if (horizontalOverlap <= rect.width() / 2f) {
                continue
            }
            val adjacent = if (below) {
                otherRect.top >= rect.bottom - tolerance && otherRect.top - rect.bottom <= tolerance
            } else {
                otherRect.bottom <= rect.top + tolerance && rect.top - otherRect.bottom <= tolerance
            }
            if (adjacent) {
                return true
            }
        }
        return false
    }

    /**
     * https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#resolveKey
     * The key under a touch at ([x], [y]) in keyboard pixels; [geometric] is plain geometry's answer (our detectHitKey's own loop).
     */
    @JvmStatic
    fun resolveKey(keyboard: Keyboard, x: Int, y: Int, geometric: Key?): Key? {
        // A touch outside every key stays outside: null means "off the keyboard" to gestures and popups (platform).
        if (geometric == null) return null
        if (!usable(keyboard)) return geometric
        val live = liveFor(keyboard)
        if (live.entries.isEmpty()) {
            return geometric
        }
        // D-27: a tap inside the space bar (its hitbox, with HeliBoard's enlarged edge) always resolves to space.
        val spaceHit = live.entries.firstOrNull { it.key.code == Constants.CODE_SPACE && it.key.isOnKey(x, y) }
        if (spaceHit != null) {
            return spaceHit.key
        }
        // D-361: right after fast Backspace activity, a tap landing in the near portion of whichever key
        // currently sits next to Backspace resolves to Backspace itself instead, checked before the offset
        // model so it is not diluted by a neighbour's own learned drift.
        if (Settings.getValues().mBackspaceSticky) {
            val backspaceEntry = live.entries.firstOrNull { it.key.code == KeyCode.DELETE }
            if (backspaceEntry != null && SystemClock.uptimeMillis() - lastBackspaceActivationAtMs <= BACKSPACE_STICKY_DELAY_MS) {
                val stickyHit = live.entries.any { entry ->
                    entry.key.code != KeyCode.DELETE && isWithinBackspaceStickyZone(backspaceEntry, entry.rect, x.toFloat(), y.toFloat())
                }
                if (stickyHit) {
                    return backspaceEntry.key
                }
            }
        }
        val model = model ?: return geometric
        // Under the model's warm-up (OffsetModel.resolve: geometry) our own hitbox loop answers, not a second geometry.
        if (model.totalSamples < OffsetModel.DEFAULT_WARMUP_SAMPLES) return geometric
        val chosen = model.resolve(live.entries.mapNotNull { it.candidate }, x.toFloat(), y.toFloat())
        if (chosen != null) {
            val match = live.entries.firstOrNull { it.id == chosen.id }
            if (match != null) {
                return match.key
            }
        }
        return geometric
    }

    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/keyboard/AdaptKeyboardView.kt#isWithinBackspaceStickyZone
    // The sticky zone of one neighbour: its own near portion plus the gap all the way to Backspace's edge, so a tap
    // landing in the gap itself is claimed too. The tolerance is the keyboard's own gap times 1.5 (gapPx there).
    private fun isWithinBackspaceStickyZone(backspaceEntry: Entry, neighbor: RectF, x: Float, y: Float): Boolean {
        val backspace = backspaceEntry.rect
        val toleranceY = backspaceEntry.key.verticalGap * 1.5f
        val toleranceX = backspaceEntry.key.horizontalGap * 1.5f
        val overlapsHorizontally = neighbor.right > backspace.left && neighbor.left < backspace.right
        val overlapsVertically = neighbor.bottom > backspace.top && neighbor.top < backspace.bottom
        return when {
            overlapsHorizontally && abs(neighbor.bottom - backspace.top) <= toleranceY -> {
                val zoneTop = neighbor.bottom - neighbor.height() * BACKSPACE_STICKY_ZONE_FRACTION
                x in neighbor.left..neighbor.right && y in zoneTop..backspace.top
            }
            overlapsHorizontally && abs(neighbor.top - backspace.bottom) <= toleranceY -> {
                val zoneBottom = neighbor.top + neighbor.height() * BACKSPACE_STICKY_ZONE_FRACTION
                x in neighbor.left..neighbor.right && y in backspace.bottom..zoneBottom
            }
            overlapsVertically && abs(neighbor.right - backspace.left) <= toleranceX -> {
                val zoneLeft = neighbor.right - neighbor.width() * BACKSPACE_STICKY_ZONE_FRACTION
                y in neighbor.top..neighbor.bottom && x in zoneLeft..backspace.left
            }
            overlapsVertically && abs(neighbor.left - backspace.right) <= toleranceX -> {
                val zoneRight = neighbor.left + neighbor.width() * BACKSPACE_STICKY_ZONE_FRACTION
                y in neighbor.top..neighbor.bottom && x in backspace.right..zoneRight
            }
            else -> false
        }
    }

    /** Learning allowed: the preference on, not a password field, not incognito, not a no-learning field. */
    @JvmStatic
    fun learningAllowed(sv: SettingsValues): Boolean =
        sv.mTouchLearning && !sv.mInputAttributes.mIsPasswordField && !sv.mIncognitoModeEnabled && !sv.mInputAttributes.mNoLearning

    /**
     * The ambiguity classify, then the record of the tap at ACTION_DOWN (PointerTracker keeps the rest of
     * the press); returns the weight applied ([OffsetModel.NOT_RECORDED_WEIGHT] when nothing was recorded).
     */
    @JvmStatic
    fun record(keyboard: Keyboard, key: Key, x: Int, y: Int, size: Float, learningAllowed: Boolean): Double {
        val model = model ?: return OffsetModel.NOT_RECORDED_WEIGHT
        if (!usable(keyboard) || isHiddenKey(key)) return OffsetModel.NOT_RECORDED_WEIGHT
        val live = liveFor(keyboard)
        val keyId = id(key)
        val ambiguity = ambiguityBands.classify(keyId, x.toFloat(), y.toFloat(), bottomLetterBoxes(live), spaceBox(live), model)
        if (!learningAllowed || ambiguity.kind != TapAmbiguity.NONE) {
            return OffsetModel.NOT_RECORDED_WEIGHT
        }
        return model.record(
            keyId,
            key.x + key.width / 2f,
            key.y + key.height / 2f,
            x.toFloat(),
            y.toFloat(),
            size,
            key.width / 2f,
            key.height / 2f
        )
    }

    /** A claimed glide is not a tap: the exact inverse of [record] (the glide claim's unrecord). */
    @JvmStatic
    fun unrecord(key: Key, x: Int, y: Int, weight: Double, size: Float) {
        if (weight == OffsetModel.NOT_RECORDED_WEIGHT) return
        model?.unrecord(id(key), key.x + key.width / 2f, key.y + key.height / 2f, x.toFloat(), y.toFloat(), weight, size)
    }
}
