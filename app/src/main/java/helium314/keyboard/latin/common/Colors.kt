// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.common

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.TypedArray
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.widget.ImageView
import androidx.annotation.ColorInt
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.graphics.BlendModeColorFilterCompat
import androidx.core.graphics.BlendModeCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.toBitmap
import com.materialkolor.contrast.Contrast
import com.materialkolor.hct.Hct
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_ROUNDED
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_GLASS
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_HOLO
import helium314.keyboard.keyboard.internal.GlassCalloutItemDrawable
import helium314.keyboard.keyboard.internal.GlassGroundDrawable
import helium314.keyboard.keyboard.internal.GlassKeyDrawable
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_MATERIAL
import helium314.keyboard.keyboard.KeyboardTheme.Companion.isOwnLayout
import helium314.keyboard.latin.common.ColorType.*
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.adjustLuminosityAndKeepAlpha
import helium314.keyboard.latin.utils.brighten
import helium314.keyboard.latin.utils.brightenOrDarken
import helium314.keyboard.latin.utils.darken
import helium314.keyboard.latin.utils.isBrightColor
import helium314.keyboard.latin.utils.isDarkColor
import java.util.EnumMap
import androidx.core.graphics.drawable.toDrawable
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

// Keyboard: the Glass style writes the language on the space bar in the letters' key text colour (iOS writes it in the label
// colour), at Material's high emphasis text opacity, 87 % (https://m2.material.io/design/color/text-legibility.html#legibility-standards);
// the colour's alpha is where MainKeyboardView's fade-out of the language name ends (mLanguageOnSpacebarFinalAlpha)
private const val GLASS_SPACE_BAR_TEXT_ALPHA = 222

// Keyboard: the library's DynamicColor tone rules are internal, so they come over here.
// not ported: fromPalette, fromArgb, getInitialToneFromBackground, Builder (platform: the keyboard builds no DynamicColor)
// not ported: ensureTextColorsGenerated (platform: Swatch caches its colours, a theme computes them once)
// https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/DynamicColor.java#tonePrefersLightForeground
fun tonePrefersLightForeground(tone: Double) = Math.round(tone) < 60

// https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/DynamicColor.java#toneAllowsLightForeground
fun toneAllowsLightForeground(tone: Double) = Math.round(tone) <= 49

// https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/DynamicColor.java#enableLightForeground
fun enableLightForeground(tone: Double): Double {
    if (tonePrefersLightForeground(tone) && !toneAllowsLightForeground(tone)) return 49.0
    return tone
}

// https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/DynamicColor.java#foregroundTone
fun foregroundTone(bgTone: Double, ratio: Double): Double {
    val lighterTone = Contrast.lighterUnsafe(bgTone, ratio)
    val darkerTone = Contrast.darkerUnsafe(bgTone, ratio)
    val lighterRatio = Contrast.ratioOfTones(lighterTone, bgTone)
    val darkerRatio = Contrast.ratioOfTones(darkerTone, bgTone)
    val preferLighter = tonePrefersLightForeground(bgTone)
    if (preferLighter) {
        // "Neglible difference" handles an edge case where the initial contrast ratio is high
        val negligibleDifference = Math.abs(lighterRatio - darkerRatio) < 0.1 && lighterRatio < ratio && darkerRatio < ratio
        return if (lighterRatio >= ratio || lighterRatio >= darkerRatio || negligibleDifference) lighterTone else darkerTone
    }
    return if (darkerRatio >= ratio || darkerRatio >= lighterRatio) darkerTone else lighterTone
}

/** Keyboard: the glass is the dark one when the background's tone prefers a light foreground (DynamicColor#tonePrefersLightForeground). */
fun prefersDarkGlass(@ColorInt background: Int) =
    android.R.color.transparent == background || tonePrefersLightForeground(Hct.fromInt(background).tone)

/** [color] at [tone], its hue, chroma and alpha kept (Hct.from, as DynamicColor's tone functions return tones). */
@ColorInt
private fun atTone(@ColorInt color: Int, tone: Double): Int {
    val hct = Hct.fromInt(color)
    return ColorUtils.setAlphaComponent(Hct.from(hct.hue, hct.chroma, tone).toInt(), Color.alpha(color))
}

/**
 * Keyboard: a [text] and its [fill] (over [ground]) readable at [ratio]: untouched when they are. Else, when the fill
 * prefers a light foreground and the text is lighter than it, the fill goes down to T49 (DynamicColor#enableLightForeground) if
 * [moveFill] allows; the text's tone then moves to DynamicColor#foregroundTone where it still fails; hue and chroma kept.
 */
private fun readablePair(@ColorInt fill: Int, @ColorInt text: Int, ratio: Double, @ColorInt ground: Int, moveFill: Boolean, moveText: Boolean = true): Pair<Int, Int> {
    fun contrast(f: Int, t: Int) = ColorUtils.calculateContrast(ColorUtils.setAlphaComponent(t, 255), ColorUtils.compositeColors(f, ground))
    if (contrast(fill, text) >= ratio) return Pair(fill, text)
    var newFill = fill
    val fillTone = Hct.fromInt(ColorUtils.compositeColors(fill, ground)).tone
    if (moveFill && Color.alpha(fill) == 255 && tonePrefersLightForeground(fillTone) && Hct.fromInt(text).tone > fillTone)
        newFill = atTone(fill, enableLightForeground(fillTone))
    if (contrast(newFill, text) >= ratio) return Pair(newFill, text)
    if (!moveText && moveFill && Color.alpha(fill) == 255) {
        // the text stays (another fill needs it): the fill's tone goes to the one Contrast gives against the text's
        val textTone = Hct.fromInt(text).tone
        val tone = if (textTone > fillTone) Contrast.darker(textTone, ratio) else Contrast.lighter(textTone, ratio)
        if (tone != null) return Pair(atTone(fill, tone), text)
    }
    val newTone = Hct.fromInt(ColorUtils.compositeColors(newFill, ground)).tone
    return Pair(newFill, atTone(text, foregroundTone(newTone, ratio)))
}

/**
 * Keyboard: the icon on the action key, white when it reaches 3:1 on [fill], as Palette's Swatch chooses its title text colour
 * (calculateMinimumAlpha of white at MIN_CONTRAST_TITLE_TEXT, -1 meaning it cannot), else the on-colour of [fill]: its hue and
 * chroma at DynamicColor#foregroundTone for 3.0.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/palette/palette/src/main/java/androidx/palette/graphics/Palette.java#ensureTextColorsGenerated
 */
@ColorInt
private fun actionIconOn(@ColorInt fill: Int, @ColorInt ground: Int): Int {
    val opaque = ColorUtils.compositeColors(fill, ground)
    if (ColorUtils.calculateMinimumAlpha(Color.WHITE, opaque, 3.0f) != -1) return Color.WHITE
    // onPrimaryContainer: tone 30 on a light container, foregroundTone(containerTone, 4.5) where that does not read 4.5:1
    // https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/ColorSpec2021.java#onPrimaryContainer
    val onContainer = atTone(opaque, 30.0)
    if (ColorUtils.calculateContrast(onContainer, opaque) >= 4.5) return onContainer
    return atTone(opaque, foregroundTone(Hct.fromInt(opaque).tone, 4.5))
}

/**
 * Keyboard: the alpha of the space bar's text, at least [floor] and the least that reaches 4.5:1 on [fill] (Palette's body
 * text, calculateMinimumAlpha at MIN_CONTRAST_BODY_TEXT); full when it cannot.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/palette/palette/src/main/java/androidx/palette/graphics/Palette.java#ensureTextColorsGenerated
 */
private fun spaceBarTextAlpha(@ColorInt text: Int, @ColorInt fill: Int, @ColorInt ground: Int, floor: Int): Int {
    val minimum = ColorUtils.calculateMinimumAlpha(ColorUtils.setAlphaComponent(text, 255), ColorUtils.compositeColors(fill, ground), 4.5f)
    return if (minimum == -1) 255 else Math.max(floor, minimum)
}

/**
 * Keyboard: each key's fill and its text read 4.5:1 (readablePair), a pair that passes staying as it is; without key borders
 * the keys lie on the background mRgb, which stays and the text moves. The space bar's text keeps the least alpha that reads
 * 4.5:1, as Palette's body text (ensureTextColorsGenerated), over foregroundTone's lighter and darker tones.
 * Returns the key fill, the functional fill, the text, the space bar fill and its text.
 * not ported: foregroundTone (in Colors.kt#foregroundTone)
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/palette/palette/src/main/java/androidx/palette/graphics/Palette.java#ensureTextColorsGenerated
 */
private fun ensureTextColorsGenerated(mRgb: Int, borders: Boolean, lightFill: Int, darkFill: Int, bodyTextColor: Int, spaceFill: Int, spaceTextColor: Int): IntArray {
    var lightBodyAlpha = lightFill
    var darkBodyAlpha = darkFill
    var titleTextColor = bodyTextColor
    // the text moves for the first fill, the second fill then moves to it
    val lightTitleAlpha = readablePair(if (borders) lightBodyAlpha else mRgb, titleTextColor, 4.5, mRgb, borders)
    if (borders) lightBodyAlpha = lightTitleAlpha.first
    titleTextColor = lightTitleAlpha.second
    val darkTitleAlpha = readablePair(if (borders) darkBodyAlpha else mRgb, titleTextColor, 4.5, mRgb, borders, moveText = !borders)
    if (borders) darkBodyAlpha = darkTitleAlpha.first
    titleTextColor = darkTitleAlpha.second
    val lighterTone = readablePair(spaceFill, ColorUtils.setAlphaComponent(spaceTextColor, 255), 4.5, mRgb, true)
    val darkerTone = spaceBarTextAlpha(lighterTone.second, lighterTone.first, mRgb, Color.alpha(spaceTextColor))
    return intArrayOf(lightBodyAlpha, darkBodyAlpha, titleTextColor, lighterTone.first, ColorUtils.setAlphaComponent(lighterTone.second, darkerTone))
}

interface Colors {
    // these theme parameters should no be in here, but are still used
    /** used in KeyboardView for label placement */
    val themeStyle: String
    /** used in parser to decide background of ZWNJ key */
    val hasKeyBorders: Boolean
    val accentShiftedIcon: Boolean get() =
        Settings.getCurrentContext().prefs().getBoolean(Settings.PREF_ACCENT_SHIFTED_ICON, Defaults.PREF_ACCENT_SHIFTED_ICON)

    /** use to check whether colors have changed, for colors (in)directly derived from context,
     *  e.g. night mode or potentially changing system colors */
    fun haveColorsChanged(context: Context): Boolean = false

    /** get the colorInt */
    @ColorInt fun get(color: ColorType): Int

    /** apply a color to the [drawable], may be through color filter or tint (with or without state list) */
    fun setColor(drawable: Drawable, color: ColorType)

    /** set a foreground color to the [view] */
    fun setColor(view: ImageView, color: ColorType)

    /** set a background to the [view], may replace or adjust existing background */
    fun setBackground(view: View, color: ColorType)

    /** returns a colored drawable selected from [attr], which must contain using R.styleable.KeyboardView_* */
    fun selectAndColorDrawable(attr: TypedArray, color: ColorType): Drawable {
        // Keyboard: Glass draws every key as a pane of glass, which keeps its own colours (no setColor)
        if (themeStyle == STYLE_GLASS && (color == POPUP_KEYS_BACKGROUND || color == ACTION_KEY_POPUP_KEYS_BACKGROUND))
            return GlassCalloutItemDrawable.forColors(Settings.getCurrentContext(), this) // Keyboard: the items of the action callout have no key under them
        if (themeStyle == STYLE_GLASS)
            return GlassKeyDrawable.forColorType(Settings.getCurrentContext(), prefersDarkGlass(get(MAIN_BACKGROUND)), color)
        val drawable = when (color) {
            KEY_BACKGROUND, MORE_SUGGESTIONS_WORD_BACKGROUND, ACTION_KEY_POPUP_KEYS_BACKGROUND, POPUP_KEYS_BACKGROUND ->
                attr.getDrawable(R.styleable.KeyboardView_keyBackground)
            FUNCTIONAL_KEY_BACKGROUND -> attr.getDrawable(R.styleable.KeyboardView_functionalKeyBackground)
            SPACE_BAR_BACKGROUND -> {
                if (hasKeyBorders) attr.getDrawable(R.styleable.KeyboardView_spacebarBackground)
                else attr.getDrawable(R.styleable.KeyboardView_spacebarNoBorderBackground)
            }
            ACTION_KEY_BACKGROUND -> {
                if (themeStyle == STYLE_HOLO && hasKeyBorders) // no borders has a very small pressed drawable otherwise
                    attr.getDrawable(R.styleable.KeyboardView_functionalKeyBackground)
                else
                    attr.getDrawable(R.styleable.KeyboardView_keyBackground)
            }
            else -> null // keyBackground
        }?.mutate() ?: attr.getDrawable(R.styleable.KeyboardView_keyBackground)?.mutate()!! // keyBackground always exists

        setColor(drawable, color)
        return drawable
    }

    /**
     * Keyboard: gives [view] the Glass ground (the look's ground and halos) as its background, once.
     * Built from drawGround (Modules glass/Glass.kt, latin/ui/glass/Glass.kt in the app) and
     * https://developer.android.com/reference/android/view/View#setBackground(android.graphics.drawable.Drawable).
     */
    fun setGlassGround(view: View) {
        if (view.background is GlassGroundDrawable) return
        val look = GlassKeyDrawable.lookFor(view.context, prefersDarkGlass(get(MAIN_BACKGROUND)))
        if (view.id != R.id.main_keyboard_frame) {
            view.background = GlassGroundDrawable(look)
            return
        }
        // Keyboard: the keyboard frame is a glass sheet with rounded top corners as iOS 26's; its shadow and the
        // views above it draw outside the bounds (ViewGroup.setClipChildren,
        // https://developer.android.com/reference/android/view/ViewGroup#setClipChildren(boolean))
        val density = view.resources.displayMetrics.density
        view.background = GlassGroundDrawable(look, GlassGroundDrawable.TOP_RADIUS_DP * density, density)
        (view as? android.view.ViewGroup)?.clipChildren = false
        (view.parent as? android.view.ViewGroup)?.clipChildren = false
    }

    /**
     * Keyboard: with the Glass style the bar above the keys has no band (the frame's ground shows under it):
     * its views get no background and its icon buttons (the emoji categories, the clipboard tools) a bare icon with the
     * round glass only under the finger (GlassKeyDrawable.forStripButton, bare), as iOS's and Gboard's, after
     * KeyboardKit 9.9.1's Autocomplete.Toolbar (https://github.com/KeyboardKit/KeyboardKit/blob/9.9.1/Sources/KeyboardKit/Autocomplete/Autocomplete%2BToolbar.swift).
     * Set as View.background (https://developer.android.com/reference/android/view/View#setBackground(android.graphics.drawable.Drawable)).
     */
    fun setGlassStrip(view: View, color: ColorType): Boolean {
        if (themeStyle != STYLE_GLASS || color != STRIP_BACKGROUND) return false
        view.background = if (view is android.widget.ImageView) GlassKeyDrawable.forStripButton(view.context, this, view, bare = true) else null
        return true
    }

    /**
     * Keyboard: with the Glass style, gives the view behind popup keys and more suggestions a pane of
     * glass (GlassKeyDrawable.Kind.PANEL) in place of the plain colour; false for any other case.
     * Set as View.background (https://developer.android.com/reference/android/view/View#setBackground(android.graphics.drawable.Drawable)).
     */
    fun setGlassPanel(view: View, color: ColorType): Boolean {
        if (setGlassStrip(view, color)) return true
        if (themeStyle != STYLE_GLASS || (color != POPUP_KEYS_BACKGROUND && color != MORE_SUGGESTIONS_BACKGROUND)) return false
        view.background = GlassKeyDrawable.forPanel(view.context, prefersDarkGlass(get(MAIN_BACKGROUND)))
        return true
    }
}

@RequiresApi(Build.VERSION_CODES.S)
class DynamicColors(context: Context, override val themeStyle: String, override val hasKeyBorders: Boolean, private var keyboardBackground: Drawable? = null,
    // Keyboard: Android's palette colours, read as ContextCompat.getColor does
    // (https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/ContextCompat.java#getColor);
    // ColourContrastTest gives the palettes of each wallpaper style
    private val systemColor: (Int) -> Int = { ContextCompat.getColor(context, it) }
) : Colors {

    private val isNight = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private val accent = getAccent(context)
    private val gesture = getGesture(context)
    private val background = getBackground(context)
    private val keyBackground = getKeyBackground(context)
    private val functionalKey = getFunctionalKey(context)
    private val spaceBar = getKeyBackground(context)
    private val keyText = getKeyText(context)
    private val keyHintText = getKeyHintText(context)
    private val spaceBarText = getSpaceBarText(context)
    private val glassSpaceBarText = ColorUtils.setAlphaComponent(keyText, GLASS_SPACE_BAR_TEXT_ALPHA) // Keyboard
    // Keyboard: white on the action key when it reaches 3:1, else its on-colour (Palette's Swatch title text colour)
    private val actionKeyIcon = actionIconOn(accent, background)

    private fun getAccent(context: Context) = if (isNight) systemColor(android.R.color.system_accent1_100)
        else systemColor(android.R.color.system_accent1_200)
    private fun getGesture(context: Context) = if (isNight) accent
        else systemColor(android.R.color.system_accent1_600)
    private fun getBackground(context: Context) = if (isNight) systemColor(android.R.color.system_neutral1_900)
        else systemColor(android.R.color.system_neutral1_50)
    private fun getKeyBackground(context: Context) = if (isNight) systemColor(android.R.color.system_neutral1_800)
        else  systemColor(android.R.color.system_neutral1_0)
    private fun getFunctionalKey(context: Context) = if (isNight) systemColor(android.R.color.system_accent2_300)
        else systemColor(android.R.color.system_accent2_100)
    private fun getKeyText(context: Context) = if (isNight) systemColor(android.R.color.system_neutral1_50)
        else systemColor(android.R.color.system_accent3_900)
    private fun getKeyHintText(context: Context) = if (isNight) keyText
        else systemColor(android.R.color.system_accent3_700)
    private fun getSpaceBarText(context: Context): Int {
        val text = if (isNight) systemColor(android.R.color.system_neutral1_50) else systemColor(android.R.color.system_accent3_700)
        // Keyboard: at least 127, and the least that reads 4.5:1 on the space bar (Palette's body text)
        return ColorUtils.setAlphaComponent(text, spaceBarTextAlpha(text, getKeyBackground(context), getBackground(context), 127))
    }

    override fun haveColorsChanged(context: Context) =
        accent != getAccent(context)
                || gesture != getGesture(context)
                || background != getBackground(context)
                || keyBackground != getKeyBackground(context)
                || functionalKey != getFunctionalKey(context)
                || keyText != getKeyText(context)
                || keyHintText != getKeyHintText(context)
                || spaceBarText != getSpaceBarText(context)

    private val navBar: Int
    /** brightened or darkened variant of [background], to be used if exact background color would be
     *  bad contrast, e.g. popup keys popup or no border space bar */
    private val adjustedBackground: Int
    /** further brightened or darkened variant of [adjustedBackground] */
    private val doubleAdjustedBackground: Int
    /** brightened or darkened variant of [keyText] */
    private val adjustedKeyText: Int

    private val backgroundFilter: ColorFilter
    private val adjustedBackgroundFilter: ColorFilter
    private val keyTextFilter: ColorFilter
    private val accentColorFilter: ColorFilter
    /** color filter for the white action key icons in material theme, switches to gray if necessary for contrast */
    private val actionKeyIconColorFilter: ColorFilter?

    private val backgroundStateList: ColorStateList
    private val keyStateList: ColorStateList
    private val functionalKeyStateList: ColorStateList
    private val actionKeyStateList: ColorStateList
    private val spaceBarStateList: ColorStateList
    private val adjustedBackgroundStateList: ColorStateList
    private val stripBackgroundList: ColorStateList
    private val toolbarKeyStateList = activatedStateList(
        keyText,
        if (isBrightColor(keyText)) darken(darken(keyText))
        else brighten(brighten(keyText))
    )

    /** darkened variant of [accent] because the accent color is always light for dynamic colors */
    private val adjustedAccent: Int = darken(accent)
    /** further darkened variant of [adjustedAccent] */
    private val doubleAdjustedAccent: Int = darken(adjustedAccent)

    /** darkened variant of [functionalKey] used in day mode */
    private val adjustedFunctionalKey: Int = darken(functionalKey)
    /** further darkened variant of [adjustedFunctionalKey] */
    private val doubleAdjustedFunctionalKey: Int = darken(adjustedFunctionalKey)

    /** brightened variant of [keyBackground] used in night mode */
    private val adjustedKeyBackground: Int = brighten(keyBackground)
    /** further brightened variant of [adjustedKeyBackground] */
    private val doubleAdjustedKeyBackground: Int = brighten(adjustedKeyBackground)
    private var backgroundSetupDone = false

    init {
        accentColorFilter = colorFilter(doubleAdjustedAccent)

        if (themeStyle == STYLE_HOLO && keyboardBackground == null) {
            val darkerBackground = adjustLuminosityAndKeepAlpha(background, -0.2f)
            navBar = darkerBackground
            keyboardBackground = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(background, darkerBackground))
            backgroundSetupDone = true
        } else {
            navBar = background
        }

        // todo (idea): make better use of the states?
        //  could also use / create StateListDrawables in colors (though that's a style than a color...)
        //  this would better allow choosing e.g. cornered/rounded drawables for poup keys or moreSuggestions
        backgroundFilter = colorFilter(background)
        adjustedKeyText = brightenOrDarken(keyText, true)

        if (isDarkColor(background)) {
            adjustedBackground = brighten(background)
            doubleAdjustedBackground = brighten(adjustedBackground)
        } else {
            adjustedBackground = darken(background)
            doubleAdjustedBackground = darken(adjustedBackground)
        }
        adjustedBackgroundStateList =
            if (themeStyle == STYLE_HOLO) {
                pressedStateList(accent, adjustedBackground)
            } else if (isNight) {
                if (hasKeyBorders) pressedStateList(doubleAdjustedAccent, keyBackground)
                else pressedStateList(adjustedAccent, adjustedKeyBackground)
            } else {
                pressedStateList(accent, Color.WHITE)
            }

        // Keyboard: our layout (Glass and Rounded, isOwnLayout) has no band: the strip's views clear at rest, as HeliBoard
        // draws them over a background image or with key borders
        val stripBackground = if (keyboardBackground == null && !hasKeyBorders && !isOwnLayout(themeStyle)) {
            if (isDarkColor(background)) 0x16ffffff else 0x11000000
        } else {
            Color.TRANSPARENT
        }
        val pressedStripElementBackground = if (keyboardBackground == null) adjustedBackground
        else if (isDarkColor(background)) 0x22ffffff else 0x11000000
        stripBackgroundList = pressedStateList(pressedStripElementBackground, stripBackground)

        adjustedBackgroundFilter =
            if (themeStyle == STYLE_HOLO) colorFilter(adjustedBackground)
            else colorFilter(keyBackground)

        if (hasKeyBorders) {
            backgroundStateList =
                if (!isNight) pressedStateList(adjustedFunctionalKey, background)
                else pressedStateList(adjustedKeyBackground, background)

            keyStateList =
                if (!isNight) pressedStateList(adjustedBackground, keyBackground)
                else pressedStateList(adjustedKeyBackground, keyBackground)

            functionalKeyStateList =
                if (!isNight) pressedStateList(doubleAdjustedFunctionalKey, functionalKey)
                else pressedStateList(functionalKey, doubleAdjustedKeyBackground)

            actionKeyStateList =
                if (!isNight) pressedStateList(gesture, accent)
                else pressedStateList(doubleAdjustedAccent, accent)

            spaceBarStateList =
                if (themeStyle == STYLE_HOLO) pressedStateList(spaceBar, spaceBar)
                else keyStateList

        } else {
            // need to set color to background if key borders are disabled, or there will be ugly keys
            backgroundStateList =
                if (!isNight) pressedStateList(adjustedFunctionalKey, background)
                else pressedStateList(adjustedKeyBackground, background)

            keyStateList =
                if (!isNight) pressedStateList(adjustedFunctionalKey, Color.TRANSPARENT)
                else pressedStateList(functionalKey, Color.TRANSPARENT)

            functionalKeyStateList =
                if (themeStyle == STYLE_HOLO) pressedStateList(functionalKey, Color.TRANSPARENT)
                else keyStateList

            actionKeyStateList =
                if (themeStyle == STYLE_HOLO) pressedStateList(accent, Color.TRANSPARENT)
                else if (!isNight) pressedStateList(gesture, accent)
                else pressedStateList(doubleAdjustedAccent, accent)

            spaceBarStateList =
                if (!isNight) pressedStateList(gesture, adjustedFunctionalKey)
                else pressedStateList(adjustedKeyBackground, spaceBar)
        }
        keyTextFilter = colorFilter(keyText)

        actionKeyIconColorFilter = when {
            themeStyle == STYLE_HOLO || themeStyle == STYLE_GLASS -> keyTextFilter
            // the white icon may not have enough contrast: the on-colour of the accent then (actionIconOn)
            actionKeyIcon != Color.WHITE -> colorFilter(actionKeyIcon)
            else -> null
        }
    }

    override fun get(color: ColorType): Int = when (color) {
        TOOL_BAR_KEY_ENABLED_BACKGROUND, EMOJI_CATEGORY_SELECTED, ACTION_KEY_BACKGROUND, CLIPBOARD_PIN -> accent
        SHIFT_KEY_ICON -> if (accentShiftedIcon) accent else keyText
        AUTOFILL_BACKGROUND_CHIP, GESTURE_PREVIEW, POPUP_KEYS_BACKGROUND, MORE_SUGGESTIONS_BACKGROUND, KEY_PREVIEW_BACKGROUND -> adjustedBackground
        TOOL_BAR_EXPAND_KEY_BACKGROUND -> if (!isNight) accent else doubleAdjustedBackground
        GESTURE_TRAIL -> gesture
        KEY_TEXT, SUGGESTION_AUTO_CORRECT, REMOVE_SUGGESTION_ICON, EMOJI_KEY_TEXT, KEY_PREVIEW_TEXT, POPUP_KEY_TEXT,
            KEY_ICON, POPUP_KEY_ICON, ONE_HANDED_MODE_BUTTON, EMOJI_CATEGORY, TOOL_BAR_KEY, FUNCTIONAL_KEY_TEXT,
            EMOJI_SEARCH_TEXT, CLIPBOARD_SUGGESTION_ICON -> keyText
        KEY_HINT_TEXT -> keyHintText
        SPACE_BAR_TEXT -> if (themeStyle == STYLE_GLASS) glassSpaceBarText else spaceBarText // Keyboard
        FUNCTIONAL_KEY_BACKGROUND, EMOJI_SEARCH_BACKGROUND -> if (!isNight) functionalKey else doubleAdjustedKeyBackground
        SPACE_BAR_BACKGROUND -> spaceBar
        MORE_SUGGESTIONS_WORD_BACKGROUND, MAIN_BACKGROUND -> background
        KEY_BACKGROUND -> keyBackground
        ACTION_KEY_POPUP_KEYS_BACKGROUND -> if (themeStyle == STYLE_HOLO) adjustedBackground else accent
        STRIP_BACKGROUND -> if (!hasKeyBorders && themeStyle == STYLE_MATERIAL) adjustedBackground else background
        CLIPBOARD_SUGGESTION_BACKGROUND -> keyBackground
        NAVIGATION_BAR -> navBar
        MORE_SUGGESTIONS_HINT, SUGGESTED_WORD, SUGGESTION_TYPED_WORD, SUGGESTION_VALID_WORD -> adjustedKeyText
        ACTION_KEY_ICON -> if (themeStyle == STYLE_GLASS) keyText else actionKeyIcon // Keyboard: Glass action key is a pale pane by day
        TOOL_BAR_EXPAND_KEY -> Color.WHITE
    }

    override fun setColor(drawable: Drawable, color: ColorType) {
        val colorStateList = when (color) {
            MORE_SUGGESTIONS_WORD_BACKGROUND -> backgroundStateList
            KEY_BACKGROUND -> keyStateList
            FUNCTIONAL_KEY_BACKGROUND -> functionalKeyStateList
            ACTION_KEY_BACKGROUND -> actionKeyStateList
            SPACE_BAR_BACKGROUND -> spaceBarStateList
            POPUP_KEYS_BACKGROUND -> adjustedBackgroundStateList
            STRIP_BACKGROUND -> stripBackgroundList
            ACTION_KEY_POPUP_KEYS_BACKGROUND -> if (themeStyle == STYLE_HOLO) adjustedBackgroundStateList
                else actionKeyStateList
            TOOL_BAR_KEY -> toolbarKeyStateList
            else -> null // use color filter
        }
        if (colorStateList == null) {
            drawable.colorFilter = getColorFilter(color)
            return
        }
        DrawableCompat.setTintMode(drawable, PorterDuff.Mode.MULTIPLY)
        DrawableCompat.setTintList(drawable, colorStateList)
    }

    override fun setColor(view: ImageView, color: ColorType) {
        if (color == TOOL_BAR_KEY) {
            setColor(view.drawable, color)
            return
        }
        view.colorFilter = getColorFilter(color)
    }

    private fun getColorFilter(color: ColorType): ColorFilter? = when (color) {
        EMOJI_CATEGORY_SELECTED, CLIPBOARD_PIN -> accentColorFilter
        SHIFT_KEY_ICON -> if (accentShiftedIcon) accentColorFilter else keyTextFilter
        REMOVE_SUGGESTION_ICON, EMOJI_CATEGORY, KEY_TEXT,
            KEY_ICON, ONE_HANDED_MODE_BUTTON, TOOL_BAR_KEY, TOOL_BAR_EXPAND_KEY -> keyTextFilter
        KEY_PREVIEW_BACKGROUND -> adjustedBackgroundFilter
        ACTION_KEY_ICON -> actionKeyIconColorFilter
        else -> colorFilter(get(color))
    }

    override fun setBackground(view: View, color: ColorType) {
        if (setGlassPanel(view, color)) return // Keyboard: Glass panels behind popup keys and more suggestions
        if (view.background == null)
            view.setBackgroundColor(Color.WHITE) // set white to make the color filters work
        when (color) {
            KEY_PREVIEW_BACKGROUND -> view.background.colorFilter = adjustedBackgroundFilter
            FUNCTIONAL_KEY_BACKGROUND, KEY_BACKGROUND, MORE_SUGGESTIONS_WORD_BACKGROUND, SPACE_BAR_BACKGROUND, STRIP_BACKGROUND, CLIPBOARD_SUGGESTION_BACKGROUND -> setColor(view.background, color)
            ONE_HANDED_MODE_BUTTON -> setColor(view.background, if (keyboardBackground == null) MAIN_BACKGROUND else STRIP_BACKGROUND)
            MORE_SUGGESTIONS_BACKGROUND -> view.background.colorFilter = backgroundFilter
            POPUP_KEYS_BACKGROUND ->
                if (themeStyle != STYLE_HOLO)
                    setColor(view.background, POPUP_KEYS_BACKGROUND)
                else view.background.colorFilter = adjustedBackgroundFilter
            MAIN_BACKGROUND -> {
                if (keyboardBackground != null) {
                    if (!backgroundSetupDone) {
                        keyboardBackground = keyboardBackground!!.toBitmap(view.width, view.height).toDrawable(view.context.resources)
                        backgroundSetupDone = true
                    }
                    view.background = keyboardBackground
                } else if (themeStyle == STYLE_GLASS) {
                    setGlassGround(view)
                } else {
                    view.background.colorFilter = backgroundFilter
                }
            }
            else -> view.background.colorFilter = backgroundFilter
        }
    }
}

class DefaultColors (
    override val themeStyle: String,
    override val hasKeyBorders: Boolean,
    private val accent: Int,
    private val background: Int,
    keyBackground0: Int,
    funcKey0: Int,
    spaceBar0: Int,
    keyText0: Int,
    private val keyHintText: Int,
    private val suggestionText: Int = keyText0,
    spaceBarText0: Int = keyHintText,
    private val gesture: Int = accent,
    private var keyboardBackground: Drawable? = null,
) : Colors {
    // Keyboard (point 22): Rounded and Material read 4.5:1 per pair (ensureTextColorsGenerated, above); Glass has no key fill of
    // its own, its text reads on the background
    // the glass's text lies on a surface of its scheme, lighter than its keys when dark, darker when light: the background's hue at T31 or T79,
    // the ground under its strongest halo at the worst (ColourContrastTest)
    private val mRgb = if (themeStyle != STYLE_GLASS) background else atTone(background, if (prefersDarkGlass(background)) 31.0 else 79.0)
    private val mBodyTextColor = if (themeStyle == STYLE_ROUNDED || themeStyle == STYLE_MATERIAL || themeStyle == STYLE_GLASS)
        ensureTextColorsGenerated(mRgb, hasKeyBorders && themeStyle != STYLE_GLASS,
            keyBackground0, funcKey0, keyText0, spaceBar0, spaceBarText0)
        else intArrayOf(keyBackground0, funcKey0, keyText0, spaceBar0, spaceBarText0)
    private val keyBackground = mBodyTextColor[0]
    private val funcKey = mBodyTextColor[1]
    private val keyText = mBodyTextColor[2]
    private val spaceBar = mBodyTextColor[3]
    private val spaceBarText = mBodyTextColor[4]
    private val navBar: Int
    /** brightened or darkened variant of [background], to be used if exact background color would be
     *  bad contrast, e.g. popup keys popup or no border space bar */
    private val adjustedBackground: Int
    /** further brightened or darkened variant of [adjustedBackground] */
    private val doubleAdjustedBackground: Int
    private val adjustedSuggestionText: Int
    // white on the action key when it reaches 3:1, else its on-colour (actionIconOn)
    private val actionKeyIcon = if (themeStyle == STYLE_ROUNDED || themeStyle == STYLE_MATERIAL) actionIconOn(accent, background) else Color.WHITE
    // Keyboard: at least its opacity, and the least that reads 4.5:1 on the ground under its strongest halo (Palette's body text)
    private val glassSpaceBarText = ColorUtils.setAlphaComponent(keyText, spaceBarTextAlpha(keyText, mRgb, mRgb, GLASS_SPACE_BAR_TEXT_ALPHA))

    private val backgroundFilter = colorFilter(background)
    private val adjustedBackgroundFilter: ColorFilter
    private val keyTextFilter: ColorFilter
    private val suggestionTextFilter = colorFilter(suggestionText)
    private val accentColorFilter = colorFilter(accent)

    /** color filter for the white action key icons in material theme, switches to gray if necessary for contrast */
    private val actionKeyIconColorFilter: ColorFilter?

    private val backgroundStateList: ColorStateList
    private val keyStateList: ColorStateList
    private val functionalKeyStateList: ColorStateList
    private val actionKeyStateList: ColorStateList
    private val spaceBarStateList: ColorStateList
    private val adjustedBackgroundStateList: ColorStateList
    private val stripBackgroundList: ColorStateList
    private val toolbarKeyStateList = activatedStateList(
        suggestionText,
        if (isBrightColor(suggestionText)) darken(darken(suggestionText))
        else brighten(brighten(suggestionText))
    )
    private var backgroundSetupDone = false

    init {
        if (isDarkColor(background)) {
            adjustedBackground = brighten(background)
            doubleAdjustedBackground = brighten(adjustedBackground)
        } else {
            adjustedBackground = darken(background)
            doubleAdjustedBackground = darken(adjustedBackground)
        }
        adjustedBackgroundStateList = pressedStateList(doubleAdjustedBackground, adjustedBackground)
        // Keyboard: the suggested word reads 4.5:1 on the strip's colour (readablePair moves the text, not the background)
        adjustedSuggestionText = brightenOrDarken(suggestionText, true).let {
            if (themeStyle == STYLE_GLASS) readablePair(mRgb, it, 4.5, mRgb, false).second
            else if (themeStyle != STYLE_ROUNDED && themeStyle != STYLE_MATERIAL) it
            else readablePair(if (!hasKeyBorders && themeStyle == STYLE_MATERIAL) adjustedBackground else background, it, 4.5, background, false).second
        }

        val stripBackground: Int
        val pressedStripElementBackground: Int
        // Keyboard: no band in our layout (isOwnLayout), the strip's views clear at rest as over a background image
        if (keyboardBackground != null || isOwnLayout(themeStyle) || (themeStyle == STYLE_HOLO && hasKeyBorders)) {
            stripBackground = Color.TRANSPARENT
            pressedStripElementBackground = if (isDarkColor(background)) 0x22ffffff // assume background is similar to the background color
                else 0x11000000
        } else if (hasKeyBorders) {
            stripBackground = background
            pressedStripElementBackground = adjustedBackground
        } else {
            stripBackground = adjustedBackground
            pressedStripElementBackground = doubleAdjustedBackground
        }
        stripBackgroundList = pressedStateList(pressedStripElementBackground, stripBackground)

        if (themeStyle == STYLE_HOLO && keyboardBackground == null) {
            val darkerBackground = adjustLuminosityAndKeepAlpha(background, -0.2f)
            navBar = darkerBackground
            keyboardBackground = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(background, darkerBackground))
            backgroundSetupDone = true
        } else {
            navBar = background
        }

        adjustedBackgroundFilter = colorFilter(adjustedBackground)
        if (hasKeyBorders) {
            backgroundStateList = pressedStateList(brightenOrDarken(background, true), background)
            keyStateList = if (themeStyle == STYLE_HOLO) pressedStateList(keyBackground, keyBackground)
                else pressedStateList(brightenOrDarken(keyBackground, true), keyBackground)
            functionalKeyStateList = pressedStateList(brightenOrDarken(funcKey, true), funcKey)
            actionKeyStateList = if (themeStyle == STYLE_HOLO) functionalKeyStateList
                else pressedStateList(brightenOrDarken(accent, true), accent)
            spaceBarStateList = if (themeStyle == STYLE_HOLO) pressedStateList(spaceBar, spaceBar)
                else pressedStateList(brightenOrDarken(spaceBar, true), spaceBar)
        } else {
            // need to set color to background if key borders are disabled, or there will be ugly keys
            backgroundStateList = pressedStateList(brightenOrDarken(background, true), background)
            keyStateList = pressedStateList(keyBackground, Color.TRANSPARENT)
            functionalKeyStateList = keyStateList
            actionKeyStateList = if (themeStyle == STYLE_HOLO) functionalKeyStateList
                else pressedStateList(brightenOrDarken(accent, true), accent)
            spaceBarStateList = pressedStateList(brightenOrDarken(spaceBar, true), spaceBar)
        }
        keyTextFilter = colorFilter(keyText)
        actionKeyIconColorFilter = when {
            themeStyle == STYLE_HOLO || themeStyle == STYLE_GLASS -> keyTextFilter
            // the white icon may not have enough contrast: the on-colour of the accent then (actionIconOn)
            actionKeyIcon != Color.WHITE -> colorFilter(actionKeyIcon)
            else -> null
        }
    }

    override fun get(color: ColorType): Int = when (color) {
        TOOL_BAR_KEY_ENABLED_BACKGROUND, EMOJI_CATEGORY_SELECTED, ACTION_KEY_BACKGROUND, CLIPBOARD_PIN -> accent
        SHIFT_KEY_ICON -> if (accentShiftedIcon) accent else keyText
        AUTOFILL_BACKGROUND_CHIP -> if (themeStyle == STYLE_MATERIAL && !hasKeyBorders) background else adjustedBackground
        GESTURE_PREVIEW, POPUP_KEYS_BACKGROUND, MORE_SUGGESTIONS_BACKGROUND, KEY_PREVIEW_BACKGROUND -> adjustedBackground
        TOOL_BAR_EXPAND_KEY_BACKGROUND, CLIPBOARD_SUGGESTION_BACKGROUND -> doubleAdjustedBackground
        GESTURE_TRAIL -> gesture
        KEY_TEXT, REMOVE_SUGGESTION_ICON, FUNCTIONAL_KEY_TEXT, KEY_ICON, EMOJI_KEY_TEXT,
            POPUP_KEY_TEXT, POPUP_KEY_ICON, KEY_PREVIEW_TEXT, EMOJI_SEARCH_TEXT, CLIPBOARD_SUGGESTION_ICON -> keyText
        KEY_HINT_TEXT -> keyHintText
        SPACE_BAR_TEXT -> if (themeStyle == STYLE_GLASS) glassSpaceBarText else spaceBarText // Keyboard
        FUNCTIONAL_KEY_BACKGROUND, EMOJI_SEARCH_BACKGROUND -> funcKey
        SPACE_BAR_BACKGROUND -> spaceBar
        MORE_SUGGESTIONS_WORD_BACKGROUND, MAIN_BACKGROUND -> background
        KEY_BACKGROUND -> keyBackground
        ACTION_KEY_POPUP_KEYS_BACKGROUND -> if (themeStyle == STYLE_HOLO) adjustedBackground else accent
        STRIP_BACKGROUND -> if (!hasKeyBorders && themeStyle == STYLE_MATERIAL) adjustedBackground else background
        NAVIGATION_BAR -> navBar
        SUGGESTION_AUTO_CORRECT, EMOJI_CATEGORY, TOOL_BAR_KEY, TOOL_BAR_EXPAND_KEY, ONE_HANDED_MODE_BUTTON -> suggestionText
        MORE_SUGGESTIONS_HINT, SUGGESTED_WORD, SUGGESTION_TYPED_WORD, SUGGESTION_VALID_WORD -> adjustedSuggestionText
        ACTION_KEY_ICON -> if (themeStyle == STYLE_GLASS) keyText else actionKeyIcon // Keyboard: Glass action key is a pale pane by day
    }

    override fun setColor(drawable: Drawable, color: ColorType) {
        val colorStateList = when (color) {
            MORE_SUGGESTIONS_WORD_BACKGROUND -> backgroundStateList
            KEY_BACKGROUND -> keyStateList
            FUNCTIONAL_KEY_BACKGROUND -> functionalKeyStateList
            ACTION_KEY_BACKGROUND -> actionKeyStateList
            SPACE_BAR_BACKGROUND -> spaceBarStateList
            POPUP_KEYS_BACKGROUND -> adjustedBackgroundStateList
            STRIP_BACKGROUND -> stripBackgroundList
            ACTION_KEY_POPUP_KEYS_BACKGROUND -> if (themeStyle == STYLE_HOLO) adjustedBackgroundStateList
                else actionKeyStateList
            TOOL_BAR_KEY -> toolbarKeyStateList
            else -> null // use color filter
        }
        if (colorStateList == null) {
            drawable.colorFilter = getColorFilter(color)
            return
        }
        DrawableCompat.setTintMode(drawable, PorterDuff.Mode.MULTIPLY)
        DrawableCompat.setTintList(drawable, colorStateList)
    }

    override fun setColor(view: ImageView, color: ColorType) {
        if (color == TOOL_BAR_KEY) {
            setColor(view.drawable, color)
            return
        }
        view.colorFilter = getColorFilter(color)
    }

    override fun setBackground(view: View, color: ColorType) {
        if (setGlassPanel(view, color)) return // Keyboard: Glass panels behind popup keys and more suggestions
        if (view.background == null)
            view.setBackgroundColor(Color.WHITE) // set white to make the color filters work
        when (color) {
            KEY_PREVIEW_BACKGROUND, POPUP_KEYS_BACKGROUND -> view.background.colorFilter = adjustedBackgroundFilter
            FUNCTIONAL_KEY_BACKGROUND, KEY_BACKGROUND, MORE_SUGGESTIONS_WORD_BACKGROUND, SPACE_BAR_BACKGROUND, STRIP_BACKGROUND, CLIPBOARD_SUGGESTION_BACKGROUND -> setColor(view.background, color)
            ONE_HANDED_MODE_BUTTON -> setColor(view.background, if (keyboardBackground == null) MAIN_BACKGROUND else STRIP_BACKGROUND)
            MORE_SUGGESTIONS_BACKGROUND -> view.background.colorFilter = backgroundFilter
            MAIN_BACKGROUND -> {
                if (keyboardBackground != null) {
                    if (!backgroundSetupDone) {
                        keyboardBackground = keyboardBackground!!.toBitmap(view.width, view.height).toDrawable(view.context.resources)
                        backgroundSetupDone = true
                    }
                    view.background = keyboardBackground
                } else if (themeStyle == STYLE_GLASS) {
                    setGlassGround(view)
                } else {
                    view.background.colorFilter = backgroundFilter
                }
            }
            else -> view.background.colorFilter = backgroundFilter
        }
    }

    private fun getColorFilter(color: ColorType): ColorFilter? = when (color) {
        EMOJI_CATEGORY_SELECTED, CLIPBOARD_PIN -> accentColorFilter
        SHIFT_KEY_ICON -> if (accentShiftedIcon) accentColorFilter else keyTextFilter
        KEY_TEXT, KEY_ICON -> keyTextFilter
        REMOVE_SUGGESTION_ICON, EMOJI_CATEGORY, ONE_HANDED_MODE_BUTTON, TOOL_BAR_KEY, TOOL_BAR_EXPAND_KEY -> suggestionTextFilter
        KEY_PREVIEW_BACKGROUND -> adjustedBackgroundFilter
        ACTION_KEY_ICON -> actionKeyIconColorFilter
        else -> colorFilter(get(color)) // create color filter (not great for performance, so the frequently used filters should be stored)
    }
}

class AllColors(private val colorMap: EnumMap<ColorType, Int>, override val themeStyle: String, override val hasKeyBorders: Boolean, backgroundImage: Drawable?) : Colors {
    private var keyboardBackground: Drawable? = backgroundImage
    private val stateListMap = EnumMap<ColorType, ColorStateList>(ColorType::class.java)
    private var backgroundSetupDone = false
    private val colorFilters = hashMapOf<ColorType, ColorFilter>()
    override fun get(color: ColorType): Int = colorMap[color] ?: color.default()

    override fun setColor(drawable: Drawable, color: ColorType) {
        val colorStateList = stateListMap.getOrPut(color) {
            // Keyboard: no band in our layout (isOwnLayout), the strip's views clear at rest as DefaultColors' over a background image
            if (color == STRIP_BACKGROUND && isOwnLayout(themeStyle)) pressedStateList(brightenOrDarken(get(color), true), Color.TRANSPARENT)
            else pressedStateList(brightenOrDarken(get(color), true), get(color))
        }
        DrawableCompat.setTintMode(drawable, PorterDuff.Mode.MULTIPLY)
        DrawableCompat.setTintList(drawable, colorStateList)
    }

    override fun setColor(view: ImageView, color: ColorType) {
        if (color == TOOL_BAR_KEY) {
            setColor(view.drawable, color)
            return
        }
        view.colorFilter = getColorFilter(color)
    }

    override fun setBackground(view: View, color: ColorType) {
        if (setGlassPanel(view, color)) return // Keyboard: Glass panels behind popup keys and more suggestions
        if (view.background == null)
            view.setBackgroundColor(Color.WHITE) // set white to make the color filters work
        when (color) {
            ONE_HANDED_MODE_BUTTON -> setColor(view.background, MAIN_BACKGROUND) // button has no separate background color
            MAIN_BACKGROUND -> {
                if (keyboardBackground != null) {
                    if (!backgroundSetupDone) {
                        keyboardBackground = keyboardBackground!!.toBitmap(view.width, view.height).toDrawable(view.context.resources)
                        backgroundSetupDone = true
                    }
                    view.background = keyboardBackground
                } else if (themeStyle == STYLE_GLASS) {
                    setGlassGround(view)
                } else {
                    setColor(view.background, color)
                }
            }
            else -> setColor(view.background, color)
        }
    }

    private fun getColorFilter(color: ColorType) = colorFilters.getOrPut(color) { colorFilter(get(color)) }
}

private fun colorFilter(color: Int, mode: BlendModeCompat = BlendModeCompat.MODULATE): ColorFilter {
    // using !! for the color filter because null is only returned for unsupported blend modes, which are not used
    return BlendModeColorFilterCompat.createBlendModeColorFilterCompat(color, mode)!!
}

private fun pressedStateList(pressed: Int, normal: Int): ColorStateList {
    val states = arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(-android.R.attr.state_pressed))
    return ColorStateList(states, intArrayOf(pressed, normal))
}

private fun activatedStateList(activated: Int, normal: Int): ColorStateList {
    val states = arrayOf(intArrayOf(android.R.attr.state_activated), intArrayOf(-android.R.attr.state_activated))
    return ColorStateList(states, intArrayOf(activated, normal))
}

enum class ColorType {
    ACTION_KEY_ICON,
    ACTION_KEY_BACKGROUND,
    ACTION_KEY_POPUP_KEYS_BACKGROUND,
    AUTOFILL_BACKGROUND_CHIP,
    CLIPBOARD_PIN,
    EMOJI_CATEGORY,
    EMOJI_CATEGORY_SELECTED,
    EMOJI_KEY_TEXT,
    EMOJI_SEARCH_TEXT,
    EMOJI_SEARCH_BACKGROUND,
    FUNCTIONAL_KEY_TEXT,
    FUNCTIONAL_KEY_BACKGROUND,
    GESTURE_TRAIL,
    GESTURE_PREVIEW,
    KEY_BACKGROUND,
    KEY_ICON,
    KEY_TEXT,
    KEY_HINT_TEXT,
    KEY_PREVIEW_BACKGROUND,
    KEY_PREVIEW_TEXT,
    MORE_SUGGESTIONS_HINT,
    MORE_SUGGESTIONS_BACKGROUND,
    MORE_SUGGESTIONS_WORD_BACKGROUND,
    POPUP_KEYS_BACKGROUND,
    POPUP_KEY_TEXT,
    POPUP_KEY_ICON,
    NAVIGATION_BAR,
    SHIFT_KEY_ICON,
    SPACE_BAR_BACKGROUND,
    SPACE_BAR_TEXT,
    ONE_HANDED_MODE_BUTTON,
    REMOVE_SUGGESTION_ICON,
    STRIP_BACKGROUND,
    CLIPBOARD_SUGGESTION_BACKGROUND,
    CLIPBOARD_SUGGESTION_ICON,
    SUGGESTED_WORD,
    SUGGESTION_AUTO_CORRECT,
    SUGGESTION_TYPED_WORD,
    SUGGESTION_VALID_WORD,
    TOOL_BAR_EXPAND_KEY,
    TOOL_BAR_EXPAND_KEY_BACKGROUND,
    TOOL_BAR_KEY,
    TOOL_BAR_KEY_ENABLED_BACKGROUND,
    MAIN_BACKGROUND,
}

// this is not used any more, but we keep in case a colorMap does not get filled for whatever reason
fun ColorType.default() = ColorUtils.setAlphaComponent(name.hashCode() and 0xffffff, 255)
