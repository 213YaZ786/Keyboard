// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.glass.rememberGlassLook
import helium314.keyboard.settings.SettingsActivity

/**
 * Material 3 Expressive leans on a wider weight range than the old scale: every app's one scale, for the settings, the
 * guide and the panels in Compose (the keys are drawn by HeliBoard's own Paint). What is not named here stays Material's.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/theme/Type.kt#FrontrTypography
 */
val KeyboardTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 40.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    // No text under 14 sp: the small styles take bodyMedium's size and line height. Material's own bodySmall and
    // labelMedium are copied, so their weight, letter spacing and line height style stay Material's.
    bodySmall = Typography().bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = Typography().labelMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
)

@Composable
fun Theme(dark: Boolean = isSystemInDarkTheme(), glass: Boolean = glassEffects(), content: @Composable () -> Unit) {
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(LocalContext.current)
        else dynamicLightColorScheme(LocalContext.current)
    } else {
        // todo (later): more colors
        if (dark) darkColorScheme(
            primary = colorResource(R.color.accent),
        )
        else lightColorScheme(
            primary = colorResource(R.color.accent)
        )
    }
    // Material 3 Expressive: the theme with its expressive springs, which every animation of the kits reads through
    // MaterialTheme.motionScheme (Modules' "Liquid glass, as built", Suite U19).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#MaterialExpressiveTheme
    // Shapes left null: MaterialExpressiveTheme's own Shapes(), as MaterialTheme's before. Its expressive colour scheme is
    // never used, since the colour scheme above is always passed.
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = KeyboardTypography,
    ) {
        // Keyboard: liquid glass over the colour scheme, as Calculator's AppSurface (ui/theme/AppSurface.kt):
        // the glass for every zone, and the page's text colour for what sits on transparent surfaces.
        // CompositionLocalProvider: https://developer.android.com/develop/ui/compose/compositionlocal
        // quiet glass, as SMS's AppSurface (https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/ui/theme/AppSurface.kt)
        // Null when Settings' Glass effects is off: every pane and control of the kits is then the stock Material 3 component.
        val look = rememberGlassLook(MaterialTheme.colorScheme, glass, quiet = true)
        CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

/**
 * Settings' "Glass effects": on while the keyboard's style is Glass, so the keyboard and its settings turn to Material You
 * together, and the default stays one value (Defaults.PREF_THEME_STYLE, Suite U23). Read as HeliBoard's screens read a
 * preference, recomposed when one changes (SettingsActivity.prefChanged):
 * https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/settings/screens/AppearanceScreen.kt#AppearanceScreen
 */
@Composable
fun glassEffects(): Boolean {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    return prefs.getString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE) == KeyboardTheme.STYLE_GLASS
}

const val previewDark = true
