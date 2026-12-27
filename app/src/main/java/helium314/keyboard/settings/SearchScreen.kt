// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.ui.component.DropdownMenuGroup
import helium314.keyboard.latin.ui.component.DropdownMenuItem
import helium314.keyboard.latin.ui.component.GlassMenu
import helium314.keyboard.latin.navigation.LocalReadableInset
import helium314.keyboard.latin.navigation.ReadableScroll
import helium314.keyboard.latin.ui.component.EmptyZone
import helium314.keyboard.latin.ui.component.FloatingAction
import helium314.keyboard.latin.ui.component.FloatingFrame
import helium314.keyboard.latin.ui.component.FloatingTop
import helium314.keyboard.latin.ui.component.SearchPill
import helium314.keyboard.latin.ui.component.TopActionSize
import helium314.keyboard.latin.ui.component.segmentedShape
import helium314.keyboard.latin.ui.component.WholeText
import helium314.keyboard.latin.ui.component.ZoneSurface
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.icon.AppIcons
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon
import helium314.keyboard.settings.preferences.PreferenceSection

// Keyboard: the settings in liquid glass, ported from Calculator's SettingsScreen (FloatingFrame, FloatingTop,
// FloatingAction, Section). Source:
// https://github.com/213YaZ786/Calculator/blob/main/app/src/main/java/com/yaz/calculator/feature/settings/SettingsScreen.kt

/**
 * The room the floating top takes at the top of the window: a page's own scrolling content starts below it
 * and runs under it. Provided as a CompositionLocal, https://developer.android.com/develop/ui/compose/compositionlocal
 */
val LocalFloatingPadding = compositionLocalOf { PaddingValues() }

/**
 * The scroll state of the page's content, made by the screen so a drag on its floating header scrolls the page
 * (FloatingFrame's `scroll`, whose drag is Material Components' AppBarLayout HeaderBehavior,
 * https://github.com/material-components/material-components-android/blob/master/lib/java/com/google/android/material/appbar/HeaderBehavior.java).
 * SettingsPage takes it. Provided as a CompositionLocal, https://developer.android.com/develop/ui/compose/compositionlocal
 */
val LocalPageScroll = compositionLocalOf<ScrollState?> { null }

/**
 * Keyboard: easter egg 5. Opens the screen's search field, which takes the keyboard at once (SearchPill autoFocus), for
 * what is in the page and needs the keyboard up: the version row of About on its seventh tap.
 * Provided as a CompositionLocal, https://developer.android.com/develop/ui/compose/compositionlocal
 */
val LocalOpenSearch = compositionLocalOf<() -> Unit> { {} }

@Composable
fun SearchSettingsScreen(
    onClickBack: () -> Unit,
    title: String,
    settings: List<Any?>,
    content: @Composable (ColumnScope.() -> Unit)? = null // overrides settings if not null
) {
    SearchScreen(
        onClickBack = onClickBack,
        title = { WholeText(title, LocalTextStyle.current) },
        content = {
            if (content != null) content()
            else {
                SettingsPage {
                    SettingsSections(settings) { SettingsActivity.settingsContainer[it]?.Preference() }
                }
                // lazyColumn has janky scroll for a while (not sure why compose gets smoother after a while)
                // maybe related to unnecessary recompositions? but even for just displaying text it's there
                // didn't manage to improve things with @Immutable list wrapper and other lazy list hints
                // so for now: just use "normal" Column
                //  even though it takes up to ~50% longer to load it's much better UX
                //  and the missing appear animations could be added
            }
        },
        filteredItems = { SettingsActivity.settingsContainer.filter(it) },
        itemContent = { it.Preference() }
    )
}

/**
 * Keyboard: the page's list (an Int is a category's title, any other item a preference, null one that is
 * hidden for now) in Calculator's Sections: each category its title, then one zone holding its rows.
 * The preferences before the first category share a zone without a title; a category with nothing
 * to show is left out. Same list as upstream's Column of PreferenceCategory and preferences.
 * Source: Section in https://github.com/213YaZ786/Calculator/blob/main/app/src/main/java/com/yaz/calculator/feature/settings/SettingsScreen.kt
 */
@Composable
fun SettingsSections(items: List<Any?>, preference: @Composable (Any) -> Unit) {
    val groups = mutableListOf<Pair<Int?, MutableList<Any?>>>()
    items.forEach {
        if (it is Int) groups.add(it to mutableListOf())
        else {
            if (groups.isEmpty()) groups.add(null to mutableListOf())
            groups.last().second.add(it)
        }
    }
    groups.forEach { (titleId, group) ->
        if (group.any { it != null }) {
            PreferenceSection(titleId?.let { stringResource(it) }) {
                group.forEach {
                    // this only animates appearing prefs
                    // a solution would be using a list(visible to key)
                    // Material's roles on AnimatedVisibility's default enter and exit: effects for alpha, spatial for size
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt
                    AnimatedVisibility(
                        visible = it != null,
                        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandIn(MaterialTheme.motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()) + shrinkOut(MaterialTheme.motionScheme.defaultSpatialSpec()),
                    ) {
                        if (it != null) preference(it)
                    }
                }
            }
        }
    }
}

/**
 * Keyboard: a page that fills the window and scrolls under the floating top, as the Column of Calculator's
 * SettingsScreen (verticalScroll, a Spacer of the top padding, room at the end). Source:
 * https://github.com/213YaZ786/Calculator/blob/main/app/src/main/java/com/yaz/calculator/feature/settings/SettingsScreen.kt
 */
@Composable
fun SettingsPage(scrollState: ScrollState = LocalPageScroll.current ?: rememberScrollState(), content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = LocalReadableInset.current)
    ) {
        Spacer(Modifier.height(LocalFloatingPadding.current.calculateTopPadding()))
        content()
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
    }
}

// Material's SearchBar swaps the bar and its field with these two fades (MotionTokens DurationShort2 = 100 ms, delay
// DurationShort1 = 50 ms, EasingStandardAccelerate (0.3, 0, 1, 1) in; 100 ms, EasingStandardDecelerate (0, 0, 0, 1) out).
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AnimationForContentFadeInSpec
private val AnimationForContentFadeInSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = 100, delayMillis = 50, easing = CubicBezierEasing(0.3f, 0.0f, 1.0f, 1.0f))
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AnimationForContentFadeOutSpec
private val AnimationForContentFadeOutSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = 100, easing = CubicBezierEasing(0.0f, 0.0f, 0.0f, 1.0f))

@Composable
fun <T: Any?> SearchScreen(
    onClickBack: () -> Unit,
    title: @Composable () -> Unit,
    filteredItems: (String) -> List<T>,
    itemContent: @Composable (T) -> Unit,
    icon: @Composable (() -> Unit)? = null,
    menu: List<Pair<String, () -> Unit>>? = null,
    empty: (@Composable () -> Unit)? = null,
    bottomInset: Dp = 0.dp, // room under the list for a button floating over it
    header: (@Composable () -> Unit)? = null, // Keyboard: above the items, scrolled with them
    list: (LazyListScope.(String) -> Unit)? = null, // Keyboard: the page's own lazy list for what is typed, in place of the items
    content: @Composable (ColumnScope.() -> Unit)? = null,
) {
    // searchText and showSearch should have the same remember or rememberSaveable
    // saveable survives orientation changes and switching between screens, but shows the
    // keyboard in unexpected situations such as going back from another screen, which is rather annoying
    var searchText by remember { mutableStateOf(TextFieldValue()) }
    var showSearch by remember { mutableStateOf(false) }
    fun setShowSearch(value: Boolean) {
        showSearch = value
        if (!value) searchText = TextFieldValue()
    }
    BackHandler {
        if (showSearch || searchText.text.isNotEmpty()) setShowSearch(false)
        else onClickBack()
    }
    val searchLabel = stringResource(R.string.label_search_key)
    // Keyboard: no bar. The content takes the whole window and scrolls under a FloatingTop (the title bare,
    // search as a round pane of glass, no back arrow: Android's Back), inside a FloatingFrame, as Calculator's SettingsScreen.
    val pageScroll = rememberScrollState()
    val resultsScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        ReadableScroll {
            FloatingFrame(
                bottom = 0.dp,
                scroll = if (searchText.text.isBlank() && content != null) pageScroll else resultsScroll,
                top = {
                    val action: @Composable () -> Unit = {
                        // a screen's own action takes the place of the search, as a FloatingAction of its own
                        if (icon == null) FloatingAction(AppIcons.Search, searchLabel, { setShowSearch(!showSearch) })
                        else icon()
                    }
                    // The search field takes the title's place, as AppBarWithSearch's field takes the bar's: the chip and
                    // the pill cross-fade in the centre slot, the closing action is the pill's cross (or Back).
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
                    val center: @Composable () -> Unit = {
                        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AnimationForContentFadeInSpec
                        AnimatedContent(
                            targetState = showSearch,
                            modifier = Modifier.fillMaxWidth(),
                            // no size animation: the header keeps its height, only the fades run
                            transitionSpec = {
                                (fadeIn(AnimationForContentFadeInSpec) togetherWith fadeOut(AnimationForContentFadeOutSpec)).using(null)
                            },
                            contentAlignment = Alignment.Center,
                            label = "searchHeader"
                        ) { open ->
                            if (open)
                                SearchPill(
                                    value = searchText.text,
                                    onChange = { searchText = TextFieldValue(it) },
                                    hint = stringResource(R.string.search_field_placeholder),
                                    modifier = Modifier.fillMaxWidth(),
                                    floating = true,
                                    autoFocus = true,
                                    onClose = { setShowSearch(false) }
                                )
                            else TitleChip(title)
                        }
                    }
                    // The header keeps the closed header's height while the field is open (a minimum only), so the page
                    // under it does not move while the query is empty.
                    var closedHeight by remember { mutableIntStateOf(0) }
                    val density = LocalDensity.current
                    Box(
                        Modifier
                            .heightIn(min = if (showSearch) with(density) { closedHeight.toDp() } else 0.dp)
                            .onSizeChanged { if (!showSearch) closedHeight = it.height }
                    ) {
                        if (menu == null)
                            FloatingTop(title = null, center = center, trailing = if (showSearch) null else action)
                        else
                            TopWithMenu(center = center, action = action, menu = menu, open = showSearch)
                    }
                }
            ) { padding ->
                CompositionLocalProvider(
                    LocalTextStyle provides MaterialTheme.typography.bodyLarge,
                    LocalFloatingPadding provides padding,
                    LocalPageScroll provides pageScroll,
                    LocalOpenSearch provides { setShowSearch(true) }
                ) {
                    if (searchText.text.isBlank() && content != null) {
                        Column(Modifier.fillMaxSize()) {
                            content()
                        }
                    } else {
                        val items = if (list == null) filteredItems(searchText.text) else emptyList()
                        // nothing to list: the page's own empty state when nothing is typed, else "No results", centred
                        // under the header (EmptyZone, Modules' kit)
                        if (items.isEmpty() && list == null && header == null) {
                            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() + 8.dp)) {
                                if (searchText.text.isBlank() && empty != null) empty()
                                else EmptyZone(title = stringResource(R.string.search_no_results), message = "", modifier = Modifier.fillMaxSize())
                            }
                        } else
                        // A long list stays lazy: its rows are zones side by side, the first and last rounded
                        // like the ends of one zone (segmented list, Material 3 Expressive).
                        LazyColumn(
                            state = resultsScroll,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp + LocalReadableInset.current,
                                end = 16.dp + LocalReadableInset.current,
                                top = padding.calculateTopPadding() + 8.dp,
                                bottom = 24.dp + bottomInset + WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
                            ),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (header != null) item(key = "header") { header() }
                            if (list != null) list(searchText.text)
                            else if (items.isEmpty()) item(key = "empty") {
                                if (searchText.text.isBlank() && empty != null) empty()
                                else EmptyZone(title = stringResource(R.string.search_no_results), message = "")
                            } else itemsIndexed(items) { index, item ->
                                // the row's corners: Modules' segmentedShape (ListItemDefaults.segmentedShapes of Material 3 with
                                // ShapeDefaults.ExtraLarge 28 dp outside and ExtraSmall 4 dp inside; one row, all four outer)
                                ZoneSurface(shape = segmentedShape(index, items.size), modifier = Modifier.fillMaxWidth()) {
                                    itemContent(item)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The screen's name bare on the ground, bold and centred as FloatingTop draws its title, whatever it holds (a text, two
 * lines). A slot of its own because the search field cross-fades in its place.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/FloatingPane.kt#FloatingTop
 * not ported: FloatingTop (in app/src/main/java/helium314/keyboard/latin/ui/component/FloatingPane.kt#FloatingTop)
 */
@Composable
private fun TitleChip(title: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.headlineSmall.copy(
            color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )
    ) {
        // As tall as the field that takes its place, as AppBarWithSearch's bar keeps the input field's height:
        // SearchPill's, bodyLarge's line height plus its vertical padding, 14 dp twice (its decorationBox)
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
        val fieldHeight = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() } + 28.dp
        Box(Modifier.fillMaxWidth().heightIn(min = fieldHeight).semantics { heading() }, contentAlignment = Alignment.Center) { title() }
    }
}


/**
 * FloatingTop with a menu pane beside the first action: same row, with room for two round panes on
 * each side so the name stays centred (FloatingTop in latin/ui/component/FloatingPane.kt).
 */
@Composable
private fun TopWithMenu(
    center: @Composable () -> Unit,
    action: @Composable () -> Unit,
    menu: List<Pair<String, () -> Unit>>,
    open: Boolean // the search field is open: it takes the centre and the actions are not drawn
) {
    val side = TopActionSize * 2 + 8.dp
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(side)) // the actions' room on this side too, so the name stays centred
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { center() }
        Row(Modifier.width(side), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (!open) action()
            if (!open) Box {
                var showMenu by remember { mutableStateOf(false) }
                FloatingAction(AppIcons.More, stringResource(R.string.more_options), { showMenu = true })
                // Keyboard: the kit's GlassMenu, composed in the anchor's Box as Material's DropdownMenu sits in its anchor's
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#DropdownMenu
                GlassMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuGroup(0, 1) {
                        menu.forEach {
                            DropdownMenuItem(
                                text = it.first,
                                onClick = { showMenu = false; it.second() }
                            )
                        }
                    }
                }
            }
        }
    }
}

// from StreetComplete
/** Expandable text field that can be dismissed and requests focus when it is expanded */
@Composable
fun ExpandableSearchField(
    expanded: Boolean,
    onDismiss: () -> Unit,
    search: TextFieldValue,
    onSearchChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    colors: TextFieldColors = TextFieldDefaults.colors(),
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(expanded) {
        if (expanded) focusRequester.requestFocus()
    }
    // Material's roles, https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt
    AnimatedVisibility(
        visible = expanded,
        modifier = Modifier.fillMaxWidth(),
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandIn(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()) + shrinkOut(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        TextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = modifier.focusRequester(focusRequester),
            leadingIcon = { SearchIcon() },
            trailingIcon = { IconButton(onClick = {
                if (search.text.isBlank()) onDismiss()
                else onSearchChange(TextFieldValue())
            }) { CloseIcon(android.R.string.cancel) } },
            singleLine = true,
            colors = colors,
            textStyle = contentTextDirectionStyle,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )
    }
}
