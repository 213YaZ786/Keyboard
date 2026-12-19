// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.core.link.LinkCleaner

/**
 * What the clipboard shows and pastes. Pure, no Android, so the unit tests run it on the JVM.
 *
 * Keyboard: sensitive items and pasted links.
 */
object ClipboardPrivacy {

    /**
     * How long a sensitive item stays in the history: FlorisBoard's historyAutoCleanSensitiveAfter, 20 s
     * (https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/app/AppPrefs.kt).
     */
    const val SENSITIVE_LIFETIME_MILLIS = 20_000L

    /**
     * The text a card or the suggestion chip shows: [mask] for a sensitive item, as FlorisBoard's
     * ClipboardItem.displayText, which gives R.string.clipboard__sensitive_clip_content
     * (https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/provider/ClipboardDatabase.kt).
     */
    fun shown(text: String?, sensitive: Boolean, mask: String): String? = if (sensitive) mask else text

    /**
     * Whether a sensitive item copied at [timeStamp] has to leave the history at [now]: FlorisBoard's
     * ClipboardManager.enforceExpiryDate, `creationTimestampMs < now - historyAutoCleanSensitiveAfter`
     * (https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardManager.kt).
     */
    fun isExpired(sensitive: Boolean, timeStamp: Long, now: Long): Boolean =
        sensitive && timeStamp < now - SENSITIVE_LIFETIME_MILLIS

    /** The wait until a sensitive item copied at [timeStamp] expires, at least 1 ms (for the Handler that removes it). */
    fun delayUntilExpiry(timeStamp: Long, now: Long): Long =
        (timeStamp + SENSITIVE_LIFETIME_MILLIS - now).coerceAtLeast(1L)

    /**
     * Whether the strip may offer the clip: not while the phone is locked, as KeyCode.isIsBlockedWhenLocked refuses
     * CLIPBOARD and CLIPBOARD_PASTE then (FlorisBoard's HistoryLockedView shows no history while locked)
     * (https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/keyboard/internal/keyboard_parser/floris/KeyCode.kt#isIsBlockedWhenLocked).
     */
    fun mayOffer(locked: Boolean): Boolean = !(locked && KeyCode.isIsBlockedWhenLocked(KeyCode.CLIPBOARD_PASTE))

    /** The stored value when no clip was pasted or closed yet, GrapheneOS's NO_CLIP_TIMESTAMP. */
    const val NO_CLIP_TIMESTAMP = 0L

    /** How old a clip may be to be offered by itself: GrapheneOS's AUTOMATIC_OFFER_MAX_AGE_MILLIS, 2 minutes. */
    const val AUTOMATIC_OFFER_MAX_AGE_MILLIS = 2 * 60 * 1000L

    /**
     * Whether the chip offers the clip copied at [clipTimestamp]: GrapheneOS's ClipboardAvailabilityMonitor.shouldOfferAutomatically
     * (https://raw.githubusercontent.com/GrapheneOS/platform_packages_inputmethods_LatinIME/5774c5f470f0cbc9b00c751a75e61a35541857de/java/src/com/android/inputmethod/latin/suggestions/ClipboardAvailabilityMonitor.java#shouldOfferAutomatically):
     * a clip exists, its age is not negative, under 2 minutes, and it is not the one last pasted or closed ([lastDispatched]).
     */
    // not ported: ClipboardAvailabilityMonitor#setActive (platform: CONTROL_KEYGUARD is a system signature permission; the lock is checked when the chip is built, in ClipboardPrivacy.kt#mayOffer)
    // not ported: the coalescing of rapid changes (in ClipboardHistoryManager.kt#getClipboardSuggestionView)
    // not ported: onPrimaryClipChanged's postDelayed (in ClipboardHistoryManager.kt#getClipboardSuggestionView)
    fun offersAutomatically(clipTimestamp: Long, lastDispatched: Long, now: Long): Boolean {
        val clipAgeMillis = now - clipTimestamp
        return clipTimestamp != NO_CLIP_TIMESTAMP
            && clipAgeMillis >= 0
            && clipAgeMillis < AUTOMATIC_OFFER_MAX_AGE_MILLIS
            && clipTimestamp != lastDispatched
    }

    // Every address of the text, as Modules' links kit PastedText.URL (core/link/PastedText.kt)
    private val URL = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    // The sentence punctuation and closing wrappers a copied line drags behind its address, as PastedText.CLOSERS
    private const val CLOSERS = ")>]},.;:!?\"'»›"

    /**
     * What is pasted for [text]: each address in it goes through the links kit's LinkCleaner.clean, as
     * PastedText.query does for the one it finds (a detour unwrapped, tracking parameters dropped); the words
     * around it and the punctuation after it stay. The history keeps what was copied.
     */
    fun textForPaste(text: String, cleanLinks: Boolean): String {
        if (!cleanLinks || !text.contains("://")) return text
        return URL.replace(text) { match ->
            val address = match.value.trimEnd(*CLOSERS.toCharArray())
            LinkCleaner.clean(address) + match.value.substring(address.length)
        }
    }
}
