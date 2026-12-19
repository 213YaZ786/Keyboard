// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Checks VolumeLevel, ported from MicButton.setVolumeLevel
 * https://raw.githubusercontent.com/Kaljurand/speechutils/master/app/src/main/java/ee/ioc/phon/android/speechutils/view/MicButton.java#setVolumeLevel
 * Written as JUnit 4's plain test (https://github.com/junit-team/junit4/wiki/Getting-started).
 */
class VolumeLevelTest {
    @Test fun silenceThenLouderThenQuieter() {
        val volume = VolumeLevel()
        assertEquals(0f, volume.level(-2f), 0.001f) // the first value is the quietest heard
        assertEquals(1f, volume.level(8f), 0.001f) // louder: the loudest heard
        assertEquals(0.5f, volume.level(3f), 0.001f) // quieter: between
    }

    @Test fun belowTheQuietestStaysZero() {
        val volume = VolumeLevel()
        volume.level(0f)
        volume.level(10f)
        assertEquals(0f, volume.level(-5f), 0.001f)
    }

    @Test fun resetForgetsTheRange() {
        val volume = VolumeLevel()
        volume.level(0f)
        volume.level(10f)
        volume.reset()
        assertEquals(0f, volume.level(4f), 0.001f)
    }
}
