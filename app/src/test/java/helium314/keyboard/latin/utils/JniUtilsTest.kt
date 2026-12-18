// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Keyboard: a user-supplied library is allowed in the debug build only
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/utils/JniUtils.java#loadNativeLibrary
class JniUtilsTest {
    @Test
    fun `release and nouserlib refuse a user library, debug allows it`() {
        assertFalse(UserLibrary.allowsUserLibrary("release"))
        assertFalse(UserLibrary.allowsUserLibrary("nouserlib"))
        assertTrue(UserLibrary.allowsUserLibrary("debug"))
    }
}
