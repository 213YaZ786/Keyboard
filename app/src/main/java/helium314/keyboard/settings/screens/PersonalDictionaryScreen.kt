// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.provider.UserDictionary
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.LocaleUtils.localizedDisplayName
import helium314.keyboard.latin.personalization.Learned
import helium314.keyboard.latin.personalization.LearnedWord
import helium314.keyboard.latin.personalization.LearnedWords
import helium314.keyboard.latin.personalization.Phrase
import helium314.keyboard.latin.personalization.UserLearnedWords
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.component.EmptyZone
import helium314.keyboard.latin.ui.component.FloatingAction
import helium314.keyboard.latin.ui.component.HoldAction
import helium314.keyboard.latin.ui.component.HoldMenu
import helium314.keyboard.latin.ui.component.ListCapsule
import helium314.keyboard.latin.ui.component.LoadingMark
import helium314.keyboard.latin.ui.component.PageGutter
import helium314.keyboard.latin.ui.component.QuietButton
import helium314.keyboard.latin.ui.component.SwipeAction
import helium314.keyboard.latin.ui.component.SwipeRow
import helium314.keyboard.latin.ui.component.WholeText
import helium314.keyboard.latin.ui.component.ZoneSurface
import helium314.keyboard.latin.ui.component.rememberHaptics
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.icon.AppIcons
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.DropDownField
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.dialogs.DeleteLearnedWordsDialog
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

/** A language's words: those learned, the phrases, those saved. Every language together has no history, only saved words. */
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/screens/PersonalDictionaryScreen.kt#PersonalDictionaryScreen
@Composable
fun PersonalDictionaryScreen(
    onClickBack: () -> Unit,
    locale: Locale?,
    learnedWords: LearnedWords? = null, // the language's own history when null
) {
    val ctx = LocalContext.current
    var part by rememberSaveable { mutableIntStateOf(if (locale == null) SAVED else LEARNED) }
    val history = rememberHistory(locale, learnedWords)
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    val words = if (part == SAVED) getAll(locale, ctx) else emptyList()
    var selectedWord: Word? by remember { mutableStateOf(null) }
    var learnedWord: LearnedWord? by remember { mutableStateOf(null) }
    SearchScreen(
        header = if (locale == null) null else { ->
            Column {
                SingleSelectConnectedButtonGroupSample(PARTS, part) { part = it }
                if (part != SAVED) LearningSettings(part != LEARNED, history.enabled)
            }
        },
        list = if (part == SAVED) null else { term ->
            FoldersContent(part != LEARNED, history, term, onToggle = { learnedWord = it }, onDelete = { showDeleteDialog = true },
                onSave = {
                    if (!doesWordExist(it.word, locale, ctx))
                        UserDictionary.Words.addWord(ctx, it.word, WEIGHT_FOR_USER_DICTIONARY_ADDS, null, locale)
                    history.onItemSaved(it)
                })
        },
        onClickBack = onClickBack,
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WholeText(stringResource(R.string.edit_personal_dictionary), LocalTextStyle.current)
                Text(
                    locale.getLocaleDisplayNameForUserDictSettings(LocalContext.current),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        // the extended button's height (56 dp) and Material's FabSpacing (16 dp) on each side of it, so the last rows clear it
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Scaffold.kt#FabSpacing
        bottomInset = if (part == SAVED) 56.dp + PageGutter * 2 else 0.dp,
        empty = {
            // no word yet: the page's extended Add button is the one way to add a word, so no action here
            EmptyZone(
                title = stringResource(R.string.personal_dictionary_empty),
                message = "",
                modifier = Modifier.fillMaxSize()
            )
        },
        filteredItems = { term ->
            // we could maybe to this using a query and getting items by position
            // requires adjusting the SearchScreen, likely not worth the effort
            words.filter { it.word.startsWith(term, true) || it.shortcut?.startsWith(term, true) == true }
        },
        // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/screens/PersonalDictionaryScreen.kt#PersonalDictionaryScreen
        itemContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedWord = it }
                    .padding(vertical = 6.dp, horizontal = 16.dp)
            ) {
                Column {
                    Text(it.word, style = MaterialTheme.typography.bodyLarge)
                    // the shortcut only when there is one, no weight, as LineageOS's UserDictionarySettings (MyAdapter's view binder)
                    if (!it.shortcut.isNullOrEmpty())
                        Text(it.shortcut,style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.user_dict_settings_edit_dialog_title))
            }
        }
    )
    if (selectedWord != null) {
        EditWordDialog(selectedWord!!, locale) { selectedWord = null }
    }
    learnedWord?.let { word ->
        EditWordDialog(
            Word(word.word, null, null), locale,
            onLearned = { saved ->
                if (saved == word.word) history.onItemSaved(word)
                else history.onItemDeleted(word) // forgotten, or its spelling corrected
            }
        ) { learnedWord = null }
    }
    if (showDeleteDialog)
        DeleteLearnedWordsDialog(onDeleted = history::clear) { showDeleteDialog = false }
    if (part != SAVED) return
    // Material's FabSpacing, 16 dp from the edges (the kit's PageGutter)
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Scaffold.kt#FabSpacing
    ExtendedFloatingActionButton(
        onClick = { selectedWord = Word("", null, null) },
        text = { Text(stringResource(R.string.user_dict_add_word_button)) },
        icon = { Icon(painter = painterResource(R.drawable.ic_edit), stringResource(R.string.user_dict_add_word_button)) },
        modifier = Modifier.wrapContentSize(Alignment.BottomEnd).padding(all = PageGutter)
            .then(Modifier.safeDrawingPadding())
    )
}

/** A learned word or phrase, its long press as Frontr's folder: HoldMenu, the row drawn again as `held`; the same on its swipe. */
// https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FolderZone
@Composable
private fun FolderZone(name: String, timestamp: Int, onDelete: () -> Unit, onSave: (() -> Unit)?, onToggle: (() -> Unit)?) {
    val haptics = rememberHaptics()
    val forget = stringResource(R.string.forget)
    val save = stringResource(R.string.save)
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var menuOpen by remember { mutableStateOf(false) }
    val onHold = {
        haptics.firm()
        menuOpen = true
    }
    if (menuOpen) {
        val widthDp = with(LocalDensity.current) { bounds.width.toDp() }
        HoldMenu(
            bounds = bounds,
            actions = listOfNotNull(
                onSave?.let { HoldAction(AppIcons.CheckCircle, save, run = it) },
                HoldAction(AppIcons.Close, forget, danger = true, run = onDelete)
            ),
            onDismiss = { menuOpen = false }
        ) {
            Box(Modifier.width(widthDp)) { FolderBody(name, timestamp, {}, {}, {}) }
        }
    }
    Box(
        Modifier
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .graphicsLayer { alpha = if (menuOpen) 0f else 1f }
    ) {
        SwipeRow(
            start = onSave?.let { SwipeAction(AppIcons.CheckCircle, save, removes = true, run = it) },
            end = SwipeAction(AppIcons.Close, forget, danger = true, run = onDelete)
        ) {
            FolderBody(name, timestamp, onToggle ?: onHold, onHold, onDelete)
        }
    }
}

/** Its name, its last use and the cross that forgets it, on the list capsule. */
// https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FolderBody
@Composable
private fun FolderBody(name: String, timestamp: Int, onToggle: () -> Unit, onHold: () -> Unit, onDelete: () -> Unit) {
    ListCapsule(
        modifier = Modifier.fillMaxWidth(),
        onClick = onToggle,
        onLongClick = onHold,
        end = { FloatingAction(AppIcons.Close, stringResource(R.string.forget), onDelete) }
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto))
        // "Used today", "Used yesterday", else the day by the phone's own format; nothing when the time is not known
        val millis = timestamp * 1000L
        if (timestamp > 0) Text(
            when {
                DateUtils.isToday(millis) -> stringResource(R.string.used_today)
                DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.used_yesterday)
                else -> stringResource(R.string.used_on, DateUtils.formatDateTime(LocalContext.current, millis, DateUtils.FORMAT_SHOW_DATE))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val LEARNED = 0
private const val SAVED = 2
private val PARTS = listOf(R.string.learned_part, R.string.phrases_part, R.string.saved_part)

/** The words of a phrase as they were written, those that lead to it included. */
private val Phrase.words get() = (key + value).joinToString(" ")

/** The learned words of the page: KeePassDX's persisted items, one gone from the list at once and then from what keeps it. */
// https://raw.githubusercontent.com/Kunzisoft/KeePassDX/master/app/src/main/java/com/kunzisoft/keepass/settings/preferencedialogfragment/AutofillBlocklistPreferenceDialogFragmentCompat.kt#onItemDeleted
private class History(private val persistedItems: LearnedWords?, private val scope: CoroutineScope) {
    var enabled by mutableStateOf(true)
    /** Null while they are read. */
    var items: Result<Learned>? by mutableStateOf(null)
        private set

    fun reload() {
        items = null
        scope.launch { items = if (enabled && persistedItems != null) persistedItems.getLearned() else Result.success(Learned(emptyList(), emptyList())) }
    }

    private fun replaceItems(change: (Learned) -> Learned) {
        items = items?.map(change)
    }

    // read again only when it could not be forgotten
    fun onItemDeleted(item: LearnedWord) {
        replaceItems { it.copy(it.words - item, it.phrases.filterNot { phrase -> item.word in phrase.key || item.word in phrase.value }) }
        scope.launch { if (persistedItems?.removeWord(item.word)?.isSuccess != true) reload() }
    }

    fun onItemDeleted(item: Phrase) {
        replaceItems { it.copy(phrases = it.phrases - item) }
        scope.launch { if (persistedItems?.removePhrase(item)?.isSuccess != true) reload() }
    }

    fun onItemSaved(item: LearnedWord) = replaceItems { it.copy(words = it.words - item) }

    fun clear() = replaceItems { Learned(emptyList(), emptyList()) }
}

// https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/screens/TextCorrectionScreen.kt#TextCorrectionScreen
// not ported: TextCorrectionScreen (in app/src/main/java/helium314/keyboard/settings/screens/TextCorrectionScreen.kt#TextCorrectionScreen)
@Composable
private fun rememberHistory(locale: Locale?, learnedWords: LearnedWords?): History {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = ctx.prefs()
    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    val enabled = prefs.getBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS)
    val history = remember(locale, learnedWords) {
        History(learnedWords ?: locale?.let { UserLearnedWords(ctx.applicationContext, it) }, scope)
    }
    LaunchedEffect(history, enabled) {
        history.enabled = enabled
        history.reload()
    }
    return history
}

/** The settings of the learned words or of the phrases, in one zone above them: the page's list of keys, as TextCorrectionScreen's. */
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/screens/TextCorrectionScreen.kt#TextCorrectionScreen
// not ported: TextCorrectionScreen (in app/src/main/java/helium314/keyboard/settings/screens/TextCorrectionScreen.kt#TextCorrectionScreen)
@Composable
private fun LearningSettings(phrases: Boolean, learning: Boolean) {
    val items = listOfNotNull(
        if (phrases) null else Settings.PREF_KEY_USE_PERSONALIZED_DICTS,
        if (learning && !phrases) Settings.PREF_NEVER_LEARN_APPS else null,
        if (learning && phrases) Settings.PREF_SUGGEST_PHRASES else null,
    )
    if (items.isEmpty()) return
    ZoneSurface(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column {
            items.forEach {
                if (it == Settings.PREF_KEY_USE_PERSONALIZED_DICTS)
                    PersonalizedDictsPreference(stringResource(R.string.learn_as_i_type), stringResource(R.string.learn_as_i_type_summary))
                else SettingsActivity.settingsContainer[it]?.Preference()
            }
        }
    }
}

/** The learned words, or the phrases, each on its zone. */
// https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FoldersContent
private fun LazyListScope.FoldersContent(
    phrases: Boolean,
    history: History,
    searchText: String,
    onToggle: (LearnedWord) -> Unit,
    onSave: (LearnedWord) -> Unit,
    onDelete: () -> Unit,
) {
    val off = R.string.learning_off.takeUnless { history.enabled }
    if (phrases) learnedItems(
        history.items?.map { it.phrases.filter { phrase -> phrase.words.contains(searchText, true) } }, searchText,
        off ?: R.string.learned_phrases_empty, history::reload, onDelete, key = { it.words }
    ) { phrase ->
        FolderZone(
            name = phrase.words,
            timestamp = phrase.last_access_time,
            onDelete = { history.onItemDeleted(phrase) },
            onSave = null,
            onToggle = null
        )
    } else learnedItems(
        history.items?.map { it.words.filter { word -> word.word.startsWith(searchText, true) } }, searchText,
        off ?: R.string.learned_words_empty, history::reload, onDelete, key = { it.word }
    ) { word ->
        FolderZone(
            name = word.word,
            timestamp = word.timestamp,
            onDelete = { history.onItemDeleted(word) },
            onSave = { onSave(word) },
            onToggle = { onToggle(word) }
        )
    }
}

/**
 * What was learned, in SearchScreen's own list: a mark while it is read, a failure said with its way out, the empty
 * state, "No results", then the items and, under them, the way to forget them all.
 */
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/SearchScreen.kt#SearchScreen
// not ported: SearchScreen (in app/src/main/java/helium314/keyboard/settings/SearchScreen.kt#SearchScreen)
private fun <T : Any> LazyListScope.learnedItems(
    filteredItems: Result<List<T>>?,
    searchText: String,
    @StringRes empty: Int,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    key: (T) -> String,
    itemContent: @Composable (T) -> Unit,
) {
    val items = filteredItems?.getOrNull()
    if (items.isNullOrEmpty()) {
        item(key = "empty") {
            if (filteredItems == null)
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { LoadingMark() }
            else if (filteredItems.isFailure)
                EmptyZone(
                    title = stringResource(R.string.learned_words_unread), message = "",
                    actionLabel = stringResource(R.string.try_again), onAction = onRetry
                )
            else EmptyZone(title = stringResource(if (searchText.isBlank()) empty else R.string.search_no_results), message = "")
        }
        return
    }
    items(items, key = { "item " + key(it) }) { itemContent(it) }
    if (searchText.isBlank()) item(key = "delete") {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
            QuietButton(onClick = onDelete) { Text(stringResource(R.string.forget_all), color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** Material's connected buttons, one chosen; too wide for one line at a large text size, they wrap. */
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/samples/src/main/java/androidx/compose/material3/samples/ButtonGroupSamples.kt#SingleSelectConnectedButtonGroupSample
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SingleSelectConnectedButtonGroupSample(options: List<Int>, selectedIndex: Int, onCheckedChange: (Int) -> Unit) {
    val haptics = rememberHaptics()
    val containerColor = LocalGlass.current?.zoneTint ?: MaterialTheme.colorScheme.surfaceContainer
    FlowRow(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            ToggleButton(
                checked = selectedIndex == index,
                onCheckedChange = {
                    haptics.tick()
                    onCheckedChange(index)
                },
                shapes =
                    when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                colors = ToggleButtonDefaults.colors(containerColor = containerColor),
                contentPadding = PaddingValues(horizontal = 8.dp), // the three names on one line at 200 % too
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(stringResource(label), softWrap = false) // whole, so the row breaks between two buttons
            }
        }
    }
}

/** [onLearned]: the word comes from the history, in no personal dictionary yet; told the word saved, or null to forget it. */
@Composable
private fun EditWordDialog(word: Word, locale: Locale?, onLearned: ((String?) -> Unit)? = null, onDismissRequest: () -> Unit) {
    val ctx = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var newWord by remember { mutableStateOf(word) }
    var newLocale by remember { mutableStateOf(locale) }
    val wordValid = (newWord.word == word.word && locale == newLocale) || !doesWordExist(newWord.word, newLocale, ctx)
    fun save() {
        if (onLearned != null || newWord != word || locale != newLocale) {
            if (onLearned == null) deleteWord(word, locale, ctx.contentResolver)
            val saveWeight = newWord.weight ?: WEIGHT_FOR_USER_DICTIONARY_ADDS
            UserDictionary.Words.addWord(ctx, newWord.word, saveWeight, newWord.shortcut, newLocale)
            onLearned?.invoke(newWord.word)
        }
    }
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { save() },
        checkOk = { newWord.word.isNotBlank() && wordValid },
        confirmButtonText = stringResource(R.string.save),
        neutralButtonText = stringResource(if (onLearned == null) R.string.delete else R.string.forget),
        onNeutral = {
            if (onLearned != null) onLearned(null)
            else deleteWord(word, locale, ctx.contentResolver) // delete the originally selected word
            onDismissRequest()
        },
        title = {
            Column {
                Text(stringResource(R.string.user_dict_settings_edit_dialog_title))
                Text(
                    locale.getLocaleDisplayNameForUserDictSettings(ctx),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        content = {
            LaunchedEffect(word) {
                if (word.word == "" && word.weight == null && word.shortcut == null)
                    focusRequester.requestFocus() // user clicked add word
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    value = newWord.word,
                    onValueChange = { newWord = newWord.copy(word = it) },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    singleLine = true,
                    label = { Text(stringResource(R.string.user_dict_settings_add_word_hint))},
                    keyboardActions = KeyboardActions {
                        if (newWord.word.isNotBlank() && wordValid) {
                            save()
                            onDismissRequest()
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.user_dict_settings_add_shortcut_option_name), Modifier.fillMaxWidth(0.3f))
                    TextField(
                        value = newWord.shortcut ?: "",
                        onValueChange = { newWord = newWord.copy(shortcut = it.ifBlank { null }) },
                        label = { Text(stringResource(R.string.user_dict_settings_add_shortcut_hint))},
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.user_dict_settings_add_weight_value), Modifier.fillMaxWidth(0.3f))
                    TextField(
                        newWord.weight?.toString() ?: "",
                        {
                            if (it.isBlank())
                                newWord = newWord.copy(weight = null)
                            else if ((it.toIntOrNull() ?: -1) in 0..255)
                                newWord = newWord.copy(weight = it.toInt())
                        },
                        label = { Text(WEIGHT_FOR_USER_DICTIONARY_ADDS.toString()) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.user_dict_settings_add_locale_option_name), Modifier.fillMaxWidth(0.3f))
                    DropDownField(
                        items = getSpecificallySortedLocales(locale),
                        selectedItem = newLocale,
                        onSelected = { newLocale = it },
                    ) {
                        Text(it.getLocaleDisplayNameForUserDictSettings(ctx))
                    }
                }
                if (!wordValid)
                    Text(
                        stringResource(R.string.user_dict_word_already_present, newLocale.getLocaleDisplayNameForUserDictSettings(ctx)),
                        color = MaterialTheme.colorScheme.error
                    )
            }
        }
    )
}

private fun deleteWord(wordDetails: Word, locale: Locale?, resolver: ContentResolver) {
    val (word, shortcut, weightInt) = wordDetails
    val weight = weightInt.toString()
    if (shortcut.isNullOrBlank()) {
        if (locale == null) {
            resolver.delete(
                UserDictionary.Words.CONTENT_URI, DELETE_SELECTION_WITHOUT_SHORTCUT_AND_WITH_ALL_LOCALES,
                arrayOf(word, weight)
            )
        } else {
            resolver.delete( // requires use of locale string for interaction with Android system
                UserDictionary.Words.CONTENT_URI, DELETE_SELECTION_WITHOUT_SHORTCUT_AND_WITH_LOCALE,
                arrayOf(word, weight, locale.toString())
            )
        }
    } else {
        if (locale == null) {
            resolver.delete(
                UserDictionary.Words.CONTENT_URI, DELETE_SELECTION_WITH_SHORTCUT_AND_WITH_ALL_LOCALES,
                arrayOf(word, shortcut, weight)
            )
        } else {
            resolver.delete( // requires use of locale string for interaction with Android system
                UserDictionary.Words.CONTENT_URI, DELETE_SELECTION_WITH_SHORTCUT_AND_WITH_LOCALE,
                arrayOf(word, shortcut, weight, locale.toString())
            )
        }
    }
}

private fun doesWordExist(word: String, locale: Locale?, context: Context): Boolean {
    val hasWordProjection = arrayOf(UserDictionary.Words.WORD, UserDictionary.Words.LOCALE)

    val select: String
    val selectArgs: Array<String>?
    if (locale == null) {
        select = "${UserDictionary.Words.WORD}=? AND ${UserDictionary.Words.LOCALE} is null"
        selectArgs = arrayOf(word)
    } else {
        select = "${UserDictionary.Words.WORD}=? AND ${UserDictionary.Words.LOCALE}=?"
        // requires use of locale string (as opposed to more useful language tag) for interaction with Android system
        selectArgs = arrayOf(word, locale.toString())
    }
    val cursor = context.contentResolver.query(UserDictionary.Words.CONTENT_URI, hasWordProjection, select, selectArgs, null)
    cursor.use {
        if (null == it) return false
        return it.count > 0
    }
}

private fun getSpecificallySortedLocales(firstLocale: Locale?): List<Locale?> {
    val list: MutableList<Locale?> = getSortedDictionaryLocales().toMutableList()
    list.remove(firstLocale)
    list.remove(null)
    list.add(0, firstLocale)
    if (firstLocale != null)
        list.add(null)
    return list
}

fun Locale?.getLocaleDisplayNameForUserDictSettings(context: Context) =
    this?.localizedDisplayName(context.resources) ?: context.resources.getString(R.string.user_dict_settings_all_languages)

// weight is frequency but different name towards user
private data class Word(val word: String, val shortcut: String?, val weight: Int?)

// getting all words instead of reading directly cursor, because filteredItems expects a list
private fun getAll(locale: Locale?, context: Context): List<Word> {
    val cursor = createCursor(locale, context) ?: return emptyList()

    if (!cursor.moveToFirst()) return emptyList()
    val result = mutableListOf<Word>()
    val wordIndex = cursor.getColumnIndexOrThrow(UserDictionary.Words.WORD)
    val shortcutIndex = cursor.getColumnIndexOrThrow(UserDictionary.Words.SHORTCUT)
    val frequencyIndex = cursor.getColumnIndexOrThrow(UserDictionary.Words.FREQUENCY)
    while (!cursor.isAfterLast) {
        result.add(Word(cursor.getString(wordIndex), cursor.getString(shortcutIndex), cursor.getInt(frequencyIndex)))
        cursor.moveToNext()
    }
    cursor.close()
    return result
}

private fun createCursor(locale: Locale?, context: Context): Cursor? {
    // locale can be any of:
    // - An actual locale, for use of Locale#toString()
    // - The emptyLocale. This means we want a cursor returning words valid for all locales.

    // Note that this contrasts with the data inside the database, where NULL means "all
    // locales" and there should never be an empty string.
    // The confusion is called by the historical use of null for "all locales".

    val select: String
    val selectArgs: Array<String>?
    if (locale == null) {
        select = QUERY_SELECTION_ALL_LOCALES
        selectArgs = null
    } else {
        select = QUERY_SELECTION
        // requires use of locale string (as opposed to more useful language tag) for interaction with Android system
        selectArgs = arrayOf(locale.toString())
    }

    return context.contentResolver.query(
        UserDictionary.Words.CONTENT_URI, QUERY_PROJECTION, select, selectArgs, SORT_ORDER
    )
}

private val QUERY_PROJECTION =
    arrayOf(UserDictionary.Words._ID, UserDictionary.Words.WORD, UserDictionary.Words.SHORTCUT, UserDictionary.Words.FREQUENCY)
// Case-insensitive sort
private const val SORT_ORDER = "UPPER(" + UserDictionary.Words.WORD + ")"

// Either the locale is empty (means the word is applicable to all locales)
// or the word equals our current locale
private const val QUERY_SELECTION = UserDictionary.Words.LOCALE + "=?"
private const val QUERY_SELECTION_ALL_LOCALES = UserDictionary.Words.LOCALE + " is null"

private const val DELETE_SELECTION_WITH_SHORTCUT_AND_WITH_LOCALE = (UserDictionary.Words.WORD + "=? AND "
        + UserDictionary.Words.SHORTCUT + "=? AND "
        + UserDictionary.Words.FREQUENCY + "=? AND "
        + UserDictionary.Words.LOCALE + "=?")

private const val DELETE_SELECTION_WITH_SHORTCUT_AND_WITH_ALL_LOCALES = (UserDictionary.Words.WORD + "=? AND "
        + UserDictionary.Words.SHORTCUT + "=? AND "
        + UserDictionary.Words.FREQUENCY + "=? AND "
        + UserDictionary.Words.LOCALE + " is null")

private const val DELETE_SELECTION_WITHOUT_SHORTCUT_AND_WITH_LOCALE = (UserDictionary.Words.WORD + "=? AND "
        + UserDictionary.Words.SHORTCUT + " is null AND "
        + UserDictionary.Words.FREQUENCY + "=? AND "
        + UserDictionary.Words.LOCALE + "=? OR "

        + UserDictionary.Words.SHORTCUT + "='' AND "
        + UserDictionary.Words.FREQUENCY + "=? AND "
        + UserDictionary.Words.LOCALE + "=?")

private const val DELETE_SELECTION_WITHOUT_SHORTCUT_AND_WITH_ALL_LOCALES = (UserDictionary.Words.WORD + "=? AND "
        + UserDictionary.Words.SHORTCUT + " is null AND "
        + UserDictionary.Words.FREQUENCY + "=? AND "
        + UserDictionary.Words.LOCALE + " is null OR "

        + UserDictionary.Words.SHORTCUT + "='' AND "
        + UserDictionary.Words.FREQUENCY + "=? AND "
        + UserDictionary.Words.LOCALE + " is null")

private const val WEIGHT_FOR_USER_DICTIONARY_ADDS = 250
