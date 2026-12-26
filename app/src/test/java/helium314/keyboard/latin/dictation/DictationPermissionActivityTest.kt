// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.provider.Settings
import android.view.MotionEvent
import androidx.activity.ComponentDialog
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsMatcher
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * Point 70: the pop-ups about the microphone, the activity itself opened as LatinIME opens it. Written as Android's own
 * test of its activity (the scenario, isFinishing read in it) and androidx's of a dialog (dismissed by Back and outside):
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/packages/SystemUI/tests/src/com/android/systemui/sensorprivacy/SensorUseStartedActivityTest.kt#onBackPressed_doNothing
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/androidDeviceTest/kotlin/androidx/compose/ui/window/DialogTest.kt#dialogTest_isDismissed_whenSpecified_backDispatched
 * What a button opens is read from Robolectric's record of the activities started:
 * https://raw.githubusercontent.com/robolectric/robolectric/robolectric-4.18.1/shadows/framework/src/main/java/org/robolectric/shadows/ShadowInstrumentation.java#getNextStartedActivity
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class DictationPermissionActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var scenario: ActivityScenario<DictationPermissionActivity>
    private lateinit var activity: DictationPermissionActivity

    @Before
    fun setUp() {
        installLanguage(application)
        shadowOf(application).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    @After
    fun tearDown() {
        scenario.close()
        Recognizers.packagesChanged()
    }

    @Test
    fun eachPopUpSaysItsWords() {
        show(SensorUse.OFF)
        assertEquals(setOf("Microphone is off", "Turn it on to dictate.", "Turn on", "Cancel"), words())
        assertTrue(shadowOf(activity).showWhenLocked)
        scenario.close()
        show(SensorUse.CALL)
        assertEquals(setOf("Microphone in use", "Dictate when the call is over.", "OK"), words())
        scenario.close()
        show(SensorUse.REFUSED)
        assertEquals(setOf("Microphone not allowed", "Keyboard needs it to dictate.", "Allow", "Cancel"), words())
        scenario.close()
        show(SensorUse.LANGUAGE)
        assertEquals(setOf("Microphone not allowed", "Language needs it to dictate.", "Allow", "Cancel"), words())
        scenario.close()
        show(SensorUse.INSTALL)
        assertEquals(setOf("Language is not installed", "It turns your voice into text.", "Install", "Cancel"), words())
    }

    @Test
    fun turnOnOpensTheMicrophonesSwitch() {
        val page = ComponentName("com.android.settings", "com.android.settings.Settings\$PrivacyControlsActivity")
        shadowOf(application.packageManager).addActivityIfNotPresent(page)
        shadowOf(application.packageManager).addIntentFilterForActivity(page, IntentFilter("android.settings.PRIVACY_CONTROLS")
            .apply { addCategory(Intent.CATEGORY_DEFAULT) })
        show(SensorUse.OFF)
        assertEquals("android.settings.PRIVACY_CONTROLS", press("Turn on")!!.action)
    }

    @Test
    fun withoutThatPageThePrivacyPageOpens() {
        show(SensorUse.OFF)
        assertEquals(Settings.ACTION_PRIVACY_SETTINGS, press("Turn on")!!.action)
    }

    @Test
    fun duringACallOkOnlyCloses() {
        show(SensorUse.CALL)
        assertNull(press("OK"))
    }

    @Test
    fun allowOpensThePageOfTheAppThatIsRefused() {
        show(SensorUse.REFUSED)
        assertDetailsOf(application.packageName, press("Allow"))
        scenario.close()
        // Language's own package, whatever the intent says
        show(SensorUse.LANGUAGE) { putExtra(Intent.EXTRA_PACKAGE_NAME, "com.example.other") }
        assertDetailsOf(LANGUAGE, press("Allow"))
    }

    @Test
    fun installOpensStore() {
        installStore(application)
        show(SensorUse.INSTALL)
        assertEquals(STORE, press("Install")!!.component!!.packageName)
    }

    @Test
    fun cancelBackAndATapOutsideCloseAndOpenNothing() {
        mapOf<String, () -> Unit>(
            "Cancel" to { compose.onNodeWithText("Cancel").performClick() },
            "Back" to { compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() } },
            "outside" to { compose.runOnUiThread { tapOutside() } },
        ).forEach { (how, dismiss) ->
            show(SensorUse.OFF)
            assertFalse(activity.isFinishing)
            dismiss()
            compose.waitForIdle()
            assertTrue(how, activity.isFinishing)
            assertNull(shadowOf(application).nextStartedActivity)
            scenario.close()
        }
    }

    @Test
    fun aTurnOfTheScreenKeepsThePopUp() {
        show(SensorUse.LANGUAGE)
        val words = words()
        turn()
        assertEquals(words, words())
        assertDetailsOf(LANGUAGE, press("Allow"))
    }

    @Test
    fun aSecondTapChangesThePopUpInPlace() {
        show(SensorUse.OFF)
        newIntent(intentFor(SensorUse.CALL))
        assertEquals(setOf("Microphone in use", "Dictate when the call is over.", "OK"), words())
        newIntent(intentFor(null)) // the microphone only asked for: what shows stays
        assertEquals(setOf("Microphone in use", "Dictate when the call is over.", "OK"), words())
        assertNull(press("OK"))
    }

    // --- the permission

    @Test
    fun allowedAlreadyNothingIsAsked() {
        scenario = ActivityScenario.launch(intentFor(null))
        assertEquals(Lifecycle.State.DESTROYED, scenario.state)
    }

    @Test
    fun aFirstRefusalSaysNothing() {
        ask()
        refuse(shouldShowRationale = true)
        assertTrue(activity.isFinishing)
        assertEquals(emptySet<String>(), words())
    }

    @Test
    fun aRefusalForGoodShowsItsPopUpWhichATurnKeeps() {
        ask()
        refuse(shouldShowRationale = false)
        assertFalse(activity.isFinishing)
        val refused = setOf("Microphone not allowed", "Keyboard needs it to dictate.", "Allow", "Cancel")
        assertEquals(refused, words())
        turn()
        assertEquals(refused, words())
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertDetailsOf(application.packageName, press("Allow"))
    }

    @Test
    fun aTurnDuringTheQuestionDoesNotAskTwice() {
        ask()
        val request = shadowOf(activity).lastRequestedPermission
        turn()
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertFalse(activity.isFinishing)
        refuse(shouldShowRationale = false, requestCode = request.requestCode)
        assertTrue("Microphone not allowed" in words())
    }

    // ---

    private fun intentFor(sensor: SensorUse?) = Intent(application, DictationPermissionActivity::class.java)
        .apply { if (sensor != null) putExtra(DictationPermissionActivity.EXTRA_SENSOR, sensor.name) }

    private fun show(sensor: SensorUse?, more: Intent.() -> Unit = {}) {
        scenario = ActivityScenario.launch(intentFor(sensor).apply(more))
        current()
        shadowOf(application).clearNextStartedActivities()
    }

    private fun current() {
        scenario.onActivity { activity = it }
        compose.waitForIdle()
    }

    private fun turn() {
        scenario.recreate()
        current()
    }

    private fun newIntent(intent: Intent) {
        compose.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, intent) }
        compose.waitForIdle()
    }

    private fun ask() {
        shadowOf(application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        show(null)
        assertNotNull(shadowOf(activity).lastRequestedPermission)
        assertEquals(emptySet<String>(), words())
    }

    private fun refuse(shouldShowRationale: Boolean, requestCode: Int = shadowOf(activity).lastRequestedPermission.requestCode) {
        shadowOf(application.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO, shouldShowRationale)
        compose.runOnUiThread {
            activity.onRequestPermissionsResult(requestCode, arrayOf(Manifest.permission.RECORD_AUDIO), intArrayOf(PackageManager.PERMISSION_DENIED))
        }
        compose.waitForIdle()
    }

    /** Everything written on the screen, the activity's window and the pop-up's. */
    private fun words(): Set<String> {
        if (compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()) return emptySet()
        val written = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }
        return compose.onAllNodes(written, useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }.toSet()
    }

    /** The button tapped: the pop-up is gone, and what it opened, in Android's own task. */
    private fun press(button: String): Intent? {
        compose.onNodeWithText(button).performClick()
        compose.waitForIdle()
        assertTrue(activity.isFinishing)
        val opened = shadowOf(application).nextStartedActivity ?: return null
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, opened.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        return opened
    }

    private fun tapOutside() = listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
        val event = MotionEvent.obtain(0, 0, action, 1f, 1f, 0)
        ShadowDialog.getLatestDialog().dispatchTouchEvent(event)
        event.recycle()
    }

    private fun assertDetailsOf(packageName: String, intent: Intent?) {
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent!!.action)
        assertEquals(Uri.parse("package:$packageName"), intent.data)
    }
}

internal const val LANGUAGE = "com.yaz.language"
private const val STORE = "com.yaz.store"

/** Language as the phone has it: its recognition service, signed with the keyboard's key. */
internal fun installLanguage(application: Application) {
    installSigned(application, LANGUAGE)
    shadowOf(application.packageManager)
        .addServiceIfNotPresent(ComponentName(LANGUAGE, "$LANGUAGE.recognition.VoiceRecognitionService"))
}

/** Store as the phone has it: the page its icon opens, signed with the keyboard's key. */
internal fun installStore(application: Application) {
    installSigned(application, STORE)
    val page = ComponentName(STORE, "$STORE.MainActivity")
    shadowOf(application.packageManager).addActivityIfNotPresent(page)
    shadowOf(application.packageManager).addIntentFilterForActivity(page, IntentFilter(Intent.ACTION_MAIN)
        .apply { addCategory(Intent.CATEGORY_LAUNCHER); addCategory(Intent.CATEGORY_DEFAULT) })
}

private fun installSigned(application: Application, name: String) {
    val packageManager = shadowOf(application.packageManager)
    val key = arrayOf(Signature("3082"))
    packageManager.getInternalMutablePackageInfo(application.packageName).signatures = key
    packageManager.installPackage(PackageInfo().apply { packageName = name; signatures = key })
    assertEquals(PackageManager.SIGNATURE_MATCH, application.packageManager.checkSignatures(application.packageName, name))
    Recognizers.packagesChanged()
}
