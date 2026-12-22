// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.ui.component.MenuIcons
import helium314.keyboard.latin.ui.component.WholeText
import helium314.keyboard.latin.ui.icon.AppIcons
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.preferences.ListPreference
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.preferences.SliderPreference
import helium314.keyboard.settings.preferences.SwitchPreference
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.settings.dialogs.ColorThemePickerDialog
import helium314.keyboard.settings.dialogs.CustomizeIconsDialog
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.preferences.BackgroundImagePref
import helium314.keyboard.settings.preferences.CustomFontPreference
import helium314.keyboard.settings.preferences.KeyboardScalePreference
import helium314.keyboard.settings.preferences.TextInputPreference
import helium314.keyboard.latin.utils.previewDark
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import helium314.keyboard.latin.ui.component.GlassSwitch

@Composable
fun AppearanceScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val b = (LocalContext.current.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    val dayNightMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT)
    val items = listOf(
        R.string.settings_screen_theme,
        SettingsWithoutKey.GLASS_EFFECTS, // Keyboard: the suite's switch, first of the theme, in place of the style list
        Settings.PREF_THEME_COLORS, // Keyboard: the themes as thumbnails
        if (dayNightMode) Settings.PREF_THEME_COLORS_NIGHT else null,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            Settings.PREF_THEME_DAY_NIGHT else null,
        Settings.PREF_THEME_KEY_BORDERS,
        Settings.PREF_KEY_SPARKLE, // Keyboard: point 54, where the style setting is
        Settings.PREF_NAVBAR_COLOR,
        SettingsWithoutKey.BACKGROUND_IMAGE,
        SettingsWithoutKey.BACKGROUND_IMAGE_LANDSCAPE,
        R.string.settings_category_icons,
        Settings.PREF_ICON_STYLE,
        Settings.PREF_ACCENT_SHIFTED_ICON,
        Settings.PREF_CUSTOM_ICON_NAMES,
        R.string.settings_category_size,
        Settings.PREF_ENABLE_SPLIT_KEYBOARD,
        if (prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
            || prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
            || prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
            || prefs.getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE, Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
            )
            Settings.PREF_SPLIT_SPACER_SCALE_PREFIX else null,
        if (prefs.getBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS))
            Settings.PREF_KEY_GAP_SCALE_PREFIX else null,
        Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX,
        Settings.PREF_BOTTOM_ROW_SCALE_PREFIX,
        Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX,
        Settings.PREF_SIDE_PADDING_SCALE_PREFIX,
        R.string.settings_category_text,
        Settings.PREF_SPACE_BAR_TEXT,
        SettingsWithoutKey.CUSTOM_FONT,
        Settings.PREF_FONT_SCALE,
        if (prefs.getBoolean(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS)) Settings.PREF_HINT_FONT_SCALE else null,
        SettingsWithoutKey.CUSTOM_EMOJI_FONT,
        Settings.PREF_EMOJI_FONT_SCALE,
        if (prefs.getFloat(Settings.PREF_EMOJI_FONT_SCALE, Defaults.PREF_EMOJI_FONT_SCALE) != 1f)
            Settings.PREF_EMOJI_KEY_FIT else null,
        if (prefs.getInt(Settings.PREF_EMOJI_MAX_SDK, 0) >= 24)
            Settings.PREF_EMOJI_SKIN_TONE else null,
    )
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.settings_screen_appearance),
        settings = items
    )
}

fun createAppearanceSettings(context: Context) = listOf(
    // Keyboard: the suite's "Glass effects" (Suite U19, U23): on, the style Glass and the settings in glass; off, the
    // style Rounded (our layout too, KeyboardTheme.isOwnLayout, in HeliBoard's Material You keys) and the settings in stock
    // Material You (Theme reads the same preference, glassEffects); any style but Glass reads as off. A switch as
    // HeliBoard's SwitchPreference, whose value is the style, changed with the style list's own steps:
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/settings/preferences/SwitchPreference.kt#SwitchPreference
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/settings/screens/AppearanceScreen.kt#L106-L126
    // not ported: the style list itself (HeliBoard's Setting of Settings.PREF_THEME_STYLE), the switch sets the style
    Setting(context, SettingsWithoutKey.GLASS_EFFECTS, R.string.glass_effects) { setting ->
        val ctx = LocalContext.current
        val prefs = ctx.prefs()
        val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
        if ((b?.value ?: 0) < 0)
            Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
        val value = prefs.getString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE) == KeyboardTheme.STYLE_GLASS
        fun switched(newValue: Boolean) {
            prefs.edit { putString(Settings.PREF_THEME_STYLE, if (newValue) KeyboardTheme.STYLE_GLASS else KeyboardTheme.STYLE_ROUNDED) }
            // Glass off: HeliBoard's own Key borders turned on, so Rounded draws each key filled
            // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/settings/screens/AppearanceScreen.kt (Settings.PREF_THEME_KEY_BORDERS, its SwitchPreference)
            if (!newValue) prefs.edit { putBoolean(Settings.PREF_THEME_KEY_BORDERS, true) }
            // Glass and Rounded are both not Holo: the style list's step for a style other than Holo.
            if (prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) == KeyboardTheme.THEME_HOLO_WHITE)
                prefs.edit { remove(Settings.PREF_THEME_COLORS) }
            if (prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) == KeyboardTheme.THEME_HOLO_WHITE)
                prefs.edit { remove(Settings.PREF_THEME_COLORS_NIGHT) }
            KeyboardIconsSet.needsReload = true // only relevant for Settings.PREF_CUSTOM_ICON_NAMES
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
        Preference(
            name = setting.title,
            onClick = { switched(!value) },
            description = setting.description,
            checked = value
        ) {
            GlassSwitch(
                checked = value,
                onCheckedChange = null,
            )
        }
    },
    // Keyboard: point 54, the ripple on a pressed key; the keyboard is rebuilt as the Glass switch above does
    Setting(context, Settings.PREF_KEY_SPARKLE, R.string.main_sparkle, R.string.tile_sparkle_summary) {
        SwitchPreference(it, Defaults.PREF_KEY_SPARKLE) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_ICON_STYLE, R.string.icon_style) { setting ->
        val ctx = LocalContext.current
        val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
        if ((b?.value ?: 0) < 0)
            Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
        val items = KeyboardTheme.STYLES.map { it.getStringResourceOrName("style_name_", ctx) to it }
        ListPreference(
            setting,
            items,
            Defaults.PREF_ICON_STYLE(ctx.prefs()),
            { ctx.prefs().edit { remove(Settings.PREF_ICON_STYLE) } }
        ) {
            KeyboardIconsSet.needsReload = true // only relevant for Settings.PREF_CUSTOM_ICON_NAMES
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        }
    },
    Setting(context, Settings.PREF_ACCENT_SHIFTED_ICON, R.string.accent_shifted_icon) {
        SwitchPreference(it, Defaults.PREF_ACCENT_SHIFTED_ICON) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_CUSTOM_ICON_NAMES, R.string.customize_icons) { setting ->
        var showDialog by rememberSaveable { mutableStateOf(false) }
        Preference(
            name = setting.title,
            onClick = { showDialog = true }
        )
        if (showDialog) {
            KeyboardIconsSet.instance.loadIcons(LocalContext.current)
            CustomizeIconsDialog(setting.key) { showDialog = false }
        }
    },
    Setting(context, Settings.PREF_THEME_COLORS, R.string.theme_colors) { setting ->
        ThemeListAdapter(setting, isNight = false, default = Defaults.PREF_THEME_COLORS)
    },
    Setting(context, Settings.PREF_THEME_COLORS_NIGHT, R.string.theme_colors_night) { setting ->
        ThemeListAdapter(setting, isNight = true, default = Defaults.PREF_THEME_COLORS_NIGHT)
    },
    Setting(context, Settings.PREF_THEME_KEY_BORDERS, R.string.key_borders) {
        SwitchPreference(it, Defaults.PREF_THEME_KEY_BORDERS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_THEME_DAY_NIGHT, R.string.day_night_mode, R.string.day_night_mode_summary) {
        SwitchPreference(it, Defaults.PREF_THEME_DAY_NIGHT) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_NAVBAR_COLOR, R.string.theme_navbar) {
        SwitchPreference(it, Defaults.PREF_NAVBAR_COLOR)
    },
    Setting(context, SettingsWithoutKey.BACKGROUND_IMAGE, R.string.customize_background_image) {
        BackgroundImagePref(it, false)
    },
    Setting(context, SettingsWithoutKey.BACKGROUND_IMAGE_LANDSCAPE,
        R.string.customize_background_image_landscape, R.string.summary_customize_background_image_landscape)
    {
        BackgroundImagePref(it, true)
    },
    Setting(context, Settings.PREF_ENABLE_SPLIT_KEYBOARD, R.string.enable_split_keyboard) {
        var show by remember { mutableStateOf(false) }
        val prefAndName = listOfNotNull(
            Settings.PREF_ENABLE_SPLIT_KEYBOARD to stringResource(R.string.button_default),
            Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE to stringResource(R.string.landscape),
            if (!FoldableUtils.isFoldable) null else
                Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED to stringResource(R.string.folded),
            if (!FoldableUtils.isFoldable) null else
                Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE to stringResource(R.string.folded) + " / " + stringResource(R.string.landscape)
        )
        Preference(
            name = stringResource(R.string.enable_split_keyboard),
            onClick = { show = true },
            description = prefAndName.filter { LocalContext.current.prefs().getBoolean(it.first, Defaults.PREF_ENABLE_SPLIT_KEYBOARD) }
                .joinToString(", ") { it.second }.takeIf { it.isNotEmpty() }
        )
        if (show) {
            ThreeButtonAlertDialog(
                onDismissRequest = { show = false },
                onConfirmed = {},
                confirmButtonText = null,
                cancelButtonText = stringResource(R.string.dialog_close),
                content = {
                    Column {
                        prefAndName.forEach {
                            SwitchPreference(name = it.second, key = it.first, default = Defaults.PREF_ENABLE_SPLIT_KEYBOARD)
                        }
                    }
                }
            )
        }
    },
    Setting(context, Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, R.string.split_spacer_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_SPLIT_SPACER_SCALE,
            range = 0.5f..2f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_KEY_GAP_SCALE_PREFIX, R.string.prefs_key_gap_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_KEY_GAP_SCALE,
            range = 0.5f..2.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, R.string.prefs_keyboard_height_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_KEYBOARD_HEIGHT_SCALE,
            range = 0.3f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_BOTTOM_ROW_SCALE_PREFIX, R.string.prefs_bottom_row_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_BOTTOM_ROW_SCALE,
            range = 0.5f..2f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, R.string.prefs_bottom_padding_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.folded)),
            defaults = Defaults.PREF_BOTTOM_PADDING_SCALE,
            range = 0f..5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SIDE_PADDING_SCALE_PREFIX, R.string.prefs_side_padding_scale) { setting ->
        KeyboardScalePreference(
            name = setting.title,
            baseKey = setting.key,
            dimensions = listOf(stringResource(R.string.landscape), stringResource(R.string.split), stringResource(R.string.folded)),
            defaults = Defaults.PREF_SIDE_PADDING_SCALE,
            range = 0f..3f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SPACE_BAR_TEXT, R.string.prefs_space_bar_text) {
        TextInputPreference(it, Defaults.PREF_SPACE_BAR_TEXT)
    },
    Setting(context, SettingsWithoutKey.CUSTOM_FONT, R.string.custom_font) {
        CustomFontPreference(it, Settings.getCustomFontFile(LocalContext.current), R.string.custom_font)
    },
    Setting(context, Settings.PREF_FONT_SCALE, R.string.prefs_font_scale) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_FONT_SCALE,
            range = 0.5f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_HINT_FONT_SCALE, R.string.prefs_hint_font_scale) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_HINT_FONT_SCALE,
            range = 0.5f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, SettingsWithoutKey.CUSTOM_EMOJI_FONT, R.string.custom_emoji_font) {
        CustomFontPreference(it, Settings.getCustomEmojiFontFile(LocalContext.current), R.string.custom_emoji_font)
    },
    Setting(context, Settings.PREF_EMOJI_FONT_SCALE, R.string.prefs_emoji_font_scale) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_EMOJI_FONT_SCALE,
            range = 0.5f..1.5f,
            description = { "${(100 * it).toInt()}%" }
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_EMOJI_KEY_FIT, R.string.prefs_emoji_key_fit) {
        SwitchPreference(it, Defaults.PREF_EMOJI_KEY_FIT) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_EMOJI_SKIN_TONE, R.string.prefs_emoji_skin_tone) { setting ->
        val items = listOf(
            stringResource(R.string.prefs_emoji_skin_tone_neutral) to "",
            "\uD83C\uDFFB" to "\uD83C\uDFFB",
            "\uD83C\uDFFC" to "\uD83C\uDFFC",
            "\uD83C\uDFFD" to "\uD83C\uDFFD",
            "\uD83C\uDFFE" to "\uD83C\uDFFE",
            "\uD83C\uDFFF" to "\uD83C\uDFFF"
        )
        ListPreference(setting, items, Defaults.PREF_EMOJI_SKIN_TONE) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
)

// Keyboard: the themes of a day or night colours setting as thumbnails in a wrapping grid, fcitx5-android's theme list
// (LGPL-2.1-or-later): every theme bound as onBindViewHolder does (setTheme, setChecked, a tap is onSelectTheme), and the
// entry that getItemViewType puts apart (ADD_THEME, onAddNewTheme) as the last tile, opening HeliBoard's picker (add,
// load, edit, delete). The entries are the picker's own list, and a tap writes it as its ColorItemRow does.
// https://raw.githubusercontent.com/fcitx5-android/fcitx5-android/master/app/src/main/java/org/fcitx/fcitx5/android/ui/main/settings/theme/ThemeListAdapter.kt#onBindViewHolder
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/dialogs/ColorThemePickerDialog.kt#ColorThemePickerDialog
// not ported: onBindViewHolder (in app/src/main/java/helium314/keyboard/settings/screens/AppearanceScreen.kt#ThemeListAdapter)
// not ported: colorThemePickerDialog (in app/src/main/java/helium314/keyboard/settings/dialogs/ColorThemePickerDialog.kt#ColorThemePickerDialog)
// not ported: onExportTheme on a long press (in app/src/main/java/helium314/keyboard/settings/dialogs/ColorThemePickerDialog.kt#ColorItemRow)
// not ported: state (platform: the grid never scrolls)
// not ported: checked (in app/src/main/java/helium314/keyboard/settings/screens/AppearanceScreen.kt#ThemeListAdapter)
// not ported: theme (in app/src/main/java/helium314/keyboard/settings/screens/AppearanceScreen.kt#ThemeListAdapter)
// not ported: LightMode and DarkMode marks (platform: day and night have their own grids)
@Composable
private fun ThemeListAdapter(setting: Setting, isNight: Boolean, default: String) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")

    val defaultColors = KeyboardTheme.getAvailableDefaultColors(prefs, isNight)

    // prefs.all is null in preview only
    val userColors = (prefs.all ?: mapOf(Settings.PREF_USER_COLORS_PREFIX + "usercolor" to "") ).keys.mapNotNull {
        when {
            it.startsWith(Settings.PREF_USER_COLORS_PREFIX) -> it.substringAfter(Settings.PREF_USER_COLORS_PREFIX)
            it.startsWith(Settings.PREF_USER_ALL_COLORS_PREFIX) -> it.substringAfter(Settings.PREF_USER_ALL_COLORS_PREFIX)
            it.startsWith(Settings.PREF_USER_MORE_COLORS_PREFIX) -> it.substringAfter(Settings.PREF_USER_MORE_COLORS_PREFIX)
            else -> null
        }
    }.toSortedSet() // we don't want duplicates, and we want a consistent order
    val selectedColor = prefs.getString(setting.key, default)!!
    if (selectedColor !in defaultColors)
        userColors.add(selectedColor) // there are cases where we have no settings for a user theme

    val entries = userColors + defaultColors
    var showDialog by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 12.dp)) {
        Text(setting.title, Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // three on a phone, more on a tablet, wider tiles for larger text
            val fontScale = LocalDensity.current.fontScale
            val columns = (maxWidth / (96.dp * (1f + (fontScale - 1f).coerceAtLeast(0f) / 2f))).toInt().coerceAtLeast(2)
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = columns,
            ) {
                entries.forEach { item ->
                    val checked = item == selectedColor
                    val theme = remember(item, isNight, b?.value) { themeColors(ctx, item, isNight) }
                    val root = Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                    val onSelectTheme = {
                        prefs.edit { putString(setting.key, item) }
                        KeyboardSwitcher.getInstance().setThemeNeedsReload()
                    }
                    ThemeEntryUi(
                        name = item.getStringResourceOrName("theme_name_", ctx),
                        root = root.selectable(selected = checked, role = Role.RadioButton, onClick = onSelectTheme),
                    ) { ThemeThumbnailUi(theme, checked, dynamic = item == KeyboardTheme.THEME_DYNAMIC) }
                }
                val onAddNewTheme = { showDialog = true }
                ThemeEntryUi(
                    name = stringResource(R.string.theme_custom),
                    root = Modifier.weight(1f).clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onAddNewTheme),
                ) { NewThemeEntryUi() }
                // the last row's tiles keep the others' width
                repeat((columns - (entries.size + 1) % columns) % columns) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (showDialog)
        ColorThemePickerDialog(
            onDismissRequest = { showDialog = false },
            setting = setting,
            isNight = isNight,
            default = default
        )
}

// One tile: the thumbnail and the theme's name under it, never a word cut.
@Composable
private fun ThemeEntryUi(name: String, root: Modifier, thumbnail: @Composable () -> Unit) {
    Column(root.padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        thumbnail()
        WholeText(name, MaterialTheme.typography.bodyMedium, Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun NewThemeEntryUi() {
    Surface(
        shape = MaterialTheme.shapes.large,
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier.fillMaxWidth().aspectRatio(3f / 2f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_plus), null)
        }
    }
}

// The colours the keyboard would have with this theme: HeliBoard's own forced theme, as ColorsScreen's preview sets it,
// put back at once. The context carries day or night for the dynamic colours.
// https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/keyboard/KeyboardTheme.kt#getColorsForCurrentTheme
// not ported: getColorsForCurrentTheme (in app/src/main/java/helium314/keyboard/keyboard/KeyboardTheme.kt#getColorsForCurrentTheme)
// not ported: colorsForCurrentTheme (in app/src/main/java/helium314/keyboard/keyboard/KeyboardTheme.kt#getColorsForCurrentTheme)
private fun themeColors(context: Context, themeName: String, isNight: Boolean): Colors {
    val configuration = Configuration(context.resources.configuration)
    configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        if (isNight) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    val themeContext = context.createConfigurationContext(configuration)
    val forceTheme = SettingsActivity.forceTheme
    val forceNight = SettingsActivity.forceNight
    SettingsActivity.forceTheme = themeName
    SettingsActivity.forceNight = isNight
    return try {
        KeyboardTheme.getColorsForCurrentTheme(themeContext)
    } finally {
        SettingsActivity.forceTheme = forceTheme
        SettingsActivity.forceNight = forceNight
    }
}

// A theme drawn from its colours: background (bkg), bar, spaceBar, round returnKey, checkMark and dynamicIcon, with the
// letter and functional keys between them. A keyboard's picture keeps its order in right to left languages.
// https://raw.githubusercontent.com/fcitx5-android/fcitx5-android/master/app/src/main/java/org/fcitx/fcitx5/android/ui/main/settings/theme/ThemeThumbnailUi.kt#ThemeThumbnailUi
// not ported: state (platform: a Boolean is enough)
// not ported: editButton (in app/src/main/java/helium314/keyboard/settings/dialogs/ColorThemePickerDialog.kt#ColorItemRow)
// not ported: rippleDrawable foreground (platform: selectable draws the ripple)
// not ported: backgroundDrawable picture (platform: image is per setting)
@Composable
private fun ThemeThumbnailUi(theme: Colors, checked: Boolean, dynamic: Boolean) {
    val backgroundColor = Color(theme.get(ColorType.MAIN_BACKGROUND))
    val barColor = Color(theme.get(ColorType.STRIP_BACKGROUND))
    val keyBackgroundColor = Color(theme.get(ColorType.KEY_BACKGROUND))
    val altKeyBackgroundColor = Color(theme.get(ColorType.FUNCTIONAL_KEY_BACKGROUND))
    val spaceBarColor = Color(theme.get(ColorType.SPACE_BAR_BACKGROUND))
    val accentKeyBackgroundColor = Color(theme.get(ColorType.ACTION_KEY_BACKGROUND))
    val foregroundTint = Color(theme.get(ColorType.FUNCTIONAL_KEY_TEXT))
    val keyShape = MaterialTheme.shapes.extraSmall
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = backgroundColor,
            shadowElevation = 2.dp, // elevation = dp(2f)
            border = if (checked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else CardDefaults.outlinedCardBorder(),
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 2f),
        ) {
            Box(Modifier.fillMaxSize()) {
                val bar = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(14.dp)
                Box(bar.background(barColor))
                Column(
                    Modifier.fillMaxSize().padding(start = 4.dp, top = 17.dp, end = 4.dp, bottom = 21.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    repeat(2) { row ->
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(5) { key ->
                                val color = if (row == 1 && (key == 0 || key == 4)) altKeyBackgroundColor else keyBackgroundColor
                                Box(Modifier.weight(1f).fillMaxHeight().background(color, keyShape))
                            }
                        }
                    }
                }
                val spaceBar = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).fillMaxWidth(0.5f).height(10.dp)
                Box(spaceBar.background(spaceBarColor, keyShape))
                val symbolKey = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 4.dp).size(14.dp)
                Box(symbolKey.background(altKeyBackgroundColor, CircleShape))
                val returnKey = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp).size(14.dp)
                Box(returnKey.background(accentKeyBackgroundColor, CircleShape))
                // fcitx5's mark is dp(60); 32 here, so the tile's keys stay seen
                val checkMark = Modifier.align(Alignment.Center).size(32.dp)
                if (checked) Icon(MenuIcons.Check, null, checkMark, tint = foregroundTint)
                val dynamicIcon = Modifier.align(Alignment.TopStart).size(32.dp).padding(5.dp)
                // Keyboard: the chosen tile shows the check alone, the 32 dp mark and the sparkle collided on it
                if (dynamic && !checked) Icon(AppIcons.AutoAwesome, null, dynamicIcon, tint = foregroundTint)
            }
        }
    }
}

@Preview
@Composable
private fun Preview() {
    initPreview(LocalContext.current)
    Theme(previewDark) {
        Surface {
            AppearanceScreen { }
        }
    }
}
