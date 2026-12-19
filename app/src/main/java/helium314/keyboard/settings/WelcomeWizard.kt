// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.core.content.edit
import helium314.keyboard.latin.SystemBroadcastReceiver
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings as KeyboardSettings
import helium314.keyboard.latin.ui.component.LoadingMark
import helium314.keyboard.latin.ui.component.PageGutter
import helium314.keyboard.latin.ui.component.SetupTile
import helium314.keyboard.latin.ui.component.SetupTileGrid
import helium314.keyboard.latin.ui.component.StartCookie
import helium314.keyboard.latin.ui.component.getCurrentAuto
import helium314.keyboard.latin.ui.component.requiredDone
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.glass.glassGround
import helium314.keyboard.latin.ui.icon.AppIcons
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.previewDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Keyboard: the setup guide as Modules' SetupTiles, after Language's WelcomeScreen, which is itself after FlorisBoard's
// SetupScreen (Apache-2.0): each step read from the system, not remembered. Only the two choices Android asks of any
// keyboard, both required; everything else takes the best default (languages are the system's) and is asked nowhere.
// The three functions below are ported under our names: rememberSetupTiles is rememberKeyboardSetupTiles, WelcomeScreen
// and SetupScreen are WelcomeWizard.
// not ported: rememberSetupTiles (as such: ported as rememberKeyboardSetupTiles, with three tiles)
// not ported: WelcomeScreen (as such: ported as WelcomeWizard)
// not ported: SetupScreen (as such: ported as WelcomeWizard, the rest in its comment)

/**
 * The two choices, as tiles: each is read from the system every half second while the screen is in front, and turns
 * done by itself (FlorisBoard's observeIsFlorisboardEnabled and observeIsFlorisboardSelected, which SetupScreen reads
 * as isFlorisBoardEnabled and isFlorisBoardSelected to set the current step). The actions are those of SetupScreen's
 * EnableIme (showImeEnablerActivity: the input method settings) and SelectIme (showImePicker).
 * Ported from rememberSetupTiles of
 * https://github.com/213YaZ786/Language/blob/main/app/src/main/java/com/yaz/language/feature/welcome/WelcomeScreen.kt#rememberSetupTiles
 * not ported: the microphone, engine, voice input, voice keyboard, languages and updates tiles (Language's own choices;
 * the user's rule, 2026-11-06: a tile only where the user must make an important choice), LifecycleResumeEffect and
 * checks (the polling below runs only while STARTED instead).
 */
@Composable
fun rememberKeyboardSetupTiles(): List<SetupTile> {
    val context = LocalContext.current
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    var enabled by remember { mutableStateOf(UncachedInputMethodManagerUtils.isThisImeEnabled(context, imm)) }
    var selected by remember { mutableStateOf(UncachedInputMethodManagerUtils.isThisImeCurrent(context, imm)) }
    val prefs = context.prefs()
    var leftHanded by remember { mutableStateOf(prefs.getBoolean(KeyboardSettings.PREF_LEFT_HANDED, Defaults.PREF_LEFT_HANDED)) }
    // only while the screen is in front: nothing runs when the user is away in Android's settings
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                enabled = withContext(Dispatchers.IO) { UncachedInputMethodManagerUtils.isThisImeEnabled(context, imm) }
                selected = withContext(Dispatchers.IO) { UncachedInputMethodManagerUtils.isThisImeCurrent(context, imm) }
                leftHanded = prefs.getBoolean(KeyboardSettings.PREF_LEFT_HANDED, Defaults.PREF_LEFT_HANDED)
                delay(500)
            }
        }
    }

    return listOf(
        SetupTile(
            id = "enable", name = "Turn on", title = "Turn on", icon = AppIcons.Keyboard,
            state = if (enabled) "On" else "Off",
            summary = "Android's keyboard list",
            done = enabled, required = true,
            onClick = {
                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT))
            }
        ),
        SetupTile(
            id = "select", name = "Use Keyboard", title = "Use Keyboard", icon = AppIcons.CheckCircle,
            state = if (selected) "Chosen" else "Not chosen",
            summary = "The keyboard you type with",
            done = selected, required = true,
            onClick = { imm.showInputMethodPicker() }
        ),
        // The one-handed side as one more step of the list, shown with the others: Settings' Left-handed tile writes
        // the same preference (MainSettingsScreen's left_handed), never waited for.
        // A preference, never a step left: done either way, its state line On or Off, as Frontr's Save media and
        // Refresh at launch tiles (done = true, required = false).
        // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/WelcomeScreen.kt#rememberSetupTiles
        // not ported: SetupScreen's own steps, layout and step order (the tiles are the three here), OneHandedMode.OFF
        // (the setting has two sides)
        SetupTile(
            id = "leftHanded", name = "Left-handed", title = "Left-handed", icon = AppIcons.FrontHand,
            state = if (leftHanded) "On" else "Off",
            summary = "Buttons on the left",
            done = true, required = false,
            onClick = {
                leftHanded = !leftHanded
                prefs.edit { putBoolean(KeyboardSettings.PREF_LEFT_HANDED, leftHanded) }
            }
        )
    )
}

/**
 * The guide: the tiles, then Start (Done when [reopened] from Settings), which waits for the required ones; both end
 * in [close]. The Surface takes every touch, so the settings behind it stay out of reach; its ground is the app's.
 * Ported from WelcomeScreen of
 * https://github.com/213YaZ786/Language/blob/main/app/src/main/java/com/yaz/language/feature/welcome/WelcomeScreen.kt#WelcomeScreen
 * not ported: onLanguages (no Languages tile).
 * Beside SetupScreen of
 * https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/app/setup/SetupScreen.kt#SetupScreen
 * not ported: awaitTransition (the flow that returns to the app once enabled: the tiles turn done by themselves),
 * SetupLinks (FlorisBoard's privacy policy and source code links: none in Keyboard's guide), hasRestoredBackup, the
 * Welcome, NotificationPermission and FinishUp steps.
 */
@Composable
fun WelcomeWizard(reopened: Boolean, close: (Offset) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val steps = rememberKeyboardSetupTiles()
    // both required tiles done = enabled and selected: the launcher icon goes (SystemBroadcastReceiver.hideAppIconOnceSetUp),
    // unless the user turned "Show app icon" on themselves
    val ready = steps.requiredDone()
    LaunchedEffect(ready) {
        if (ready) SystemBroadcastReceiver.hideAppIconOnceSetUp(ctx)
    }

    // The kit's tiles open no pane of text: a long press does what the tap does.
    WelcomeFrame(modifier) { WelcomeContent(steps, reopened) { origin -> guideStart(steps, origin, close) } }
}

/**
 * The frame WelcomeWizard draws the guide in, taken out of its body so the guide's pictures draw through the same
 * frame: the app's ground, its content colour and the side insets. SetupScreen of FlorisBoard likewise wraps its steps
 * in one Scaffold frame:
 * https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/app/setup/SetupScreen.kt#SetupScreen
 */
@Composable
internal fun WelcomeFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxSize().glassGround(LocalGlass.current, MaterialTheme.colorScheme.background),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            content()
        }
    }
}

/**
 * What the guide draws from the tiles it is given: the mark, one line, the tiles, the round Start (Done when
 * [reopened] from Settings); no title, no "N left", no "Still needed".
 * Ported from WelcomeContent of
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/WelcomeScreen.kt#WelcomeContent
 * The mark is Keyboard's LoadingMark, the keycap pressed and let go (running; the user, 2026-11-07).
 * not ported: onExplain (a tile's long press does its tap)
 */
@Composable
internal fun WelcomeContent(tiles: List<SetupTile>, reopened: Boolean, onStart: (Offset) -> Unit) {
    val steps = tiles
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .widthIn(max = 720.dp).fillMaxWidth().heightIn(min = screen)
                    .windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp)
            ) {
                LoadingMark(size = 160.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Type, swipe and dictate",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = PageGutter)
                )
                Spacer(Modifier.height(24.dp))
                SetupTileGrid(steps)
                Spacer(Modifier.height(40.dp))
                StartCookie(description = if (reopened) "Done" else "Start", onClick = onStart)
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

/**
 * Start's tap, as SetupScreen's steps: while a step is not done, its button does the current one (setCurrentAuto
 * picks the first step not done, StepButton runs it: EnableIme, then SelectIme); FinishUp, once none is left, closes
 * the guide from the Start button's centre.
 * https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/app/setup/SetupScreen.kt#steps
 * not ported: content (in app/src/main/java/helium314/keyboard/settings/WelcomeWizard.kt#WelcomeContent)
 * not ported: footer (point 42)
 * not ported: PreferenceUiScope (platform: Floris preference model absent)
 * not ported: SetupScreen (in app/src/main/java/helium314/keyboard/settings/WelcomeWizard.kt#WelcomeWizard)
 */
internal fun guideStart(steps: List<SetupTile>, origin: Offset, finishUp: (Offset) -> Unit) {
    val stepState = steps.getCurrentAuto()
    if (stepState != null && !steps.requiredDone()) stepState.onClick() else finishUp(origin)
}

@Preview
@Composable
private fun Preview() {
    Theme(previewDark) {
        Surface {
            WelcomeWizard(reopened = false, close = {})
        }
    }
}
