// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.component.EmptyZone
import helium314.keyboard.latin.ui.component.GlassCheck
import helium314.keyboard.latin.ui.component.LoadingMark
import helium314.keyboard.latin.ui.component.WholeText
import helium314.keyboard.latin.ui.component.rememberHaptics
import helium314.keyboard.latin.utils.AppsUtils
import helium314.keyboard.latin.utils.dpToPx
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SearchScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The apps the keyboard never learns from: KeePassDX's blocklist, a set of names kept in the preferences, chosen among
 * the launcher's apps as in HeliBoard's own list of apps. The chosen ones come first when the page opens and nothing
 * moves under the finger after.
 */
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/BackgroundGatheringSettings.kt#L250-L340
@Composable
fun NeverLearnScreen(
    onClickBack: () -> Unit,
    getPackages: (PackageManager) -> List<Triple<String, String, Drawable?>> = AppsUtils::getPackagesWithNameAndIcon,
) {
    val ctx = LocalContext.current
    val haptics = rememberHaptics()
    var persistedItems by remember { mutableStateOf(getPersistedStringSet(ctx)) }
    var sortedPackagesAndNames: List<Triple<String, String, Drawable?>>? by remember { mutableStateOf(null) }
    LaunchedEffect(Unit) {
        sortedPackagesAndNames = withContext(Dispatchers.IO) {
            getPackages(ctx.packageManager)
                .sortedWith(compareBy({ it.first !in persistedItems }, { it.second.lowercase() }))
        }
    }
    SearchScreen(
        onClickBack = onClickBack,
        title = { WholeText(stringResource(R.string.never_learn_apps), LocalTextStyle.current) },
        empty = {
            if (sortedPackagesAndNames == null)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark() }
            else
                EmptyZone(title = stringResource(R.string.never_learn_apps_empty), message = "", modifier = Modifier.fillMaxSize())
        },
        filteredItems = { filter ->
            sortedPackagesAndNames.orEmpty().filter { filter.lowercase() in it.first || filter.lowercase() in it.second.lowercase() }
        },
        itemContent = { (packageName, name, icon) ->
            val excluded = packageName in persistedItems
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = excluded, role = Role.Checkbox) {
                        haptics.toggle(it)
                        persistedItems = if (it) persistedItems + packageName else persistedItems - packageName
                        persistStringSet(ctx, persistedItems)
                    }
                    .heightIn(min = 56.dp)
                    .padding(vertical = 8.dp, horizontal = 16.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically
            ) {
                Box(Modifier.size(32.dp)) {
                    if (icon != null) {
                        val px = 32.dpToPx(LocalResources.current)
                        val bitmap = remember(icon) { icon.toBitmap(px, px).asImageBitmap() }
                        Image(bitmap, null)
                    }
                }
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                GlassCheck(excluded, null)
            }
        }
    )
}

// getPersistedStringSet and persistStringSet, called by the dialog's onCreate and onDialogClosed
// https://raw.githubusercontent.com/Kunzisoft/KeePassDX/master/app/src/main/java/com/kunzisoft/keepass/settings/preferencedialogfragment/AutofillBlocklistPreferenceDialogFragmentCompat.kt#onDialogClosed
// not ported: onDialogClosed (platform: no dialog here, each tap is kept at once)
private fun getPersistedStringSet(ctx: Context): Set<String> =
    ctx.prefs().getStringSet(Settings.PREF_NEVER_LEARN_APPS, Defaults.PREF_NEVER_LEARN_APPS)!!.toSet()

private fun persistStringSet(ctx: Context, persistedItems: Set<String>) =
    ctx.prefs().edit { putStringSet(Settings.PREF_NEVER_LEARN_APPS, persistedItems) }
