// SPDX-License-Identifier: GPL-3.0-or-later
package helium314.keyboard.settings.dialogs

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.keyboard.touch.OffsetModel
import helium314.keyboard.keyboard.touch.OffsetStore
import helium314.keyboard.keyboard.touch.PatternSeed
import helium314.keyboard.keyboard.touch.TouchResolver
import helium314.keyboard.latin.R

/**
 * Keyboard: "Forget tap zones" (point 52), a confirmation in the app's glass dialog (ThreeButtonAlertDialog) as
 * DeleteLearnedWordsDialog, no checkbox: one dialog where AdaptKey's CalibrationActivity asks twice.
 * https://raw.githubusercontent.com/213YaZ786/Keyboard/main/app/src/main/java/helium314/keyboard/settings/dialogs/DeleteLearnedWordsDialog.kt#DeleteLearnedWordsDialog
 * not ported: DeleteLearnedWordsDialog's checkbox and its toast (point 52)
 */
@Composable
fun ForgetTapZonesDialog(onDismissRequest: () -> Unit) {
    val ctx = LocalContext.current
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { confirmResetFinal(ctx.applicationContext) },
        confirmButtonText = stringResource(R.string.forget),
        title = { Text(stringResource(R.string.forget_tap_zones)) },
        content = { Text(stringResource(R.string.forget_tap_zones_message)) }
    )
}

/**
 * The reset of CalibrationActivity's second confirmation: a fresh model restored from the pattern's seed over the live
 * keyboard's geometry (D-656, the extended seed geometry, the char keys as reference), saved; LatinIME's
 * offsetModelPrefsListener reloads the keyboard's model from the store.
 * https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/settings/CalibrationActivity.kt#confirmResetFinal
 */
internal fun confirmResetFinal(context: Context) {
    val pattern = OffsetStore.loadDetectedPattern(context)
    val model = OffsetModel()
    model.restore(PatternSeed.seed(pattern, TouchResolver.seedGeometry(), TouchResolver.charKeyGeometry()))
    OffsetStore.save(context, model)
}
