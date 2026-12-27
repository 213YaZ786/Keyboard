// SPDX-License-Identifier: BSD-3-Clause AND GPL-3.0-only
package helium314.keyboard.latin.personalization

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Mozc's own cases on a history kept in memory, counted as the native dictionary counts it: one more use of every
 * n-gram, of one to three words before, each time a sentence is written.
 * https://github.com/google/mozc/blob/master/src/prediction/user_history_predictor_test.cc
 */
class PhraseChainTest {
    private val entries = LinkedHashMap<Pair<List<String>, String>, Entry>()
    private var time = 1000
    private val history = NextEntries { value -> entries.values.filter { it.key.last() == value } }

    private fun type(sentence: String, times: Int = 1) = repeat(times) {
        time += 60
        val words = sentence.split(" ")
        for (i in 1..words.lastIndex) for (size in 1..minOf(3, i)) {
            val key = words.subList(i - size, i).toList()
            val old = entries[key to words[i]]
            entries[key to words[i]] = Entry(key, words[i], (old?.suggestion_freq ?: 0) + 1, time)
        }
    }

    private fun phrase(before: String) = PhraseChain.getKeyValueForExactAndRightPrefixMatch(before.split(" "), history)
    private fun forget(phrase: Phrase) = PhraseChain.removeNgramChain(phrase, history).forEach { entries.remove(it.key to it.value) }
    private fun phrases() = PhraseChain.phrases(entries.keys.map { it.first.last() }.distinct(), history)

    @Test fun offeredFromTheThirdTime() {
        type("je vais bien merci", 2)
        assertNull(phrase("je"))
        type("je vais bien merci")
        assertEquals("vais bien merci", phrase("je")?.text)
        assertEquals("vais bien merci", phrase("aujourd'hui je")?.text) // the words before it were never written with it
    }

    @Test fun oneWordIsNoPhrase() {
        type("je vais", 5)
        assertNull(phrase("je"))
    }

    @Test fun fiveWordsAtMost() {
        type("a b c d e f g h", 3)
        assertEquals("b c d e f", phrase("a")?.text)
    }

    @Test fun punctuationEndsIt() {
        type("je vais bien . merci", 3)
        assertEquals("vais bien", phrase("je")?.text)
        assertTrue(PhraseChain.startsWithPunctuation("؟"))
    }

    @Test fun aRepeatedWordEndsIt() {
        type("un pas puis un autre", 3)
        assertEquals("pas puis", phrase("un")?.text)
    }

    @Test fun theLatestFirst() {
        type("je vais bien merci", 6)
        type("je suis en retard", 3)
        assertEquals("suis en retard", phrase("je")?.text)
    }

    @Test fun oneRunIsFollowed() {
        type("on va au bureau", 3)
        type("elle court au parc demain", 3)
        assertEquals("va au bureau", phrase("on")?.text) // never "va au parc", though it is the latest after "au"
    }

    @Test fun aRefusedWordEndsIt() {
        type("je vais bien merci beaucoup", 3)
        assertEquals("vais bien", PhraseChain.getKeyValueForExactAndRightPrefixMatch(listOf("je"), history) { it != "merci" }?.text)
    }

    @Test fun shownTooOftenIsForgotten() {
        assertFalse(PhraseChain.maybeRemoveUnselectedHistory(3, 60))
        assertTrue(PhraseChain.maybeRemoveUnselectedHistory(3, 61))
    }

    @Test fun forgottenThenTypedAgain() {
        type("je vais bien merci", 3)
        forget(assertNotNull(phrase("je")))
        assertNull(phrase("je"))
        assertTrue(phrases().isEmpty())
        assertEquals(3, entries[listOf("je") to "vais"]?.suggestion_freq) // the words and their pairs stay
        type("je vais bien merci", 2)
        assertNull(phrase("je"))
        type("je vais bien merci")
        assertEquals("vais bien merci", phrase("je")?.text)
    }

    @Test fun aShorterPhraseOfItsOwnStays() {
        type("je vais bien merci", 3)
        type("je vais bien", 2)
        forget(assertNotNull(phrase("je")))
        assertEquals("vais bien", phrase("je")?.text)
    }

    // The engine's own clean-up leaves no key of three words, only those of one and two
    // https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/main/native/jni/src/dictionary/structure/v4/content/language_model_dict_content.cpp
    private fun cleanUp() = entries.keys.removeAll { it.first.size == 3 }

    @Test fun wholeAfterTheCleanUp() {
        type("je vais bien merci beaucoup", 5)
        cleanUp()
        assertEquals("vais bien merci beaucoup", phrase("je")?.text)
        assertEquals("bien merci beaucoup", phrase("je vais")?.text)
    }

    @Test fun runsSharingOneWordDoNotJoin() {
        type("on va au", 3)
        type("elle court au parc demain", 3)
        cleanUp()
        assertEquals("va au", phrase("on")?.text) // "au" alone never leads to "parc"
        assertEquals("court au parc demain", phrase("elle")?.text)
    }

    @Test fun forgottenAfterTheCleanUp() {
        type("je vais bien merci beaucoup", 5)
        cleanUp()
        forget(assertNotNull(phrase("je")))
        assertNull(phrase("je"))
        assertTrue(phrases().isEmpty())
        listOf("je" to "vais", "vais" to "bien", "bien" to "merci", "merci" to "beaucoup").forEach { (before, word) ->
            assertEquals(5, entries[listOf(before) to word]?.suggestion_freq)
        }
    }

    @Test fun thePageShowsEachRunOnce() {
        type("je vais bien merci", 3)
        type("on arrive bientôt", 4)
        assertEquals(listOf("on arrive bientôt", "je vais bien merci"), phrases().map { (it.key + it.value).joinToString(" ") })
    }
}
