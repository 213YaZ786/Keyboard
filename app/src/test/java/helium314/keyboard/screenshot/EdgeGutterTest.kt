// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.settings.SettingsSubtype
import helium314.keyboard.latin.ui.component.PageGutter
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.screens.AdvancedSettingsScreen
import helium314.keyboard.settings.screens.AppearanceScreen
import helium314.keyboard.settings.screens.ColorsScreen
import helium314.keyboard.settings.screens.DictionaryScreen
import helium314.keyboard.settings.screens.LanguageScreen
import helium314.keyboard.settings.screens.MainSettingsScreen
import helium314.keyboard.settings.screens.MoreSettingsScreen
import helium314.keyboard.settings.screens.NeverLearnScreen
import helium314.keyboard.settings.screens.PersonalDictionaryScreen
import helium314.keyboard.latin.personalization.Learned
import helium314.keyboard.latin.personalization.LearnedWord
import helium314.keyboard.latin.personalization.LearnedWords
import helium314.keyboard.latin.personalization.Phrase
import helium314.keyboard.settings.screens.SubtypeScreen
import helium314.keyboard.settings.screens.TextCorrectionScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Nothing tappable nearer to the window's edge than the kit's PageGutter (16 dp), on every page of the list, at phone
 * and tablet width: every node with a click action has its bounds read in the root and compared to the gutter. The
 * bounds are read as Compose's test library reads them:
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/BoundsAssertions.kt#getBoundsInRoot
 * Every offender is collected and the test fails once with the whole list.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class EdgeGutterTest : ScreenshotBase() {

    @Before
    fun state() {
        initPreview(compose.activity)
        AudioAndHapticFeedbackManager.init(compose.activity)
    }

    // Offenders of the kit's files (latin/ui/component), kept out of the list so the test still guards the rest:
    // "page|device|label" prefixes, each with the kit file that owns it. Empty while no offender is named.
    private val kitAllowlist = emptyList<String>()

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/dictionary/ExpandableBinaryDictionary.java#getWordPropertiesForSyncing
    private val learnedWords = object : LearnedWords {
        override suspend fun getLearned() = Result.success(Learned(listOf(LearnedWord("azul", 1760270400)), emptyList()))
        override suspend fun removeWord(word: String) = Result.success(true)
        override suspend fun removePhrase(phrase: Phrase) = Result.success(true)
    }

    private val pages: List<Pair<String, @Composable () -> Unit>> = listOf(
        "MainSettingsScreen" to { MainSettingsScreen({}, {}, {}, {}, {}) },
        "MoreSettingsScreen" to { MoreSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}) },
        "AppearanceScreen" to { AppearanceScreen {} },
        "TextCorrectionScreen" to { TextCorrectionScreen {} },
        "AdvancedScreen" to { AdvancedSettingsScreen {} },
        "PersonalDictionaryScreen" to { PersonalDictionaryScreen(onClickBack = {}, locale = null) },
        "Learned words" to { PersonalDictionaryScreen(onClickBack = {}, locale = Locale.ENGLISH, learnedWords = learnedWords) },
        "NeverLearnScreen" to { NeverLearnScreen({}) { listOf(Triple("org.example.mail", "Mail", null)) } },
        "LanguageScreen" to { LanguageScreen {} },
        "SubtypeScreen" to { SubtypeScreen(initialSubtype = SettingsSubtype(Locale.ENGLISH, ""), onClickBack = {}) },
        "ColorsScreen" to { ColorsScreen(isNight = false, theme = "Mine") {} },
        "DictionaryScreen" to { DictionaryScreen {} },
    )

    private val devices = listOf("phone 411 dp" to "w411dp-h914dp-420dpi", "tablet 1280 dp" to "w1280dp-h800dp-320dpi")

    @Test
    fun nothingTappableNearerToTheEdgeThanTheGutter() {
        val offenders = mutableListOf<String>()
        val saved = RuntimeEnvironment.getQualifiers()
        try {
            devices.forEach { (device, qualifiers) ->
                pages.forEach { (page, body) ->
                    RuntimeEnvironment.setQualifiers(qualifiers)
                    draw(plain = false, dark = false, held = false, body = body)
                    val rootWidth = compose.onRoot().getBoundsInRoot().right
                    val clickable = compose.onAllNodes(hasClickAction(), useUnmergedTree = false)
                    val count = clickable.fetchSemanticsNodes().size
                    for (i in 0 until count) {
                        val node = clickable[i]
                        // getBoundsInRoot clips a row scrolled out of view to nothing: the layout bounds, same file
                        val bounds = node.getUnclippedBoundsInRoot()
                        if (bounds.left >= PageGutter - 0.5.dp && bounds.right <= rootWidth - PageGutter + 0.5.dp) continue
                        val config = node.fetchSemanticsNode().config
                        val label = config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                            ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                            ?: "(no text)"
                        val line = "$page|$device|$label"
                        if (kitAllowlist.none { line.startsWith(it) }) offenders += "$line: left ${bounds.left}, right ${bounds.right} of $rootWidth"
                    }
                }
            }
        } finally {
            RuntimeEnvironment.setQualifiers(saved)
        }
        if (offenders.isNotEmpty()) throw AssertionError("Tappable nearer to the edge than $PageGutter:\n" + offenders.joinToString("\n"))
    }
}
