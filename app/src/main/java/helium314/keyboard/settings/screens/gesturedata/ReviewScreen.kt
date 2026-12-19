// SPDX-License-Identifier: GPL-3.0-only
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#ReviewScreen
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/767908a0dc7ddc2738fc9828b5b0e89298464954/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#ReviewScreen
// not ported: controlColumn (point 41)
// not ported: dataColumn (point 41)
package helium314.keyboard.settings.screens.gesturedata

import android.text.format.DateFormat as AndroidDateFormat
import androidx.core.text.BidiFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import helium314.keyboard.latin.ui.component.DockClearance
import helium314.keyboard.latin.ui.component.EmptyZone
import helium314.keyboard.latin.ui.component.GlassCheck
import helium314.keyboard.latin.ui.component.PageGutter
import helium314.keyboard.latin.ui.component.PillItem
import helium314.keyboard.latin.ui.component.PillMenu
import helium314.keyboard.latin.ui.component.PillMotion
import helium314.keyboard.latin.ui.component.QuietButton
import helium314.keyboard.latin.ui.component.DropdownMenuGroup
import helium314.keyboard.latin.ui.component.DropdownMenuItem
import helium314.keyboard.latin.ui.component.FloatingAction
import helium314.keyboard.latin.ui.component.FloatingFrame
import helium314.keyboard.latin.ui.component.FloatingPane
import helium314.keyboard.latin.ui.component.FloatingTop
import helium314.keyboard.latin.ui.component.GlassMenu
import helium314.keyboard.latin.ui.component.RoundAction
import helium314.keyboard.latin.ui.component.SearchPill
import helium314.keyboard.latin.ui.component.TitlePill
import helium314.keyboard.latin.ui.component.ZoneSurface
import helium314.keyboard.latin.ui.component.rememberPillMenu
import helium314.keyboard.latin.ui.icon.AppIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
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
import java.text.SimpleDateFormat
import java.util.Date

// functionality for gesture data gathering as part of the NLNet Project (nlnet.nl, GestureTyping)
// will be removed once the project is finished

// singleInstancePerWord of 767908a, applied with distinctBy as the commit does
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val dao = GestureDataDao.getInstance(ctx)
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var filter by rememberSaveable { mutableStateOf("") }
    var gestureDataInfos by remember { mutableStateOf(listOf<GestureDataInfo>()) }

    // all that filtering stuff
    var sortByName: Boolean by rememberSaveable { mutableStateOf(false) }
    var reverseSort: Boolean by rememberSaveable { mutableStateOf(true) }
    var includeActive by rememberSaveable { mutableStateOf(false) }
    var includeBackground by rememberSaveable { mutableStateOf(true) }
    var includeExported by rememberSaveable { mutableStateOf(false) }
    var singleInstancePerWord by rememberSaveable { mutableStateOf(false) }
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
            filter.takeIf { it.isNotEmpty() },
            startDate,
            endDate,
            if (includeExported) null else false,
            if (includeActive && includeBackground) null else includeActive
        ).orEmpty()
        selected = emptyList() // unselect on filter changes
        if (singleInstancePerWord) setAndSortWords(infos.distinctBy { it.targetWord })
        else setAndSortWords(infos)
    }
    LifecycleResumeEffect(Unit) {
        reloadGestureDataInfos()
        onPauseOrDispose {  }
    }
    LaunchedEffect(filter, startDate, endDate, includeExported, reverseSort, includeActive, includeBackground, singleInstancePerWord) {
        reloadGestureDataInfos()
    }
    LaunchedEffect(reverseSort, sortByName) {
        setAndSortWords(gestureDataInfos)
    }
    val wordListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(reverseSort, sortByName) {
        if (gestureDataInfos.isNotEmpty())
            wordListState.scrollToItem(0)
    }
    val deleteJobs = remember { mutableMapOf<Long, Job>() }
    val sortMenu = rememberPillMenu()
    var showDateRangePicker by remember { mutableStateOf(false) }
    // each date as the locale writes day and month ("Dec 1"), isolated for the bidirectional text of the range
    val locale = LocalConfiguration.current.locales[0]
    val df = SimpleDateFormat(AndroidDateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    val bidi = BidiFormatter.getInstance(locale)
    val dateLabel = if (startDate == null && endDate == null) stringResource(R.string.gesture_data_all_dates)
        else stringResource(
            R.string.gesture_data_range_to,
            bidi.unicodeWrap(df.format(Date((startDate ?: endDate)!!))),
            bidi.unicodeWrap(df.format(Date((endDate ?: startDate)!!)))
        )
    val sortLabel = stringResource(
        if (sortByName) (if (reverseSort) R.string.gesture_data_sort_z_to_a else R.string.gesture_data_sort_a_to_z)
        else (if (reverseSort) R.string.gesture_data_sort_newest else R.string.gesture_data_sort_oldest)
    )
    val count = if (selected.isNotEmpty()) selected.size else gestureDataInfos.size
    // the pane's own height: the list ends above it (point 41), whatever the font size
    var paneHeightPx by remember { mutableIntStateOf(0) }
    val paneHeight = with(LocalDensity.current) { paneHeightPx.toDp() }
    val sortAlpha = ImageVector.vectorResource(R.drawable.ic_sort_alphabetically)
    val sortTime = ImageVector.vectorResource(R.drawable.ic_sort_chronologically)

    // the floating top takes the TopAppBar's place, https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#L468-L519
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
                { includeExported = it },
                singleInstancePerWord,
                { singleInstancePerWord = it }
            )
        },
        overlay = {
            // Delete and Share on the selection, else on every row shown; hidden when there is nothing
            if (count > 0) BottomBar(
                Modifier.align(Alignment.BottomCenter),
                count,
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
                },
                { paneHeightPx = it }
            )
        }
    ) { floatingPadding ->
        // nothing gathered, or nothing under the filter: the page says so, centred (no Add: the data comes from typing)
        if (gestureDataInfos.isEmpty()) {
            paneHeightPx = 0
            EmptyZone(
                title = stringResource(R.string.gesture_data_empty),
                message = "",
                modifier = Modifier.fillMaxSize().padding(top = floatingPadding.calculateTopPadding())
            )
        } else LazyColumn(
            state = wordListState,
            contentPadding = PaddingValues(
                top = floatingPadding.calculateTopPadding(),
                // the pane, its 16 dp gap and the navigation bar, then the gutter
                bottom = (if (paneHeightPx > 0) paneHeight + 16.dp else DockClearance) +
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + PageGutter
            )
        ) {
            // allow regex in the filter?
            item {
                SearchPill(
                    value = filter,
                    onChange = { filter = it },
                    hint = stringResource(R.string.label_search_key),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter)
                )
            }
            item {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ZoneSurface(shape = CircleShape, onClick = { showDateRangePicker = true }) {
                        Text(dateLabel, Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    Box {
                        ZoneSurface(shape = CircleShape, onClick = { sortMenu.open() }) {
                            Text(sortLabel, Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        PillMenu(sortMenu, listOf(
                            PillItem(sortAlpha, stringResource(R.string.gesture_data_sort_a_to_z), PillMotion.DROP, selected = sortByName && !reverseSort) { sortByName = true; reverseSort = false },
                            PillItem(sortAlpha, stringResource(R.string.gesture_data_sort_z_to_a), PillMotion.DROP, selected = sortByName && reverseSort) { sortByName = true; reverseSort = true },
                            PillItem(sortTime, stringResource(R.string.gesture_data_sort_newest), PillMotion.DROP, selected = !sortByName && reverseSort) { sortByName = false; reverseSort = true },
                            PillItem(sortTime, stringResource(R.string.gesture_data_sort_oldest), PillMotion.DROP, selected = !sortByName && !reverseSort) { sortByName = false; reverseSort = false }
                        ))
                    }
                }
            }
            item {
                // bodyMedium, 14 sp: https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/TypeScaleTokens.kt#BodyMediumSize
                Text(
                    if (selected.isEmpty()) stringResource(R.string.gesture_data_long_press_select_hint)
                    else stringResource(R.string.gesture_data_selected_count, selected.size),
                    Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
            items(gestureDataInfos, { it.id }) { item ->
                val dismissState = rememberSwipeToDismissBoxState()
                // the delete icon and Undo exist only while the row is dragged or swiped, the row covers them otherwise
                val dragged = dismissState.progress < 1f || dismissState.settledValue != SwipeToDismissBoxValue.Settled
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
                        if (dragged) Row(verticalAlignment = Alignment.CenterVertically) {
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
                        Box(if (dragged) Modifier.background(MaterialTheme.colorScheme.background) else Modifier) {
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
                    }
                )
            }
        }
        if (showDateRangePicker)
            DateRangePickerModal({ startDate = it.first; endDate = it.second }) { showDateRangePicker = false }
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
    Row(
        modifier
            .semantics { this.selected = selected } // chosen by its state, not by its colour alone
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp, horizontal = PageGutter),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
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
        if (selected) GlassCheck(true, null, Modifier.padding(start = 12.dp))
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

// ReviewScreen's BottomBar as a pane of glass: Delete and Share (its dialogs as they were), centred at the bottom
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#BottomBar
@Composable
private fun BottomBar(
    modifier: Modifier,
    wordcount: Int,
    getExportIds: () -> List<Long>,
    onChanged: () -> Unit,
    delete: () -> Unit,
    onHeight: (Int) -> Unit
) {
    var showExportDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    FloatingPane(
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
            .onSizeChanged { onHeight(it.height) }
    ) {
        Row(
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            RoundAction(AppIcons.Delete, stringResource(R.string.delete), MaterialTheme.colorScheme.error) { showDeleteDialog = true }
            RoundAction(ImageVector.vectorResource(R.drawable.ic_share), stringResource(R.string.gesture_data_share)) { showExportDialog = true }
        }
    }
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

@Composable
private fun TopBar(
    onClickBack: () -> Unit,
    includeActive: Boolean,
    setIncludeActive: (Boolean) -> Unit,
    includeBackground: Boolean,
    setIncludeBackground: (Boolean) -> Unit,
    includeExported: Boolean,
    setIncludeExported: (Boolean) -> Unit,
    singleInstance: Boolean,
    setSingleInstance: (Boolean) -> Unit,
) {
    var infoDialog by remember { mutableStateOf(false) }
    // the TopAppBar of https://raw.githubusercontent.com/HeliBorg/HeliBoard/767908a0dc7ddc2738fc9828b5b0e89298464954/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#TopBar
    // as the kit's floating top: title pill, round back, round menu
    FloatingTop(
        title = null,
        center = { TitlePill(stringResource(R.string.gesture_data_review_screen_title)) },
        leading = { FloatingAction(AppIcons.ArrowBack, stringResource(R.string.spoken_description_action_previous), onClickBack) },
        trailing = {
            Box {
                var showMenu by remember { mutableStateOf(false) }
                FloatingAction(AppIcons.More, stringResource(R.string.more_options), { showMenu = true })
                // the kit's GlassMenu with its group, as SearchScreen.kt's TopWithMenu; same rows, same order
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
                            text = stringResource(R.string.gesture_data_single_instance_per_word),
                            leadingIcon = { GlassCheck(singleInstance, setSingleInstance) },
                            onClick = { showMenu = false; setSingleInstance(!singleInstance) }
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
