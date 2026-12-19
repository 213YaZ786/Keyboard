// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens.gesturedata

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import helium314.keyboard.latin.ui.component.EmptyZone
import helium314.keyboard.latin.ui.component.GlassCheck
import helium314.keyboard.latin.ui.component.PageGutter
import helium314.keyboard.latin.ui.component.QuietButton
import helium314.keyboard.latin.ui.component.DropdownMenuGroup
import helium314.keyboard.latin.ui.component.DropdownMenuItem
import helium314.keyboard.latin.ui.component.FloatingAction
import helium314.keyboard.latin.ui.component.FloatingFrame
import helium314.keyboard.latin.ui.component.FloatingTop
import helium314.keyboard.latin.ui.component.GlassMenu
import helium314.keyboard.latin.ui.component.TitlePill
import helium314.keyboard.latin.ui.icon.AppIcons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.Links
import helium314.keyboard.latin.common.decapitalize
import helium314.keyboard.latin.utils.GestureData
import helium314.keyboard.latin.utils.GestureDataDao
import helium314.keyboard.latin.utils.GestureDataGatheringSettings
import helium314.keyboard.latin.utils.GestureDataInfo
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.dialogs.InfoDialog
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.text.DateFormat
import java.util.Date

// functionality for gesture data gathering as part of the NLNet Project https://nlnet.nl/project/GestureTyping/
// will be removed once the project is finished

@Composable
fun ReviewScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val dao = GestureDataDao.getInstance(ctx)
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var filter by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var gestureDataInfos by remember { mutableStateOf(listOf<GestureDataInfo>()) }

    // all that filtering stuff
    var sortByName: Boolean by rememberSaveable { mutableStateOf(false) }
    var reverseSort: Boolean by rememberSaveable { mutableStateOf(true) }
    var includeActive by rememberSaveable { mutableStateOf(false) }
    var includeBackground by rememberSaveable { mutableStateOf(true) }
    var includeExported by rememberSaveable { mutableStateOf(false) }
    var startDate: Long? by rememberSaveable { mutableStateOf(null) }
    var endDate: Long? by rememberSaveable { mutableStateOf(null) }
    fun setAndSortWords(infos: List<GestureDataInfo>) {
        gestureDataInfos = if (sortByName) {
            if (reverseSort) infos.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.targetWord })
            else infos.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.targetWord })
        } else {
            if (reverseSort) infos.sortedByDescending { it.timestamp }
            else infos.sortedBy { it.timestamp }
        }
    }
    fun reloadGestureDataInfos() {
        val infos = if (!includeActive && !includeBackground) emptyList() else dao?.filterInfos(
            filter.text.takeIf { it.isNotEmpty() },
            startDate,
            endDate,
            if (includeExported) null else false,
            if (includeActive && includeBackground) null else includeActive
        ).orEmpty()
        selected = emptyList() // unselect on filter changes
        setAndSortWords(infos)
    }
    LifecycleResumeEffect(Unit) {
        reloadGestureDataInfos()
        onPauseOrDispose {  }
    }
    Scaffold(
        containerColor = Color.Transparent, // Keyboard: glass ground behind
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        bottomBar = { BottomBar(
            if (selected.isNotEmpty()) selected.size else gestureDataInfos.size,
            sortByName,
            { sortByName = it },
            reverseSort,
            { reverseSort = it },
            {
                val toShare = if (selected.isEmpty()) gestureDataInfos else gestureDataInfos.filter { it.id in selected }
                val toIgnore = GestureDataGatheringSettings.getWordExclusions(ctx)
                toShare.filterNot { it.targetWord in toIgnore }.map { it.id }.take(10000)
            },
            ::reloadGestureDataInfos,
            {
                val ids = selected.ifEmpty { gestureDataInfos.map { it.id } }
                dao?.delete(ids, false, ctx)
                reloadGestureDataInfos()
            }
        )}
    ) { innerPadding ->
        @Composable fun dataColumn() {
            val wordListState = LazyListState()
            val scope = rememberCoroutineScope()
            LaunchedEffect(reverseSort, sortByName) {
                scope.launch {
                    if (gestureDataInfos.isNotEmpty())
                        wordListState.scrollToItem(0)
                }
            }
            CompositionLocalProvider(
                // bodyMedium, 14 sp: https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/TypeScaleTokens.kt#BodyMediumSize
                LocalTextStyle provides MaterialTheme.typography.bodyMedium
            ) {
                Text(stringResource(R.string.gesture_data_long_press_select_hint), Modifier.padding(horizontal = PageGutter))
            }
            val deleteJobs = remember { mutableMapOf<Long, Job>() }
            // nothing gathered, or nothing under the filter: the page says so, centred (no Add: the data comes from typing)
            if (gestureDataInfos.isEmpty()) EmptyZone(
                title = stringResource(R.string.gesture_data_empty),
                message = "",
                modifier = Modifier.fillMaxSize()
            ) else LazyColumn(state = wordListState) {
                items(gestureDataInfos, { it.id }) { item ->
                    val dismissState = rememberSwipeToDismissBoxState()
                    // todo: how to prevent SwipeToDismissBox from taking the EndToStart gesture? because of this we can't swipe up nicely...
                    //  in general it should be less sensitive to swiping the wrong direction
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromEndToStart = false,
                        gesturesEnabled = selected.isEmpty(),
                        onDismiss = {
                            deleteJobs[item.id] = scope.launch {
                                delay(4000)
                                dao?.delete(listOf(item.id), false, ctx)
                                gestureDataInfos = gestureDataInfos - item
                            }
                        },
                        backgroundContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.ic_bin), stringResource(R.string.delete))
                                val undoVisible = dismissState.progress == 1f && dismissState.settledValue == SwipeToDismissBoxValue.StartToEnd
                                QuietButton( // Keyboard: glass button
                                    onClick = {
                                        deleteJobs.remove(item.id)?.cancel()
                                        scope.launch { dismissState.reset() }
                                    },
                                    modifier = Modifier.alpha(if (undoVisible) 1f else 0f)
                                ) { Text(stringResource(R.string.undo)) }
                            }
                        },
                        content = {
                            GestureDataEntry(
                                item,
                                item.id in selected,
                                selected.isNotEmpty(),
                                { sel ->
                                    selected = if (!sel) selected.filterNot { it == item.id }
                                    else selected + item.id
                                },
                                {
                                    scope.launch {
                                        delay(20)
                                        reloadGestureDataInfos()
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
        @Composable fun controlColumn() {
            Column(Modifier.padding(horizontal = PageGutter)) {
                LaunchedEffect(filter, startDate, endDate, includeExported, reverseSort, includeActive, includeBackground) {
                    reloadGestureDataInfos()
                }
                LaunchedEffect(reverseSort, sortByName) {
                    setAndSortWords(gestureDataInfos)
                }
                var showDateRangePicker by remember { mutableStateOf(false) }
                val df = DateFormat.getDateInstance(DateFormat.SHORT)
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // allow regex in the filter?
                    TextField(
                        value = filter,
                        onValueChange = { filter = it},
                        modifier = Modifier.weight(0.7f),
                        label = { Text(stringResource(R.string.label_search_key)) },
                        keyboardOptions = KeyboardOptions(platformImeOptions = PlatformImeOptions("noBackground"))
                    )
                    Column(Modifier
                        .clickable { showDateRangePicker = true }
                        .weight(0.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.gesture_data_date_range), style = MaterialTheme.typography.bodyLarge)
                        if (startDate == null && endDate == null)
                            Text("-", style = MaterialTheme.typography.bodyMedium)
                        else {
                            Text(startDate?.let { df.format(Date(it)) }.toString(), style = MaterialTheme.typography.bodyMedium)
                            Text(endDate?.let { df.format(Date(it)) }.toString(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (showDateRangePicker)
                    DateRangePickerModal({ startDate = it.first; endDate = it.second }) { showDateRangePicker = false }
            }
        }

        // the floating top takes the TopAppBar's place, https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#L468-L519
        // like it, it is outside the scaffold's content, so the data column is not covered in the wide layout
        FloatingFrame(
            bottom = 0.dp,
            top = {
                TopBar(
                    onClickBack,
                    includeActive,
                    { includeActive = it },
                    includeBackground,
                    { includeBackground = it },
                    includeExported,
                    { includeExported = it }
                )
            }
        ) { floatingPadding ->
            Column(Modifier.padding(innerPadding).padding(top = floatingPadding.calculateTopPadding())) {
                controlColumn()
                HorizontalDivider()
                dataColumn()
            }
        }
    }
}

@Composable
private fun GestureDataEntry(
    gestureDataInfo: GestureDataInfo,
    selected: Boolean,
    anythingSelected: Boolean,
    onSelect: (Boolean) -> Unit,
    onExcludeWord: () -> Unit,
) {
    var showDetails by remember { mutableStateOf(false) }
    val modifier = if (!anythingSelected)
        Modifier.combinedClickable(
            onClick = { showDetails = true },
            onLongClick = { onSelect(true) },
        )
    else Modifier.selectable(
        selected = selected,
        onClick = { onSelect(!selected) },
    )
    Column(modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.background)
        .padding(vertical = 6.dp, horizontal = PageGutter)
    ) {
        Text(
            text = gestureDataInfo.targetWord,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        val infos = listOfNotNull(
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM)
                .format(Date(gestureDataInfo.timestamp)),
            if (gestureDataInfo.activeMode) stringResource(R.string.gesture_data_active).decapitalize(Locale.current.platformLocale) else null,
            if (gestureDataInfo.exported) stringResource(R.string.gesture_data_shared) else null
        ).joinToString(", ")
        CompositionLocalProvider(
            // bodyMedium, 14 sp: https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/TypeScaleTokens.kt#BodyMediumSize
            LocalTextStyle provides MaterialTheme.typography.bodyMedium,
            LocalContentColor provides if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Text(text = infos, modifier = Modifier.padding(top = 2.dp))
        }
    }
    if (showDetails) {
        val ctx = LocalContext.current
        val jsonData = GestureDataDao.getInstance(ctx)?.getJsonData(listOf(gestureDataInfo.id), ctx)?.firstOrNull()
        val data = runCatching { jsonData?.let { Json.decodeFromString<GestureData>(it) } }.getOrNull()
        if (data != null) {
            ThreeButtonAlertDialog(
                onDismissRequest = { showDetails = false },
                cancelButtonText = stringResource(R.string.dialog_close),
                onConfirmed = {},
                confirmButtonText = null,
                onNeutral = {
                    GestureDataGatheringSettings.addWordExclusion(ctx, gestureDataInfo.targetWord)
                    onExcludeWord()
                    showDetails = false
                },
                neutralButtonText = stringResource(R.string.gesture_data_background_exclude_words),
                title = { Text(gestureDataInfo.targetWord) },
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.gesture_data_background_dictionary, data.dictionaries.lastOrNull()?.let { "${it.type}:${it.language}" } ?: ""))
                        Text(stringResource(R.string.gesture_data_background_position, (data.suggestions.indexOfFirst { it.word.isNotEmpty() } + 1)))
                    }
                }
            )
        }
    }
}

@Composable
private fun BottomBar(
    wordcount: Int,
    sortByName: Boolean,
    setSortByName: (Boolean) -> Unit,
    reverseSort: Boolean,
    setReverseSort: (Boolean) -> Unit,
    getExportIds: () -> List<Long>,
    onChanged: () -> Unit,
    delete: () -> Unit
) {
    var showExportDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    BottomAppBar(
        actions = {
            val buttonColors = ButtonColors(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    { showDeleteDialog = true },
                    colors = buttonColors,
                    modifier = Modifier.weight(1f),
                    enabled = wordcount > 0
                ) {
                    Column {
                        Icon(
                            painterResource(R.drawable.ic_bin),
                            stringResource(R.string.delete),
                            Modifier.align(Alignment.CenterHorizontally).size(30.dp)
                        )
                        Text(stringResource(R.string.gesture_data_words_selected, wordcount))
                    }
                }
                Button(
                    { showExportDialog = true },
                    colors = buttonColors,
                    modifier = Modifier.weight(1f),
                    enabled = wordcount > 0
                ) {
                    Column {
                        Icon(
                            painterResource(R.drawable.ic_share),
                            "share",
                            Modifier.align(Alignment.CenterHorizontally).size(30.dp)
                        )
                        Text(stringResource(R.string.gesture_data_words_selected, wordcount))
                    }
                }
                IconButton(
                    onClick = {
                        if (sortByName) setReverseSort(!reverseSort)
                        else setSortByName(true)
                    }
                ) {
                    Icon(
                        painterResource(R.drawable.ic_sort_alphabetically),
                        "sort alphabetically"
                    )
                }
                IconButton(
                    onClick = {
                        if (!sortByName) setReverseSort(!reverseSort)
                        else setSortByName(false)
                    }
                ) {
                    Icon(
                        painterResource(R.drawable.ic_sort_chronologically),
                        "sort chronologically"
                    )
                }
            }
        }
    )
    if (showExportDialog) {
        ThreeButtonAlertDialog(
            onDismissRequest = { showExportDialog = false },
            content = {
                Column {
                    val ids = getExportIds()
                    ShareGestureData(
                        ids,
                        { onChanged() },
                        { onChanged(); showExportDialog = false }
                    )
                }
            },
            cancelButtonText = stringResource(R.string.dialog_close),
            onConfirmed = { },
            confirmButtonText = null
        )
    }
    if (showDeleteDialog) {
        ConfirmationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onConfirmed = delete,
            content = {
                Text(stringResource(R.string.gesture_data_delete_dialog_all, wordcount))
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(
    onClickBack: () -> Unit,
    includeActive: Boolean,
    setIncludeActive: (Boolean) -> Unit,
    includeBackground: Boolean,
    setIncludeBackground: (Boolean) -> Unit,
    includeExported: Boolean,
    setIncludeExported: (Boolean) -> Unit,
) {
    var infoDialog by remember { mutableStateOf(false) }
    // the TopAppBar of https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#L468-L519
    // as the kit's floating top: title pill, round back, round menu
    FloatingTop(
        title = null,
        center = { TitlePill(stringResource(R.string.gesture_data_review_screen_title)) },
        leading = { FloatingAction(AppIcons.ArrowBack, stringResource(R.string.spoken_description_action_previous), onClickBack) },
        trailing = {
            Box {
                var showMenu by remember { mutableStateOf(false) }
                FloatingAction(AppIcons.More, stringResource(R.string.more_options), { showMenu = true })
                // the kit's GlassMenu with its group, as SearchScreen.kt's TopWithMenu; same four rows, same order
                GlassMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuGroup(0, 1) {
                        DropdownMenuItem(
                            text = stringResource(R.string.gesture_data_show_active),
                            leadingIcon = { GlassCheck(includeActive, setIncludeActive) }, // Keyboard: the glass check of Modules
                            onClick = { showMenu = false; setIncludeActive(!includeActive) }
                        )
                        DropdownMenuItem(
                            text = stringResource(R.string.gesture_data_show_background),
                            leadingIcon = { GlassCheck(includeBackground, setIncludeBackground) },
                            onClick = { showMenu = false; setIncludeBackground(!includeBackground) }
                        )
                        DropdownMenuItem(
                            text = stringResource(R.string.gesture_data_include_shared),
                            leadingIcon = { GlassCheck(includeExported, setIncludeExported) },
                            onClick = { showMenu = false; setIncludeExported(!includeExported) }
                        )
                        DropdownMenuItem(
                            text = stringResource(R.string.gesture_data_background_gathering_info),
                            leadingIcon = { GlassCheck(false, { showMenu = false; infoDialog = true }, Modifier.alpha(0f)) }, // just for alignment
                            onClick = { showMenu = false; infoDialog = true }
                        )
                    }
                }
            }
        }
    )
    if (infoDialog) {
        val text = stringResource(
            R.string.gesture_data_background_gathering_review_message,
            stringResource(R.string.gesture_data_review_screen_title),
            Links.SWIPE_O_SCOPE
        )
        InfoDialog(AnnotatedString.fromHtml(text)) { infoDialog = false }
    }
}

@Preview
@Composable
private fun Preview() {
    Theme(previewDark) {
        ReviewScreen { }
    }
}
