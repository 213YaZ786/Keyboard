// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.personalization

import android.content.Context
import android.provider.UserDictionary
import helium314.keyboard.latin.dictionary.DictionaryFactory
import helium314.keyboard.latin.makedict.WordProperty
import helium314.keyboard.latin.utils.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** A word learned from the typing and its last use, in seconds; 0 when it is not known. */
data class LearnedWord(val word: String, val timestamp: Int)

/** What was learned in one language: the words of no other dictionary and the usual phrases, latest use first. */
data class Learned(val words: List<LearnedWord>, val phrases: List<Phrase>)

/** What the page reads and forgets, apart from it so its pictures need no native engine. */
interface LearnedWords {
    /** A failure when the history could not be read, never an empty list in its place. */
    suspend fun getLearned(): Result<Learned>
    suspend fun removeWord(word: String): Result<Boolean>
    suspend fun removePhrase(phrase: Phrase): Result<Boolean>

    companion object {
        /** The history's own words, latest first, without those of [isInDictionary]; null, not read in time, is a failure. */
        // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/dictionary/ExpandableBinaryDictionary.java#getWordPropertiesForSyncing
        // not ported: getWordPropertiesForSyncing (in app/src/main/java/helium314/keyboard/latin/dictionary/ExpandableBinaryDictionary.java#getWordPropertiesForSyncing)
        fun fromWordProperties(wordPropertyList: Array<WordProperty>?, isInDictionary: (String) -> Boolean): Result<Learned> {
            if (wordPropertyList == null) return Result.failure(IllegalStateException("history not read in time"))
            val properties = wordPropertyList.filter { it.mWord.isNotEmpty() && !it.mIsBeginningOfSentence && !it.mIsNotAWord }
                .associateBy { it.mWord }
            val words = properties.values.filterNot { isInDictionary(it.mWord) }
                .map { LearnedWord(it.mWord, maxOf(0, it.mProbabilityInfo.mTimestamp)) }
                .sortedByDescending { it.timestamp }
            val entries = properties.mapValues { it.value.nextEntries() }
            val phrases = PhraseChain.phrases(properties.keys, { entries[it].orEmpty() }) { it in properties }
            return Result.success(Learned(words, phrases))
        }
    }
}

/** The history the keyboard itself uses: PersonalizationHelper keeps one for the process, so nothing is left behind. */
class UserLearnedWords(private val context: Context, private val locale: Locale) : LearnedWords {
    private val dictionary get() = PersonalizationHelper.getUserHistoryDictionary(context, locale)

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/dictionary/ExpandableBinaryDictionary.java#getWordPropertiesForSyncing
    override suspend fun getLearned(): Result<Learned> = withContext(Dispatchers.IO) {
        val wordPropertyList = dictionary.getWordPropertiesForSyncing(TIMEOUT)
        val saved = getSavedWords()
        val mainDictionary = DictionaryFactory.createMainDictionaryCollection(context, locale, false)
        try {
            LearnedWords.fromWordProperties(wordPropertyList) {
                it in saved || mainDictionary.isInDictionary(it) || mainDictionary.isInDictionary(it.lowercase(locale))
            }
        } finally {
            mainDictionary.close()
        }
    }

    /**
     * Forgets a word as the bin of the bar does (DictionaryGroup.removeWord): out of the history, with every phrase that
     * held it. In no main dictionary, it needs no blacklist: typed again, it is learned again.
     */
    // https://raw.githubusercontent.com/urikdev/Urik/main/app/src/main/java/com/urik/keyboard/service/WordLearningEngine.kt#removeWord
    override suspend fun removeWord(word: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val cleanWord = word.trim()
        if (cleanWord.isBlank()) return@withContext Result.success(false)
        try {
            dictionary.removeUnigramEntryDynamically(cleanWord)
            dictionary.phrases.write()
            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "Exception while trying to remove a word", e)
            Result.failure(e)
        }
    }

    // https://raw.githubusercontent.com/urikdev/Urik/main/app/src/main/java/com/urik/keyboard/service/WordLearningEngine.kt#removeWord
    override suspend fun removePhrase(phrase: Phrase): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            dictionary.phrases.remove(phrase)
            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "Exception while trying to remove a phrase", e)
            Result.failure(e)
        }
    }

    // the personal dictionary's words of this language and of every language, as PersonalDictionaryScreen's getAll
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/screens/PersonalDictionaryScreen.kt#getAll
    // not ported: getAll (in app/src/main/java/helium314/keyboard/settings/screens/PersonalDictionaryScreen.kt#getAll)
    private fun getSavedWords(): Set<String> {
        val result = hashSetOf<String>()
        context.contentResolver.query(
            UserDictionary.Words.CONTENT_URI, arrayOf(UserDictionary.Words.WORD),
            "${UserDictionary.Words.LOCALE}=? OR ${UserDictionary.Words.LOCALE} is null", arrayOf(locale.toString()), null
        )?.use { cursor -> while (cursor.moveToNext()) result.add(cursor.getString(0)) }
        return result
    }

    companion object {
        private val TAG = UserLearnedWords::class.java.simpleName
        /** Long enough for 10 000 words on a slow phone, in ms. */
        private const val TIMEOUT = 10_000L
    }
}
