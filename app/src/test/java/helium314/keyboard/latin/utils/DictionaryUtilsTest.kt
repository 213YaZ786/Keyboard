// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import helium314.keyboard.latin.common.LocaleUtils.constructLocale
import kotlin.test.Test
import kotlin.test.assertEquals

// Keyboard: cases from the comments of createPersonalDictionaryRequest in
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/a78f739f167e3ce8165a482be583a6b7ad88a4af/app/src/main/java/helium314/keyboard/latin/dictionary/DictionaryUtils.kt#createPersonalDictionaryRequest
class DictionaryUtilsTest {
    @Test fun languageOnly() {
        val (request, args) = createPersonalDictionaryRequest("en".constructLocale(), false)
        assertEquals("(locale is NULL) or (locale=?)", request)
        assertEquals(listOf("en"), args.toList())
    }

    @Test fun languageAndCountryWithMoreRestrictiveLocales() {
        val (request, args) = createPersonalDictionaryRequest("en_US".constructLocale(), true)
        assertEquals("(locale is NULL) or (locale=?) or (locale=?) or (locale like ?)", request)
        assertEquals(listOf("en", "en_US", "en_US_%"), args.toList())
    }

    @Test fun variantNeedsNoMoreRestrictiveLocale() {
        val (_, args) = createPersonalDictionaryRequest("en_US_foo".constructLocale(), true)
        assertEquals(3, args.size)
    }

    @Test fun nonDefaultScriptIsExactMatch() {
        val locale = "sr-Latn".constructLocale()
        val (request, args) = createPersonalDictionaryRequest(locale, true)
        assertEquals("(locale is NULL) or (locale=?)", request)
        assertEquals(listOf(locale.toString()), args.toList())
    }
}
