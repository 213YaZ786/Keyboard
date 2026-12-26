// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.component.BoldButton
import helium314.keyboard.latin.ui.component.LocalLeftHanded
import helium314.keyboard.latin.ui.component.ZoneAlertDialog
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.prefs

/**
 * The small transparent activity that asks for the microphone: an input method cannot show the permission dialog,
 * an activity of the app can. The user then taps the mic again (DictationController).
 * Same as Transcribro, which asks RECORD_AUDIO from its recognition screen
 * https://github.com/soupslurpr/Transcribro/blob/main/app/src/main/kotlin/dev/soupslurpr/transcribro/ui/action_recognize_speech/ActionRecognizeSpeechScreen.kt
 * with the RequestPermission contract of Android's guide ("Allow the system to manage the permission request code")
 * https://developer.android.com/training/permissions/requesting#allow-system-manage-request-code
 * and, once the user has refused for good (the dialog no longer comes), shows the pop-up that leads to the app's page in
 * Android's settings (SensorUse.REFUSED), as the guide's "explain why" flow
 * ends: https://developer.android.com/training/permissions/requesting#handle-denial
 *
 * It shows every pop-up about the microphone the same way, the one [EXTRA_SENSOR] names: Android's own when an app
 * records with the microphone off, an activity over that app whose dialog has an icon, a title, one text and two buttons
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/packages/SystemUI/src/com/android/systemui/sensorprivacy/SensorUseStartedActivity.kt#onCreate
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/packages/SystemUI/src/com/android/systemui/sensorprivacy/SensorUseStartedActivity.kt#onClick
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/packages/SystemUI/src/com/android/systemui/sensorprivacy/SensorUseStartedActivity.kt#onDismiss
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/packages/SystemUI/src/com/android/systemui/sensorprivacy/SensorUseStartedActivity.kt#onNewIntent
 * Android's closes by itself once the sensor is on and turns it on itself: the sensors' switches are read and set by the
 * system alone (OBSERVE_SENSOR_PRIVACY, MANAGE_SENSOR_PRIVACY), so the button opens the page that holds them.
 */
class DictationPermissionActivity : ComponentActivity() {

    /** The pop-up shown; null while Android's own question is. */
    private var sensor by mutableStateOf<SensorUse?>(null)

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // refused and the system will not ask again: only Android's settings can allow it
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) sensor = SensorUse.REFUSED
        else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensor = sensorOf(savedInstanceState?.getString(EXTRA_SENSOR) ?: intent.getStringExtra(EXTRA_SENSOR))
        if (sensor == null) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                finish()
                return
            }
            if (savedInstanceState == null) ask.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            setShowWhenLocked(true) // over the lock screen too, where a notification is answered
        }
        // Left-handed (the kit's LocalLeftHanded) at the root, as the Translate panel's
        val leftHanded = prefs().getBoolean(Settings.PREF_LEFT_HANDED, Defaults.PREF_LEFT_HANDED)
        setContent {
            CompositionLocalProvider(LocalLeftHanded provides leftHanded) {
                Theme { sensor?.let { SensorUseDialog(it, clickListener = ::onClick, dismissListener = ::onDismiss) } }
            }
        }
    }

    // The pop-up shown comes back after a turn of the screen, the refusal's too, which no intent names
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_SENSOR, sensor?.name)
    }

    /** The button that acts: Android's page for it, or Store, then the pop-up is gone. */
    private fun onClick() {
        val page = when (sensor) {
            SensorUse.OFF -> {
                // the page of the microphone's switch, Settings.ACTION_PRIVACY_CONTROLS, is hidden in the SDK and may be missing
                val controls = Intent("android.settings.PRIVACY_CONTROLS")
                if (controls.resolveActivity(packageManager) != null) controls
                else Intent(android.provider.Settings.ACTION_PRIVACY_SETTINGS)
            }
            SensorUse.REFUSED -> appDetailsIntent(packageName)
            SensorUse.LANGUAGE -> Recognizers.voice(this)?.let { appDetailsIntent(it.packageName) }
            SensorUse.INSTALL -> Recognizers.storeIntent(this)
            SensorUse.CALL, null -> null
        }
        if (page != null) startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    // Cancel, Back or a tap outside. A turn of the screen does not come here, as Compose dismisses only for the user.
    private fun onDismiss() = finish()

    // A second tap on the mic: Android's activity is made again on the new intent, here the pop-up is state and changes in
    // place. One that only asks for the microphone leaves what shows: the question is there already, or its refusal.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sensorOf(intent.getStringExtra(EXTRA_SENSOR))?.let { sensor = it }
    }

    private fun sensorOf(name: String?) = SensorUse.entries.find { it.name == name }

    // The page of an app in Android's settings, where its permissions are given
    // https://raw.githubusercontent.com/GrapheneOS/AppStore/main/app/src/main/java/app/grapheneos/apps/util/PackageManagerUtils.kt#appDetailsIntent
    private fun appDetailsIntent(pkgName: String) =
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkgName, null))

    companion object {
        /** The [SensorUse] to show, by its name; without it the microphone is asked for. */
        const val EXTRA_SENSOR = "sensor"
    }
}

/** What the microphone's pop-up is about: Android's own knows a sensor that is off, the keyboard four cases more. */
enum class SensorUse { OFF, CALL, REFUSED, LANGUAGE, INSTALL }

/**
 * One pop-up, Android's SensorUseDialog in the slots of Material's dialog, which the kit draws, with the buttons of
 * ThreeButtonAlertDialog: OK alone when there is nothing to open. Android's cannot be cancelled by a tap outside; ours
 * closes, as every dialog of the app.
 * What lies behind is another app, which the kit does not blur (BlurBehind blurs the activity's own window): the pane is
 * opaque, as the kit's where nothing blurs (Modifier.dialogGlass).
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/packages/SystemUI/src/com/android/systemui/sensorprivacy/SensorUseDialog.kt#SensorUseDialog
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AlertDialog.kt#AlertDialog
 */
@Composable
internal fun SensorUseDialog(sensor: SensorUse, clickListener: () -> Unit, dismissListener: () -> Unit) {
    val icon = if (sensor == SensorUse.INSTALL) R.drawable.sym_keyboard_voice_rounded else R.drawable.sym_keyboard_voice_off_rounded
    val title = when (sensor) {
        SensorUse.OFF -> R.string.sensor_privacy_start_use_mic_dialog_title
        SensorUse.CALL -> R.string.dictation_microphone_call
        SensorUse.REFUSED, SensorUse.LANGUAGE -> R.string.dictation_microphone_refused
        SensorUse.INSTALL -> R.string.dictation_language_missing
    }
    val text = when (sensor) {
        SensorUse.OFF -> R.string.sensor_privacy_start_use_mic_dialog_content
        SensorUse.CALL -> R.string.dictation_microphone_call_message
        SensorUse.REFUSED -> R.string.dictation_microphone_refused_message
        SensorUse.LANGUAGE -> R.string.dictation_microphone_language_message
        SensorUse.INSTALL -> R.string.dictation_language_missing_message
    }
    val button = when (sensor) {
        SensorUse.OFF -> R.string.sensor_privacy_start_use_dialog_turn_on_button
        SensorUse.CALL -> android.R.string.ok
        SensorUse.REFUSED, SensorUse.LANGUAGE -> R.string.dictation_microphone_allow
        SensorUse.INSTALL -> R.string.dictation_language_install
    }
    ZoneAlertDialog(
        onDismissRequest = dismissListener,
        modifier = Modifier.background(AlertDialogDefaults.containerColor, AlertDialogDefaults.shape),
        icon = { Icon(painterResource(icon), contentDescription = null) },
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { BoldButton(onClick = clickListener, filled = true) { Text(stringResource(button)) } },
        dismissButton = if (sensor == SensorUse.CALL) null else {
            { BoldButton(onClick = dismissListener) { Text(stringResource(android.R.string.cancel)) } }
        },
    )
}
