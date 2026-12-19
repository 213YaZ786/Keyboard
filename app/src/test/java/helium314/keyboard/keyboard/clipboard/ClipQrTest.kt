// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import helium314.keyboard.latin.ClipboardHistoryEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which clips get "Show as QR code": the rule of ClipQr.canShow, as QRCodeEncoder.encodeAsBitmap gives up (null) on a
 * contents zxing cannot write
 * https://raw.githubusercontent.com/zxing/zxing/master/android/src/com/google/zxing/client/android/encode/QRCodeEncoder.java#encodeAsBitmap
 */
class ClipQrTest {

    private fun clip(text: String?, sensitive: Boolean = false, filename: String? = null) =
        ClipboardHistoryEntry(1, 0, false, text, filename, null, sensitive)

    @Test
    fun `a sensitive clip has no code`() = assertFalse(ClipQr.canShow(clip("4417 1234 5678 9113", sensitive = true)))

    @Test
    fun `a picture has no code`() = assertFalse(ClipQr.canShow(clip(null, filename = "a.png")))

    @Test
    fun `a text too long for a code has none`() = assertFalse(ClipQr.canShow(clip("a".repeat(4000))))

    @Test
    fun `the long text has one`() = assertTrue(ClipQr.canShow(clip("The meeting is moved to Thursday afternoon, in the " +
        "large room on the second floor, with the whole team and the people from the other office.")))

    @Test
    fun `a text beyond Latin 1 has one`() = assertTrue(ClipQr.canShow(clip("ⵣ ⴰⵣⵓⵍ")))
}
