/*
 * Copyright (C) 2011 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package helium314.keyboard.latin.suggestions

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.children
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme.Companion.STYLE_GLASS
import helium314.keyboard.keyboard.KeyboardTheme.Companion.isOwnLayout
import helium314.keyboard.keyboard.internal.GlassKeyDrawable
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.dictation.VolumeLevel
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.R
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.common.prefersDarkGlass
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.personalization.Phrase
import helium314.keyboard.latin.personalization.UserHistoryDictionary
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.addPinnedKey
import helium314.keyboard.latin.utils.createToolbarKey
import helium314.keyboard.latin.utils.dpToPx
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.isTranslateKeyShown
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.removeFirst
import helium314.keyboard.latin.utils.removePinnedKey
import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.core.view.isGone
import helium314.keyboard.latin.utils.onClickToolbarKey
import helium314.keyboard.latin.utils.onLongClickToolbarKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@SuppressLint("InflateParams")
class SuggestionStripView(context: Context, attrs: AttributeSet?, defStyle: Int) :
    RelativeLayout(context, attrs, defStyle), View.OnClickListener, OnLongClickListener, OnSharedPreferenceChangeListener {

    /** Construct a [SuggestionStripView] for showing suggestions to be picked by the user. */
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, R.attr.suggestionStripViewStyle)

    interface Listener {
        fun pickSuggestionManually(word: SuggestedWordInfo?)
        fun onCodeInput(primaryCode: Int, x: Int, y: Int, isKeyRepeat: Boolean)
        fun removeSuggestion(word: String?)
        fun removeExternalSuggestions()
        fun onSwipeDownOnToolbar()
        // Keyboard: the saved word's check mark is over, the strip shows the suggestions again; the callback of AOSP
        // LatinIME's Listener (jb-mr2-release, SuggestionStripView.java) that followed the hint, now after the check mark
        fun onSavedWordEnd()
    }

    private val moreSuggestionsContainer: View
    private val wordViews = ArrayList<TextView>()
    private val debugInfoViews = ArrayList<TextView>()
    private val dividerViews = ArrayList<View>()

    init {
        val inflater = LayoutInflater.from(context)
        inflater.inflate(R.layout.suggestions_strip, this)
        moreSuggestionsContainer = inflater.inflate(R.layout.more_suggestions, null)

        val colors = Settings.getValues().mColors
        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
        repeat(SuggestedWords.MAX_SUGGESTIONS) {
            val word = TextView(context, null, R.attr.suggestionWordStyle)
            word.contentDescription = resources.getString(R.string.spoken_empty_suggestion)
            word.setOnClickListener(this)
            word.setOnLongClickListener(this)
            colors.setBackground(word, ColorType.STRIP_BACKGROUND)
            // Keyboard: ToolbarItemStyle of KeyboardKit 9.9.1 (Autocomplete+ToolbarItem.swift): padding 2 across; the
            // text is centred in the 48 dp slot, which leaves the 10 dp above and below it
            if (isOwnLayout(colors.themeStyle)) word.setPadding(2.dpToPx(resources), 0, 2.dpToPx(resources), 0)
            wordViews.add(word)
            val divider = inflater.inflate(R.layout.suggestion_divider, null)
            dividerViews.add(divider)
            val info = TextView(context, null, R.attr.suggestionWordStyle)
            info.setTextColor(colors.get(ColorType.KEY_TEXT))
            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, DEBUG_INFO_TEXT_SIZE_IN_DIP)
            debugInfoViews.add(info)
        }

        DEBUG_SUGGESTIONS = context.prefs().getBoolean(DebugSettings.PREF_SHOW_SUGGESTION_INFOS, Defaults.PREF_SHOW_SUGGESTION_INFOS)
    }

    // toolbar views, drawables and setup
    private val toolbar: ViewGroup = findViewById(R.id.toolbar)
    // Android's own fading edge, drawn only where the toolbar row is cut (View#setHorizontalFadingEdgeEnabled, length as View's default)
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/view/View.java#setVerticalFadingEdgeEnabled
    private val toolbarContainer: View = findViewById<View>(R.id.toolbar_container).apply {
        isHorizontalFadingEdgeEnabled = true
        setFadingEdgeLength(android.view.ViewConfiguration.get(context).scaledFadingEdgeLength)
    }
    private val pinnedKeys: ViewGroup = findViewById(R.id.pinned_keys)
    private val suggestionsStrip: ViewGroup = findViewById(R.id.suggestions_strip)
    private val toolbarExpandKey = findViewById<ImageButton>(R.id.suggestions_strip_toolbar_key)
    private val incognitoIcon = KeyboardIconsSet.instance.getNewDrawable(ToolbarKey.INCOGNITO.name, context)
    // Keyboard: isGlass draws the glass (the round glass buttons); ownLayout lays the bar out as ours, with Glass effects on
    // (Glass) and off (Rounded), KeyboardTheme.isOwnLayout
    private val isGlass = Settings.getValues().mColors.themeStyle == STYLE_GLASS
    private val ownLayout = isOwnLayout(Settings.getValues().mColors.themeStyle)
    private val toolbarArrowIcon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_TOOLBAR_KEY, context)
    private val defaultToolbarBackground: Drawable = toolbarExpandKey.background
    private val enabledToolKeyBackground = GradientDrawable()
    private var direction = 1 // 1 if LTR, -1 if RTL

    // Keyboard: our bar has no grid key (the tools are the ones checked in Settings > Advanced > Toolbar, shown
    // when nothing is typed, as iOS's bar); the voice key sits alone at the right end, no separator before it (Gboard's
    // strip has none); null in HeliBoard's layout (Material, Holo). The voice key is not among the tools then.
    private var voiceSlotKey: ImageButton? = null

    private val toolbarKeyLayoutParams = LinearLayout.LayoutParams(
        if (ownLayout) ResourceUtils.getStripButtonSize(resources) // Keyboard: the round button's size
        else resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width),
        LinearLayout.LayoutParams.MATCH_PARENT
    )

    init {
        val colors = Settings.getValues().mColors

        // expand key
        // weird way of setting size (default is config_suggestions_strip_edge_key_width)
        // but better not change it or people will complain
        val toolbarHeight = min(toolbarExpandKey.layoutParams.height, resources.getDimension(R.dimen.config_suggestions_strip_height).toInt())
        toolbarExpandKey.layoutParams.height = toolbarHeight
        toolbarExpandKey.layoutParams.width = toolbarHeight // we want it square
        if (ownLayout) { // Keyboard: as big as the other tools, so its glass circle is
            toolbarExpandKey.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
            toolbarExpandKey.layoutParams.width = ResourceUtils.getStripButtonSlot(resources)
        }
        colors.setBackground(toolbarExpandKey, ColorType.STRIP_BACKGROUND) // necessary because background is re-used for defaultToolbarBackground
        if (isGlass) toolbarExpandKey.background = GlassKeyDrawable.forStripButton(context, colors, toolbarExpandKey, bare = true) // Keyboard: the grid alone, glass under the finger
        colors.setColor(toolbarExpandKey, ColorType.TOOL_BAR_EXPAND_KEY)
        colors.setColor(toolbarExpandKey.background, ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND)

        // background indicator for pinned keys
        val color = colors.get(ColorType.TOOL_BAR_KEY_ENABLED_BACKGROUND) or -0x1000000 // ignore alpha (in Java this is more readable 0xFF000000)
        enabledToolKeyBackground.colors = intArrayOf(color, Color.TRANSPARENT)
        enabledToolKeyBackground.gradientType = GradientDrawable.RADIAL_GRADIENT
        enabledToolKeyBackground.gradientRadius = resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_height) / 2.1f

        val mToolbarMode = if (isGone) ToolbarMode.HIDDEN else Settings.getValues().mToolbarMode
        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS) {
            setToolbarVisibility(true)
        }

        // toolbar keys setup (no need to hide them any more when locked, because then suggestion strip is gone anyway
        val enabledKeys = getEnabledToolbarKeys(context.prefs())
        val pinnedToolbarKeys = getPinnedToolbarKeys(context.prefs())
        for (key in enabledKeys) {
            if (ownLayout && key == ToolbarKey.VOICE) continue // Keyboard: the voice key has its own place at the right end
            val button = createToolbarKey(context, key)
            button.layoutParams = toolbarKeyLayoutParams
            setupKey(button, colors)
            toolbar.addView(button)
        }
        for (pinnedKey in pinnedToolbarKeys) {
            if (ownLayout && pinnedKey == ToolbarKey.VOICE) continue // Keyboard: same
            val button = createToolbarKey(context, pinnedKey)
            button.layoutParams = toolbarKeyLayoutParams
            setupKey(button, colors)
            pinnedKeys.addView(button)
            val pinnedKeyInToolbar = toolbar.findViewWithTag<View>(pinnedKey)
            if (pinnedKeyInToolbar != null && Settings.getValues().mQuickPinToolbarKeys)
                pinnedKeyInToolbar.background = enabledBackground(pinnedKeyInToolbar)
        }
        if (ownLayout) setupSlots(colors, ToolbarKey.VOICE in enabledKeys || ToolbarKey.VOICE in pinnedToolbarKeys)
        // Keyboard: no scroll bar under the tools in our bar (the thin line along the bar's bottom edge, @color/toolbar_scrollbar),
        // https://developer.android.com/reference/android/view/View#setHorizontalScrollBarEnabled(boolean)
        if (ownLayout) toolbarContainer.isHorizontalScrollBarEnabled = false
        toolbarContainer.doOnNextLayout {
            // set min with of the toolbar so the weight of the toolbar keys actually does something
            // todo: results in requestLayout() improperly called by android.widget.LinearLayout during layout: running second layout pass
            toolbar.minimumWidth = toolbarContainer.width
        }

        updateKeys()
    }

    /**
     * Keyboard: our bar's slots, with Glass effects on and off (ownLayout): at the right end the voice key, made as
     * HeliBoard's toolbar keys setup makes a tool (createToolbarKey, its layoutParams, setupKey, addView), so its tap and
     * its code are HeliBoard's, in the strip's wrapper; it is added only when the user keeps it among the tools or the
     * pinned keys. Only its background differs: a round glass in Glass, HeliBoard's tool background (setupKey) in Rounded.
     * https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt#L155-L170
     */
    private fun setupSlots(colors: Colors, withVoiceKey: Boolean) {
        val wrapper = findViewById<LinearLayout>(R.id.suggestions_strip_wrapper)
        // The words take exactly what the two slots leave (0 dp wide with weight 1, LinearLayout.LayoutParams.weight),
        // so the last one never runs under the voice key
        suggestionsStrip.layoutParams = (suggestionsStrip.layoutParams as LinearLayout.LayoutParams).apply { width = 0 }
        // The suggestions change in place, as iOS's bar: no LayoutTransition on the wrapper (android:animateLayoutChanges
        // in suggestions_strip.xml sets one), https://developer.android.com/reference/android/animation/LayoutTransition
        wrapper.layoutTransition = null
        // The keys' outer margin from the screen edge (iOS 26: 6.5 pt of 402): the side padding KeyboardParams.readAttributes
        // applies (config_keyboard_left_padding times the side padding scale) plus half the keys' horizontal gap
        // (config_key_horizontal_gap_holo of the keyboard's width, times the gap scale), as ClipboardLayoutParams computes the gap
        val settingsValues = Settings.getValues()
        val keyboardWidth = ResourceUtils.getKeyboardWidth(context, settingsValues)
        val keyGap = resources.getFraction(R.fraction.config_key_horizontal_gap_holo, keyboardWidth, keyboardWidth) * settingsValues.mKeyGapScale
        val sidePadding = resources.getFraction(R.fraction.config_keyboard_left_padding, keyboardWidth, keyboardWidth) * settingsValues.mSidePaddingScale
        val outerMargin = (sidePadding + keyGap / 2).toInt()
        // The pinned keys sit at the left of the suggestions (HeliBoard puts them at their right), their first at the keys' margin
        wrapper.removeView(pinnedKeys)
        wrapper.addView(pinnedKeys, wrapper.indexOfChild(suggestionsStrip), LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
            .apply { marginStart = outerMargin })
        if (!withVoiceKey) return
        val mic = createToolbarKey(context, ToolbarKey.VOICE)
        // The voice key's slot: a square of the bar's height (ResourceUtils.getStripButtonSlot, QuickActionButton's aspectRatio(1f)
        // https://github.com/florisboard/florisboard/blob/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/smartbar/quickaction/QuickActionButton.kt#QuickActionButton),
        // its circle centred in it, so the margin loses half of what the slot gains
        val slot = ResourceUtils.getStripButtonSlot(resources)
        mic.layoutParams = LinearLayout.LayoutParams(slot, LayoutParams.MATCH_PARENT)
            .apply { marginEnd = outerMargin - (slot - ResourceUtils.getStripButtonSize(resources)) / 2 }
        setupKey(mic, colors)
        (mic.layoutParams as LinearLayout.LayoutParams).weight = 0f // setupKey gives the tools a share of the row
        // Glass: on the functional keys' ground (Kind.FUNCTIONAL, the ?123 key's tint, darker than the accent) and their icon
        // colour; Rounded keeps what setupKey gave it, HeliBoard's tool background and colour
        if (isGlass) {
            mic.background = GlassKeyDrawable.forStripButton(context, colors, mic)
            colors.setColor(mic, ColorType.KEY_ICON)
        }
        voiceSlotKey = mic
        wrapper.addView(mic)
    }

    private lateinit var listener: Listener
    private var suggestedWords = SuggestedWords.getEmptyInstance()
    private var startIndexOfMoreSuggestions = 0
    private var isExternalSuggestionVisible = false // Required to disable the more suggestions if other suggestions are visible
    private val layoutHelper = SuggestionStripLayoutHelper(context, attrs, defStyle, wordViews, dividerViews, debugInfoViews)
    private val moreSuggestionsView = moreSuggestionsContainer.findViewById<MoreSuggestionsView>(R.id.more_suggestions_view).apply {
        val slidingListener = object : SimpleOnGestureListener() {
            override fun onScroll(down: MotionEvent?, me: MotionEvent, deltaX: Float, deltaY: Float): Boolean {
                if (down == null) return false
                val dy = me.y - down.y
                val dx = me.x - down.x

                if (Settings.getValues().mToolbarSwipeDownToHide && dy > 50.dpToPx(resources) && abs(dy) > abs(dx)) {
                    listener.onSwipeDownOnToolbar()
                    return true
                }

                return if (!isExternalSuggestionVisible && toolbarContainer.visibility != VISIBLE && deltaY > 0 && dy < (-10).dpToPx(resources)) showMoreSuggestions()
                else false
            }
        }
        gestureDetector = GestureDetector(context, slidingListener)
    }

    // public stuff

    val isShowingMoreSuggestionPanel get() = moreSuggestionsView.isShowingInParent

    /** A connection back to the input method. */
    fun setListener(newListener: Listener, inputView: View) {
        listener = newListener
        moreSuggestionsView.listener = newListener
        moreSuggestionsView.mainKeyboardView = inputView.findViewById(R.id.keyboard_view)
    }

    fun setRtl(isRtlLanguage: Boolean) {
        val newLayoutDirection: Int
        if (!Settings.getValues().mVarToolbarDirection)
            newLayoutDirection = LAYOUT_DIRECTION_LOCALE
        else {
            newLayoutDirection = if (isRtlLanguage) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
            direction = if (isRtlLanguage) -1 else 1
            toolbarExpandKey.scaleX = (if (toolbarContainer.visibility != VISIBLE) 1f else -1f) * direction
        }
        layoutDirection = newLayoutDirection
        suggestionsStrip.layoutDirection = newLayoutDirection
    }

    fun setToolbarVisibility(toolbarVisible: Boolean) {
        pinnedKeys.isVisible = !toolbarVisible
        suggestionsStrip.isVisible = !toolbarVisible
        toolbarContainer.isVisible = toolbarVisible

        if (DEBUG_SUGGESTIONS) {
            for (view in debugInfoViews) {
                view.visibility = suggestionsStrip.visibility
            }
        }

        toolbarExpandKey.scaleX = (if (toolbarVisible) -1f else 1f) * direction
    }

    fun setSuggestions(suggestions: SuggestedWords, isRtlLanguage: Boolean) {
        // Keyboard: a message the user asked for stays until it is dismissed, as AOSP LatinIME's add-to-dictionary hint
        // (isSuggestionsStripVisible and maybeRetrieveOlderSuggestions check isShowingAddToDictionaryHint, branch jb-mr2-release)
        // https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/jb-mr2-release/java/src/com/android/inputmethod/latin/LatinIME.java
        if (isShowingMessage) return
        clear()
        setRtl(isRtlLanguage)
        suggestedWords = suggestions
        startIndexOfMoreSuggestions = layoutHelper.layoutAndReturnStartIndexOfMoreSuggestions(
            context, suggestedWords, suggestionsStrip, this
        )
        countPhrase()
        isExternalSuggestionVisible = false
        updateKeys()
        // Keyboard: no swap of the tools and the suggestions in the Glass bar (iOS 26's bar keeps its place): the pinned keys,
        // the suggestions and the mic stay, so HeliBoard's own code stands here (the "Auto show toolbar" and "Auto hide
        // toolbar" settings are off by default, Defaults)
    }

    /**
     * Keyboard: the saved word shown alone with a check mark for 1.2 s, then the suggestions again. The idea is iOS 26's
     * keyboard (one tap on the quoted unknown word keeps it and learns it, no text); the strip's calls are AOSP LatinIME's
     * SuggestionStripView.showAddToDictionaryHint, isShowingAddToDictionaryHint and dismissAddToDictionaryHint (branch
     * jb-mr2-release)
     * https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/jb-mr2-release/java/src/com/android/inputmethod/latin/suggestions/SuggestionStripView.java
     */
    fun showSavedWord(word: String) {
        clear()
        suggestedWords = SuggestedWords.getEmptyInstance() // nothing to pull up as more suggestions
        startIndexOfMoreSuggestions = 0
        isExternalSuggestionVisible = false
        layoutHelper.layoutSavedWord(word, suggestionsStrip, suggestionsStrip.width)
        postDelayed(savedWordEnd, 1200)
    }

    val isShowingSavedWord get() = layoutHelper.isSavedWordShowing(suggestionsStrip.getChildAt(0))

    fun dismissSavedWord(): Boolean {
        if (!isShowingSavedWord) return false
        clear()
        return true
    }

    /**
     * Keyboard: a message the user asked for (what a dictation ended on, DictationErrorView) put in the bar with its close
     * button and kept there while it shows: setSuggestions and the neutral strip leave it, as AOSP LatinIME leaves its
     * add-to-dictionary hint (isShowingAddToDictionaryHint, dismissAddToDictionaryHint, branch jb-mr2-release)
     * https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/jb-mr2-release/java/src/com/android/inputmethod/latin/LatinIME.java
     * The view goes in as HeliBoard's inline autofill view does, setExternalSuggestionView, beside the pinned keys. The flag
     * is the strip's, like isShowingSavedWord above; clear() puts it down, so any other content replaces the message.
     */
    fun showMessage(view: View) {
        val toolbarVisible = toolbarContainer.isVisible
        setExternalSuggestionView(view, true)
        if (toolbarVisible) setToolbarVisibility(false) // the tools leave their place to the message, clear() brings them back
        toolbarBehindMessage = toolbarVisible
        isShowingMessage = true
    }

    private var toolbarBehindMessage = false

    var isShowingMessage = false
        private set

    fun dismissMessage(): Boolean {
        if (!isShowingMessage) return false
        clear()
        return true
    }

    private val savedWordEnd = Runnable { if (isShowingSavedWord) listener.onSavedWordEnd() }

    fun setExternalSuggestionView(view: View?, addCloseButton: Boolean) {
        clear()
        isExternalSuggestionVisible = true

        if (addCloseButton) {
            val wrapper = LinearLayout(context)
            suggestionsStrip.doOnNextLayout {
                // Keyboard: our bar's close button is the round button's size, not 30 dp
                val closeWidth = if (ownLayout) ResourceUtils.getStripButtonSize(resources) else 30.dpToPx(resources)
                wrapper.layoutParams = LinearLayout.LayoutParams(suggestionsStrip.width - closeWidth, LayoutParams.MATCH_PARENT)
            }
            wrapper.addView(view)
            suggestionsStrip.addView(wrapper)

            val closeButton = createToolbarKey(context, ToolbarKey.CLOSE_HISTORY)
            closeButton.layoutParams = toolbarKeyLayoutParams
            setupKey(closeButton, Settings.getValues().mColors)
            closeButton.setOnClickListener {
                listener.removeExternalSuggestions()
            }
            suggestionsStrip.addView(closeButton)
        } else {
            suggestionsStrip.addView(view)
        }

        if (Settings.getValues().mAutoHideToolbar) setToolbarVisibility(false)
    }

    fun setMoreSuggestionsHeight(remainingHeight: Int) {
        layoutHelper.setMoreSuggestionsHeight(remainingHeight)
    }

    fun dismissMoreSuggestionsPanel() {
        moreSuggestionsView.dismissPopupKeysPanel()
    }

    // overrides: necessarily public, but not used from outside

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        setToolbarButtonsActivatedStateOnPrefChange(pinnedKeys, key)
        setToolbarButtonsActivatedStateOnPrefChange(toolbar, key)
        if (key == Settings.PREF_ALWAYS_INCOGNITO_MODE)
            GlobalScope.launch { delay(10); withContext(Dispatchers.Main) { updateKeys() } }
    }

    override fun onVisibilityChanged(view: View, visibility: Int) {
        super.onVisibilityChanged(view, visibility)
        // workaround for a bug with inline suggestions views that just keep showing up otherwise, https://github.com/HeliBorg/HeliBoard/pull/386
        if (view === this)
            suggestionsStrip.visibility = visibility
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        dismissMoreSuggestionsPanel()
        removeCallbacks(savedWordEnd)
        // Must stop infinite animation to prevent activity leak
        attachedToWindow = false
        updateColorAnimator()
        restOrbView()
    }

    /**
     * Keyboard: the mic while it dictates. As iOS 26's keyboard does, the mic becomes an animated stop button and the
     * keys stay (Apple, "Dictate text on iPhone", https://support.apple.com/guide/iphone/dictate-text-iph2c0651d2/ios):
     * the icon is Material Symbols' stop on the listening orb below, with Glass effects on and off.
     */
    fun setDictating(on: Boolean) {
        volumeLevels.reset()
        if (on) showListening() else if (listening) showNotListening()
    }

    // The listening orb of Android's voice search, leanback's SearchOrbView (a disc whose colour pulses without end) and
    // SpeechOrbView (it grows with the voice), drawn as the background of the mic key; what the mic had is put back after
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SearchOrbView.java#getBrightColor
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SearchOrbView.java#enableOrbColorAnimation
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SearchOrbView.java#updateColorAnimator
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SearchOrbView.java#setOrbViewColor
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SearchOrbView.java#onAttachedToWindow
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SpeechOrbView.java#showListening
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SpeechOrbView.java#showNotListening
    private class OrbKey(val icon: Drawable?, val iconColor: ColorFilter?, val background: Drawable?, val orbView: GradientDrawable)
    private val orbKeys = HashMap<ImageButton, OrbKey>()
    private val volumeLevels = VolumeLevel()
    private val colorEvaluator = ArgbEvaluator()
    internal var colorAnimator: ValueAnimator? = null
        private set
    private var colorAnimationEnabled = false
    private var attachedToWindow = false
    private var orbColor = 0
    private var brightColor = 0
    private var currentLevel = 0
    private var listening = false

    private fun showListening() {
        val dark = prefersDarkGlass(Settings.getValues().mColors.get(ColorType.MAIN_BACKGROUND))
        val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        orbColor = scheme.primary.toArgb()
        // a light colour hardly shows getBrightColor's 15 %: SpeechOrbView gives its own light orb a pulsed colour, two
        // thirds of the way to white (lb_speech_orb_not_recording #CCCCCC, lb_speech_orb_not_recording_pulsed #EEEEEE)
        brightColor = getBrightColor(orbColor, if (dark) LIGHT_ORB_BRIGHTNESS_ALPHA else BRIGHTNESS_ALPHA)
        for (key in micKeys()) {
            val orbKey = orbKeys.getOrPut(key) {
                OrbKey(key.drawable, key.colorFilter, key.background, GradientDrawable().apply { shape = GradientDrawable.OVAL })
            }
            key.setImageDrawable(context.getDrawable(R.drawable.ic_dictation_stop)?.mutate())
            key.setColorFilter(scheme.onPrimary.toArgb())
            // a disc of the round button's size in the middle of the slot, which it fills at the loudest
            val size = ResourceUtils.getStripButtonSize(resources)
            key.background = LayerDrawable(arrayOf(orbKey.orbView)).apply {
                setLayerSize(0, size, size)
                setLayerGravity(0, Gravity.CENTER)
            }
            key.contentDescription = context.getString(R.string.dictation_stop)
        }
        setOrbViewColor(orbColor)
        listening = true
        restOrbView()
        enableOrbColorAnimation(isShown)
    }

    private fun showNotListening() {
        enableOrbColorAnimation(false)
        restOrbView()
        listening = false
        for ((key, orbKey) in orbKeys) {
            key.setImageDrawable(orbKey.icon)
            key.colorFilter = orbKey.iconColor
            key.background = orbKey.background
            key.contentDescription = ToolbarKey.VOICE.name.lowercase().getStringResourceOrName("", context)
        }
        orbKeys.clear()
    }

    private fun getBrightColor(color: Int, brightnessAlpha: Float): Int {
        val brightnessValue = 0xff * brightnessAlpha
        val red = (Color.red(color) * (1 - brightnessAlpha) + brightnessValue).toInt()
        val green = (Color.green(color) * (1 - brightnessAlpha) + brightnessValue).toInt()
        val blue = (Color.blue(color) * (1 - brightnessAlpha) + brightnessValue).toInt()
        val alpha = (Color.alpha(color) * (1 - brightnessAlpha) + brightnessValue).toInt()
        return Color.argb(alpha, red, green, blue)
    }

    private fun enableOrbColorAnimation(enable: Boolean) {
        colorAnimationEnabled = enable
        updateColorAnimator()
    }

    private fun updateColorAnimator() {
        colorAnimator?.end() // on its last colour, the orb's own
        colorAnimator = null
        // Keyboard: with Android's animations off the disc simply stands there
        if (colorAnimationEnabled && attachedToWindow && ValueAnimator.areAnimatorsEnabled()) {
            colorAnimator = ValueAnimator.ofObject(colorEvaluator, orbColor, brightColor, orbColor).apply {
                repeatCount = ValueAnimator.INFINITE
                duration = PULSE_DURATION_MS * 2
                addUpdateListener { animator -> setOrbViewColor(animator.animatedValue as Int) }
                start()
            }
        }
    }

    private fun setOrbViewColor(color: Int) {
        orbKeys.values.forEach { it.orbView.setColor(color) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachedToWindow = true
        updateColorAnimator()
    }

    // Keyboard: nothing moves in a bar that is not seen (the emoji or clipboard page, the keyboard hidden)
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!listening) return
        enableOrbColorAnimation(isVisible)
        if (!isVisible) restOrbView()
    }

    // the keys that show the mic (the list setDictating always had): View.findViewWithTag
    // https://developer.android.com/reference/android/view/View
    private fun micKeys() = listOfNotNull(
        voiceSlotKey,
        toolbar.findViewWithTag<View>(ToolbarKey.VOICE) as? ImageButton,
        pinnedKeys.findViewWithTag<View>(ToolbarKey.VOICE) as? ImageButton,
    )

    // the orb's scale, from one level to the next over Material's DurationShort4 (MotionTokens.kt)
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SearchOrbView.java#scaleOrbViewOnly
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/leanback/leanback/src/main/java/androidx/leanback/widget/SpeechOrbView.java#setSoundLevel
    private fun scaleOrbViewOnly(scale: Float) {
        orbKeys.keys.forEach { it.animate().scaleX(scale).scaleY(scale).setDuration(VOLUME_LEVEL_DURATION_MS).start() }
    }

    private fun restOrbView() {
        currentLevel = 0
        orbKeys.keys.forEach {
            it.animate().cancel()
            it.scaleX = 1f
            it.scaleY = 1f
        }
    }

    private fun setSoundLevel(level: Int) {
        if (!listening || !ValueAnimator.areAnimatorsEnabled()) return

        // Either ease towards the target level, or decay away from it depending on whether
        // its higher or lower than the current.
        if (level > currentLevel) {
            currentLevel += (level - currentLevel) / 2
        } else {
            currentLevel = (currentLevel * 0.7f).toInt()
        }

        // Keyboard: at the loudest as high as the bar, so nothing of the disc is cut
        val soundLevelMaxZoom = ResourceUtils.getStripButtonSlot(resources).toFloat() / ResourceUtils.getStripButtonSize(resources)
        scaleOrbViewOnly(1f + (soundLevelMaxZoom - 1f) * currentLevel / 100)
    }

    // the level between the quietest and the loudest heard (VolumeLevel), as SpeechOrbView's 0 to 100
    // https://raw.githubusercontent.com/Kaljurand/speechutils/master/app/src/main/java/ee/ioc/phon/android/speechutils/view/MicButton.java#setVolumeLevel
    fun setVolumeLevel(rmsdB: Float) = setSoundLevel((volumeLevels.level(rmsdB) * 100).roundToInt())

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Called by the framework when the size is known. Show the important notice if applicable.
        // This may be overridden by showing suggestions later, if applicable.
    }

    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean {
        // Don't populate accessibility event with suggested words and voice key.
        return true
    }

    override fun onInterceptTouchEvent(motionEvent: MotionEvent): Boolean {
        // Detecting sliding up finger to show MoreSuggestionsView.
        return moreSuggestionsView.shouldInterceptTouchEvent(motionEvent)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(motionEvent: MotionEvent): Boolean {
        moreSuggestionsView.touchEvent(motionEvent)
        return true
    }

    override fun onClick(view: View) {
        val tag = view.tag
        if (tag is ToolbarKey) {
            onClickToolbarKey(view) { listener.onCodeInput(it, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false) }
            return
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, this, HapticEvent.KEY_PRESS)
        if (view === toolbarExpandKey) {
            setToolbarVisibility(toolbarContainer.visibility != VISIBLE)
        }

        // tag for word views is set in SuggestionStripLayoutHelper (setupWordViewsTextAndColor, layoutPunctuationSuggestions)
        if (tag is Int) {
            if (tag >= suggestedWords.size()) {
                return
            }
            val wordInfo = suggestedWords.getInfo(tag)
            listener.pickSuggestionManually(wordInfo)
        }
        if (tag is SuggestedWordInfo) listener.pickSuggestionManually(tag) // Keyboard: the phrase
    }

    // Keyboard: a phrase counts once each time it comes into the bar, not each time the bar is laid out again
    private var shownPhrase: Phrase? = null

    // Mozc's MaybeRemoveUnselectedHistory counts there (UserPhrases.shown); the views' tags as onClick reads them
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt#removeSuggestion
    private fun countPhrase() {
        val wordView = wordViews.firstOrNull { it.parent === suggestionsStrip && it.tag is SuggestedWordInfo }
        val info = wordView?.tag as? SuggestedWordInfo
        val word = info?.mPhrase
        if (word != null && word != shownPhrase) info.phrases?.shown(word)
        shownPhrase = word
    }

    private val SuggestedWordInfo.phrases get() = (mSourceDict as? UserHistoryDictionary)?.phrases

    override fun onLongClick(view: View): Boolean {
        if (view.tag is ToolbarKey) {
            onLongClickToolbarKey(view)
            return true
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
        return if (view is TextView && wordViews.contains(view)) {
            onLongClickSuggestion(view)
        } else {
            showMoreSuggestions()
        }
    }

    // actually private stuff

    private fun onLongClickToolbarKey(view: View) {
        val tag = view.tag as? ToolbarKey ?: return
        if (!Settings.getValues().mQuickPinToolbarKeys || view.parent === pinnedKeys) {
            onLongClickToolbarKey(view) { code, isRepeat -> listener.onCodeInput(code, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, isRepeat) }
        } else if (view.parent === toolbar) {
            AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
            val pinnedKeyView = pinnedKeys.findViewWithTag<View>(tag)
            if (pinnedKeyView == null) {
                addKeyToPinnedKeys(tag)
                toolbar.findViewWithTag<View>(tag).let { it.background = enabledBackground(it) }
                addPinnedKey(context.prefs(), tag)
            } else {
                removePinnedKey(context.prefs(), tag)
                toolbar.findViewWithTag<View>(tag).let { it.background = defaultBackground(it) }
                pinnedKeys.removeView(pinnedKeyView)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility") // no need for View#performClick, we only return false mostly anyway
    private fun onLongClickSuggestion(wordView: TextView): Boolean {
        var showIcon = true
        if (wordView.tag is Int) {
            val index = wordView.tag as Int
            val type = suggestedWords.getInfo(index).mSourceDict
            if (type == Dictionary.DICTIONARY_USER_TYPED || type == Dictionary.DICTIONARY_HARDCODED)
                showIcon = false
        }
        if (showIcon) {
            val icon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)!!
            Settings.getValues().mColors.setColor(icon, ColorType.REMOVE_SUGGESTION_ICON)
            // Keyboard: the bin's tap target is the strip's whole height and at least 48 dp wide (Material's minimum touch
            // target, https://developer.android.com/develop/ui/compose/accessibility/key-steps#touch-target-size), not the
            // icon's own box, which sits in the middle of the 48 dp strip and left half of it out of the test
            val hitWidth = maxOf(icon.intrinsicWidth, 48.dpToPx(resources))
            wordView.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
            wordView.ellipsize = TextUtils.TruncateAt.END
            val downOk = AtomicBoolean(false)
            wordView.setOnTouchListener { _, motionEvent ->
                if (motionEvent.action == MotionEvent.ACTION_UP && downOk.get()) {
                    val x = motionEvent.x
                    val y = motionEvent.y
                    if (0 < x && x < hitWidth && 0 < y && y < wordView.height) {
                        removeSuggestion(wordView)
                        wordView.cancelLongPress()
                        wordView.isPressed = false
                        return@setOnTouchListener true
                    }
                } else if (motionEvent.action == MotionEvent.ACTION_DOWN) {
                    val x = motionEvent.x
                    val y = motionEvent.y
                    if (0 < x && x < hitWidth && 0 < y && y < wordView.height) {
                        downOk.set(true)
                    }
                }
                false
            }
        }
        if (DebugFlags.DEBUG_ENABLED && (isShowingMoreSuggestionPanel || !showMoreSuggestions())) {
            showSourceDict(wordView)
            return true
        }
        return showMoreSuggestions()
    }

    private fun showMoreSuggestions(): Boolean {
        if (suggestedWords.size() <= startIndexOfMoreSuggestions) {
            return false
        }
        if (!moreSuggestionsView.show(
                suggestedWords, startIndexOfMoreSuggestions, moreSuggestionsContainer, layoutHelper, this
        ))
            return false
        for (i in 0..<startIndexOfMoreSuggestions) {
            wordViews[i].isPressed = false
        }
        return true
    }

    private fun showSourceDict(wordView: TextView) {
        val word = wordView.text.toString()
        val index = wordView.tag as? Int ?: return
        if (index >= suggestedWords.size()) return
        val info = suggestedWords.getInfo(index)
        if (info.word != word) return

        val text = info.mSourceDict.mDictType + ":" + info.mSourceDict.mLocale
        if (isShowingMoreSuggestionPanel) {
            moreSuggestionsView.dismissPopupKeysPanel()
        }
        KeyboardSwitcher.getInstance().showToast(text, true)
    }

    private fun removeSuggestion(wordView: TextView) {
        // Keyboard: the word of the suggestion, not the text on screen (an unknown typed word shows in quotes)
        val tag = wordView.tag
        if (tag is SuggestedWordInfo) { // Keyboard: the phrase alone goes, its words stay
            tag.mPhrase?.let { tag.phrases?.remove(it) }
            suggestedWords.mPhraseInfo = null
            setSuggestions(suggestedWords, direction != 1)
            suggestionsStrip.isVisible = true
            return
        }
        val word = if (tag is Int && tag < suggestedWords.size()) suggestedWords.getInfo(tag).word else wordView.text.toString()
        listener.removeSuggestion(word)
        moreSuggestionsView.dismissPopupKeysPanel()
        // show suggestions, but without the removed word
        val suggestedWordInfos = ArrayList<SuggestedWordInfo>()
        for (i in 0..<suggestedWords.size()) {
            val info = suggestedWords.getInfo(i)
            if (info.word != word) suggestedWordInfos.add(info)
        }
        suggestedWords.mRawSuggestions?.removeFirst { it.word == word }

        val newSuggestedWords = SuggestedWords(
            suggestedWordInfos, suggestedWords.mRawSuggestions, suggestedWords.typedWordInfo, suggestedWords.mTypedWordValid,
            suggestedWords.mWillAutoCorrect, suggestedWords.mIsObsoleteSuggestions, suggestedWords.mInputStyle, suggestedWords.mSequenceNumber
        )
        newSuggestedWords.mPhraseInfo = suggestedWords.mPhraseInfo?.takeIf { word !in it.word.split(" ") }
        setSuggestions(newSuggestedWords, direction != 1)
        suggestionsStrip.isVisible = true

        // Show the toolbar if no suggestions are left and the "Auto show toolbar" setting is enabled
        if (this.suggestedWords.isEmpty && Settings.getValues().mAutoShowToolbar) {
            setToolbarVisibility(true)
        }
    }

    private fun clear() {
        if (toolbarBehindMessage) setToolbarVisibility(true) // Keyboard: see showMessage
        toolbarBehindMessage = false
        isShowingMessage = false
        removeCallbacks(savedWordEnd)
        suggestionsStrip.removeAllViews()
        if (DEBUG_SUGGESTIONS) removeAllDebugInfoViews()
        if (!toolbarContainer.isVisible)
            suggestionsStrip.isVisible = true
        dismissMoreSuggestionsPanel()
        for (word in wordViews) {
            word.setOnTouchListener(null)
        }
    }

    private fun removeAllDebugInfoViews() {
        for (debugInfoView in debugInfoViews) {
            val parent = debugInfoView.parent
            if (parent is ViewGroup) {
                parent.removeView(debugInfoView)
            }
        }
    }

    fun updateVoiceKey() {
        // Keyboard: no mic in incognito mode nor in a password field (mIncognitoModeEnabled covers both)
        val show = Settings.getValues().mShowsVoiceInputKey && !Settings.getValues().mIncognitoModeEnabled
        toolbar.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
        pinnedKeys.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
        voiceSlotKey?.isVisible = show // Keyboard: nothing at the right end when the voice key is hidden
        val showTranslate = isTranslateKeyShown(context) // Keyboard: Translate, by field and by Translator's presence
        toolbar.findViewWithTag<View>(ToolbarKey.TRANSLATE)?.isVisible = showTranslate
        pinnedKeys.findViewWithTag<View>(ToolbarKey.TRANSLATE)?.isVisible = showTranslate
    }

    private fun updateKeys() {
        updateVoiceKey()
        val settingsValues = Settings.getValues()

        val toolbarIsExpandable = settingsValues.mToolbarMode == ToolbarMode.EXPANDABLE
        // Keyboard: our bar keeps its layout in incognito, as FlorisBoard's Smartbar in its display-behind-keyboard mode (the mark
        // is drawn behind the keys, KeyboardSwitcher.withIncognitoMode)
        // https://github.com/florisboard/florisboard/blob/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/smartbar/Smartbar.kt#Smartbar
        // not ported: Smartbar's other display mode, REPLACE_SHARED_ACTIONS_TOGGLE (point 3: our layout keeps one mode)
        if (settingsValues.mIncognitoModeEnabled && !ownLayout) {
            toolbarExpandKey.setImageDrawable(incognitoIcon)
            toolbarExpandKey.isVisible = true
        } else {
            toolbarExpandKey.setImageDrawable(toolbarArrowIcon)
            toolbarExpandKey.isVisible = toolbarIsExpandable && !ownLayout // Keyboard: our bar has no grid key, it shows the checked tools
        }

        toolbarExpandKey.setOnClickListener(if (!toolbarIsExpandable) null else this)
        // Keyboard: by the toolbar alone, as setToolbarVisibility. HeliBoard copies the suggestions' visibility, which goes with
        // the whole strip's (onVisibilityChanged): asked while the emoji page shows, the keys stayed hidden after it
        pinnedKeys.isVisible = !toolbarContainer.isVisible
        isExternalSuggestionVisible = false
    }

    private fun addKeyToPinnedKeys(pinnedKey: ToolbarKey) {
        val original = toolbar.findViewWithTag<ImageButton>(pinnedKey) ?: return
        // copy the original key to a new ImageButton
        val copy = ImageButton(context, null, R.attr.suggestionWordStyle)
        copy.tag = pinnedKey
        copy.scaleType = original.scaleType
        copy.scaleX = original.scaleX
        copy.scaleY = original.scaleY
        copy.contentDescription = original.contentDescription
        copy.setImageDrawable(original.drawable)
        copy.layoutParams = original.layoutParams
        copy.isActivated = original.isActivated
        setupKey(copy, Settings.getValues().mColors)
        pinnedKeys.addView(copy)
    }

    // Keyboard: the background of a pinned tool and of a tool that is not (HeliBoard's onLongClickToolbarKey above):
    // in the Glass style a round glass button, accent glass for a pinned one, set as View.background
    // (https://developer.android.com/reference/android/view/View#setBackground(android.graphics.drawable.Drawable));
    // the button is KeyboardKit's toolbar without band (Autocomplete+Toolbar.swift, 9.9.1,
    // https://github.com/KeyboardKit/KeyboardKit/tree/9.9.1/Sources/KeyboardKit/Autocomplete), else HeliBoard's drawables
    private fun enabledBackground(view: View): Drawable {
        val colors = Settings.getValues().mColors
        return if (colors.themeStyle == STYLE_GLASS) GlassKeyDrawable.forStripButton(context, colors, view, true) else enabledToolKeyBackground
    }

    private fun defaultBackground(view: View): Drawable? {
        val colors = Settings.getValues().mColors
        // Keyboard: bare, the icon alone at rest and a round glass under the finger (Gboard's tools)
        return if (colors.themeStyle == STYLE_GLASS) GlassKeyDrawable.forStripButton(context, colors, view, bare = true)
        else defaultToolbarBackground.constantState?.newDrawable(resources)
    }

    private fun setupKey(view: ImageButton, colors: Colors) {
        view.setOnClickListener(this)
        view.setOnLongClickListener(this)
        (view.layoutParams as LinearLayout.LayoutParams).weight = 1f
        colors.setColor(view, ColorType.TOOL_BAR_KEY)
        colors.setBackground(view, ColorType.STRIP_BACKGROUND)
        if (isGlass) view.background = defaultBackground(view) // Keyboard: no glass circle at rest, also for the pinned tools
    }

    companion object {
        @JvmField
        var DEBUG_SUGGESTIONS = false
        private const val DEBUG_INFO_TEXT_SIZE_IN_DIP = 6.5f
        /** SearchOrbView.Colors.BRIGHTNESS_ALPHA. */
        private const val BRIGHTNESS_ALPHA = 0.15f
        /** leanback's light orb: from #CCCCCC to #EEEEEE, 0x22 of the 0x33 left to white (values/colors.xml, lb_speech_orb_not_recording_pulsed). */
        private const val LIGHT_ORB_BRIGHTNESS_ALPHA = 2f / 3
        /** leanback's lb_search_orb_pulse_duration_ms (values/integers.xml). */
        private const val PULSE_DURATION_MS = 1000L
        /** MotionTokens.DurationShort4 = 200.0, https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/MotionTokens.kt */
        private const val VOLUME_LEVEL_DURATION_MS = 200L
        private val TAG = SuggestionStripView::class.java.simpleName
    }
}
