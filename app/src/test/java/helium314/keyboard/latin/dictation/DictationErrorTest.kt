// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.speech.SpeechRecognizer
import helium314.keyboard.latin.R
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Checks that each SpeechRecognizer error code gets its line, as Kõnele's SpeechInputView.onError maps them
 * https://raw.githubusercontent.com/Kaljurand/K6nele/master/app/src/main/java/ee/ioc/phon/android/speak/view/SpeechInputView.java#onError
 * Written as JUnit 4's plain test (https://github.com/junit-team/junit4/wiki/Getting-started).
 */
class DictationErrorTest {
    private fun message(errorCode: Int): Int {
        var shown = 0
        DictationController.onError(errorCode) { shown = it }
        return shown
    }

    @Test fun eachCodeHasItsLine() {
        assertEquals(R.string.dictation_error_audio, message(SpeechRecognizer.ERROR_AUDIO))
        assertEquals(R.string.dictation_error_busy, message(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals(R.string.dictation_error_server, message(SpeechRecognizer.ERROR_SERVER))
        assertEquals(R.string.dictation_error_network, message(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(R.string.dictation_error_network_timeout, message(SpeechRecognizer.ERROR_NETWORK_TIMEOUT))
        assertEquals(R.string.dictation_error_client, message(SpeechRecognizer.ERROR_CLIENT))
        assertEquals(R.string.dictation_error_permissions, message(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals(R.string.dictation_error_no_match, message(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(R.string.dictation_error_speech_timeout, message(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertEquals(R.string.dictation_error_too_many, message(SpeechRecognizer.ERROR_TOO_MANY_REQUESTS))
    }

    @Test fun anUnknownCodeReadsAsTheClientError() {
        assertEquals(R.string.dictation_error_client, message(99))
    }
}
