// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.clipboard

import androidx.recyclerview.widget.RecyclerView
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.database.ClipboardDao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import androidx.test.ext.junit.runners.AndroidJUnit4

// Keyboard: the adapter has stable ids, so notifyDataSetChanged animates as moves; a clip's id is its own, a header's a fixed
// negative one, all unique (RecyclerView.Adapter#hasStableIds, #getItemId)
// https://developer.android.com/reference/androidx/recyclerview/widget/RecyclerView.Adapter#getItemId(int)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [ShadowInputMethodService::class, ShadowLooper::class, ShadowBinaryDictionaryUtils::class])
class ClipboardAdapterTest {
    @Test
    fun stableUniqueIds() {
        val latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        val dao = ClipboardDao.getInstance(latinIME)!!
        dao.clear()
        val now = System.currentTimeMillis()
        dao.addClip(now - 2, true, "pinned")
        dao.addClip(now - 1, false, "recent")
        val adapter = ClipboardAdapter(ClipboardLayoutParams(latinIME), object : OnKeyEventListener {
            override fun onKeyDown(clipId: Long) {}
            override fun onKeyUp(clipId: Long) {}
            // an empty listener, as the two above (OnKeyEventListener.onLongPress, FlorisBoard's popupItem set by the item's long press)
            // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#ClipItemView
            override fun onLongPress(clipId: Long) {}
        })
        adapter.clipboardHistoryManager = latinIME.clipboardHistoryManager
        assertTrue(adapter.hasStableIds())
        val ids = (0 until adapter.itemCount).map { adapter.getItemId(it) }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(RecyclerView.NO_ID !in ids)
        for (position in 0 until adapter.itemCount) {
            val index = adapter.dataIndex(position)
            if (index >= 0) assertEquals(dao.getAt(index).id, adapter.getItemId(position))
            else assertTrue(adapter.getItemId(position) < 0 || !adapter.ownLayout)
        }
        dao.clear()
    }
}
