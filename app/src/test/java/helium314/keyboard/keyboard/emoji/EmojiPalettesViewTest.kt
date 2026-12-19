// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The indicator's offset while the finger moves between two categories, LatinIME's onPageScrolled choice:
 * https://raw.githubusercontent.com/LineageOS/android_packages_inputmethods_LatinIME/lineage-24.2/java/src/com/android/inputmethod/keyboard/emoji/EmojiPalettesView.java#onPageScrolled
 */
class EmojiPalettesViewTest {
    @Test
    fun towardsLaterCategoryTakesTheOffset() {
        assertArrayEquals(floatArrayOf(0.25f), EmojiPalettesView.indicatorOffset(3, 2, 0.25f), 0f)
    }

    @Test
    fun towardsEarlierCategoryTakesOffsetMinusOne() {
        assertArrayEquals(floatArrayOf(-0.75f), EmojiPalettesView.indicatorOffset(1, 2, 0.25f), 0f)
    }

    @Test
    fun sameCategoryAtRestLeavesTheVerticalScrollDrawing() {
        assertNull(EmojiPalettesView.indicatorOffset(2, 2, 0f))
    }

    @Test
    fun sameCategoryMovingLaterFollowsTheFinger() {
        assertArrayEquals(floatArrayOf(0.4f), EmojiPalettesView.indicatorOffset(2, 2, 0.4f), 0f)
    }
}
