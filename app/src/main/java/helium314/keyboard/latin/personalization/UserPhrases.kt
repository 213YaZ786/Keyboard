// SPDX-License-Identifier: BSD-3-Clause AND GPL-3.0-only
@file:Suppress("PropertyName", "LocalVariableName", "FunctionName")

package helium314.keyboard.latin.personalization

import android.os.SystemClock
import com.android.inputmethod.latin.BinaryDictionary
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.dictionary.ExpandableBinaryDictionary
import helium314.keyboard.latin.makedict.NgramProperty
import helium314.keyboard.latin.makedict.WeightedString
import helium314.keyboard.latin.makedict.WordProperty
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.Log
import java.io.File
import java.io.IOException

/** The n-grams of a word, nearest previous word first in the dictionary, in the order written here. */
fun WordProperty.nextEntries(): List<Entry> = mNgrams.orEmpty().mapNotNull { ngram ->
    val context = ngram.mNgramContext
    val key = (context.prevWordCount downTo 1).map {
        if (context.isNthPrevWordBeginningOfSentence(it)) "" else context.getNthPrevWord(it)?.toString().orEmpty()
    }
    if (key.any { it.isEmpty() }) return@mapNotNull null // the beginning of a sentence is no word of a phrase
    val info = ngram.mTargetWord.mProbabilityInfo
    Entry(key, ngram.mTargetWord.mWord, info.mCount, info.mTimestamp)
}

/** The phrases of one language's history dictionary, and how often each was shown, in [shownFile] beside it. */
class UserPhrases(private val dict: ExpandableBinaryDictionary, private val shownFile: File) {
    private val shown_freq = object : LinkedHashMap<String, Int>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Int>) = size > MAX_SHOWN
    }
    private var loaded = false
    private var changed = false

    /** The history read once per word for one phrase, nothing more once [deadline] is past. */
    private inner class Storage(private val deadline: Long) : NextEntries {
        private val entries = HashMap<String, List<Entry>>()
        var expired = false
            private set

        override fun next_entry_fps(value: String): List<Entry> = entries.getOrPut(value) {
            val left = deadline - SystemClock.elapsedRealtime()
            expired = expired || left <= 0
            if (expired) emptyList() else dict.getWordProperty(value, left)?.nextEntries().orEmpty()
        }
    }

    /** The phrase to offer after [ngramContext], or null, also when it takes longer than [timeout] ms. */
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L845-L958
    fun phraseAfter(ngramContext: NgramContext, timeout: Long, isValidEntry: (String) -> Boolean): Phrase? {
        val request_key = (1..PhraseChain.kMaxKeySize)
            .map { if (ngramContext.isNthPrevWordBeginningOfSentence(it)) "" else ngramContext.getNthPrevWord(it)?.toString().orEmpty() }
            .takeWhile { it.isNotEmpty() }
            .map { word -> if (dict.isInDictionary(word)) word else word.lowercase(dict.mLocale) }
            .reversed()
        val storage_ = Storage(SystemClock.elapsedRealtime() + timeout)
        val result = PhraseChain.getKeyValueForExactAndRightPrefixMatch(request_key, storage_) { dict.isInDictionary(it) && isValidEntry(it) }
        return result.takeUnless { storage_.expired }
    }

    /** Counts a phrase put in the bar; one hardly ever written is forgotten. */
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L2077-L2107
    fun shown(phrase: Phrase) = ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
        val entry = (phrase.key + phrase.value).joinToString(" ")
        val removed = synchronized(shown_freq) {
            load()
            val freq = (shown_freq[entry] ?: 0) + 1
            shown_freq[entry] = freq
            changed = true
            PhraseChain.maybeRemoveUnselectedHistory(phrase.suggestion_freq, freq)
        }
        if (removed) remove(phrase)
    }

    /** Forgets a phrase, its words stay. */
    // https://raw.githubusercontent.com/google/mozc/master/src/prediction/user_history_predictor.cc#L365-L467
    fun remove(phrase: Phrase) = ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
        val removed = PhraseChain.removeNgramChain(phrase, Storage(SystemClock.elapsedRealtime() + REMOVE_TIMEOUT))
        dict.removeNgramEntriesDynamically(removed.map { entry ->
            val context = NgramContext(*entry.key.reversed().map { NgramContext.WordInfo(it) }.toTypedArray())
            NgramProperty(WeightedString(entry.value, BinaryDictionary.NOT_A_PROBABILITY), context)
        })
        val target = (phrase.key + phrase.value).joinToString(" ")
        removeShown { it == target }
    }

    /** The counts of the phrases that held [word]. */
    fun removeWord(word: String) = removeShown { word in it.split(" ") }

    private fun removeShown(predicate: (String) -> Boolean) = synchronized(shown_freq) {
        load()
        if (shown_freq.keys.removeAll(predicate)) changed = true
    }

    fun clear() = synchronized(shown_freq) {
        shown_freq.clear()
        loaded = true
        changed = false
        shownFile.delete()
    }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/45230ec49587e54e68e20a83b9cd528912e63f58/app/src/main/java/helium314/keyboard/latin/DictionaryFacilitatorImpl.kt#removeFromBlacklist
    fun write() = ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
        synchronized(shown_freq) {
            if (!changed) return@synchronized
            try {
                shownFile.writeText(shown_freq.entries.joinToString("\n") { "${it.value} ${it.key}" })
                changed = false
            } catch (e: IOException) {
                Log.e(TAG, "Exception while trying to write ${shownFile.name}", e)
            }
        }
    }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/45230ec49587e54e68e20a83b9cd528912e63f58/app/src/main/java/helium314/keyboard/latin/DictionaryFacilitatorImpl.kt#removeFromBlacklist
    private fun load() {
        if (loaded) return
        loaded = true
        if (!shownFile.isFile) return
        try {
            shownFile.readLines().forEach { line ->
                shown_freq[line.substringAfter(" ")] = line.substringBefore(" ").toIntOrNull() ?: return@forEach
            }
        } catch (e: IOException) {
            Log.e(TAG, "Exception while trying to read ${shownFile.name}", e)
        }
    }

    companion object {
        private val TAG = UserPhrases::class.java.simpleName
        private const val MAX_SHOWN = 500
        private const val REMOVE_TIMEOUT = 2000L
        /** The longest the bar waits for a phrase, in ms. */
        const val TIMEOUT = 20L
    }
}
