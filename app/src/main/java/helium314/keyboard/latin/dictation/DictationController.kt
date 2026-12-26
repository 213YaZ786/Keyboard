// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import androidx.annotation.StringRes
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.suggestions.SuggestionStripView
import java.util.Locale

/**
 * Dictation in the keyboard, the way iOS 26 does it: the keyboard stays, the mic turns into a stop button, the words
 * go into the field as they are recognised and typing is still possible (a key ends the dictation).
 * The words are heard by Android's SpeechRecognizer (KeyboardRecognizer): our Voice app's recognition service, else the
 * phone's own on-device recognizer (Recognizers); this class is the keyboard's side: the right to the microphone, the
 * words into the field (InputLogic.dictationComposing and onTextInput), the stop button
 * (SuggestionStripView.setDictating), and the end of the dictation when the user types, the keyboard closes or the
 * field changes. With neither Voice nor an on-device recognizer, a pop-up says Voice is not installed and offers Store
 * (SensorUse.INSTALL; Voice is installed from Store).
 * Never in incognito mode nor in a password field (SettingsValues.mIncognitoModeEnabled covers both, as
 * isTranslateKeyShown in ToolbarUtils does for Translate).
 *
 * Sources: the microphone is asked for from an activity because an input method cannot ask, as Transcribro does in
 * its ActionRecognizeSpeechScreen
 * https://github.com/soupslurpr/Transcribro/blob/main/app/src/main/kotlin/dev/soupslurpr/transcribro/ui/action_recognize_speech/ActionRecognizeSpeechScreen.kt
 * (DictationPermissionActivity); the words appear in the field as Android's SpeechRecognizer clients show partial
 * results (RecognitionListener.onPartialResults,
 * https://developer.android.com/reference/android/speech/RecognitionListener#onPartialResults(android.os.Bundle)),
 * which HeliBoard's input logic takes as composing text (InputLogic, RichInputConnection.setComposingText
 * https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/RichInputConnection.java).
 * HeliBoard's own mic key switches to another voice input method (LatinIME.onEvent, RichInputMethodManager.switchToShortcutIme):
 * that is replaced here.
 */
class DictationController(private val ime: LatinIME) : KeyboardRecognizer.Listener {

    private val dictation = KeyboardRecognizer(ime)
    private val handler = Handler(Looper.getMainLooper())

    /** The stop button shows: a dictation is listening. */
    var listening = false
        private set

    /** Words may still arrive (a tap on stop lets the last phrase be written out first). */
    private var accepting = false
    private var composing = false
    private var prefix = ""
    private var committing = false
    private var service: ComponentName? = null
    private var triedOnDevice = false

    // Whether the dictation's capture is given silence (the microphone off in Android's settings, a call). Android's own
    // reminder goes to the app that records, Voice or the recognizer, so the keyboard watches the phone's recordings as
    // CameraX watches its own:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/camera/camera-video/src/main/java/androidx/camera/video/internal/audio/AudioStreamImpl.java#onRecordingConfigChanged
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/camera/camera-video/src/main/java/androidx/camera/video/internal/audio/AudioStreamImpl.java#registerAudioRecordingCallback
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/camera/camera-video/src/main/java/androidx/camera/video/internal/audio/AudioStreamImpl.java#unregisterAudioRecordingCallback
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/camera/camera-video/src/main/java/androidx/camera/video/internal/audio/AudioStreamImpl.java#notifySilenced
    // CameraX knows its session's id. Here the recording is another app's, whose copy keeps its session and isClientSilenced
    // but not its name: it is the first one, in the order they began, that was not there when the dictation did
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/media/java/android/media/AudioRecordingConfiguration.java#isClientSilenced
    // not ported: isClientSilenced (platform: Android's own method, called here)
    private val audioManager = ime.getSystemService(AudioManager::class.java)
    private var otherAudioSessionIds = emptySet<Int>()
    private var isAudioRecordingCallbackRegistered = false
    private val audioRecordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            for (config in configs) {
                if (config.clientAudioSessionId !in otherAudioSessionIds) {
                    notifySilenced(config.isClientSilenced)
                    break
                }
            }
        }
    }

    private fun registerAudioRecordingCallback() {
        if (isAudioRecordingCallbackRegistered) return
        otherAudioSessionIds = audioManager.activeRecordingConfigurations.map { it.clientAudioSessionId }.toSet()
        audioManager.registerAudioRecordingCallback(audioRecordingCallback, handler)
        isAudioRecordingCallbackRegistered = true
    }

    private fun unregisterAudioRecordingCallback() {
        if (!isAudioRecordingCallbackRegistered) return
        isAudioRecordingCallbackRegistered = false
        audioManager.unregisterAudioRecordingCallback(audioRecordingCallback)
    }

    /** Nothing can be heard: the dictation ends and a pop-up says why, with Android's own switch when that is the cause. */
    private fun notifySilenced(isSilenced: Boolean) {
        if (!isSilenced || !listening) return
        stop(flush = false)
        val inCall = audioManager.mode == AudioManager.MODE_IN_CALL || audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        showSensorUseDialog(if (inCall) SensorUse.CALL else SensorUse.OFF)
    }

    /** The tap on the mic: starts, or stops. */
    fun toggle() {
        if (listening) stop(flush = true) else start()
    }

    /** A key was typed, a suggestion picked: the dictation ends and what is shown stays as it is. */
    fun onTyping() {
        if (committing || !listening) return
        stop(flush = false)
    }

    /**
     * Ends the dictation. [flush]: the words still held are written out first (the user tapped stop); else they are
     * dropped (a key, the keyboard closing, another field).
     */
    fun stop(flush: Boolean) {
        if (!listening && !accepting) return
        listening = false
        unregisterAudioRecordingCallback()
        ime.setDictating(false)
        if (flush) {
            dictation.stop(true)
        } else {
            accepting = false
            dictation.stop(false)
            finishComposing()
        }
    }

    /** The keyboard is going: nothing of the recognizer stays. */
    fun destroy() {
        stop(flush = false)
    }

    private fun start() {
        if (dictation.busy) return
        if (Settings.getValues().mIncognitoModeEnabled) return // incognito and password fields: no microphone
        if (ime.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            showSensorUseDialog(null)
            return
        }
        val voice = Recognizers.voice(ime)
        if (voice == null && !Recognizers.onDevice(ime)) {
            // nobody to listen: a pop-up says so and offers Store, where Voice is installed from. No Store either: the mic key
            // is hidden then (Recognizers.anyway), and the pop-up's button would do nothing
            if (Recognizers.storeIntent(ime) != null) showSensorUseDialog(SensorUse.INSTALL)
            return
        }
        triedOnDevice = voice == null
        begin(voice)
    }

    /** Listens with Voice's service [with], or the phone's on-device recognizer when null. */
    private fun begin(with: ComponentName?) {
        service = with
        suggestionStripView()?.dismissMessage() // what the last dictation ended on is no longer true
        ime.dictationBegin()
        composing = false
        prefix = ""
        accepting = true
        listening = true
        ime.setDictating(true)
        registerAudioRecordingCallback() // before the recognizer opens the microphone: what records now is not ours
        if (!dictation.start(language(), with, this)) {
            listening = false
            accepting = false
            unregisterAudioRecordingCallback()
            ime.setDictating(false)
        }
    }

    /** The language of the keyboard now (its current subtype); the phone's when the keyboard is not running. */
    private fun language(): Locale =
        runCatching { RichInputMethodManager.getInstance().currentSubtypeLocale }.getOrNull() ?: Locale.getDefault()

    override fun partial(text: String) {
        if (!accepting) return
        if (!composing) {
            prefix = if (ime.dictationSpaceBefore() && !startsWithSign(text)) " " else ""
            composing = true
        }
        ime.dictationComposing(prefix + text)
    }

    // the level goes to the mic key as setDictating does (LatinIME.setDictating), MicButton.setVolumeLevel
    // https://raw.githubusercontent.com/Kaljurand/speechutils/master/app/src/main/java/ee/ioc/phon/android/speechutils/view/MicButton.java#setVolumeLevel
    override fun level(rmsdB: Float) {
        if (accepting) ime.setDictationLevel(rmsdB)
    }

    override fun committed(text: String) {
        if (!accepting) return
        val lead = if (composing) prefix else if (ime.dictationSpaceBefore() && !startsWithSign(text)) " " else ""
        composing = false
        prefix = ""
        committing = true
        try {
            ime.onTextInput(lead + text)
        } finally {
            committing = false
        }
    }

    override fun stopped(why: KeyboardRecognizer.Why, error: Int) {
        accepting = false
        val wasListening = listening
        listening = false
        unregisterAudioRecordingCallback()
        if (wasListening) ime.setDictating(false)
        finishComposing()
        when (why) {
            KeyboardRecognizer.Why.NO_MICROPHONE_RIGHT -> insufficientPermissions(error)
            KeyboardRecognizer.Why.UNAVAILABLE -> fallBack()
            KeyboardRecognizer.Why.FAILED -> onError(error) { message -> showMessage(message) }
            else -> Unit
        }
    }

    // The strip of the input view, as LatinIME finds it
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/latin/LatinIME.java#updateSuggestionStripView
    private fun suggestionStripView(): SuggestionStripView? =
        KeyboardSwitcher.getInstance().wrapperView?.rootView?.findViewById(R.id.suggestion_strip_view)

    /** What ended the dictation with nothing for the user to do about it: a line in the bar (SuggestionStripView.showMessage). */
    private fun showMessage(@StringRes message: Int) {
        suggestionStripView()?.showMessage(DictationErrorView(ime, message))
    }

    // The microphone refused: to the keyboard, which asks for it; to the app that records, whose page gives it; to the phone's
    // own recognizer, which has no page to open
    // https://raw.githubusercontent.com/soupslurpr/Transcribro/main/app/src/main/kotlin/dev/soupslurpr/transcribro/ui/voiceinput/VoiceInput.kt#L209-L236
    private fun insufficientPermissions(error: Int) {
        if (ime.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) showSensorUseDialog(null)
        else if (service == null) onError(error) { message -> showMessage(message) }
        else showSensorUseDialog(SensorUse.LANGUAGE)
    }

    /** Voice cannot hear this language: the phone's on-device recognizer takes over once, else Voice itself opens. */
    private fun fallBack() {
        if (service != null && !triedOnDevice && Recognizers.onDevice(ime)) {
            triedOnDevice = true
            begin(null)
        } else {
            Recognizers.voiceIntent(ime)?.let { ime.startActivity(it) }
        }
    }

    private fun finishComposing() {
        if (composing) {
            composing = false
            prefix = ""
            ime.dictationEnd()
        }
    }

    /** Words may start with a sign that joins them to the text before ("," "." ")"): no space then. */
    private fun startsWithSign(text: String): Boolean = text.isNotEmpty() && ",.;:!?)]}…%".indexOf(text[0]) >= 0

    /**
     * An input method can neither ask for the microphone nor open a dialog over the app: a transparent activity of the app
     * does, DictationPermissionActivity. [sensor] is the pop-up it shows; null, it asks for the microphone, and the user
     * then taps again. Started as Android starts its own, the sensor in an extra; in a task apart, so the app's settings
     * left open do not come up behind it, and once only when tapped twice (the launchMode singleTop of Android's, here the flag).
     * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/services/core/java/com/android/server/sensorprivacy/SensorPrivacyService.java#showSensorUserReminderDialog
     */
    private fun showSensorUseDialog(sensor: SensorUse?) {
        val dialogIntent = Intent(ime, DictationPermissionActivity::class.java)
        dialogIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        if (sensor != null) dialogIntent.putExtra(DictationPermissionActivity.EXTRA_SENSOR, sensor.name)
        ime.startActivity(dialogIntent)
    }

    companion object {
        /**
         * One short line per SpeechRecognizer error code, as Kõnele's SpeechInputView.onError switch gives it to
         * setGuiInitState(R.string.errorImeResult...); any code it does not list reads as the client error.
         * https://raw.githubusercontent.com/Kaljurand/K6nele/master/app/src/main/java/ee/ioc/phon/android/speak/view/SpeechInputView.java#onError
         */
        fun onError(errorCode: Int, setGuiInitState: (Int) -> Unit) {
            when (errorCode) {
                SpeechRecognizer.ERROR_AUDIO -> setGuiInitState(R.string.dictation_error_audio)
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> setGuiInitState(R.string.dictation_error_busy)
                SpeechRecognizer.ERROR_SERVER -> setGuiInitState(R.string.dictation_error_server)
                SpeechRecognizer.ERROR_NETWORK -> setGuiInitState(R.string.dictation_error_network)
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> setGuiInitState(R.string.dictation_error_network_timeout)
                SpeechRecognizer.ERROR_CLIENT -> setGuiInitState(R.string.dictation_error_client)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> setGuiInitState(R.string.dictation_error_permissions)
                SpeechRecognizer.ERROR_NO_MATCH -> setGuiInitState(R.string.dictation_error_no_match)
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> setGuiInitState(R.string.dictation_error_speech_timeout)
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> setGuiInitState(R.string.dictation_error_too_many)
                else -> setGuiInitState(R.string.dictation_error_client)
            }
        }

        /** The keys that change nothing typed (shift, the layout switches) do not end a dictation. */
        fun endsDictation(keyCode: Int): Boolean = with(KeyCode) { !keyCode.isModifier() && keyCode != KeyCode.VOICE_INPUT }
    }
}
