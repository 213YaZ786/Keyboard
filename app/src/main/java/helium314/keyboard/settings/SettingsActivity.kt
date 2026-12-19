// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import helium314.keyboard.latin.ui.component.StartRevealOverlay
import helium314.keyboard.latin.ui.component.StartRevealState
import helium314.keyboard.latin.ui.component.startRevealHole
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.compat.locale
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.FileUtils
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.component.LocalLeftHanded
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.glass.glassGround
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.GestureDataGatheringSettings
import helium314.keyboard.latin.utils.IntentUtils
import helium314.keyboard.latin.utils.JniUtils
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.cleanUnusedMainDicts
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.dialogs.NewDictionaryDialog
import helium314.keyboard.settings.screens.gesturedata.END_DATE_EPOCH_MILLIS
import helium314.keyboard.settings.screens.gesturedata.TWO_WEEKS_IN_MILLIS
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// todo: with compose, app startup is slower and UI needs some "warmup" time to be snappy
//  maybe baseline profiles help?
//  https://developer.android.com/codelabs/android-baseline-profiles-improve
//  https://developer.android.com/codelabs/jetpack-compose-performance#2
//  https://developer.android.com/topic/performance/baselineprofiles/overview
// todo: consider viewModel, at least for LanguageScreen and ColorsScreen it might help making them less awkward and complicated
/**
 * Shows the welcome pages again, from About's "Guide" row. Provided as a CompositionLocal, as LocalOpenSearch
 * (https://developer.android.com/develop/ui/compose/compositionlocal).
 */
val LocalOpenGuide = compositionLocalOf<() -> Unit> { {} }

open class SettingsActivity :ComponentActivity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val prefs by lazy { this.prefs() }
    val prefChanged = MutableStateFlow(0) // simple counter, as the only relevant information is that something changed
    fun prefChanged() = prefChanged.value++
    private val dictUriFlow = MutableStateFlow<Uri?>(null)
    private val cachedDictionaryFile by lazy { File(this.cacheDir.path + File.separator + "temp_dict") }
    private val crashReportFiles = MutableStateFlow<List<File>>(emptyList())
    private var paused = true

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Settings.getValues() == null) {
            val inputAttributes = InputAttributes(EditorInfo(), false, packageName)
            Settings.getInstance().loadSettings(this, resources.configuration.locale(), inputAttributes)
        }
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute { cleanUnusedMainDicts(this) }
        crashReportFiles.value = findCrashReports(!BuildConfig.DEBUG && !DebugFlags.DEBUG_ENABLED)
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (!UncachedInputMethodManagerUtils.isThisImeCurrent(this, imm))
            KeyboardIconsSet.instance.loadIcons(this) // otherwise we may crash when displaying toolbar keys

        settingsContainer = SettingsContainer(this)

        val spellchecker = intent?.getBooleanExtra("spellchecker", false) ?: false

        val cv = ComposeView(context = this)
        setContentView(cv)
        cv.setContent {
            // Left-handed (the kit's LocalLeftHanded) at the root, read again when a pref changes
            val prefChange by prefChanged.collectAsState()
            Theme { CompositionLocalProvider(
                LocalLeftHanded provides (prefChange >= 0 && prefs.getBoolean(Settings.PREF_LEFT_HANDED, Defaults.PREF_LEFT_HANDED))
            ) {
                // Keyboard: the window paints the glass ground (wallpaper tones and halos), as Calculator's AppSurface
                // (ui/theme/AppSurface.kt: Box with glassGround); the screens above it are transparent.
                // propagateMinConstraints as the root Surface's Box (androidx material3 Surface.kt#Surface)
                Box(Modifier.fillMaxSize().glassGround(LocalGlass.current, MaterialTheme.colorScheme.background), propagateMinConstraints = true) {
                    val dictUri by dictUriFlow.collectAsState()
                    val crashReports by crashReportFiles.collectAsState()
                    val crashFilePicker = filePicker { saveCrashReports(it) }
                    var showWelcomeWizard by rememberSaveable { mutableStateOf(
                        !UncachedInputMethodManagerUtils.isThisImeCurrent(this@SettingsActivity, imm)
                                || !UncachedInputMethodManagerUtils.isThisImeEnabled(this@SettingsActivity, imm)
                    ) }
                    var showGuide by rememberSaveable { mutableStateOf(false) }
                    // The guide stays drawn while the app opens from the Start button outward. Not saved: a turn of the
                    // screen ends it. Ported from DialerApp's startReveal, revealing and closeWelcome of
                    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/navigation/DialerApp.kt#DialerApp
                    // not ported: welcomeSeen (platform: first run read from Android)
                    // not ported: predictive back progress (platform: predictive back stays off)
                    val startReveal = remember { StartRevealState() }
                    var revealing by remember { mutableStateOf(false) }
                    var revealReopened by remember { mutableStateOf(false) }
                    LaunchedEffect(revealing) {
                        if (revealing) startReveal.startRipple { revealing = false }
                    }
                    // [origin] is the Start button's centre, Unspecified when the guide closes any other way.
                    fun closeGuide(origin: Offset = Offset.Unspecified) {
                        revealReopened = showGuide
                        showWelcomeWizard = false
                        showGuide = false
                        if (origin != Offset.Unspecified) {
                            startReveal.origin = origin
                            startReveal.currentPlayTime = 0f
                            revealing = true
                        }
                    }
                    if (spellchecker)
                        SpellCheckerSettingsScreen(onClickBack = { this@SettingsActivity.finish() })
                    else {
                        CompositionLocalProvider(LocalOpenGuide provides { showGuide = true }) {
                            SettingsNavHost(onClickBack = { this@SettingsActivity.finish() })
                        }
                        if (showWelcomeWizard || showGuide || revealing) {
                            // One call site, as DialerApp's `if (showWelcome || revealing)`: the guide (first run, or About's
                            // "Guide" on demand) stays the same composition while the reveal runs, a hole opening in its
                            // frame where Start was tapped.
                            WelcomeWizard(
                                reopened = if (revealing) revealReopened else showGuide,
                                close = { closeGuide(it) },
                                modifier = if (revealing) Modifier.startRevealHole(startReveal) else Modifier
                            )
                        } else if (crashReports.isNotEmpty()) {
                            val ctx = LocalContext.current
                            ConfirmationDialog(
                                cancelButtonText = "ignore",
                                onDismissRequest = { crashReportFiles.value = emptyList() },
                                neutralButtonText = "delete",
                                onNeutral = { crashReports.forEach { it.delete() }; crashReportFiles.value = emptyList() },
                                confirmButtonText = "get",
                                onConfirmed = {
                                    val intent = IntentUtils.getResolvableTypeIntent(ctx, "application/zip")
                                        .setAction(Intent.ACTION_CREATE_DOCUMENT)
                                        .putExtra(Intent.EXTRA_TITLE, "crash_reports.zip")
                                    crashFilePicker.launch(intent)
                                },
                                content = { Text("Crash report files found") },
                            )
                        } else if (JniUtils.sHaveGestureLib && System.currentTimeMillis() < END_DATE_EPOCH_MILLIS + TWO_WEEKS_IN_MILLIS) {
                            GestureDataGatheringSettings.GestureDataPromotionReminderDialog()
                        }
                        // The sparkle ripple over the guide and the app, gone with the reveal.
                        if (revealing) StartRevealOverlay(startReveal)
                    }
                    if (!spellchecker) UpdateCheck() // Keyboard: the update kit, when the settings open and the Network switch is on
                    if (dictUri != null) {
                        NewDictionaryDialog(
                            onDismissRequest = { dictUriFlow.value = null },
                            cachedFile = cachedDictionaryFile,
                            mainLocale = null
                        )
                    }
                }
            } }
        }

        if (intent?.action == Intent.ACTION_VIEW) {
            intent?.data?.let {
                cachedDictionaryFile.delete()
                FileUtils.copyContentUriToNewFile(it, this, cachedDictionaryFile)
                dictUriFlow.value = it
            }
            intent = null
        }

        enableEdgeToEdge()
    }

    override fun onStart() {
        super.onStart()
        prefs.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onStop() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onStop()
    }

    override fun onPause() {
        super.onPause()
        setForceTheme(null, null)
        paused = true
    }

    override fun onResume() {
        super.onResume()
        paused = false
    }

    fun setForceTheme(theme: String?, night: Boolean?) {
        if (paused) return
        if (forceTheme == theme && forceNight == night)
            return
        forceTheme = theme
        forceNight = night
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
    }

    private fun findCrashReports(onlyUnprotected: Boolean): List<File> {
        val unprotected = DeviceProtectedUtils.getFilesDir(this)?.listFiles().orEmpty()
        if (onlyUnprotected)
            return unprotected.filter { it.name.startsWith("crash_report") }

        val dir = getExternalFilesDir(null)
        val allFiles = dir?.listFiles()?.toList().orEmpty() + unprotected
        return allFiles.filter { it.name.startsWith("crash_report") }
    }

    private fun saveCrashReports(uri: Uri) {
        val files = findCrashReports(false)
        if (files.isEmpty()) return
        runCatching {
            contentResolver.openOutputStream(uri)?.use {
                val bos = BufferedOutputStream(it)
                val z = ZipOutputStream(bos)
                for (file in files) {
                    val f = FileInputStream(file)
                    z.putNextEntry(ZipEntry(file.name))
                    FileUtils.copyStreamToOtherStream(f, z)
                    f.close()
                    z.closeEntry()
                }
                z.close()
                bos.close()
                for (file in files) {
                    file.delete()
                }
            }
        }
    }

    companion object {
        // public write so compose previews can show the screens
        // having it in a companion object is not ideal as it will stay in memory even after settings are closed
        // but it's small enough to not care
        lateinit var settingsContainer: SettingsContainer

        var forceNight: Boolean? = null
        var forceTheme: String? = null
    }

    override fun onSharedPreferenceChanged(prefereces: SharedPreferences?, key: String?) {
        prefChanged()
    }
}

// Keyboard: the spell checker's page drawn as every other page, the same four keys as before, built as
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/TextCorrectionScreen.kt#TextCorrectionScreen
// (SearchSettingsScreen with its title and its settings)
@Composable
fun SpellCheckerSettingsScreen(onClickBack: () -> Unit) {
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.settings_screen_spell_checker),
        settings = listOf(
            Settings.PREF_USE_CONTACTS,
            Settings.PREF_USE_APPS,
            Settings.PREF_BLOCK_POTENTIALLY_OFFENSIVE,
            Settings.PREF_SPELLCHECK_SUGGEST,
        )
    )
}

// duplicate of SettingsActivity so we can launch it when the app icon is disabled in Android 9 and older
class SettingsActivity2 : SettingsActivity()
