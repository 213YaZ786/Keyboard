// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.core.update.Updates
import helium314.keyboard.latin.gesture.FreeGlide
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.component.SettingsActionTile
import helium314.keyboard.latin.ui.component.SettingsFoldedSections
import helium314.keyboard.latin.ui.component.SettingsHeaderSpacer
import helium314.keyboard.latin.ui.component.SettingsListDetail
import helium314.keyboard.latin.ui.component.SettingsSection
import helium314.keyboard.latin.ui.component.SettingsSwitchTile
import helium314.keyboard.latin.ui.component.SettingsTile
import helium314.keyboard.latin.ui.component.SettingsTileGrid
import helium314.keyboard.latin.ui.icon.AppIcons
import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.defaultPinnedToolbarPref
import helium314.keyboard.latin.utils.defaultToolbarPref
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.LocalFloatingPadding
import helium314.keyboard.settings.LocalPageScroll
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.preferences.setVoiceKey

// Keyboard: one page of tiles instead of HeliBoard's ten screens, inside the page's own search shell (back, title,
// search over every setting): each setting a tile (an icon, a short name and under it its state, as Android's Quick
// Settings tile, drawn by the kit's SettingsTiles.kt), in four sections as Dialer's Settings lays them out, folded on
// a phone, list and detail from 600 dp. Ported from SettingsScreen (sectionId, openId, compactScroll, detailScroll,
// the folded and the list and detail layouts) of
// https://github.com/213YaZ786/Dialer/blob/main/app/src/main/java/com/yaz/dialer/feature/settings/SettingsScreen.kt#SettingsScreen
// The settings, their keys and defaults, and what each switch does when changed come from HeliBoard's page and its
// SwitchPreference (the prefs read when drawn and written when switched, the row's own callback after):
// https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/settings/screens/MainSettingsScreen.kt#MainSettingsScreen
// https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/settings/preferences/SwitchPreference.kt#SwitchPreference
// Everything else HeliBoard has stays one tap away under More settings (MoreSettingsScreen). Its render is the draft
// DraftSettingsTiles of SettingsScreenshotTest.
// not ported: SwitchPreference (in app/src/main/java/helium314/keyboard/settings/screens/MainSettingsScreen.kt#MainSettingsScreen)
// not ported: SettingsScreen (in app/src/main/java/helium314/keyboard/settings/screens/MainSettingsScreen.kt#MainSettingsScreen)
@Composable
fun MainSettingsScreen(
    onClickLanguage: () -> Unit,
    onClickTextReplacement: () -> Unit,
    onClickAppearance: () -> Unit,
    onClickAdvanced: () -> Unit,
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    // A tile reads its pref when drawn: SettingsActivity's counter and our own say a pref changed, as SwitchPreference
    val changed = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    var edits by remember { mutableIntStateOf(0) }
    val redrawn = (changed?.value ?: 0) + edits

    val sections = listOf(
        SettingsSection("keyboard", stringResource(R.string.section_keyboard), AppIcons.Keyboard),
        SettingsSection("typing", stringResource(R.string.section_typing), AppIcons.Spellcheck),
        SettingsSection("voice", stringResource(R.string.section_voice), AppIcons.Mic),
        SettingsSection("more", stringResource(R.string.section_more), AppIcons.Tune)
    )
    // the current style's name as AppearanceScreen names its styles
    val styleName = prefs.getString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE)!!
        .getStringResourceOrName("style_name_", ctx)
    val dictationOn = ToolbarKey.VOICE in getEnabledToolbarKeys(prefs) || ToolbarKey.VOICE in getPinnedToolbarKeys(prefs)
    val tiles = mapOf(
        "keyboard" to listOf<SettingsTile>(
            SettingsActionTile("languages", stringResource(R.string.tile_languages), stringResource(R.string.language_and_layouts_title), AppIcons.Language,
                value = SubtypeSettings.getEnabledSubtypes(true).firstOrNull()?.displayName() ?: "",
                summary = stringResource(R.string.tile_languages_summary), onClick = onClickLanguage),
            SettingsActionTile("replacement", stringResource(R.string.tile_replacement), stringResource(R.string.main_text_replacement), AppIcons.FindReplace,
                value = "", summary = stringResource(R.string.tile_replacement_summary), onClick = onClickTextReplacement),
            SettingsActionTile("appearance", stringResource(R.string.tile_appearance), stringResource(R.string.settings_screen_appearance), AppIcons.Palette,
                value = styleName, summary = stringResource(R.string.tile_appearance_summary), onClick = onClickAppearance),
            SettingsSwitchTile("left_handed", stringResource(R.string.tile_left_handed), stringResource(R.string.tile_left_handed), AppIcons.FrontHand,
                summary = stringResource(R.string.tile_left_handed_summary),
                checked = prefs.getBoolean(Settings.PREF_LEFT_HANDED, Defaults.PREF_LEFT_HANDED),
                onChange = { prefs.edit { putBoolean(Settings.PREF_LEFT_HANDED, it) }; edits++ }),
            // point 54: the ripple on a pressed key, off by default; the keyboard rebuilt as the predictions tile does
            SettingsSwitchTile("sparkle", stringResource(R.string.tile_sparkle), stringResource(R.string.main_sparkle), AppIcons.AutoAwesome,
                summary = stringResource(R.string.tile_sparkle_summary),
                checked = prefs.getBoolean(Settings.PREF_KEY_SPARKLE, Defaults.PREF_KEY_SPARKLE),
                onChange = {
                    prefs.edit { putBoolean(Settings.PREF_KEY_SPARKLE, it) }; edits++
                    KeyboardSwitcher.getInstance().setThemeNeedsReload()
                })
        ),
        "typing" to listOfNotNull(
            SettingsSwitchTile("auto_cap", stringResource(R.string.tile_capitals), stringResource(R.string.auto_cap), AppIcons.MatchCase,
                summary = stringResource(R.string.tile_capitals_summary),
                checked = prefs.getBoolean(Settings.PREF_AUTO_CAP, Defaults.PREF_AUTO_CAP),
                onChange = { prefs.edit { putBoolean(Settings.PREF_AUTO_CAP, it) }; edits++ }),
            SettingsSwitchTile("autocorrect", stringResource(R.string.tile_autocorrect), stringResource(R.string.autocorrect), AppIcons.Spellcheck,
                summary = stringResource(R.string.tile_autocorrect_summary),
                checked = prefs.getBoolean(Settings.PREF_AUTO_CORRECTION, Defaults.PREF_AUTO_CORRECTION),
                onChange = { prefs.edit { putBoolean(Settings.PREF_AUTO_CORRECTION, it) }; edits++ }),
            SettingsSwitchTile("spell_check", stringResource(R.string.tile_spell_check), stringResource(R.string.main_spell_check), AppIcons.FactCheck,
                summary = stringResource(R.string.tile_spell_check_summary),
                checked = prefs.getBoolean(Settings.PREF_SPELLCHECK_SUGGEST, Defaults.PREF_SPELLCHECK_SUGGEST),
                onChange = { prefs.edit { putBoolean(Settings.PREF_SPELLCHECK_SUGGEST, it) }; edits++ }),
            SettingsSwitchTile("predictions", stringResource(R.string.tile_next_word), stringResource(R.string.main_predictions), AppIcons.Lightbulb,
                summary = stringResource(R.string.tile_next_word_summary),
                checked = prefs.getBoolean(Settings.PREF_BIGRAM_PREDICTIONS, Defaults.PREF_BIGRAM_PREDICTIONS),
                onChange = {
                    prefs.edit { putBoolean(Settings.PREF_BIGRAM_PREDICTIONS, it) }; edits++
                    KeyboardSwitcher.getInstance().setThemeNeedsReload()
                }),
            SettingsSwitchTile("smart_punctuation", stringResource(R.string.tile_punctuation), stringResource(R.string.main_smart_punctuation), AppIcons.SpaceBar,
                summary = stringResource(R.string.tile_punctuation_summary),
                checked = prefs.getBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, Defaults.PREF_AUTOSPACE_AFTER_PUNCTUATION),
                onChange = { prefs.edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, it) }; edits++ }),
            SettingsSwitchTile("period_shortcut", stringResource(R.string.tile_double_space), stringResource(R.string.main_period_shortcut), AppIcons.KeyboardDoubleArrowRight,
                summary = stringResource(R.string.tile_double_space_summary),
                checked = prefs.getBoolean(Settings.PREF_KEY_USE_DOUBLE_SPACE_PERIOD, Defaults.PREF_KEY_USE_DOUBLE_SPACE_PERIOD),
                onChange = { prefs.edit { putBoolean(Settings.PREF_KEY_USE_DOUBLE_SPACE_PERIOD, it) }; edits++ }),
            // free glide typing (latin/gesture) works without Google's library
            if (FreeGlide.AVAILABLE)
                SettingsSwitchTile("glide", stringResource(R.string.tile_glide), stringResource(R.string.main_glide_typing), AppIcons.Gesture,
                    summary = stringResource(R.string.tile_glide_summary),
                    checked = prefs.getBoolean(Settings.PREF_GESTURE_INPUT, Defaults.PREF_GESTURE_INPUT),
                    onChange = { prefs.edit { putBoolean(Settings.PREF_GESTURE_INPUT, it) }; edits++ })
            else null,
            // point 52: the keys' learning of where the user taps, AdaptKey's d474_touch_learning
            SettingsSwitchTile("touch_learning", stringResource(R.string.tile_tap_zones), stringResource(R.string.tile_tap_zones), AppIcons.TouchApp,
                summary = stringResource(R.string.tile_tap_zones_summary),
                checked = prefs.getBoolean(Settings.PREF_TOUCH_LEARNING, Defaults.PREF_TOUCH_LEARNING),
                onChange = { prefs.edit { putBoolean(Settings.PREF_TOUCH_LEARNING, it) }; edits++ }),
            SettingsSwitchTile("key_preview", stringResource(R.string.tile_key_preview), stringResource(R.string.main_key_preview), AppIcons.Visibility,
                summary = stringResource(R.string.tile_key_preview_summary),
                checked = prefs.getBoolean(Settings.PREF_POPUP_ON, Defaults.PREF_POPUP_ON),
                onChange = {
                    prefs.edit { putBoolean(Settings.PREF_POPUP_ON, it) }; edits++
                    KeyboardSwitcher.getInstance().reloadKeyboard()
                })
        ),
        "voice" to listOfNotNull(
            // DictationPreference's switch: the voice key among the toolbar keys
            SettingsActionTile("dictation", stringResource(R.string.tile_dictation), stringResource(R.string.main_dictation), AppIcons.Mic,
                value = stringResource(if (dictationOn) R.string.tile_value_on else R.string.tile_value_off),
                summary = stringResource(R.string.tile_dictation_summary),
                onClick = {
                    // off: gone from the toolbar and from the pinned keys; on: back among the toolbar keys
                    setVoiceKey(prefs, Settings.PREF_TOOLBAR_KEYS, defaultToolbarPref, !dictationOn)
                    if (dictationOn) setVoiceKey(prefs, Settings.PREF_PINNED_TOOLBAR_KEYS, defaultPinnedToolbarPref, false)
                    KeyboardSwitcher.getInstance().setThemeNeedsReload()
                    edits++
                }),
            if (AudioAndHapticFeedbackManager.getInstance().hasVibrator())
                SettingsSwitchTile("vibration", stringResource(R.string.tile_vibration), stringResource(R.string.main_vibration), AppIcons.Vibration,
                    summary = stringResource(R.string.tile_vibration_summary),
                    checked = prefs.getBoolean(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON),
                    onChange = { prefs.edit { putBoolean(Settings.PREF_VIBRATE_ON, it) }; edits++ })
            else null,
            SettingsSwitchTile("sound", stringResource(R.string.tile_sound), stringResource(R.string.main_sound), AppIcons.VolumeUp,
                summary = stringResource(R.string.tile_sound_summary),
                checked = prefs.getBoolean(Settings.PREF_SOUND_ON, Defaults.PREF_SOUND_ON),
                onChange = { prefs.edit { putBoolean(Settings.PREF_SOUND_ON, it) }; edits++ })
        ),
        "more" to listOf<SettingsTile>(
            // off, nothing of the app touches the network: no update check, no dictionary download
            SettingsSwitchTile("network", stringResource(R.string.tile_network), stringResource(R.string.network_title), AppIcons.Public,
                summary = stringResource(R.string.tile_network_summary),
                checked = prefs.getBoolean(Settings.PREF_NETWORK, Defaults.PREF_NETWORK),
                onChange = {
                    prefs.edit { putBoolean(Settings.PREF_NETWORK, it) }; edits++
                    if (!it) Updates.drop() // an update downloaded and waiting is forgotten
                }),
            SettingsActionTile("more_settings", stringResource(R.string.tile_more_settings), stringResource(R.string.settings_screen_more), AppIcons.Tune,
                value = "", summary = stringResource(R.string.tile_more_settings_summary), onClick = onClickAdvanced)
        )
    )
    // The open section survives a turn of the screen (SettingsTiles.kt: the id is what an app saves)
    var openId by rememberSaveable { mutableStateOf<String?>("keyboard") }
    var sectionId by rememberSaveable { mutableStateOf("keyboard") }
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.ime_settings),
        settings = emptyList(),
    ) {
        val padding = LocalFloatingPadding.current
        val compactScroll = LocalPageScroll.current ?: rememberScrollState()
        val detailScroll = rememberSaveable(sectionId, saver = ScrollState.Saver) { ScrollState(0) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            if (wide) {
                val section = sections.first { it.id == sectionId }
                SettingsListDetail(
                    padding = PaddingValues(top = (padding.calculateTopPadding() - 8.dp).coerceAtLeast(0.dp)),
                    sections = sections,
                    section = section,
                    onSection = { sectionId = it.id },
                    detailScroll = detailScroll,
                    detail = { SettingsTileGrid(tiles.getValue(section.id)) }
                )
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(compactScroll)) {
                    SettingsHeaderSpacer(padding)
                    Spacer(Modifier.height(16.dp))
                    SettingsFoldedSections(
                        sections,
                        open = sections.firstOrNull { it.id == openId },
                        onOpen = { openId = it?.id },
                        padding = padding
                    ) { which -> SettingsTileGrid(tiles.getValue(which.id)) }
                    Spacer(Modifier.height(24.dp))
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewScreen() {
    initPreview(LocalContext.current)
    Theme(previewDark) {
        Surface {
            MainSettingsScreen({}, {}, {}, {}, {})
        }
    }
}
