// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.AttributeSet
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.keyboard.PointerTracker
import helium314.keyboard.keyboard.internal.GlassKeyDrawable
import helium314.keyboard.keyboard.internal.KeyDrawParams
import helium314.keyboard.keyboard.internal.KeyVisualAttributes
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.ClipboardHistoryManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.createToolbarKey
import helium314.keyboard.latin.utils.getEnabledClipboardToolbarKeys
import helium314.keyboard.latin.utils.onClickToolbarKey
import helium314.keyboard.latin.utils.onLongClickToolbarKey
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange

@SuppressLint("CustomViewStyleable")
class ClipboardHistoryView @JvmOverloads constructor(
        context: Context,
        attrs: AttributeSet?,
        defStyle: Int = R.attr.clipboardHistoryViewStyle
) : LinearLayout(context, attrs, defStyle), View.OnClickListener,
    ClipboardDao.Listener, OnKeyEventListener,
    View.OnLongClickListener, SharedPreferences.OnSharedPreferenceChangeListener {

    private val clipboardLayoutParams = ClipboardLayoutParams(context)
    private val pinIconId: Int
    private val keyBackgroundId: Int

    private lateinit var clipboardRecyclerView: ClipboardHistoryRecyclerView
    private lateinit var placeholderView: TextView
    private val toolbarKeys = mutableListOf<ImageButton>()
    private lateinit var clipboardAdapter: ClipboardAdapter

    // FlorisBoard's popupItem: the clip whose menu is open, null when none; setting it closes the one before
    // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#ClipboardInputLayout
    private var popupItem: ClipPopup? = null
        set(value) {
            field?.close()
            field = value
        }

    lateinit var keyboardActionListener: KeyboardActionListener
    private lateinit var clipboardHistoryManager: ClipboardHistoryManager

    // Keyboard: point 49, the page with the history off: the block standing where the empty text stands (no clip), the arguments
    // the page was started with (the button starts it again with the history on), the clip found to be no picture
    private var historyDisabledBlock: View? = null
    private var pageKeyVisualAttr: KeyVisualAttributes? = null
    private lateinit var pageEditorInfo: EditorInfo
    private var clipGone = false

    init {
        val clipboardViewAttr = context.obtainStyledAttributes(attrs,
                R.styleable.ClipboardHistoryView, defStyle, R.style.ClipboardHistoryView)
        pinIconId = clipboardViewAttr.getResourceId(R.styleable.ClipboardHistoryView_iconPinnedClip, 0)
        clipboardViewAttr.recycle()
        @SuppressLint("UseKtx") // suggestion does not work
        val keyboardViewAttr = context.obtainStyledAttributes(attrs, R.styleable.KeyboardView, defStyle, R.style.KeyboardView)
        keyBackgroundId = keyboardViewAttr.getResourceId(R.styleable.KeyboardView_keyBackground, 0)
        keyboardViewAttr.recycle()
        getEnabledClipboardToolbarKeys(context.prefs())
            .forEach { toolbarKeys.add(createToolbarKey(context, it)) }
        fitsSystemWindows = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val res = context.resources
        // The main keyboard expands to the entire this {@link KeyboardView}.
        val width = ResourceUtils.getKeyboardWidth(context, Settings.getValues()) + paddingLeft + paddingRight
        val height = ResourceUtils.getSecondaryKeyboardHeight(res, Settings.getValues()) + paddingTop + paddingBottom
        setMeasuredDimension(width, height)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initialize() { // needs to be delayed for access to ClipboardStrip, which is not a child of this view
        if (this::clipboardAdapter.isInitialized) return
        val colors = Settings.getValues().mColors
        clipboardAdapter = ClipboardAdapter(clipboardLayoutParams, this).apply {
            itemBackgroundId = keyBackgroundId
            pinnedIconResId = pinIconId
        }
        placeholderView = findViewById(R.id.clipboard_empty_view)
        clipboardRecyclerView = findViewById<ClipboardHistoryRecyclerView>(R.id.clipboard_list).apply {
            val colCount = resources.getInteger(R.integer.config_clipboard_keyboard_col_count)
            layoutManager = StaggeredGridLayoutManager(colCount, StaggeredGridLayoutManager.VERTICAL)
            @Suppress("deprecation") // "no cache" should be fine according to warning in https://developer.android.com/reference/android/view/ViewGroup#setPersistentDrawingCache(int)
            persistentDrawingCache = PERSISTENT_NO_CACHE
            // Android's own fading edge, drawn only where entries are cut (View#setVerticalFadingEdgeEnabled, length as View's default)
            // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/view/View.java#setVerticalFadingEdgeEnabled
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(android.view.ViewConfiguration.get(context).scaledFadingEdgeLength)
            clipboardLayoutParams.setListProperties(this)
            placeholderView = this@ClipboardHistoryView.placeholderView
        }
        val clipboardStrip = KeyboardSwitcher.getInstance().clipboardStrip
        toolbarKeys.forEach {
            clipboardStrip.addView(it)
            it.setOnClickListener(this@ClipboardHistoryView)
            it.setOnLongClickListener(this@ClipboardHistoryView)
            colors.setColor(it, ColorType.TOOL_BAR_KEY)
            colors.setBackground(it, ColorType.STRIP_BACKGROUND)
        }
    }

    private fun setupClipKey(params: KeyDrawParams) {
        clipboardAdapter.apply {
            itemBackgroundId = keyBackgroundId
            itemTypeFace = params.mTypeface
            itemTextColor = params.mTextColor
            itemTextSize = params.mLabelSize.toFloat()
        }
    }

    private fun setupToolbarKeys() {
        // set layout params
        // Keyboard: in our layout (Glass and Rounded, KeyboardTheme.isOwnLayout) the tools share the width (the spacer that
        // pushed them to the right gets no share); a single tool (the default, the clear key) keeps HeliBoard's place at the
        // end instead of being centred on the row
        val ownLayout = KeyboardTheme.isOwnLayout(Settings.getValues().mColors.themeStyle)
        val glass = Settings.getValues().mColors.themeStyle == KeyboardTheme.STYLE_GLASS
        val share = ownLayout && toolbarKeys.size > 1
        if (share) (KeyboardSwitcher.getInstance().clipboardStrip?.getChildAt(0)?.layoutParams as? LayoutParams)?.weight = 0f
        val toolbarKeyLayoutParams = LayoutParams(if (ownLayout) ResourceUtils.getStripButtonSize(resources) else resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width), LayoutParams.MATCH_PARENT, if (share) 1f else 0f)
        // Keyboard: a lone tool sits where the mic sits in the bar (SuggestionStripView): the round button's size, half the
        // keys' gap from the screen edge; in Glass the bar tools' bare glass (a round glass under the finger), icon at its
        // own size, in Rounded HeliBoard's strip background (set in initialize)
        if (ownLayout && !share) {
            val settingsValues = Settings.getValues()
            val keyboardWidth = ResourceUtils.getKeyboardWidth(context, settingsValues)
            val keyGap = resources.getFraction(R.fraction.config_key_horizontal_gap_holo, keyboardWidth, keyboardWidth) * settingsValues.mKeyGapScale
            // the slot is a square of the bar's height, the circle centred in it (ResourceUtils.getStripButtonSlot,
            // https://github.com/florisboard/florisboard/blob/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/smartbar/quickaction/QuickActionButton.kt#QuickActionButton),
            // the margin computed as SuggestionStripView's init computes outerMargin
            val sidePadding = resources.getFraction(R.fraction.config_keyboard_left_padding, keyboardWidth, keyboardWidth) * settingsValues.mSidePaddingScale
            val slot = ResourceUtils.getStripButtonSlot(resources)
            toolbarKeyLayoutParams.width = slot
            toolbarKeyLayoutParams.marginEnd = (sidePadding + keyGap / 2).toInt() - (slot - ResourceUtils.getStripButtonSize(resources)) / 2
        }
        toolbarKeys.forEach {
            it.layoutParams = toolbarKeyLayoutParams
            if (glass) it.background = GlassKeyDrawable.forStripButton(context, Settings.getValues().mColors, it, bare = true)
        }
    }

    private fun setupBottomRowKeyboard(editorInfo: EditorInfo, listener: KeyboardActionListener) {
        val keyboardView = findViewById<MainKeyboardView>(R.id.bottom_row_keyboard)
        keyboardView.setKeyboardActionListener(listener)
        PointerTracker.switchTo(keyboardView)
        val kls = KeyboardLayoutSet.Builder.buildEmojiClipBottomRow(context, editorInfo)
        val keyboard = kls.getKeyboard(KeyboardElement.CLIPBOARD_BOTTOM_ROW)
        keyboardView.setKeyboard(keyboard)
    }

    fun setHardwareAcceleratedDrawingEnabled(enabled: Boolean) {
        if (!enabled) return
        // TODO: Should use LAYER_TYPE_SOFTWARE when hardware acceleration is off?
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun startClipboardHistory(
            historyManager: ClipboardHistoryManager,
            keyVisualAttr: KeyVisualAttributes?,
            editorInfo: EditorInfo,
            keyboardActionListener: KeyboardActionListener
    ) {
        clipboardHistoryManager = historyManager
        pageKeyVisualAttr = keyVisualAttr
        pageEditorInfo = editorInfo
        initialize()
        setupToolbarKeys()
        historyManager.prepareClipboardHistory()
        historyManager.setHistoryChangeListener(this)
        clipboardAdapter.clipboardHistoryManager = historyManager

        val params = KeyDrawParams()
        params.updateParams(clipboardLayoutParams.bottomRowKeyboardHeight, keyVisualAttr)
        val settings = Settings.getInstance()
        KeyboardTypeface.customTypeface()?.let { params.mTypeface = it }
        setupClipKey(params)
        setupBottomRowKeyboard(editorInfo, keyboardActionListener)

        placeholderView.apply {
            KeyboardTypeface.applyToTextView(this)
            setTextColor(params.mTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, params.mLabelSize.toFloat() * 2)
            if (clipboardAdapter.ownLayout) {
                // Keyboard: FlorisBoard's HistoryEmptyView (ClipboardInputLayout.kt): a title and a message, centred
                // (https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt)
                text = android.text.SpannableStringBuilder(context.getString(R.string.clipboard_empty_title)).apply {
                    setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, length, 0)
                    append("\n").append(context.getString(R.string.clipboard_empty_message))
                }
                gravity = android.view.Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
        }
        clipboardRecyclerView.apply {
            adapter = clipboardAdapter
            val keyboardWidth = ResourceUtils.getKeyboardWidth(context, settings.current)
            if (clipboardAdapter.ownLayout) {
                // Keyboard: StaggeredGridCells.Adaptive(160.dp) of FlorisBoard's HistoryMainView: as many columns as
                // fit 160 dp, at least 2
                (layoutManager as StaggeredGridLayoutManager).spanCount =
                    maxOf(2, (keyboardWidth / (160 * resources.displayMetrics.density)).toInt())
            }
            layoutParams.width = keyboardWidth
            // Keyboard: a picture is decoded at the width of its column
            clipboardAdapter.thumbnailSidePx = keyboardWidth / (layoutManager as StaggeredGridLayoutManager).spanCount
            // new ClipboardLayoutParams means ClipboardAdapter has wrong gaps, but that's ok (only relevant when resizing floating keyboard)
            ClipboardLayoutParams(context).setListProperties(this)

            // set side padding
            val keyboardAttr = context.obtainStyledAttributes(
                null, R.styleable.Keyboard, R.attr.keyboardStyle, R.style.Keyboard)
            val leftPadding = (keyboardAttr.getFraction(R.styleable.Keyboard_keyboardLeftPadding,
                keyboardWidth, keyboardWidth, 0f)
                    * settings.current.mSidePaddingScale).toInt()
            val rightPadding =  (keyboardAttr.getFraction(R.styleable.Keyboard_keyboardRightPadding,
                keyboardWidth, keyboardWidth, 0f)
                    * settings.current.mSidePaddingScale).toInt()
            keyboardAttr.recycle()
            setPadding(leftPadding, paddingTop, rightPadding, paddingBottom)
        }

        // Keyboard: ClipboardInputLayout shows HistoryDisabledView while historyEnabled is false (point 49): the list then holds
        // the primary clip alone as one card, read now as the page opens, with the block under it, 16 dp below the card; with no
        // clip the block stands in the frame where the empty text stands; the page keeps its height, all of it in the list's area
        // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#HistoryDisabledView
        // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardHistoryView.kt#startClipboardHistory
        // not ported: HistoryDisabledView (in app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardHistoryView.kt#HistoryDisabledView)
        // not ported: startClipboardHistory (in app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardHistoryView.kt#startClipboardHistory)
        (clipboardRecyclerView.parent as FrameLayout).apply {
            historyDisabledBlock?.let { removeView(it) }
            historyDisabledBlock = null
            val historyEnabled = settings.current.mClipboardHistoryEnabled
            val clipboardClip = if (historyEnabled || clipGone) null else historyManager.getPageClip(editorInfo)
            clipboardAdapter.historyEnabled = historyEnabled
            clipboardAdapter.clipboardItems = clipboardClip?.entry
            clipboardAdapter.clipboardUri = clipboardClip?.uri
            // the block as the list's last item, over the whole width, 16 dp below the card
            // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#HistoryDisabledView
            val historyDisabledView: (ViewGroup) -> View = { parent ->
                HistoryDisabledView(parent).apply {
                    layoutParams = StaggeredGridLayoutManager.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                        .apply { isFullSpan = true; topMargin = (16 * resources.displayMetrics.density).toInt() }
                }
            }
            clipboardAdapter.historyDisabledView = if (historyEnabled) null else historyDisabledView
            // the bytes were no picture: the page shows no clip
            clipboardAdapter.onNotPicture = { post { clipGone = true; startClipboardHistory(historyManager, keyVisualAttr, editorInfo, keyboardActionListener) } }
            clipboardAdapter.notifyDataSetChanged()
            if (!historyEnabled && clipboardClip == null) {
                placeholderView.text = ""
                historyDisabledBlock = HistoryDisabledView(this).also { addView(it, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)) }
            }
        }

        // absurd workaround so Android sets the correct color from stateList (depending on "activated")
        toolbarKeys.forEach { it.isEnabled = false; it.isEnabled = true }
    }

    // Keyboard: FlorisBoard's HistoryDisabledView, the page's content while historyEnabled is false: the title
    // (ClipboardHistoryDisabledTitle, bold, 14 sp) then the button (ClipboardHistoryDisabledButton) whose onClick sets the history
    // on, both in clipboard_history_off.xml; the button is a TextView drawn as the bar's clip chip: a capsule of glass in Glass,
    // the chip's colour otherwise (getClipboardSuggestionView's textView, colors, GlassKeyDrawable.forAutocorrect, pillRadiusDp 32)
    // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#HistoryDisabledView
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/ClipboardHistoryManager.kt#getClipboardSuggestionView
    // not ported: ClipboardHistoryDisabledMessage, the message's paragraph (point 49)
    // not ported: ClipboardSuggestionView (in app/src/main/java/helium314/keyboard/latin/ClipboardHistoryManager.kt#getClipboardSuggestionView)
    private fun HistoryDisabledView(parent: ViewGroup): View {
        val colors = Settings.getValues().mColors
        val binding = LayoutInflater.from(context).inflate(R.layout.clipboard_history_off, parent, false)
        val title = binding.findViewById<TextView>(R.id.clipboard_history_off_title)
        val textView = binding.findViewById<TextView>(R.id.clipboard_history_off_button)
        title.typeface = Typeface.create(placeholderView.typeface, Typeface.BOLD)
        title.setTextColor(placeholderView.currentTextColor)
        textView.typeface = placeholderView.typeface
        textView.setTextColor(placeholderView.currentTextColor)
        if (colors.themeStyle == KeyboardTheme.STYLE_GLASS)
            textView.background = GlassKeyDrawable.forAutocorrect(context, colors, textView).also { it.pillRadiusDp = 32f }
        else colors.setBackground(textView, ColorType.CLIPBOARD_SUGGESTION_BACKGROUND)
        textView.setOnClickListener(this)
        return binding
    }

    fun stopClipboardHistory() {
        if (!this::clipboardAdapter.isInitialized) return
        popupItem = null
        clipGone = false
        clipboardRecyclerView.adapter = null
        clipboardHistoryManager.setHistoryChangeListener(null)
        clipboardAdapter.clipboardHistoryManager = null
    }

    override fun onClick(view: View) {
        if (view.id == R.id.clipboard_history_off_button) {
            // Keyboard: HistoryDisabledView's button, scope.launch { prefs.clipboard.historyEnabled.set(true) }: the setting on,
            // the settings reloaded first as onSharedPreferenceChanged does, the page again with the history on, the clip in it
            val prefs = context.prefs()
            prefs.edit().putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true).apply()
            Settings.getInstance().onSharedPreferenceChanged(prefs, Settings.PREF_ENABLE_CLIPBOARD_HISTORY)
            startClipboardHistory(clipboardHistoryManager, pageKeyVisualAttr, pageEditorInfo, keyboardActionListener)
            clipboardHistoryManager.fetchPrimaryClip()
            return
        }
        if (view.tag is ToolbarKey) {
            onClickToolbarKey(view) {
                keyboardActionListener.onCodeInput(it, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
            }
        }
    }

    override fun onLongClick(view: View): Boolean {
        if (view.tag is ToolbarKey) {
            onLongClickToolbarKey(view) { code, isRepeat ->
                keyboardActionListener.onCodeInput(code, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, isRepeat)
            }
            return true
        }
        return false
    }

    override fun onKeyDown(clipId: Long) {
        keyboardActionListener.onPressKey(KeyCode.NOT_SPECIFIED, 0, 1, HapticEvent.KEY_PRESS)
    }

    override fun onKeyUp(clipId: Long) {
        // Keyboard: the card of the primary clip (history off) pastes by the chip's path, getClipboardSuggestionView's onClickListener:
        // the clip marked as dispatched, a text by textForPaste (links cleaned), a picture by CLIPBOARD_PASTE
        // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/ClipboardHistoryManager.kt#getClipboardSuggestionView
        val offClip = if (clipId == ClipboardHistoryManager.OFF_CLIP_ID) clipboardAdapter.clipboardItems else null
        if (offClip != null) {
            clipboardHistoryManager.markCurrentClipDispatched()
            if (clipboardAdapter.clipboardUri != null)
                keyboardActionListener.onCodeInput(KeyCode.CLIPBOARD_PASTE, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
            else keyboardActionListener.onTextInput(offClip.text?.let { clipboardHistoryManager.textForPaste(it) })
            keyboardActionListener.onReleaseKey(KeyCode.NOT_SPECIFIED, false)
            return
        }
        val clipContent = clipboardHistoryManager.getHistoryEntryContent(clipId)
        if (clipContent?.filename != null) keyboardActionListener.onContent(clipContent.getContentInfo(context))
        else keyboardActionListener.onTextInput(clipContent?.text?.let { clipboardHistoryManager.textForPaste(it) }) // Keyboard: links cleaned
        keyboardActionListener.onReleaseKey(KeyCode.NOT_SPECIFIED, false)
        if (Settings.getValues().mAlphaAfterClipHistoryEntry)
            keyboardActionListener.onCodeInput(KeyCode.ALPHA, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
    }

    // A long press on a clip sets popupItem, its menu over the list (point 32), taking the clip as onKeyUp takes it
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardHistoryView.kt#onKeyUp
    // not ported: onKeyUp (in ClipboardHistoryView.kt#onKeyUp)
    override fun onLongPress(clipId: Long) {
        val clipContent = clipboardHistoryManager.getHistoryEntryContent(clipId) ?: return
        popupItem = ClipPopup(context, clipboardRecyclerView, clipboardAdapter, clipContent,
            { clipboardHistoryManager.toggleClipPinned(clipId) }, { deleteClip(clipContent, false) })
    }

    // The menu's Delete is the left swipe's removal (the manager's removeEntry, which only takes an unpinned clip), a pinned
    // clip being unpinned first as FlorisBoard's deleteClip(item, onlyIfUnpinned = false) takes it whatever its pin
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardHistoryRecyclerView.kt#onSwiped
    // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardManager.kt#deleteClip
    // not ported: onSwiped (in ClipboardHistoryRecyclerView.kt#onSwiped)
    private fun deleteClip(clipContent: ClipboardHistoryEntry, onlyIfUnpinned: Boolean) {
        if (clipContent.isPinned) {
            if (onlyIfUnpinned) return
            clipboardHistoryManager.toggleClipPinned(clipContent.id)
        }
        val position = (0 until clipboardHistoryManager.getHistorySize()).firstOrNull { clipboardHistoryManager.getHistoryEntry(it)?.id == clipContent.id } ?: return
        clipboardHistoryManager.removeEntry(position)
        clipboardAdapter.notifyDataSetChanged() // the headers change too
    }

    override fun onClipInserted(position: Int) {
        if (clipboardAdapter.ownLayout) { // Keyboard: the headers move the positions, the whole list is set again
            clipboardAdapter.notifyDataSetChanged()
            clipboardRecyclerView.smoothScrollToPosition(clipboardAdapter.scrollPositionOf(position))
            return
        }
        clipboardAdapter.notifyItemInserted(position)
        clipboardRecyclerView.smoothScrollToPosition(position)
    }

    override fun onClipsRemoved(position: Int, count: Int) {
        popupItem = null // the eraser or the clock took a clip: the menu may hold it
        if (clipboardAdapter.ownLayout) { clipboardAdapter.notifyDataSetChanged(); return } // Keyboard: as above
        clipboardAdapter.notifyItemRangeRemoved(position, count)
    }

    override fun onClipMoved(oldPosition: Int, newPosition: Int) {
        if (clipboardAdapter.ownLayout) { // Keyboard: as above
            clipboardAdapter.notifyDataSetChanged()
            if (newPosition < oldPosition) clipboardRecyclerView.smoothScrollToPosition(clipboardAdapter.scrollPositionOf(newPosition))
            return
        }
        clipboardAdapter.notifyItemMoved(oldPosition, newPosition)
        clipboardAdapter.notifyItemChanged(newPosition)
        if (newPosition < oldPosition) clipboardRecyclerView.smoothScrollToPosition(newPosition)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        setToolbarButtonsActivatedStateOnPrefChange(KeyboardSwitcher.getInstance().clipboardStrip, key)

        // The setting can only be changed from a settings screen, but adding it to this listener seems necessary: https://github.com/HeliBorg/HeliBoard/pull/1903#issuecomment-3478424606
        if (::clipboardHistoryManager.isInitialized && key == Settings.PREF_CLIPBOARD_HISTORY_PINNED_FIRST) {
            // Ensure settings are reloaded first
            Settings.getInstance().onSharedPreferenceChanged(prefs, key)
            clipboardHistoryManager.sortHistoryEntries()
            clipboardAdapter.notifyDataSetChanged()
        }
    }
}
