// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings

/**
 * Keyboard: what the bar shows when a dictation failed: one short line, in the key text colour, centred, given to the
 * bar like VoiceMissingView (SuggestionStripView.showMessage). The line is chosen by DictationController.onError, as
 * Kõnele's SpeechInputView.onError maps each SpeechRecognizer error to a message:
 * https://raw.githubusercontent.com/Kaljurand/K6nele/master/app/src/main/java/ee/ioc/phon/android/speak/view/SpeechInputView.java#onError
 * Layout: a horizontal LinearLayout holding the text, as VoiceMissingView.
 */
class DictationErrorView(context: Context, @StringRes message: Int) : LinearLayout(context) {

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        addView(TextView(context, null, R.attr.suggestionWordStyle).apply {
            setText(message)
            setTextColor(Settings.getValues().mColors.get(ColorType.KEY_TEXT))
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
    }
}
