// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.dialogs

import androidx.compose.foundation.selection.toggleable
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
import helium314.keyboard.latin.ui.component.GlassSwitch
import helium314.keyboard.latin.ui.component.softBottomEdge
import helium314.keyboard.latin.ui.component.softTopEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark

// modified version of ListPickerDialog for selecting multiple items
@Composable
fun <T: Any> MultiListPickerDialog(
    onDismissRequest: () -> Unit,
    items: List<T>,
    onConfirmed: (Collection<T>) -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    initialSelection: List<T> = emptyList(),
    getItemName: (@Composable (T) -> String) = { it.toString() },
) {
    var selected by remember { mutableStateOf(initialSelection.toSet()) }
    val state = rememberLazyListState()
    val haptics = rememberHaptics()

    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { onConfirmed(selected) },
        confirmButtonText = stringResource(android.R.string.ok),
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
                        .softTopEdge({ 0.dp }, { if (state.canScrollBackward) 1f else 0f })
                        .softBottomEdge({ 0.dp }, { if (state.canScrollForward) 1f else 0f }),
                ) {
                    items(items) { item ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/samples/src/main/java/androidx/compose/material3/samples/CheckboxSamples.kt#CheckboxWithTextSample
                            modifier = Modifier
                                .toggleable(
                                    value = item in selected,
                                    onValueChange = {
                                        haptics.toggle(it)
                                        selected = if (it) selected + item else selected - item
                                    },
                                    role = Role.Switch,
                                )
                                .padding(horizontal = 16.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = getItemName(item),
                                modifier = Modifier.weight(1f),
                            )
                            GlassSwitch( // Keyboard: the glass switch of Modules
                                checked = item in selected,
                                onCheckedChange = null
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
private fun Preview() {
    val items = remember { (0..<5).toList() }
    Theme(previewDark) {
        MultiListPickerDialog(
            onDismissRequest = {},
            items = items,
            onConfirmed = {},
            title = { Text("Select something") },
            initialSelection = listOf(2, 4),
            getItemName = { "Item $it" },
        )
    }
}
