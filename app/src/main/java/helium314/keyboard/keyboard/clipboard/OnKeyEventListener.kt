// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

interface OnKeyEventListener {

    fun onKeyDown(clipId: Long)

    fun onKeyUp(clipId: Long)

    /** A long press on a clip: its menu opens (ClipPopup), as FlorisBoard's popupItem is set by the item's long press
     *  https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#ClipItemView */
    fun onLongPress(clipId: Long)

}