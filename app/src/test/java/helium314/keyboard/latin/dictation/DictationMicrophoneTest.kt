// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.media.audiofx.AudioEffect
import android.os.Binder
import android.os.IBinder
import android.speech.SpeechRecognizer
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.core.view.allViews
import androidx.core.view.isVisible
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.suggestions.SuggestionStripView
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSpeechRecognizer
import org.robolectric.shadows.ShadowValueAnimator
import org.robolectric.util.ReflectionHelpers

// Points 67 to 70: the pop-up started when the microphone gives nothing, the disc that pulses while the keyboard listens,
// and the clipboard keys beside a message of the bar. The path runs from the tap on the mic to the activity started: the
// service and its bar set up as ToolbarOnlyTest does, the recognizer and the phone's recordings from Robolectric's shadows
// https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowSpeechRecognizer.java
// https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowAudioManager.java
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [ShadowInputMethodService::class, ShadowLooper::class, ShadowBinaryDictionaryUtils::class])
class DictationMicrophoneTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val audioManager = application.getSystemService(AudioManager::class.java)
    private lateinit var latinIME: LatinIME
    private lateinit var inputView: View
    private lateinit var activity: Activity
    private val strip get() = inputView.findViewById<SuggestionStripView>(R.id.suggestion_strip_view)

    @Before
    fun setUp() {
        installLanguage(application)
        shadowOf(application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        Settings.getInstance().loadSettings(latinIME)
        inputView = KeyboardSwitcher.getInstance().onCreateInputView(latinIME, true)
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setContentView(inputView)
        latinIME.updateSuggestionStripView(inputView)
        KeyboardSwitcher.getInstance().reloadMainKeyboard()
        startField()
        // the window the service shows, given the token Android gives it when it binds
        val window = InputMethodService::class.java.getDeclaredField("mWindow").apply { isAccessible = true }.get(latinIME)
        window.javaClass.getDeclaredMethod("setToken", IBinder::class.java).apply { isAccessible = true }.invoke(window, Binder())
    }

    @After
    fun tearDown() {
        latinIME.dictation.destroy()
        KeyboardSwitcher.getInstance().mainKeyboardView?.closing()
        audioManager.mode = AudioManager.MODE_NORMAL
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        animations(on = true)
        latinIME.prefs().edit(commit = true) { remove(Settings.PREF_ALWAYS_INCOGNITO_MODE) }
        ShadowInputMethodService.reset()
        Recognizers.packagesChanged()
    }

    // --- 67 and 70: the microphone gives nothing, a pop-up says it. The pop-up is the activity the service starts, read
    // from Robolectric's record of the activities started; the activity itself is DictationPermissionActivityTest's
    // https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowInstrumentation.java#getNextStartedActivity

    @Test
    fun aCaptureSilencedFromTheStartEndsTheDictationAndSaysTheMicrophoneIsOff() {
        dictate()
        recordings(recording(7, silenced = true))
        assertFalse(latinIME.dictation.listening)
        assertEquals(SensorUse.OFF, popUp())
        assertNull(popUp()) // one, not two
        assertNull(message()) // nothing in the bar
    }

    @Test
    fun theWordsHeldAreDroppedNotWritten() {
        dictate()
        recordings(recording(7, silenced = true))
        assertTrue(recognizer().isDestroyed)
        assertFalse(latinIME.dictation.listening)
        assertEquals("", ShadowInputMethodService.text)
    }

    @Test
    fun aCaptureThatIsHeardGoesOnAndEndsWithNoPopUp() {
        dictate()
        recordings(recording(7))
        assertTrue(latinIME.dictation.listening)
        latinIME.dictation.toggle() // the stop button
        idle()
        assertFalse(latinIME.dictation.listening)
        assertNull(message())
        assertNull(popUp())
    }

    @Test
    fun aSilenceThatComesInTheMiddleEndsIt() {
        dictate()
        recordings(recording(7))
        assertNull(popUp())
        recordings(recording(7, silenced = true))
        assertFalse(latinIME.dictation.listening)
        assertEquals(SensorUse.OFF, popUp())
    }

    @Test
    fun anotherAppsSilencedCaptureFromBeforeEndsNothing() {
        recordings(recording(3, silenced = true))
        dictate()
        recordings(recording(3, silenced = true), recording(7))
        assertTrue(latinIME.dictation.listening)
        assertNull(popUp())
        recordings(recording(3, silenced = true), recording(7, silenced = true))
        assertFalse(latinIME.dictation.listening)
    }

    @Test
    fun aCallIsNamed() {
        listOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION).forEach {
            audioManager.mode = it
            dictate()
            recordings(recording(7, silenced = true))
            assertEquals(SensorUse.CALL, popUp())
            recordings()
        }
    }

    @Test
    fun theRecordingsAreWatchedOnlyWhileItListens() {
        assertEquals(0, watchers())
        dictate()
        assertEquals(1, watchers())
        latinIME.dictation.toggle() // the stop button
        assertEquals(0, watchers())
        idle()

        latinIME.dictation.destroy()
        dictate()
        recognizer().triggerOnError(SpeechRecognizer.ERROR_AUDIO)
        assertEquals(0, watchers())

        dictate()
        latinIME.dictation.destroy()
        assertEquals(0, watchers())
    }

    // The recognizer's errors, as the shadow gives them
    // https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowSpeechRecognizer.java#triggerOnError
    @Test
    fun anErrorWithNothingToDoIsALineOfTheBarAndTheNextDictationPutsItAway() {
        dictate()
        recognizer().triggerOnError(SpeechRecognizer.ERROR_NETWORK)
        assertEquals(listOf("No network"), message())
        dictate()
        assertTrue(latinIME.dictation.listening)
        assertNull(message())
        assertNull(popUp())
    }

    @Test
    fun withoutThePermissionTheMicrophoneIsAskedFor() {
        shadowOf(application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        latinIME.dictation.toggle()
        assertFalse(latinIME.dictation.listening)
        assertNull(started()!!.getStringExtra(DictationPermissionActivity.EXTRA_SENSOR))
    }

    @Test
    fun languageWithoutTheMicrophoneIsNamed() {
        dictate()
        recognizer().triggerOnError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertEquals(SensorUse.LANGUAGE, popUp())
        assertNull(message())
    }

    @Test
    fun thePhonesOwnRecognizerHasOnlyTheWords() {
        shadowOf(application.packageManager).deletePackage(LANGUAGE)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        Recognizers.packagesChanged()
        dictate()
        recognizer().triggerOnError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertEquals(listOf(application.getString(R.string.dictation_error_permissions)), message())
        assertNull(popUp())
    }

    // The packages of the phone are the shadow's
    // https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowPackageManager.java#deletePackage
    // and its own recognizer, there unless it is told otherwise, is put away
    // https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowSpeechRecognizer.java#setIsOnDeviceRecognitionAvailable
    @Test
    fun withNobodyToListenLanguageIsOffered() {
        shadowOf(application.packageManager).deletePackage(LANGUAGE)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        installStore(application)
        Recognizers.packagesChanged()
        latinIME.dictation.toggle()
        assertFalse(latinIME.dictation.listening)
        assertEquals(SensorUse.INSTALL, popUp())
        assertNull(message())
    }

    @Test
    fun withNobodyToListenAndNoStoreNothingIsOffered() {
        shadowOf(application.packageManager).deletePackage(LANGUAGE)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        Recognizers.packagesChanged()
        latinIME.dictation.toggle()
        assertFalse(latinIME.dictation.listening)
        assertNull(popUp())
    }

    // --- 68: it is seen to listen

    @Test
    fun theDiscPulsesWithoutEndAndGoesWithTheDictation() {
        val before = mic().background
        val icon = mic().drawable
        latinIME.setDictating(true)
        val animator = strip.colorAnimator!!
        assertTrue(animator.isStarted)
        assertEquals(ValueAnimator.INFINITE, shadowOf(animator).actualRepeatCount)
        assertEquals(primary(), discColor())
        animator.currentPlayTime = animator.duration / 2
        assertNotEquals(primary(), discColor())
        assertEquals(application.getString(R.string.dictation_stop), mic().contentDescription)

        latinIME.setDictating(false)
        assertFalse(animator.isStarted)
        assertNull(strip.colorAnimator)
        assertEquals(before, mic().background)
        assertEquals(icon, mic().drawable)
        assertEquals(1f, mic().scaleX)
        assertNotEquals(application.getString(R.string.dictation_stop), mic().contentDescription)
    }

    @Test
    fun theDiscGrowsWithTheVoiceUpToTheBarsHeightAndComesBack() {
        latinIME.setDictating(true)
        latinIME.setDictationLevel(0f) // the range opens
        repeat(12) { latinIME.setDictationLevel(10f) }
        idle()
        val loud = mic().scaleX
        val size = ResourceUtils.getStripButtonSize(latinIME.resources)
        assertTrue("$loud", loud > 1.15f)
        assertTrue("$loud", size * loud <= ResourceUtils.getStripButtonSlot(latinIME.resources))
        latinIME.setDictationLevel(0f)
        idle()
        assertTrue(mic().scaleX < loud)
        latinIME.setDictating(false)
        assertEquals(1f, mic().scaleX)
    }

    @Test
    fun nothingMovesInABarThatIsHidden() {
        // Robolectric leaves the window's own visibility at gone, and View.setVisibility tells only a visible window's views
        // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/view/View.java#setFlags
        ReflectionHelpers.setField(ReflectionHelpers.getField<Any>(strip, "mAttachInfo"), "mWindowVisibility", View.VISIBLE)
        latinIME.setDictating(true)
        val animator = strip.colorAnimator!!
        strip.isVisible = false
        assertFalse(animator.isStarted)
        assertNull(strip.colorAnimator)
        assertEquals(primary(), discColor())
        strip.isVisible = true
        assertTrue(strip.colorAnimator!!.isStarted)
    }

    @Test
    fun nothingMovesInABarThatIsGone() {
        latinIME.setDictating(true)
        val animator = strip.colorAnimator!!
        activity.setContentView(FrameLayout(activity))
        idle()
        assertFalse(animator.isStarted)
        assertNull(strip.colorAnimator)
    }

    @Test
    fun withAnimationsOffTheDiscStandsStill() {
        animations(on = false)
        latinIME.setDictating(true)
        assertNull(strip.colorAnimator)
        assertEquals(primary(), discColor())
        latinIME.setDictationLevel(0f)
        repeat(5) { latinIME.setDictationLevel(10f) }
        idle()
        assertEquals(1f, mic().scaleX)
    }

    // --- 69: the clipboard keys stay

    @Test
    fun aMessageLeavesTheClipboardKeys() {
        dictate()
        recognizer().triggerOnError(SpeechRecognizer.ERROR_AUDIO)
        idle()
        assertNotNull(message())
        assertClipboardKeysShown()
        latinIME.removeExternalSuggestions()
        assertClipboardKeysShown()
    }

    @Test
    fun keysUpdatedWhileTheBarIsHiddenComeBackWithIt() {
        strip.visibility = View.GONE
        // the strip updates its keys when the incognito setting is written, 10 ms later
        strip.onSharedPreferenceChanged(latinIME.prefs(), Settings.PREF_ALWAYS_INCOGNITO_MODE)
        Thread.sleep(500)
        idle()
        strip.visibility = View.VISIBLE
        assertClipboardKeysShown()
    }

    // ---

    private fun startField() {
        val editorInfo = EditorInfo().apply { inputType = android.text.InputType.TYPE_CLASS_TEXT }
        latinIME.mHandler.onStartInput(editorInfo, false)
        latinIME.mHandler.onStartInputView(editorInfo, false)
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
    }

    private fun idle() = ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)

    private fun dictate() {
        latinIME.dictation.toggle()
        assertTrue("it does not listen", latinIME.dictation.listening)
        ShadowLooper.idleMainLooper()
    }

    private fun recognizer() = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

    private fun recordings(vararg configs: AudioRecordingConfiguration) {
        shadowOf(audioManager).setActiveRecordingConfigurations(configs.toList(), true)
        ShadowLooper.idleMainLooper()
    }

    private fun watchers() = ReflectionHelpers.getField<Set<*>>(shadowOf(audioManager), "audioRecordingCallbacks").size

    // Another app's recording as Android hands it over: no name nor uid, its session and whether it is given silence. The
    // shadow's own are never silenced, so AOSP's constructor for tests is called
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/media/java/android/media/AudioRecordingConfiguration.java#AudioRecordingConfiguration
    private fun recording(session: Int, silenced: Boolean = false): AudioRecordingConfiguration {
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        val source = MediaRecorder.AudioSource.VOICE_RECOGNITION
        val noEffects = emptyArray<AudioEffect.Descriptor>()
        return AudioRecordingConfiguration::class.java.declaredConstructors.first { it.parameterCount == 12 }
            .apply { isAccessible = true }
            .newInstance(-1, session, source, format, format, 0, "", 0, silenced, source, noEffects, noEffects) as AudioRecordingConfiguration
    }

    // The microphone's activity when the service has just started it: in a task apart, and once only when tapped twice
    // https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowInstrumentation.java#getNextStartedActivity
    private fun started(): Intent? {
        val intent = shadowOf(application).nextStartedActivity ?: return null
        assertEquals(DictationPermissionActivity::class.java.name, intent.component!!.className)
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(flags, intent.flags and flags)
        return intent
    }

    private fun popUp() = started()?.let { SensorUse.valueOf(it.getStringExtra(DictationPermissionActivity.EXTRA_SENSOR)!!) }

    private fun message() = strip.allViews.filterIsInstance<DictationErrorView>().firstOrNull()
        ?.allViews?.filterIsInstance<TextView>()?.map { it.text.toString() }?.toList()

    private fun mic() = strip.findViewById<ViewGroup>(R.id.suggestions_strip_wrapper).allViews
        .filterIsInstance<ImageButton>().first { it.tag == ToolbarKey.VOICE }

    private fun discColor() = ((mic().background as LayerDrawable).getDrawable(0) as GradientDrawable).color!!.defaultColor

    private fun primary() = dynamicLightColorScheme(strip.context).primary.toArgb()

    private fun assertClipboardKeysShown() = listOf(ToolbarKey.CLIPBOARD, ToolbarKey.CLEAR_CLIPBOARD).forEach {
        assertTrue("$it", strip.findViewById<ViewGroup>(R.id.pinned_keys).findViewWithTag<View>(it).isShown)
    }

    // ValueAnimator.areAnimatorsEnabled, Android's "Remove animations"
    private fun animations(on: Boolean) = ReflectionHelpers.callStaticMethod<Unit>(ShadowValueAnimator::class.java, "setDurationScale",
        ReflectionHelpers.ClassParameter.from(Float::class.javaPrimitiveType!!, if (on) 1f else 0f))
}
