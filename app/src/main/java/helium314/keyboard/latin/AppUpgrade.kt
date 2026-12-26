// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.view.inputmethod.InputMethodSubtype
import androidx.core.content.edit
import helium314.keyboard.compat.isDeviceLocked
import helium314.keyboard.compat.isUserLocked
import helium314.keyboard.keyboard.ColorSetting
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.emoji.RecentEmojis
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode.checkAndConvertCode
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Constants.Separators
import helium314.keyboard.latin.common.Constants.Subtype.ExtraValue
import helium314.keyboard.latin.common.LocaleUtils.constructLocale
import helium314.keyboard.latin.common.StringUtils
import helium314.keyboard.latin.common.encodeBase36
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsSubtype
import helium314.keyboard.latin.settings.SettingsSubtype.Companion.toSettingsSubtype
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.DictionaryInfoUtils
import helium314.keyboard.latin.utils.DictionaryInfoUtils.USER_DICTIONARY_SUFFIX
import helium314.keyboard.latin.utils.JsonUtils
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.LayoutType.Companion.folder
import helium314.keyboard.latin.utils.LayoutUtilsCustom
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.ScriptUtils.SCRIPT_LATIN
import helium314.keyboard.latin.utils.ScriptUtils.script
import helium314.keyboard.latin.utils.SubtypeLocaleUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.defaultPinnedToolbarPref
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.getResourceSubtypes
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.mainLayoutNameOrQwerty
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.latin.utils.upgradeToolbarPrefs
import helium314.keyboard.latin.utils.writeCustomKeyCodes
import helium314.keyboard.settings.screens.colorPrefsAndResIds
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.EnumMap
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.set

// Keyboard: HeliBoard's versionCode that our code is merged up to. AppUpgrade's ladder (HeliBoard's, thresholds in
// HeliBoard's numbering) runs against this number, stored apart from our own versionCode (Settings.PREF_UPSTREAM_VERSION_CODE).
// Raise it at each upstream merge, to the versionCode of the merged HeliBoard commit (app/build.gradle.kts).
const val UPSTREAM_VERSION_CODE = 4201

// Keyboard: the first versionCode with the clipboard history off by default
private const val CLIPBOARD_HISTORY_OFF_VERSION = 20261201

// Keyboard: the first versionCode that turns the clipboard and clear keys on in a saved choice of pinned keys
private const val CLIPBOARD_KEYS_PINNED_VERSION = 20261208

// Source: https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt (checkVersionUpgrade)
// Keyboard: also runs when the upstream code stored is not ours yet (existing installs, ladder keyed on HeliBoard's numbering)
fun checkVersionUpgrade(context: Context) {
    val prefs = context.prefs()
    val oldVersion = prefs.getInt(Settings.PREF_VERSION_CODE, 0)
    val oldUpstream = prefs.getInt(Settings.PREF_UPSTREAM_VERSION_CODE, 0)
    if (oldVersion != BuildConfig.VERSION_CODE || oldUpstream != UPSTREAM_VERSION_CODE)
        AppUpgrade.onUpgrade(context)
}

fun transferOldPinnedClips(context: Context) {
    @Serializable
    data class OldClipboardHistoryEntry (
        var timeStamp: Long,
        val content: String,
        var isPinned: Boolean = false
    )
    if (isUserLocked(context) || isDeviceLocked(context)) return
    try {
        val pinnedClipString = context.protectedPrefs().getString("pinned_clips", "")
        if (pinnedClipString.isNullOrBlank())
            return
        val pinnedClips: List<OldClipboardHistoryEntry> = Json.decodeFromString(pinnedClipString)
        val dao = ClipboardDao.getInstance(context) ?: return
        pinnedClips.forEach { dao.addClip(it.timeStamp, it.isPinned, it.content) }
        context.protectedPrefs().edit { remove("pinned_clips") }
    } catch (e: Throwable) {
        Log.e("upgrade", "error transferring old pinned clips", e)
    }
}

private object AppUpgrade {
    // Source: https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt (onUpgrade)
    // Keyboard: the ladder is keyed on HeliBoard's numbering (PREF_UPSTREAM_VERSION_CODE), our versionCode only tracks our updates
    fun onUpgrade(context: Context) {
        val prefs = context.prefs()
        val oldVersion = prefs.getInt(Settings.PREF_VERSION_CODE, 0)
        val storedUpstream = prefs.getInt(Settings.PREF_UPSTREAM_VERSION_CODE, 0)
        if (oldVersion == 0 && storedUpstream == 0) {
            // fresh install -> no need to upgrade, as this does things like keeping old defaults which is on wanted on actual upgrade
            prefs.edit {
                putInt(Settings.PREF_VERSION_CODE, BuildConfig.VERSION_CODE)
                putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
            }
            return
        }
        val oldUpstream = when {
            storedUpstream != 0 -> storedUpstream
            oldVersion in 1..999 -> {
                // an install of ours from before the upstream code was stored: its prefs are in the current format, but the
                // ladder ran on them at each update, with our small versionCode read as HeliBoard's. Undo that, run no block.
                repairAfterWrongLadder(context)
                UPSTREAM_VERSION_CODE
            }
            else -> oldVersion // HeliBoard's own numbering, e.g. a backup made with HeliBoard restored
        }
        // Keyboard: the clipboard history is off by default now; an install from before keeps it off once, the clips stay in the database
        if (oldVersion in 1 until CLIPBOARD_HISTORY_OFF_VERSION)
            prefs.edit { putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, false) }
        // clear extracted dictionaries, in case updated version contains newer ones
        DictionaryInfoUtils.getCacheDirectories(context).forEach {
            for (file in it.listFiles()!!) {
                if (!file.name.endsWith(USER_DICTIONARY_SUFFIX))
                    file.delete()
            }
        }
        if (oldUpstream < UPSTREAM_VERSION_CODE)
            upgradeFromUpstream(context, oldUpstream)
        // Keyboard: once, before a key the choice does not know is added at its end; what the user picks later stays
        if (oldVersion in 1 until CLIPBOARD_KEYS_PINNED_VERSION)
            repairStep("pinned clipboard keys") { pinClipboardKeys(prefs) }
        upgradeToolbarPrefs(prefs)
        // Keyboard: the style list is gone, Settings' Glass effects writes Glass or Rounded (KeyboardTheme.isOwnLayout): a
        // Material or Holo style stored before (or restored from a backup) becomes Rounded, as the switch writes it when off,
        // with the style list's own step for a style other than Holo (the Holo white colours dropped). Written as the
        // ladder's other steps rewrite a stored value (prefs.getString, then prefs.edit with putString or remove).
        val oldStyle = prefs.getString(Settings.PREF_THEME_STYLE, null)
        if (oldStyle == KeyboardTheme.STYLE_MATERIAL || oldStyle == KeyboardTheme.STYLE_HOLO) {
            prefs.edit { putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED) }
            if (prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) == KeyboardTheme.THEME_HOLO_WHITE)
                prefs.edit { remove(Settings.PREF_THEME_COLORS) }
            if (prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) == KeyboardTheme.THEME_HOLO_WHITE)
                prefs.edit { remove(Settings.PREF_THEME_COLORS_NIGHT) }
        }
        LayoutUtilsCustom.onLayoutFileChanged() // just to be sure
        prefs.edit {
            putInt(Settings.PREF_VERSION_CODE, BuildConfig.VERSION_CODE)
            putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
        }
    }

    // Keyboard: one repairing step, never lets an exception out (App.onCreate calls this)
    private fun repairStep(name: String, step: () -> Unit) {
        runCatching(step).onFailure { Log.e("upgrade", "repair of $name failed", it) }
    }

    // Source: the block 2000 ("upgrade pinned toolbar keys pref") of
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt#onUpgrade
    // Keyboard: the clipboard and clear keys are pinned by default since 2026-11-01 only, a choice saved before keeps them off.
    // They go on, first in the order; the user's other keys stay as they are. No choice saved: the default has them.
    private fun pinClipboardKeys(prefs: SharedPreferences) {
        if (!prefs.contains(Settings.PREF_PINNED_TOOLBAR_KEYS)) return
        val pinnedKeys = listOf(ToolbarKey.CLIPBOARD, ToolbarKey.CLEAR_CLIPBOARD)
        if (getPinnedToolbarKeys(prefs).containsAll(pinnedKeys)) return
        val oldPinnedKeysPref = prefs.getString(Settings.PREF_PINNED_TOOLBAR_KEYS, "")!!
        val newPinnedKeysPref = (pinnedKeys.map { it.name + Separators.KV + true } + oldPinnedKeysPref.split(Separators.ENTRY))
            .filter { it.isNotEmpty() }
            .distinctBy { it.split(Separators.KV).first() }
            .joinToString(Separators.ENTRY)
        prefs.edit { putString(Settings.PREF_PINNED_TOOLBAR_KEYS, newPinnedKeysPref) }
    }

    // Source: inverse of the blocks 2000, 2302, 2305, 2306, 3201 and 3901 of
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt
    // Keyboard: one-time repair of what the ladder wrote on current-format prefs, each step the inverse of its block
    private fun repairAfterWrongLadder(context: Context) {
        val prefs = context.prefs()
        // reverses 3901: the key gap scales it sets on non-tablets (1.75 / 1.1); our default applies again
        repairStep("key gap scales") {
            val written = listOf(1.75f, 1.1f, 1.75f, 1.1f) // indices 0..3, as the block writes them
            written.forEachIndexed { i, value ->
                val key = createPrefKeyForBooleanSettings(Settings.PREF_KEY_GAP_SCALE_PREFIX, i, 2)
                if (runCatching { prefs.contains(key) && prefs.getFloat(key, 0f) == value }.getOrDefault(false))
                    prefs.edit { remove(key) }
            }
        }
        // reverses 2000: it forces the language switch key on when the old setting exists; our default (off) applies again
        repairStep("language switch key") { prefs.edit { remove(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY) } }
        // reverses 2000 and 2305: the pinned toolbar pref it resets and the separators it rewrites; kept only if it parses
        repairStep("toolbar prefs") {
            listOf(Settings.PREF_PINNED_TOOLBAR_KEYS, Settings.PREF_TOOLBAR_KEYS, Settings.PREF_CLIPBOARD_TOOLBAR_KEYS).forEach {
                if (prefs.contains(it) && !isToolbarPrefValid(prefs.getString(it, "")!!))
                    prefs.edit { remove(it) }
            }
        }
        // reverses 3201: it overwrites the suggest punctuation setting from the bigram setting
        repairStep("suggest punctuation") { prefs.edit { remove(Settings.PREF_SUGGEST_PUNCTUATION) } }
        // reverses 2302: it rewrites the custom toolbar key codes (all read as null from the current format)
        repairStep("custom toolbar key codes") {
            if (prefs.contains(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES) && !isCustomKeyCodesUsable(prefs.getString(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, "")!!))
                prefs.edit { remove(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES) }
        }
        // reverses 2305 and 2306: the subtype separators it changes and the subtypes it rebuilds; additional first, as
        // an enabled or selected subtype may be one of them
        repairStep("additional subtypes") {
            repairSubtypePref(prefs, Settings.PREF_ADDITIONAL_SUBTYPES) { isSubtypeEntryValid(it) }
        }
        repairStep("enabled subtypes") {
            val resourceSubtypes = getResourceSubtypes(context.resources)
            repairSubtypePref(prefs, Settings.PREF_ENABLED_SUBTYPES) { isSubtypeEntryValid(it) && isKnownSubtype(prefs, resourceSubtypes, it) }
        }
        repairStep("selected subtype") {
            val resourceSubtypes = getResourceSubtypes(context.resources)
            repairSubtypePref(prefs, Settings.PREF_SELECTED_SUBTYPE) { isSubtypeEntryValid(it) && isKnownSubtype(prefs, resourceSubtypes, it) }
        }
    }

    // Source: the parsing of getEnabledToolbarKeys and upgradeToolbarPref in
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/utils/ToolbarUtils.kt
    // Keyboard: every entry must be "KEY:true" or "KEY:false" with a known ToolbarKey, entries joined by Separators.ENTRY
    private fun isToolbarPrefValid(value: String): Boolean =
        value.isEmpty() || value.split(Separators.ENTRY).all { entry ->
            val split = entry.split(Separators.KV)
            split.size == 2 && (split[1] == "true" || split[1] == "false")
                && runCatching { ToolbarKey.valueOf(split[0]) }.isSuccess
        }

    // Source: readCustomKeyCodes / writeCustomKeyCodes in
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/utils/ToolbarUtils.kt
    // Keyboard: entries "KEY,code,code" joined by ";", a code being an int or "null"; a pref where no entry has a code
    // holds nothing to keep (that is what 2302 leaves behind), so it is not usable either
    private fun isCustomKeyCodesUsable(value: String): Boolean {
        if (value.isEmpty()) return true
        val entries = value.split(";").map { it.split(",") }
        val parses = entries.all { s ->
            s.size == 3 && runCatching { ToolbarKey.valueOf(s[0]) }.isSuccess
                && s.drop(1).all { it == "null" || it.toIntOrNull() != null }
        }
        return parses && entries.any { s -> s.drop(1).any { it != "null" } }
    }

    // Source: SettingsSubtype.toSettingsSubtype and LayoutType.getLayoutMap in
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/settings/SettingsSubtype.kt
    // Keyboard: an entry is "language tag§extra,values": known extra value keys only, the layout set a list of
    // "LAYOUTTYPE:name" joined by Separators.ENTRY (a name never holds "=" or a separator)
    private fun isSubtypeEntryValid(entry: String): Boolean {
        if (entry.count { it.toString() == Separators.SET } != 1 || Separators.SETS in entry) return false
        val subtype = entry.toSettingsSubtype()
        if (subtype.locale.toLanguageTag() == "und" || entry.substringBefore(Separators.SET).isBlank()) return false
        // the two Android IME keys are in every resource subtype (res/xml/method.xml, Constants.Subtype.ExtraValue's comment)
        val known = setOf("TrySuppressingImeSwitcher", "SupportTouchPositionCorrection", ExtraValue.ASCII_CAPABLE,
            ExtraValue.ENABLED_WHEN_DEFAULT_IS_NOT_ASCII_CAPABLE, ExtraValue.EMOJI_CAPABLE,
            ExtraValue.NO_SHIFT_KEY, ExtraValue.NO_SHIFT_PROXIMITY_CORRECTION, ExtraValue.UNTRANSLATABLE_STRING_IN_SUBTYPE_NAME,
            ExtraValue.KEYBOARD_LAYOUT_SET, ExtraValue.IS_ADDITIONAL_SUBTYPE, ExtraValue.COMBINING_RULES, ExtraValue.POPUP_ORDER,
            ExtraValue.HINT_ORDER, ExtraValue.SECONDARY_LOCALES, ExtraValue.MORE_POPUPS, ExtraValue.LOCALIZED_NUMBER_ROW)
        return subtype.extraValues.split(",").filter { it.isNotBlank() }.all { element ->
            val key = element.substringBefore("=")
            if (key !in known) return@all false
            if (key != ExtraValue.KEYBOARD_LAYOUT_SET) return@all true
            element.substringAfter("=", "").split(Separators.ENTRY).all { layout ->
                val s = layout.split(Separators.KV)
                s.size == 2 && s[1].isNotBlank() && '=' !in s[1]
                    && runCatching { LayoutType.valueOf(s[0]) }.isSuccess
            }
        }
    }

    // Source: loadEnabledSubtypes in
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/utils/SubtypeSettings.kt
    // Keyboard: an enabled or selected subtype is read as an additional subtype, the fallback one, or the resource subtype
    // of the same locale and main layout
    private fun isKnownSubtype(prefs: SharedPreferences, resourceSubtypes: List<InputMethodSubtype>, entry: String): Boolean {
        val subtype = entry.toSettingsSubtype()
        if (subtype.isAdditionalSubtype(prefs) || subtype == SettingsSubtype.fallbackSubtype) return true
        val mainLayout = subtype.mainLayoutName() ?: SubtypeLocaleUtils.QWERTY
        return resourceSubtypes.any { it.locale() == subtype.locale && it.mainLayoutNameOrQwerty() == mainLayout }
    }

    // Source: SubtypeSettings.createSettingsSubtypes (entries split by Separators.SETS) in
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/utils/SubtypeSettings.kt
    // Keyboard: keeps the entries accepted, drops the others, removes the pref when entries were there and none is left
    private fun repairSubtypePref(prefs: SharedPreferences, key: String, isValid: (String) -> Boolean) {
        if (!prefs.contains(key)) return
        val value = prefs.getString(key, "")!!
        val entries = value.split(Separators.SETS).filter { it.isNotEmpty() }
        val kept = entries.filter { runCatching { isValid(it) }.getOrDefault(false) }
        if (kept.size == entries.size) return
        if (kept.isEmpty()) prefs.edit { remove(key) }
        else prefs.edit { putString(key, kept.joinToString(Separators.SETS)) }
    }

    // Source: the blocks of https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt
    // Keyboard: HeliBoard's ladder, oldVersion in HeliBoard's numbering (the upstream code stored), not our versionCode
    private fun upgradeFromUpstream(context: Context, oldVersion: Int) {
        val prefs = context.prefs()
        if (oldVersion <= 1000) { // upgrade old custom layouts name
            val oldShiftSymbolsFile = getCustomLayoutFile("custom.shift_symbols", context)
            if (oldShiftSymbolsFile.exists()) {
                oldShiftSymbolsFile.renameTo(getCustomLayoutFile("custom.symbols_shifted", context))
            }
            if (prefs.contains("enabled_input_styles")) {
                // rename subtype setting, and clean old subtypes that might remain in some cases
                val subtypesPref = prefs.getString("enabled_input_styles", "")!!
                    .split(";").filter { it.isNotEmpty() }
                    .map {
                        val localeAndLayout = it.split(":").toMutableList()
                        localeAndLayout[0] = localeAndLayout[0].constructLocale().toLanguageTag()
                        localeAndLayout.joinToString(":")
                    }.toSet().joinToString(";")
                prefs.edit { remove("enabled_input_styles").putString(Settings.PREF_ENABLED_SUBTYPES, subtypesPref) }
            }
            if (prefs.contains("selected_input_style")) {
                val selectedSubtype = prefs.getString("selected_input_style", "")
                prefs.edit { remove("selected_input_style").putString(Settings.PREF_SELECTED_SUBTYPE, selectedSubtype) }
            }
        }
        if (oldVersion <= 2000) {
            // upgrade pinned toolbar keys pref
            val oldPinnedKeysPref = prefs.getString(Settings.PREF_PINNED_TOOLBAR_KEYS, "")!!
            val pinnedKeys = oldPinnedKeysPref.split(";").mapNotNull {
                try {
                    ToolbarKey.valueOf(it)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            val newPinnedKeysPref = (pinnedKeys.map { "${it.name},true" } + defaultPinnedToolbarPref.split(";"))
                .distinctBy { it.split(",").first() }
                .joinToString(";")
            prefs.edit { putString(Settings.PREF_PINNED_TOOLBAR_KEYS, newPinnedKeysPref) }

            // enable language switch key if it was enabled previously
            if (prefs.contains(Settings.PREF_LANGUAGE_SWITCH_KEY) && prefs.getString(Settings.PREF_LANGUAGE_SWITCH_KEY, "") != "off")
                prefs.edit { putBoolean(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, true) }
        }
        if (oldVersion <= 2100) {
            if (prefs.contains("show_more_colors")) {
                val moreColors = prefs.getInt("show_more_colors", 0)
                prefs.edit {
                    putInt("theme_color_show_more_colors", moreColors)
                    if (prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, false))
                        putInt("theme_dark_color_show_more_colors", moreColors)
                    remove("show_more_colors")
                }
            }
        }
        if (oldVersion <= 2201) {
            val additionalSubtypeString = prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, Defaults.PREF_ADDITIONAL_SUBTYPES)!!
            if (additionalSubtypeString.contains(".")) { // means there are custom layouts
                val subtypeStrings = additionalSubtypeString.split(";")
                val newSubtypeStrings = subtypeStrings.mapNotNull {
                    if ("." !in it) // not a custom subtype, nothing to do
                        return@mapNotNull it
                    val split = it.split(":").toMutableList()
                    if (split.size < 2) return@mapNotNull null // should never happen
                    val oldName = split[1]
                    val newName = oldName.substringBeforeLast(".") + "."
                    if (oldName == newName) return@mapNotNull split.joinToString(":") // should never happen
                    val oldFile = getCustomLayoutFile(oldName, context)
                    val newFile = getCustomLayoutFile(newName, context)
                    if (!oldFile.exists()) return@mapNotNull null // should never happen
                    if (newFile.exists()) newFile.delete() // should never happen
                    oldFile.renameTo(newFile)
                    val enabledSubtypes = prefs.getString(Settings.PREF_ENABLED_SUBTYPES, "")!!
                    if (enabledSubtypes.contains(oldName))
                        prefs.edit { putString(Settings.PREF_ENABLED_SUBTYPES, enabledSubtypes.replace(oldName, newName)) }
                    val selectedSubtype = prefs.getString(Settings.PREF_SELECTED_SUBTYPE, "")!!
                    if (selectedSubtype.contains(oldName))
                        prefs.edit { putString(Settings.PREF_SELECTED_SUBTYPE, selectedSubtype.replace(oldName, newName)) }
                    split[1] = newName
                    split.joinToString(":")
                }
                prefs.edit { putString(Settings.PREF_ADDITIONAL_SUBTYPES, newSubtypeStrings.joinToString(";")) }
            }
            // rename other custom layouts
            LayoutUtilsCustom.onLayoutFileChanged()
            File(DeviceProtectedUtils.getFilesDir(context), "layouts").listFiles()?.forEach {
                val newFile = getCustomLayoutFile(it.name.substringBeforeLast(".") + ".", context)
                if (newFile.name == it.name) return@forEach
                if (newFile.exists()) newFile.delete() // should never happen
                it.renameTo(newFile)
            }
        }
        if (oldVersion <= 2301) {
            // upgrade and remove old color prefs
            fun readAllColorsMap(isNight: Boolean): EnumMap<ColorType, Int> {
                val prefPrefix = if (isNight) "theme_dark_color_" else "theme_color_"
                val colorsString = prefs.getString(prefPrefix + "all_colors", "") ?: ""
                val colorMap = EnumMap<ColorType, Int>(ColorType::class.java)
                colorsString.split(";").forEach {
                    val ct = try {
                        ColorType.valueOf(it.substringBefore(",").uppercase())
                    } catch (_: Exception) {
                        return@forEach
                    }
                    val i = it.substringAfter(",").toIntOrNull() ?: return@forEach
                    colorMap[ct] = i
                }
                return colorMap
            }
            // day colors
            val themeNameDay = context.getString(R.string.theme_name_user)
            val colorsDay = colorPrefsAndResIds.map {
                val pref = "theme_color_" + it.first
                val color = if (prefs.contains(pref)) prefs.getInt(pref, 0) else null
                val result = ColorSetting(it.first, prefs.getBoolean(pref + "_auto", true), color)
                prefs.edit { remove(pref).remove(pref + "_auto") }
                result
            }
            if (colorsDay.any { it.color != null }) {
                KeyboardTheme.writeUserColors(prefs, themeNameDay, colorsDay)
            }
            if (prefs.contains("theme_color_show_more_colors")) {
                val moreColorsDay = prefs.getInt("theme_color_show_more_colors", 0)
                prefs.edit { remove("theme_color_show_more_colors") }
                KeyboardTheme.writeUserMoreColors(prefs, themeNameDay, moreColorsDay)
            }
            if (prefs.contains("theme_color_all_colors")) {
                val allColorsDay = readAllColorsMap(false)
                prefs.edit { remove("theme_color_all_colors") }
                KeyboardTheme.writeUserAllColors(prefs, themeNameDay, allColorsDay)
            }
            if (prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS) == "user")
                prefs.edit { putString(Settings.PREF_THEME_COLORS, themeNameDay) }

            // same for night colors
            val themeNameNight = "User-Defined (night)"
            val colorsNight = colorPrefsAndResIds.map {
                val pref = "theme_dark_color_" + it.first
                val color = if (prefs.contains(pref)) prefs.getInt(pref, 0) else null
                val result = ColorSetting(it.first, prefs.getBoolean(pref + "_auto", true), color)
                prefs.edit { remove(pref).remove(pref + "_auto") }
                result
            }
            if (colorsNight.any { it.color!= null }) {
                KeyboardTheme.writeUserColors(prefs, themeNameNight, colorsNight)
            }
            if (prefs.contains("theme_dark_color_show_more_colors")) {
                val moreColorsNight = prefs.getInt("theme_dark_color_show_more_colors", 0)
                prefs.edit { remove("theme_dark_color_show_more_colors") }
                KeyboardTheme.writeUserMoreColors(prefs, themeNameNight, moreColorsNight)
            }
            if (prefs.contains("theme_dark_color_all_colors")) {
                val allColorsNight = readAllColorsMap(true)
                prefs.edit { remove("theme_dark_color_all_colors") }
                KeyboardTheme.writeUserAllColors(prefs, themeNameNight, allColorsNight)
            }
            if (prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT) == "user_night")
                prefs.edit { putString(Settings.PREF_THEME_COLORS_NIGHT, themeNameNight) }
        }
        if (oldVersion <= 2302) {
            fun readCustomKeyCodes(setting: String) =
                prefs.getString(setting, "")!!
                    .split(";").filter { it.isNotEmpty()}.associate {
                        val code = runCatching { it.substringAfter(",").toIntOrNull()?.checkAndConvertCode() }.getOrNull()
                        it.substringBefore(",") to code
                    }
            val customCodes = readCustomKeyCodes("toolbar_custom_key_codes")
            val customLongpressCodes = readCustomKeyCodes("toolbar_custom_longpress_codes")
            prefs.edit { remove("toolbar_custom_longpress_codes").remove("toolbar_custom_key_codes") }
            val combined = EnumMap<ToolbarKey, Pair<Int?, Int?>>(ToolbarKey::class.java)
            customCodes.forEach { runCatching {
                val key = ToolbarKey.valueOf(it.key)
                combined[key] = (combined[key] ?: (null to null)).copy(first = it.value)
            } }
            customLongpressCodes.forEach { runCatching {
                val key = ToolbarKey.valueOf(it.key)
                combined[key] = (combined[key] ?: (null to null)).copy(second = it.value)
            } }
            writeCustomKeyCodes(prefs, combined)
        }
        if (oldVersion <= 2303) {
            File(DeviceProtectedUtils.getFilesDir(context), "layouts").listFiles()?.forEach { file ->
                val folder = DeviceProtectedUtils.getFilesDir(context)
                if (file.isDirectory) return@forEach
                when (file.name) {
                    "custom.symbols." -> {
                        val dir = File(folder, LayoutType.SYMBOLS.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("symbols")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.SYMBOLS.name, name) }
                    }
                    "custom.symbols_shifted." -> {
                        val dir = File(folder, LayoutType.MORE_SYMBOLS.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("symbols_shifted")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.MORE_SYMBOLS.name, name) }
                    }
                    "custom.symbols_arabic." -> {
                        val dir = File(folder, LayoutType.SYMBOLS.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("symbols_arabic")}."
                        file.renameTo(File(dir, name))
                    }
                    "custom.numpad." -> {
                        val dir = File(folder, LayoutType.NUMPAD.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("numpad")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.NUMPAD.name, name) }
                    }
                    "custom.numpad_landscape." -> {
                        val dir = File(folder, LayoutType.NUMPAD_LANDSCAPE.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("numpad_landscape")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.NUMPAD_LANDSCAPE.name, name) }
                    }
                    "custom.number." -> {
                        val dir = File(folder, LayoutType.NUMBER.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("number")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.NUMBER.name, name) }
                    }
                    "custom.phone." -> {
                        val dir = File(folder, LayoutType.PHONE.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("phone")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.PHONE.name, name) }
                    }
                    "custom.phone_symbols." -> {
                        val dir = File(folder, LayoutType.PHONE_SYMBOLS.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("phone_symbols")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.PHONE_SYMBOLS.name, name) }
                    }
                    "custom.number_row." -> {
                        val dir = File(folder, LayoutType.NUMBER_ROW.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("number_row")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.NUMBER_ROW.name, name) }
                    }
                    "custom.emoji_bottom_row." -> {
                        val dir = File(folder, LayoutType.EMOJI_BOTTOM.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("emoji_bottom_row")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.EMOJI_BOTTOM.name, name) }
                    }
                    "custom.clip_bottom_row." -> {
                        val dir = File(folder, LayoutType.CLIPBOARD_BOTTOM.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("clip_bottom_row")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.CLIPBOARD_BOTTOM.name, name) }
                    }
                    "custom.functional_keys." -> {
                        val dir = File(folder, LayoutType.FUNCTIONAL.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("functional_keys")}."
                        file.renameTo(File(dir, name))
                        prefs.edit { putString(Settings.PREF_LAYOUT_PREFIX + LayoutType.FUNCTIONAL.name, name) }
                    }
                    "custom.functional_keys_symbols." -> {
                        val dir = File(folder, LayoutType.FUNCTIONAL.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("functional_keys_symbols")}."
                        file.renameTo(File(dir, name))
                    }
                    "custom.functional_keys_symbols_shifted." -> {
                        val dir = File(folder, LayoutType.FUNCTIONAL.folder)
                        dir.mkdirs()
                        val name = "custom.${encodeBase36("functional_keys_symbols_shifted")}."
                        file.renameTo(File(dir, name))
                    }
                    else -> {
                        // main layouts
                        val dir = File(folder, LayoutType.MAIN.folder)
                        dir.mkdirs()
                        file.renameTo(File(dir, file.name))
                    }
                }
            }
            if (prefs.contains(Settings.PREF_ADDITIONAL_SUBTYPES))
                prefs.edit {
                    putString(
                        Settings.PREF_ADDITIONAL_SUBTYPES, prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, "")!!
                            .replace(":", Separators.SET)
                    )
                }
        }
        if (oldVersion <= 2304) {
            // rename layout files for latin scripts, and adjust layouts stored in prefs accordingly
            LayoutUtilsCustom.getLayoutFiles(LayoutType.MAIN, context).forEach {
                val locale = it.name.substringAfter("custom.").substringBefore(".").constructLocale()
                if (locale.script() != SCRIPT_LATIN) return@forEach
                // change language tag to SCRIPT_LATIN, but
                //  avoid overwriting if 2 layouts have a different language tag, but the same name
                val layoutDisplayName = LayoutUtilsCustom.getDisplayName(it.name)
                var newFile = File(it.parentFile!!, LayoutUtilsCustom.getLayoutName(layoutDisplayName, LayoutType.MAIN, locale))
                var i = 1
                while (newFile.exists()) // make sure name is not already in use, e.g. custom.en.abcd. and custom.it.abcd. would both be custom.Latn.abcd
                    newFile = File(it.parentFile!!, LayoutUtilsCustom.getLayoutName(layoutDisplayName + i++, LayoutType.MAIN, locale))
                it.renameTo(newFile)
                // modify prefs
                listOf(Settings.PREF_ENABLED_SUBTYPES, Settings.PREF_SELECTED_SUBTYPE, Settings.PREF_ADDITIONAL_SUBTYPES).forEach { key ->
                    val value = prefs.getString(key, "")!!
                    if (it.name in value)
                        prefs.edit { putString(key, value.replace(it.name, newFile.name)) }
                }
                LayoutUtilsCustom.onLayoutFileChanged()
            }
        }
        if (oldVersion <= 2305) {
            (prefs.all.keys.filter { it.startsWith(Settings.PREF_POPUP_KEYS_ORDER) || it.startsWith(Settings.PREF_POPUP_KEYS_HINT_ORDER) } +
                listOf(Settings.PREF_TOOLBAR_KEYS, Settings.PREF_PINNED_TOOLBAR_KEYS, Settings.PREF_CLIPBOARD_TOOLBAR_KEYS)).forEach {
                if (!prefs.contains(it)) return@forEach
                val newValue = prefs.getString(it, "")!!.replace(",", Separators.KV).replace(";", Separators.ENTRY)
                prefs.edit { putString(it, newValue) }
            }
            listOf(Settings.PREF_ENABLED_SUBTYPES, Settings.PREF_SELECTED_SUBTYPE, Settings.PREF_ADDITIONAL_SUBTYPES).forEach {
                if (!prefs.contains(it)) return@forEach
                val value = prefs.getString(it, "")!!.replace(":", Separators.SET)
                prefs.edit { putString(it, value) }
            }
            prefs.all.keys.filter { it.startsWith("secondary_locales_") }.forEach {
                val newValue = prefs.getString(it, "")!!.replace(";", Separators.KV)
                prefs.edit { putString(it, newValue) }
            }
        }
        if (oldVersion <= 2306) {
            // upgrade additional, enabled, and selected subtypes to same format of locale and (filtered) extra value
            if (prefs.contains(Settings.PREF_ADDITIONAL_SUBTYPES)) {
                val new = prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, "")!!
                    .split(Separators.SETS)
                    .filter { it.isNotEmpty() }
                    .mapNotNull { pref ->
                        val oldSplit = pref.split(Separators.SET)
                        if (oldSplit.size < 3) return@mapNotNull null
                        val languageTag = oldSplit[0]
                        val mainLayoutName = oldSplit[1]
                        val extraValue = oldSplit[2]
                        SettingsSubtype(
                            languageTag.constructLocale(),
                            ExtraValue.KEYBOARD_LAYOUT_SET + "=MAIN" + Separators.KV + mainLayoutName + "," + extraValue
                        ).toAdditionalSubtype().toSettingsSubtype().toPref()
                    }.joinToString(Separators.SETS)
                prefs.edit { putString(Settings.PREF_ADDITIONAL_SUBTYPES, new) }
            }
            listOf(Settings.PREF_ENABLED_SUBTYPES, Settings.PREF_SELECTED_SUBTYPE).forEach { key ->
                if (!prefs.contains(key)) return@forEach
                val resourceSubtypes = getResourceSubtypes(context.resources)
                val additionalSubtypeString = prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, Defaults.PREF_ADDITIONAL_SUBTYPES)!!
                val additionalSubtypes = SubtypeUtilsAdditional.createAdditionalSubtypes(additionalSubtypeString)
                val new = prefs.getString(key, "")!!.split(Separators.SETS).filter { it.isNotEmpty() }.joinToString(Separators.SETS) { pref ->
                    val oldSplit = pref.split(Separators.SET)
                    val languageTag = oldSplit[0]
                    if (oldSplit.size == 1)
                        return@joinToString resourceSubtypes.first { it.locale().language == languageTag.constructLocale().language }
                            .toSettingsSubtype().toPref()
                    val mainLayoutName = oldSplit[1]
                    // we now need more information than just locale and main layout name, get it from existing subtypes
                    val filtered = additionalSubtypes.filter {
                        it.locale().toLanguageTag() == languageTag && (it.mainLayoutNameOrQwerty()) == mainLayoutName
                    }
                    if (filtered.isNotEmpty())
                        return@joinToString filtered.first().toSettingsSubtype().toPref()
                    // find best matching resource subtype
                    val goodMatch = resourceSubtypes.filter {
                        it.locale().toLanguageTag() == languageTag && (it.mainLayoutNameOrQwerty()) == mainLayoutName
                    }
                    if (goodMatch.isNotEmpty())
                        return@joinToString goodMatch.first().toSettingsSubtype().toPref()
                    // not sure how we can get here, but better deal with it
                    val okMatch = resourceSubtypes.filter {
                        it.locale().language == languageTag.constructLocale().language && (it.mainLayoutNameOrQwerty()) == mainLayoutName
                    }
                    if (okMatch.isNotEmpty())
                        okMatch.first().toSettingsSubtype().toPref()
                    else resourceSubtypes.first { it.locale().language == languageTag.constructLocale().language }
                        .toSettingsSubtype().toPref()
                }
                prefs.edit { putString(key, new) }
            }
        }
        if (oldVersion <= 2307) {
            prefs.all.keys.forEach {
                if (!it.startsWith(Settings.PREF_POPUP_KEYS_ORDER) && !it.startsWith(Settings.PREF_POPUP_KEYS_HINT_ORDER))
                    return@forEach
                prefs.edit { putString(it, prefs.getString(it, "")!!.replace("popup_keys_", "")) }
            }
        }
        if (oldVersion <= 2308) {
            SubtypeSettings.reloadEnabledSubtypes(context)
            prefs.all.keys.toList().forEach { key ->
                if (key.startsWith(Settings.PREF_POPUP_KEYS_ORDER+"_")) {
                    val locale = key.substringAfter(Settings.PREF_POPUP_KEYS_ORDER+"_").constructLocale()
                    SubtypeSettings.getEnabledSubtypes().forEach {
                        if (it.locale() == locale && !SubtypeSettings.isAdditionalSubtype(it)) {
                            SubtypeUtilsAdditional.changeAdditionalSubtype(it.toSettingsSubtype(), it.toSettingsSubtype(), context)
                        }
                    }
                    val additional = prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, "")!!
                    additional.split(Separators.SETS).filter { it.isNotEmpty() }.forEach inner@{
                        val subtype = it.toSettingsSubtype()
                        if (subtype.locale != locale) return@inner
                        val newSubtype = subtype.with(ExtraValue.POPUP_ORDER, prefs.getString(key, ""))
                        SubtypeUtilsAdditional.changeAdditionalSubtype(subtype, newSubtype, context)
                    }
                    prefs.edit { remove(key) }
                }
                if (key.startsWith(Settings.PREF_POPUP_KEYS_HINT_ORDER+"_")) {
                    val locale = key.substringAfter(Settings.PREF_POPUP_KEYS_HINT_ORDER+"_").constructLocale()
                    SubtypeSettings.getEnabledSubtypes().forEach {
                        if (it.locale() == locale && !SubtypeSettings.isAdditionalSubtype(it)) {
                            SubtypeUtilsAdditional.changeAdditionalSubtype(it.toSettingsSubtype(), it.toSettingsSubtype(), context)
                        }
                    }
                    val additional = prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, "")!!
                    additional.split(Separators.SETS).filter { it.isNotEmpty() }.forEach inner@{
                        val subtype = it.toSettingsSubtype()
                        if (subtype.locale != locale) return@inner
                        val newSubtype = subtype.with(ExtraValue.HINT_ORDER, prefs.getString(key, ""))
                        SubtypeUtilsAdditional.changeAdditionalSubtype(subtype, newSubtype, context)
                    }
                    prefs.edit { remove(key) }
                }
                if (key.startsWith("secondary_locales_")) {
                    val locale = key.substringAfter("secondary_locales_").constructLocale()
                    SubtypeSettings.getEnabledSubtypes().forEach {
                        if (it.locale() == locale && !SubtypeSettings.isAdditionalSubtype(it)) {
                            SubtypeUtilsAdditional.changeAdditionalSubtype(it.toSettingsSubtype(), it.toSettingsSubtype(), context)
                        }
                    }
                    val additional = prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, "")!!
                    val secondaryLocales = prefs.getString(key, "")!!.split(Separators.KV).filter { it.isNotBlank() }.joinToString(Separators.KV)
                    additional.split(Separators.SETS).filter { it.isNotEmpty() }.forEach inner@{
                        val subtype = it.toSettingsSubtype()
                        if (subtype.locale != locale) return@inner
                        val newSubtype = subtype.with(ExtraValue.SECONDARY_LOCALES, secondaryLocales)
                        SubtypeUtilsAdditional.changeAdditionalSubtype(subtype, newSubtype, context)
                    }
                    prefs.edit { remove(key) }
                }
            }
        }
        if (oldVersion <= 2309) {
            if (prefs.contains("auto_correction_confidence")) {
                val value = when (prefs.getString("auto_correction_confidence", "0")) {
                    "1" -> 0.067f
                    "2" -> -1f
                    else -> 0.185f
                }
                prefs.edit { remove("auto_correction_confidence").putFloat("auto_correct_threshold", value) }
            }
        }
        if (oldVersion <= 2310) {
            listOf(
                Settings.PREF_ENABLED_SUBTYPES,
                Settings.PREF_SELECTED_SUBTYPE,
                Settings.PREF_ADDITIONAL_SUBTYPES
            ).forEach { key ->
                val value = prefs.getString(key, "")!!
                if ("bengali," in value) {
                    prefs.edit { putString(key, value.replace("bengali,", "bengali_inscript,")) }
                }
            }
        }
        if (oldVersion <= 3001 && prefs.getInt(Settings.PREF_CLIPBOARD_HISTORY_RETENTION_TIME, Defaults.PREF_CLIPBOARD_HISTORY_RETENTION_TIME) <= 0) {
            prefs.edit { putInt(Settings.PREF_CLIPBOARD_HISTORY_RETENTION_TIME, 121) }
        }
        if (oldVersion <= 3002) {
            prefs.all.filterKeys { it.startsWith(Settings.PREF_USER_ALL_COLORS_PREFIX) }.forEach {
                val oldValue = prefs.getString(it.key, "")!!
                if ("KEY_PREVIEW" !in oldValue) return@forEach
                val newValue = oldValue.replace("KEY_PREVIEW", "KEY_PREVIEW_BACKGROUND")
                prefs.edit { putString(it.key, newValue) }
            }
        }
        if (oldVersion <= 3101) {
            @SuppressLint("UseKtx") val e = prefs.edit()
            prefs.all.toMap().forEach { (key, value) ->
                if (key == "side_padding_scale") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_SIDE_PADDING_SCALE_PREFIX, 0, 2), value as Float)
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_SIDE_PADDING_SCALE_PREFIX, 2, 2), value)
                } else if (key == "side_padding_scale_landscape") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_SIDE_PADDING_SCALE_PREFIX, 1, 2), value as Float)
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_SIDE_PADDING_SCALE_PREFIX, 3, 2), value)
                } else if (key == "bottom_padding_scale") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, 0, 1), value as Float)
                } else if (key == "bottom_padding_scale_landscape") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, 1, 1), value as Float)
                } else if (key == "split_spacer_scale") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, 0, 1), value as Float)
                } else if (key == "split_spacer_scale_landscape") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, 1, 1), value as Float)
                } else if (key == "one_handed_mode_enabled_p_true") {
                    e.putBoolean(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, 0, 2), value as Boolean)
                } else if (key == "one_handed_mode_enabled_p_false") {
                    e.putBoolean(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, 1, 2), value as Boolean)
                } else if (key == "one_handed_mode_scale_p_true") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_SCALE_PREFIX, 0, 2), value as Float)
                } else if (key == "one_handed_mode_scale_p_false") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_SCALE_PREFIX, 1, 2), value as Float)
                } else if (key == "one_handed_mode_gravity_p_true") {
                    e.putInt(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_GRAVITY_PREFIX, 0, 2), value as Int)
                } else if (key == "one_handed_mode_gravity_p_false") {
                    e.putInt(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_GRAVITY_PREFIX, 1, 2), value as Int)
                } else if (key == "keyboard_height_scale") {
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, 1, 1), value as Float)
                    e.putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, 1, 1), value)
                } else {
                    if (key == Settings.PREF_ADDITIONAL_SUBTYPES || key == Settings.PREF_ENABLED_SUBTYPES) {
                        val subtypes = prefs.getString(key, "")!!.split(Separators.SETS).filter { it.isNotEmpty() }.map {
                            val st = it.toSettingsSubtype()
                            if (st.locale.language == "ko") st.with(ExtraValue.COMBINING_RULES, "hangul")
                            else st
                        }
                        e.putString(key, subtypes.joinToString(Separators.SETS) { it.toPref() })
                    } else if (key == Settings.PREF_SELECTED_SUBTYPE) {
                        val subtype = prefs.getString(key, "")!!.toSettingsSubtype()
                        if (subtype.locale.language == "ko")
                            e.putString(key, subtype.with(ExtraValue.COMBINING_RULES, "hangul").toPref())
                    }
                    return@forEach
                }
                e.remove(key)
            }
            e.apply()
        }
        if (oldVersion <= 3201) {
            prefs.edit {
                putBoolean(Settings.PREF_SUGGEST_PUNCTUATION,
                    !prefs.getBoolean(Settings.PREF_BIGRAM_PREDICTIONS, Defaults.PREF_BIGRAM_PREDICTIONS))
            }
        }
        if (oldVersion <= 3901) {
            prefs.edit {
                val prefixes2 = listOf(Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX,
                    Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, Settings.PREF_BOTTOM_ROW_SCALE_PREFIX)
                prefixes2.forEach { prefix ->
                    for (i in 0..1) {
                        val key = createPrefKeyForBooleanSettings(prefix, i, 1)
                        if (prefs.contains(key)) {
                            val newKey = createPrefKeyForBooleanSettings(prefix, i, 2)
                            putFloat(newKey, prefs.getFloat(key, 0f))
                            remove(key)
                        }
                    }
                }
                val prefixes3 = listOf(Settings.PREF_SIDE_PADDING_SCALE_PREFIX, Settings.PREF_ONE_HANDED_SCALE_PREFIX)
                prefixes3.forEach { prefix ->
                    for (i in 0..3) {
                        val key = createPrefKeyForBooleanSettings(prefix, i, 2)
                        if (prefs.contains(key)) {
                            val newKey = createPrefKeyForBooleanSettings(prefix, i, 3)
                            putFloat(newKey, prefs.getFloat(key, 0f))
                            remove(key)
                        }
                    }
                }
                for (i in 0..3) {
                    val keyA = createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, i, 2)
                    val keyB = createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_GRAVITY_PREFIX, i, 2)
                    if (prefs.contains(keyA)) {
                        val newKey = createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, i, 3)
                        putBoolean(newKey, prefs.getBoolean(keyA, false))
                        remove(keyA)
                    }
                    if (prefs.contains(keyB)) {
                        val newKey = createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_GRAVITY_PREFIX, i, 3)
                        putInt(newKey, prefs.getInt(keyB, 0))
                        remove(keyB)
                    }
                }
            }
            prefs.edit {
                if (prefs.contains(Settings.PREF_SPACE_HORIZONTAL_SWIPE))
                    putString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, prefs.getString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, "")!!.uppercase())
                if (prefs.contains(Settings.PREF_SPACE_VERTICAL_SWIPE))
                    putString(Settings.PREF_SPACE_VERTICAL_SWIPE, prefs.getString(Settings.PREF_SPACE_VERTICAL_SWIPE, "")!!.uppercase())
            }
            if (prefs.contains("auto_correct_threshold")) {
                val newValue = when (prefs.getFloat("auto_correct_threshold", 0f)) {
                    in -2f..0f -> 1f
                    in 0f..0.1f -> 0.65f
                    else -> 0.24f
                }
                prefs.edit {
                    remove("auto_correct_threshold")
                    putFloat(Settings.PREF_AUTO_CORRECT_CONFIDENCE, newValue)
                }
            }
            prefs.edit {
                if (!prefs.getBoolean("narrow_key_gaps", false) && !Settings.getInstance().isTablet) {
                    putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEY_GAP_SCALE_PREFIX, 0, 2), 1.75f)
                    putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEY_GAP_SCALE_PREFIX, 1, 2), 1.1f)
                    putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEY_GAP_SCALE_PREFIX, 2, 2), 1.75f)
                    putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEY_GAP_SCALE_PREFIX, 3, 2), 1.1f)
                }
                remove("narrow_key_gaps")
            }
        }
        if (oldVersion <= 4005) {
            if (prefs.contains("emoji_recent_keys")) {
                val old = JsonUtils.jsonStrToList(prefs.getString("emoji_recent_keys", ""))
                    .mapNotNull { it as? String ?: (it as? Int)?.let { StringUtils.newSingleCodePointString(it) } }
                RecentEmojis.set(old)
                prefs.edit { remove("emoji_recent_keys")  }
            }
        }
    }

    // old variant for old folder structure
    private fun getCustomLayoutFile(layoutName: String, context: Context): File =
        File(File(DeviceProtectedUtils.getFilesDir(context), "layouts"), layoutName)
}
