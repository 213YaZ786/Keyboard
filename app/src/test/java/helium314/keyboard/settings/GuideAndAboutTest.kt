// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.common.Links
import helium314.keyboard.latin.ui.component.SetupTile
import helium314.keyboard.latin.ui.icon.AppIcons
import helium314.keyboard.settings.screens.createAboutSettings
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Point 42: Start does the first required step left, as FlorisBoard's current step
// https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/app/setup/SetupScreen.kt#steps
// Point 46: About's rows and links.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuideAndAboutTest {
    private fun tile(id: String, done: Boolean, required: Boolean, onClick: () -> Unit = {}) =
        SetupTile(id = id, name = id, title = id, icon = AppIcons.Keyboard, state = "", summary = "",
            done = done, required = required, onClick = onClick)

    @Test
    fun startDoesTheFirstRequiredTileLeft() {
        val ran = mutableListOf<String>()
        var closedAt: Offset? = null
        val tiles = listOf(
            tile("enable", done = true, required = true) { ran += "enable" },
            tile("select", done = false, required = true) { ran += "select" },
            tile("other", done = false, required = true) { ran += "other" },
            tile("leftHanded", done = true, required = false) { ran += "leftHanded" }
        )
        guideStart(tiles, Offset(3f, 4f)) { closedAt = it }
        assertEquals(listOf("select"), ran)
        assertNull(closedAt)
    }

    @Test
    fun startClosesWhenNoRequiredTileIsLeft() {
        val ran = mutableListOf<String>()
        var closedAt: Offset? = null
        val tiles = listOf(
            tile("enable", done = true, required = true) { ran += "enable" },
            tile("select", done = true, required = true) { ran += "select" },
            tile("leftHanded", done = true, required = false) { ran += "leftHanded" }
        )
        guideStart(tiles, Offset(3f, 4f)) { closedAt = it }
        assertTrue(ran.isEmpty())
        assertEquals(Offset(3f, 4f), closedAt)
    }

    @Test
    fun sourceLinksPointToOurRepository() {
        assertTrue(Links.SOURCE.startsWith("https://github.com/213YaZ786/Keyboard"))
        assertTrue(Links.SOURCE_LICENSE.startsWith("https://github.com/213YaZ786/Keyboard"))
    }

    @Test
    fun aboutHoldsNoHeliBoardRows() {
        val keys = createAboutSettings(ApplicationProvider.getApplicationContext<Context>()).map { it.key }
        for (gone in listOf("github_wiki", "community_links", "hidden_features", "app"))
            assertFalse(gone in keys, gone)
        assertTrue("github" in keys)
    }
}
