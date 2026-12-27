// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.personalization

import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.makedict.ProbabilityInfo
import helium314.keyboard.latin.makedict.WeightedString
import helium314.keyboard.latin.makedict.WordProperty
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the page of the learned words lists, from the content the dictionary gives for syncing.
 * https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/dictionary/ExpandableBinaryDictionary.java#getWordPropertiesForSyncing
 */
@RunWith(RobolectricTestRunner::class)
class LearnedWordsTest {
    private fun property(word: String, timestamp: Int, notAWord: Boolean = false) =
        WordProperty(word, ProbabilityInfo(100, timestamp, 0, 1), arrayListOf(), null, notAWord, false)

    @Test fun latestFirstWithoutTheDictionaryWords() {
        val learned = LearnedWords.fromWordProperties(
            arrayOf(property("azul", 100), property("hello", 300), property("tanemmirt", 200), property("", 400), property("x", 500, true))
        ) { it == "hello" }.getOrThrow()
        assertEquals(listOf(LearnedWord("tanemmirt", 200), LearnedWord("azul", 100)), learned.words)
        assertTrue(learned.phrases.isEmpty())
    }

    @Test fun aTimeoutIsAFailureNotAnEmptyList() {
        assertTrue(LearnedWords.fromWordProperties(null) { false }.isFailure)
        assertEquals(Learned(emptyList(), emptyList()), LearnedWords.fromWordProperties(emptyArray()) { false }.getOrNull())
    }

    @Test fun anUnknownTimeIsZero() {
        val learned = LearnedWords.fromWordProperties(arrayOf(property("azul", -1))) { false }.getOrThrow()
        assertEquals(listOf(LearnedWord("azul", 0)), learned.words)
    }

    // The words before, nearest first in the engine, in the order written for the phrase; a sentence's start is no word
    @Test fun theWordsBeforeAreInTheOrderWritten() {
        val context = NgramContext(NgramContext.WordInfo("vais"), NgramContext.WordInfo("je"))
        val word = property("bien", 100)
        val bigram = WordProperty("bien", word.mProbabilityInfo, arrayListOf(), arrayListOf(WeightedString("merci", ProbabilityInfo(1, 100, 0, 3))), false, false)
        assertEquals(listOf(Entry(listOf("bien"), "merci", 3, 100)), bigram.nextEntries())
        assertEquals("vais", context.getNthPrevWord(1).toString())
        assertTrue(word.nextEntries().isEmpty())
    }
}
