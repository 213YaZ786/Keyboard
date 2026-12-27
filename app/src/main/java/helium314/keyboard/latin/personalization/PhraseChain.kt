// SPDX-License-Identifier: BSD-3-Clause AND GPL-3.0-only
// Copyright 2010-2021, Google Inc. (Mozc), modified
@file:Suppress("PropertyName", "LocalVariableName", "ConstPropertyName", "ConstructorParameterNaming", "FunctionParameterNaming")

package helium314.keyboard.latin.personalization

/**
 * A word written after others, with Mozc's names: [key] the words before it in the order written (one to three, the
 * last one just before), [value] the word, how many times, and when for the last time (seconds).
 */
data class Entry(val key: List<String>, val value: String, val suggestion_freq: Int, val last_access_time: Int)

/** What the history holds after a word, whatever came before that word. */
fun interface NextEntries {
    fun next_entry_fps(value: String): List<Entry>
}

/** A usual run of words: [key] already written, [value] offered; its uses are those of its weakest link. */
data class Phrase(val key: List<String>, val value: List<String>, val suggestion_freq: Int, val last_access_time: Int) {
    val text get() = value.joinToString(" ")
}

/** Follows the user's own words from one to the next, as Mozc does with its history. */
object PhraseChain {
    /** Every link was written at least this many times. */
    const val kMinSuggestionFreq = 3
    const val kMinNextEntriesSize = 2
    const val kMaxNextEntriesSize = 5
    const val kMaxKeySize = 3
    const val kMinSelectedRatio = 0.05f

    private val kPunctuations = listOf("。", ".", "、", ",", "？", "?", "！", "!", "，", "．", ";", ":", "؟", "،", "؛")

    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L147-L151
    fun startsWithPunctuation(value: String) = kPunctuations.any { value.startsWith(it) }

    /**
     * The phrase to offer after [request_key], or null: the latest entry first, a punctuation or a word already in the
     * phrase ends it. The first link may come from fewer words before; each next one follows the same run.
     */
    // GetKeyValueForExactAndRightPrefixMatch
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L845-L958
    fun getKeyValueForExactAndRightPrefixMatch(
        request_key: List<String>, storage_: NextEntries, isValidEntry: (String) -> Boolean = { true },
    ): Phrase? {
        val next_entry_fps = storage_.next_entry_fps(request_key.lastOrNull() ?: return null)
        for (size in minOf(request_key.size, kMaxKeySize) downTo 1) {
            val entry = latestEntry(next_entry_fps, request_key.takeLast(size), isValidEntry) ?: continue
            return appendNextEntries(entry, storage_, isValidEntry)
        }
        return null
    }

    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L845-L958
    private fun latestEntry(next_entry_fps: List<Entry>, key: List<String>, isValidEntry: (String) -> Boolean): Entry? {
        var latest_entry: Entry? = null
        for (tmp_next_entry in next_entry_fps) {
            if (tmp_next_entry.key != key || tmp_next_entry.suggestion_freq < kMinSuggestionFreq) continue
            if (!isValidEntry(tmp_next_entry.value)) continue
            if (latest_entry == null || latest_entry.last_access_time < tmp_next_entry.last_access_time) {
                latest_entry = tmp_next_entry
            }
        }
        return latest_entry
    }

    // Mozc prefers a link of the same second as the one before; here the link holds the words before it, which says more.
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L845-L958
    private fun appendNextEntries(entry: Entry, storage_: NextEntries, isValidEntry: (String) -> Boolean): Phrase? {
        val seen = hashSetOf(entry.key.last())
        val result_value = mutableListOf<String>()
        var suggestion_freq = entry.suggestion_freq
        var current_entry = entry
        var next_entry: Entry? = entry
        while (true) {
            // Don't predict the next phrase if it starts with punctuation.
            if (next_entry == null || next_entry.value.isEmpty() || startsWithPunctuation(next_entry.value)) break
            // If duplicate entry is found, don't expand more.
            if (!seen.add(next_entry.value)) break
            result_value.add(next_entry.value)
            suggestion_freq = minOf(suggestion_freq, next_entry.suggestion_freq)
            current_entry = next_entry
            if (result_value.size == kMaxNextEntriesSize) break
            // The engine's clean-up drops the keys of three words: two are then followed, never one, which joins other runs.
            val key = entry.key + result_value
            val next_entry_fps = storage_.next_entry_fps(current_entry.value)
            next_entry = (minOf(key.size, kMaxKeySize) downTo 2)
                .firstNotNullOfOrNull { latestEntry(next_entry_fps, key.takeLast(it), isValidEntry) }
        }
        if (result_value.size < kMinNextEntriesSize) return null
        return Phrase(entry.key, result_value, suggestion_freq, current_entry.last_access_time)
    }

    /** Every phrase of the history, latest first, each from its first word: a run held by a longer one is not repeated. */
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L845-L958
    fun phrases(values: Collection<String>, storage_: NextEntries, isValidEntry: (String) -> Boolean = { true }): List<Phrase> =
        values.flatMap { value ->
            val next_entry_fps = storage_.next_entry_fps(value)
                .filter { it.suggestion_freq >= kMinSuggestionFreq && isValidEntry(it.value) }
            next_entry_fps
                .filter { entry -> entry.key.size == 1 && next_entry_fps.none { it.key.size == 2 && it.value == entry.value } }
                .mapNotNull { appendNextEntries(it, storage_, isValidEntry) }
        }.sortedByDescending { it.last_access_time }

    /**
     * The links to erase so that [target] is no longer offered: its last one, the words and the pairs stay. The links
     * before it go too while they were only ever written with it, else its own beginning would come back in its place.
     */
    // RemoveNgramChain
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L365-L467
    fun removeNgramChain(target: Phrase, storage_: NextEntries): List<Entry> {
        val key_ngrams = target.key + target.value
        val removed = mutableListOf<Entry>()
        var suggestion_freq = Int.MAX_VALUE
        for (tail in key_ngrams.lastIndex downTo target.key.size + kMinNextEntriesSize - 1) {
            val next_entry_fps = storage_.next_entry_fps(key_ngrams[tail - 1]).filter {
                it.value == key_ngrams[tail] && it.key.size >= 2 && it.key[it.key.size - 2] == key_ngrams[tail - 2]
            }
            val entry = next_entry_fps.maxByOrNull { it.suggestion_freq } ?: continue
            if (entry.suggestion_freq > suggestion_freq) break
            removed.addAll(next_entry_fps)
            suggestion_freq = entry.suggestion_freq
        }
        return removed
    }

    /** Shown often and hardly ever written: it goes. */
    // MaybeRemoveUnselectedHistory
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L2077-L2107
    fun maybeRemoveUnselectedHistory(suggestion_freq: Int, shown_freq: Int): Boolean {
        val selected_ratio = 1f * suggestion_freq / shown_freq
        return selected_ratio < kMinSelectedRatio
    }
}
