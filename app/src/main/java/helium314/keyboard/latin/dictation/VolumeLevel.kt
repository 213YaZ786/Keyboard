// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

/**
 * The voice's level between the quietest and the loudest heard in this dictation, from RecognitionListener.onRmsChanged.
 * Ported from MicButton.setVolumeLevel
 * https://raw.githubusercontent.com/Kaljurand/speechutils/master/app/src/main/java/ee/ioc/phon/android/speechutils/view/MicButton.java#setVolumeLevel
 * (min and max dB kept, the first value opens a range of 1 dB, the level is the position in it).
 * not ported from MicButton: its state drawables and setState (the strip draws leanback's orb instead), the
 * MAX_LEVEL steps (the level stays a fraction, 0 to 1).
 */
class VolumeLevel {
    private var minRmsDb = 0f
    private var maxRmsDb = 0f

    /** A new dictation: the range is forgotten. */
    fun reset() {
        minRmsDb = 0f
        maxRmsDb = 0f
    }

    /** [rmsdB] as a level from 0 (the quietest heard) to 1 (the loudest heard). */
    fun level(rmsdB: Float): Float {
        if (minRmsDb == maxRmsDb) {
            minRmsDb = rmsdB
            maxRmsDb = minRmsDb + 1
        } else if (rmsdB < minRmsDb) {
            minRmsDb = rmsdB
        } else if (rmsdB > maxRmsDb) {
            maxRmsDb = rmsdB
        }
        return ((rmsdB - minRmsDb) / (maxRmsDb - minRmsDb)).coerceIn(0f, 1f)
    }
}
