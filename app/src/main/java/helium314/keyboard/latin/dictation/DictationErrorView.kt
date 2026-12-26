// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.dictation

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.dpToPx

/**
 * Keyboard: what the bar shows when a dictation failed: one short line, in the key text colour, centred, given to the
 * bar by SuggestionStripView.showMessage. The line is chosen by DictationController.onError, as Kõnele's
 * SpeechInputView.onError maps each SpeechRecognizer error to a message:
 * https://raw.githubusercontent.com/Kaljurand/K6nele/master/app/src/main/java/ee/ioc/phon/android/speak/view/SpeechInputView.java#onError
 * Layout: a horizontal LinearLayout holding the text.
 */
class DictationErrorView(context: Context, @StringRes message: Int) : LinearLayout(context) {

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        addView(TextView(context).apply {
            setText(message)
            setTextColor(Settings.getValues().mColors.get(ColorType.KEY_TEXT))
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            // the room is the bar's, whose height does not follow the font size: with a large font the text takes the
            // largest size that fits, TextView's own auto size, from its size at 100 % to its size now
            // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/widget/TextView.java#setAutoSizeTextTypeUniformWithConfiguration
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            val autoSizeMinTextSize = 14.dpToPx(resources)
            val autoSizeMaxTextSize = textSize.toInt()
            if (autoSizeMaxTextSize > autoSizeMinTextSize)
                setAutoSizeTextTypeUniformWithConfiguration(autoSizeMinTextSize, autoSizeMaxTextSize, 1, TypedValue.COMPLEX_UNIT_PX)
        })
    }
}
