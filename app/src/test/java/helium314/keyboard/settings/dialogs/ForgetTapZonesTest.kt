// SPDX-License-Identifier: GPL-3.0-or-later
package helium314.keyboard.settings.dialogs

import helium314.keyboard.keyboard.touch.OffsetModel
import helium314.keyboard.keyboard.touch.OffsetStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Point 52: the reset of ForgetTapZonesDialog (CalibrationActivity#confirmResetFinal) leaves the stored model empty, the
 * keyboard's geometry being absent (no keyboard attached on the JVM: PatternSeed seeds nothing), after taps were saved.
 * Written as OffsetStoreRoboTest, which replays CalibrationActivity's sequence:
 * https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/test/kotlin/de/froehlichmedia/adaptkey/touch/OffsetStoreRoboTest.kt
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ForgetTapZonesTest {

    @Test
    fun `forgetting leaves no sample in the store`() {
        val context = RuntimeEnvironment.getApplication()
        val learned = OffsetModel()
        repeat(300) { learned.record("c:a", centerX = 50f, centerY = 50f, x = 70f, y = 65f) }
        OffsetStore.save(context, learned)
        assertEquals(true, OffsetStore.load(context).totalSamples > 0L)

        confirmResetFinal(context)

        assertEquals(0L, OffsetStore.load(context).totalSamples)
    }
}
