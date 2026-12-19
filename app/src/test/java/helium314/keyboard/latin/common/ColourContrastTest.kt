// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.common

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.Variant
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_GLASS
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_MATERIAL
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_ROUNDED
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.glass.GlassLook
import helium314.keyboard.latin.ui.glass.glassLookOf
import helium314.keyboard.latin.utils.isBrightColor
import helium314.keyboard.latin.utils.isDarkColor
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsActivity
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import androidx.compose.ui.graphics.Color as ComposeColor

// Point 22: the keyboard's colours readable on every wallpaper style. The test reports; it fixes no colour.
//
// Contrast: androidx's ColorUtils.calculateContrast, ported below with the compositing it uses
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#calculateContrast
// Thresholds: WCAG 2.2, 1.4.3 (text 4.5:1) and 1.4.11 (icons 3:1).
// Palettes: one scheme per variant of material-color-utilities, the wallpaper styles of Android's Material You
// https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/Variant.java#Variant
// built as SchemeTonalSpot is, with Hct seeds and no contrast boost
// https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/scheme/SchemeTonalSpot.java#SchemeTonalSpot
@RunWith(RobolectricTestRunner::class)
class ColourContrastTest {

    private class Failure(
        val variant: String, val seed: String, val mode: String, val style: String, val borders: String,
        val under: String, val pair: String, val foreground: Int, val background: Int, val ratio: Double, val minimum: Double,
    ) {
        override fun toString() = "%.2f (min %.1f)  %s | seed %s | %s | %s | borders %s | under %s | %s | %s on %s".format(
            ratio, minimum, variant, seed, mode, style, borders, under, pair, "#%08X".format(foreground), "#%08X".format(background))
    }

    private val failures = ArrayList<Failure>()
    private var checks = 0

    private val seeds = listOf(0xFF6750A4.toInt(), 0xFFB3261E.toInt(), 0xFF386A20.toInt(), 0xFF0061A4.toInt(), 0xFFF9A825.toInt())

    // the variants of Variant.java the library has a scheme class for (CMF is a spec, not a wallpaper style)
    private val variants: List<Pair<Variant, (Hct, Boolean) -> DynamicScheme>> = listOf(
        Variant.TONAL_SPOT to { h, d -> SchemeTonalSpot(h, d, 0.0) },
        Variant.VIBRANT to { h, d -> SchemeVibrant(h, d, 0.0) },
        Variant.EXPRESSIVE to { h, d -> SchemeExpressive(h, d, 0.0) },
        Variant.NEUTRAL to { h, d -> SchemeNeutral(h, d, 0.0) },
        Variant.MONOCHROME to { h, d -> SchemeMonochrome(h, d, 0.0) },
        Variant.CONTENT to { h, d -> SchemeContent(h, d, 0.0) },
        Variant.FIDELITY to { h, d -> SchemeFidelity(h, d, 0.0) },
        Variant.RAINBOW to { h, d -> SchemeRainbow(h, d, 0.0) },
        Variant.FRUIT_SALAD to { h, d -> SchemeFruitSalad(h, d, 0.0) },
    )

    private val styles = listOf(STYLE_GLASS, STYLE_ROUNDED, STYLE_MATERIAL)

    // the fixed colour themes of KeyboardTheme (holo_white only exists in the Holo style, which this app no longer shows)
    private val fixedThemes = listOf(
        KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_DARK, KeyboardTheme.THEME_DARKER, KeyboardTheme.THEME_BLACK,
        KeyboardTheme.THEME_BLUE_GRAY, KeyboardTheme.THEME_BROWN, KeyboardTheme.THEME_CHOCOLATE, KeyboardTheme.THEME_CLOUDY,
        KeyboardTheme.THEME_FOREST, KeyboardTheme.THEME_INDIGO, KeyboardTheme.THEME_OCEAN, KeyboardTheme.THEME_PINK,
        KeyboardTheme.THEME_SAND, KeyboardTheme.THEME_VIOLETTE,
    )

    // Android's tonal palette ids: system_<group>_<N>, tone (1000 - N) / 10
    private val steps = listOf(0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000)

    private fun palettesOf(scheme: DynamicScheme): Map<Int, Int> {
        val groups = mapOf(
            "accent1" to scheme.primaryPalette, "accent2" to scheme.secondaryPalette, "accent3" to scheme.tertiaryPalette,
            "neutral1" to scheme.neutralPalette, "neutral2" to scheme.neutralVariantPalette,
        )
        val map = HashMap<Int, Int>()
        for ((group, palette) in groups) for (n in steps) {
            val id = android.R.color::class.java.getField("system_${group}_$n").getInt(null)
            map[id] = palette.tone((1000 - n) / 10)
        }
        return map
    }

    private fun contextFor(night: Boolean): Context {
        val app = RuntimeEnvironment.getApplication()
        val configuration = Configuration(app.resources.configuration)
        configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        return app.createConfigurationContext(configuration)
    }

    /**
     * The glass of GlassKeyDrawable: its look is glassLookOf of the phone's Material You scheme (Compose's
     * dynamicLightColorScheme31 / dynamicDarkColorScheme31 read these tones of the same palettes), quiet, drawn by
     * drawPane's quiet branch: the key's tint over the zone tint over the ground (Kind.FUNCTIONAL and ACTION lay
     * floatTint and accentTint on the zone tint, the letter keys and the space bar the zone tint alone).
     * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidMain/kotlin/androidx/compose/material3/DynamicTonalPalette.android.kt#dynamicLightColorScheme31
     */
    private fun glassLook(scheme: DynamicScheme, dark: Boolean): GlassLook {
        val p = scheme.primaryPalette
        val nv = scheme.neutralVariantPalette
        val compose = if (dark) darkColorScheme(
            primary = ComposeColor(p.tone(80)), primaryContainer = ComposeColor(p.tone(30)), onPrimaryContainer = ComposeColor(p.tone(90)),
            background = ComposeColor(nv.tone(6)), surface = ComposeColor(nv.tone(6)),
            surfaceContainer = ComposeColor(nv.tone(12)), surfaceContainerHigh = ComposeColor(nv.tone(17)),
            surfaceContainerHighest = ComposeColor(nv.tone(22)), surfaceContainerLow = ComposeColor(nv.tone(10)),
            surfaceContainerLowest = ComposeColor(nv.tone(4)),
        ) else lightColorScheme(
            primary = ComposeColor(p.tone(40)), primaryContainer = ComposeColor(p.tone(90)), onPrimaryContainer = ComposeColor(p.tone(10)),
            background = ComposeColor(nv.tone(98)), surface = ComposeColor(nv.tone(98)),
            surfaceContainer = ComposeColor(nv.tone(94)), surfaceContainerHigh = ComposeColor(nv.tone(92)),
            surfaceContainerHighest = ComposeColor(nv.tone(90)), surfaceContainerLow = ComposeColor(nv.tone(96)),
            surfaceContainerLowest = ComposeColor(nv.tone(100)),
        )
        return glassLookOf(compose, quiet = true)
    }

    private class Fills(val letter: Int, val functional: Int, val action: Int, val spaceBar: Int, val strip: Int, val ground: Int)

    private fun glassFills(look: GlassLook, withHalo: Boolean): Fills {
        var ground = look.ground.toArgb()
        // the wash from the top centre at its strongest, the worst case under the bar and the top row
        if (withHalo) ground = compositeColors(look.halos[0].color.toArgb(), ground)
        val zone = compositeColors(look.zoneTint.toArgb(), ground)
        return Fills(
            letter = zone,
            functional = compositeColors(look.floatTint.toArgb(), zone),
            action = compositeColors(look.accentTint.toArgb(), zone),
            spaceBar = zone,
            strip = ground,
            ground = ground,
        )
    }

    private fun plainFills(colors: Colors, style: String): Fills {
        val main = colors.get(ColorType.MAIN_BACKGROUND)
        val borders = colors.hasKeyBorders
        // without key borders a letter or functional key has no fill: its text lies on the keyboard's background
        val letter = if (borders) colors.get(ColorType.KEY_BACKGROUND) else main
        val functional = if (borders) colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND) else main
        return Fills(
            letter = compositeColors(letter, main),
            functional = compositeColors(functional, main),
            action = compositeColors(colors.get(ColorType.ACTION_KEY_BACKGROUND), main),
            spaceBar = compositeColors(colors.get(ColorType.SPACE_BAR_BACKGROUND), main),
            strip = compositeColors(colors.get(ColorType.STRIP_BACKGROUND), main),
            ground = main,
        )
    }

    private fun checkPairs(
        colors: Colors, fills: Fills, variant: String, seed: String, mode: String, style: String, borders: String, under: String,
    ) {
        val keyText = colors.get(ColorType.KEY_TEXT)
        // the action key's icon as the keyboard draws it: ACTION_KEY_ICON, which actionKeyIconColorFilter paints
        val actionIcon = colors.get(ColorType.ACTION_KEY_ICON)
        fun check(pair: String, foreground: Int, background: Int, minimum: Double) {
            checks++
            val ratio = calculateContrast(foreground, background)
            if (ratio < minimum) failures.add(Failure(variant, seed, mode, style, borders, under, pair, foreground, background, ratio, minimum))
        }
        check("KEY_TEXT on KEY_BACKGROUND", keyText, fills.letter, 4.5)
        check("KEY_TEXT on FUNCTIONAL_KEY_BACKGROUND", colors.get(ColorType.FUNCTIONAL_KEY_TEXT), fills.functional, 4.5)
        check("ACTION_KEY_ICON on ACTION_KEY_BACKGROUND", actionIcon, fills.action, 3.0)
        check("SPACE_BAR_TEXT on SPACE_BAR_BACKGROUND", colors.get(ColorType.SPACE_BAR_TEXT), fills.spaceBar, 4.5)
        check("SUGGESTED_WORD on STRIP_BACKGROUND", colors.get(ColorType.SUGGESTED_WORD), fills.strip, 4.5)
        check("KEY_ICON on KEY_BACKGROUND", colors.get(ColorType.KEY_ICON), fills.letter, 3.0)
    }

    private fun fill(colors: Colors, style: String, scheme: DynamicScheme?, dark: Boolean, halo: Boolean) =
        if (style == STYLE_GLASS) glassFills(glassLook(scheme!!, dark), halo) else plainFills(colors, style)

    @Test
    fun `dynamic colours are readable on every wallpaper style`() {
        for ((variant, build) in variants) for (seed in seeds) for (night in listOf(false, true)) {
            val scheme = build(Hct.fromInt(seed), night)
            val palettes = palettesOf(scheme)
            val context = contextFor(night)
            val mode = if (night) "night" else "day"
            for (style in styles) {
                // Glass fills ignore the key borders: once
                for (borders in if (style == STYLE_GLASS) listOf(false) else listOf(true, false)) {
                    val colors = DynamicColors(context, style, borders, null) { palettes.getValue(it) }
                    val bordersLabel = if (style == STYLE_GLASS) "n/a" else if (borders) "on" else "off"
                    for (halo in if (style == STYLE_GLASS) listOf(false, true) else listOf(false)) {
                        checkPairs(colors, fill(colors, style, scheme, night, halo), variant.name, "#%06X".format(seed and 0xFFFFFF),
                            mode, style, bordersLabel, if (style != STYLE_GLASS) "main" else if (halo) "halo" else "ground")
                    }
                }
            }
        }
        report("dynamic")
    }

    @Test
    fun `fixed colour themes are readable in every style`() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.prefs()
        try {
            for (theme in fixedThemes) for (style in styles) for (borders in listOf(true, false)) {
                prefs.edit {
                    putString(Settings.PREF_THEME_STYLE, style)
                    putBoolean(Settings.PREF_THEME_KEY_BORDERS, borders)
                }
                SettingsActivity.forceTheme = theme
                SettingsActivity.forceNight = false
                val colors = KeyboardTheme.getColorsForCurrentTheme(context)
                if (style != STYLE_GLASS) {
                    checkPairs(colors, plainFills(colors, style), "fixed", theme, "theme", style, if (borders) "on" else "off", "main")
                } else if (!borders) {
                    // Glass keys are the glass of the phone's wallpaper scheme (GlassKeyDrawable.forColorType), dark by the theme's
                    // background, under the theme's text colours: every wallpaper style and seed of the matching darkness
                    val dark = prefersDarkGlass(colors.get(ColorType.MAIN_BACKGROUND))
                    for ((variant, build) in variants) for (seed in seeds) {
                        val scheme = build(Hct.fromInt(seed), dark)
                        for (halo in listOf(false, true)) {
                            checkPairs(colors, glassFills(glassLook(scheme, dark), halo), "fixed:$theme", "${variant.name} #%06X".format(seed and 0xFFFFFF),
                                if (dark) "night glass" else "day glass", style, "n/a", if (halo) "halo" else "ground")
                        }
                    }
                }
            }
        } finally {
            SettingsActivity.forceTheme = null
            SettingsActivity.forceNight = null
        }
        report("fixed")
    }

    private fun report(what: String) {
        if (failures.isEmpty()) return
        val sorted = failures.sortedBy { it.ratio }
        fail("$what: ${sorted.size} failures of $checks checks\n" + sorted.joinToString("\n"))
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#calculateContrast
    private fun calculateContrast(foreground: Int, background: Int): Double {
        var foreground = foreground
        require(Color.alpha(background) == 255) { "background can not be translucent: #" + Integer.toHexString(background) }
        if (Color.alpha(foreground) < 255) {
            // If the foreground is translucent, composite the foreground over the background
            foreground = compositeColors(foreground, background)
        }
        val luminance1 = calculateLuminance(foreground) + 0.05
        val luminance2 = calculateLuminance(background) + 0.05
        // Now return the lighter luminance divided by the darker luminance
        return Math.max(luminance1, luminance2) / Math.min(luminance1, luminance2)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#calculateLuminance
    private fun calculateLuminance(color: Int): Double {
        val result = DoubleArray(3)
        colorToXYZ(color, result)
        // Luminance is the Y component
        return result[1] / 100
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#colorToXYZ
    private fun colorToXYZ(color: Int, outXyz: DoubleArray) {
        RGBToXYZ(Color.red(color), Color.green(color), Color.blue(color), outXyz)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#RGBToXYZ
    private fun RGBToXYZ(r: Int, g: Int, b: Int, outXyz: DoubleArray) {
        var sr = r / 255.0
        sr = if (sr < 0.04045) sr / 12.92 else Math.pow((sr + 0.055) / 1.055, 2.4)
        var sg = g / 255.0
        sg = if (sg < 0.04045) sg / 12.92 else Math.pow((sg + 0.055) / 1.055, 2.4)
        var sb = b / 255.0
        sb = if (sb < 0.04045) sb / 12.92 else Math.pow((sb + 0.055) / 1.055, 2.4)
        outXyz[0] = 100 * (sr * 0.4124 + sg * 0.3576 + sb * 0.1805)
        outXyz[1] = 100 * (sr * 0.2126 + sg * 0.7152 + sb * 0.0722)
        outXyz[2] = 100 * (sr * 0.0193 + sg * 0.1192 + sb * 0.9505)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#compositeColors
    private fun compositeColors(foreground: Int, background: Int): Int {
        val bgAlpha = Color.alpha(background)
        val fgAlpha = Color.alpha(foreground)
        val a = compositeAlpha(fgAlpha, bgAlpha)
        val r = compositeComponent(Color.red(foreground), fgAlpha, Color.red(background), bgAlpha, a)
        val g = compositeComponent(Color.green(foreground), fgAlpha, Color.green(background), bgAlpha, a)
        val b = compositeComponent(Color.blue(foreground), fgAlpha, Color.blue(background), bgAlpha, a)
        return Color.argb(a, r, g, b)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#compositeAlpha
    private fun compositeAlpha(foregroundAlpha: Int, backgroundAlpha: Int) =
        0xFF - (((0xFF - backgroundAlpha) * (0xFF - foregroundAlpha)) / 0xFF)

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#compositeComponent
    private fun compositeComponent(fgC: Int, fgA: Int, bgC: Int, bgA: Int, a: Int): Int {
        if (a == 0) return 0
        return ((0xFF * fgC * fgA) + (bgC * bgA * (0xFF - fgA))) / (a * 0xFF)
    }
}
