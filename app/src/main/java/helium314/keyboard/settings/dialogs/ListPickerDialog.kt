// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import helium314.keyboard.latin.ui.component.rememberHaptics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import helium314.keyboard.latin.ui.component.GlassRadio
import helium314.keyboard.latin.ui.component.softBottomEdge
import helium314.keyboard.latin.ui.component.softTopEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark

// taken from StreetComplete
@Composable
fun <T: Any> ListPickerDialog(
    onDismissRequest: () -> Unit,
    items: List<T>,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    selectedItem: T? = null,
    getItemName: (@Composable (T) -> String) = { it.toString() },
    confirmImmediately: Boolean = true,
    showRadioButtons: Boolean = true,
    onDefault: (() -> Unit)? = null,
) {
    var selected by remember { mutableStateOf(selectedItem) }
    val haptics = rememberHaptics()
    val state = rememberLazyListState()

    LaunchedEffect(selectedItem) {
        val index = items.indexOf(selectedItem)
        if (index != -1) state.scrollToItem(index, -state.layoutInfo.viewportSize.height / 3)
    }
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { selected?.let { onItemSelected(it) } },
        confirmButtonText = if (confirmImmediately) null else stringResource(android.R.string.ok),
        checkOk = { selected != null },
        onNeutral = { onDefault?.invoke(); onDismissRequest(); },
        neutralButtonText = onDefault?.let { stringResource(R.string.button_default) },
        modifier = modifier,
        title = title,
        content = {
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.bodyLarge
            ) {
                // fades where the list is cut, as latin/ui/component/ChoiceDialog.kt (softTopEdge, softBottomEdge)
                LazyColumn(
                    state = state,
                    modifier = Modifier
                        .selectableGroup()
                        .softTopEdge({ 0.dp }, { if (state.canScrollBackward) 1f else 0f })
                        .softBottomEdge({ 0.dp }, { if (state.canScrollForward) 1f else 0f }),
                ) {
                    items(items) { item ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/samples/src/main/java/androidx/compose/material3/samples/RadioButtonSamples.kt#RadioGroupSample
                            modifier = Modifier
                                .selectable(
                                    selected = selected == item,
                                    onClick = {
                                        haptics.tick()
                                        if (confirmImmediately) {
                                            onDismissRequest()
                                            onItemSelected(item)
                                        }
                                        selected = item
                                    },
                                    role = if (showRadioButtons) Role.RadioButton else null,
                                )
                                .padding(horizontal = 16.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            if (showRadioButtons)
                                GlassRadio( // Keyboard: the glass radio of Modules
                                    selected = selected == item,
                                    onClick = null,
                                )
                            Text(
                                text = getItemName(item),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
    )
}

@Preview
@Composable
private fun PreviewListPickerDialog() {
    val items = remember { (0..<5).toList() }
    Theme(previewDark) {
        ListPickerDialog(
            onDismissRequest = {},
            items = items,
            onItemSelected = {},
            title = { Text("Select something") },
            selectedItem = 2,
            getItemName = { "Item $it" },
        )
    }
}
