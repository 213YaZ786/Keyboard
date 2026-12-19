// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.internal.GlassKeyDrawable
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import java.text.DateFormat
import java.util.EnumMap
import java.util.Locale
import kotlin.math.min

/**
 * A clip's long press menu and its QR code, over the clip list (point 32). The overlay is the last child of the FrameLayout
 * holding the list (clipboard_history_view.xml), opened by ClipboardHistoryView.
 *
 * Menu state: FlorisBoard's popupItem layout, the list behind blurred and dimmed, the held clip at the start with its time
 * under it, the actions at the end; a tap outside closes.
 * https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#ClipboardInputLayout
 * QR state: the clip's QR code as zxing's QRCodeEncoder makes it.
 * https://raw.githubusercontent.com/zxing/zxing/master/android/src/com/google/zxing/client/android/encode/QRCodeEncoder.java#encodeAsBitmap
 *
 * not ported: ClipboardInputLayout (in ClipboardHistoryView.kt#startClipboardHistory)
 * not ported: isPopupSurfaceActive (platform: one overlay, its presence says it)
 * not ported: HeaderRow (in ClipboardHistoryView.kt#setupToolbarKeys)
 * not ported: ClipItemView (in ClipboardAdapter.kt#ViewHolder)
 * not ported: HistoryMainView (in ClipboardAdapter.kt#updateRows)
 * not ported: clipboardItems (in ClipboardAdapter.kt#onBindViewHolder)
 * not ported: FilterChip (platform: Compose chips, Views list)
 * not ported: HistoryEmptyView (in ClipboardHistoryView.kt#initialize)
 * not ported: HistoryDisabledView (platform: history switch lives in Settings)
 * not ported: HistoryLockedView (platform: no lock in this keyboard)
 * not ported: ClipCategoryTitle (in ClipboardAdapter.kt#createHeader)
 * not ported: ClipTextItemDescription (in ClipboardAdapter.kt#setContent)
 * not ported: QRCodeEncoder's intent and contact encoders (platform: text only, no intents)
 */
class ClipPopup(
    context: Context,
    private val list: ClipboardHistoryRecyclerView,
    private val adapter: ClipboardAdapter,
    val entry: ClipboardHistoryEntry,
    private val onTogglePin: () -> Unit,
    private val onDelete: () -> Unit,
) : FrameLayout(context) {

    private val colors = Settings.getValues().mColors
    private val keyText = colors.get(ColorType.KEY_TEXT)
    private val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val glass = colors.themeStyle == KeyboardTheme.STYLE_GLASS
    private val content = FrameLayout(context)
    private var qrView: View? = null
    private var closeButton: View? = null

    init {
        // the list behind blurred 24 dp (View.setRenderEffect, API 31) and dimmed by the scrim
        list.setRenderEffect(RenderEffect.createBlurEffect(dp(24f), dp(24f), Shader.TileMode.CLAMP))
        setBackgroundColor(ColorUtils.setAlphaComponent(colors.get(ColorType.MAIN_BACKGROUND), 0x99))
        layoutDirection = LAYOUT_DIRECTION_LOCALE // the sides follow the system's language, as the bar's (SuggestionStripView.setRtl)
        isClickable = true
        setOnClickListener { close() } // FlorisBoard's detectTapGestures { popupItem = null }
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        showMenu()
        (list.parent as ViewGroup).addView(this, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) // the last child of the list's panel
    }

    fun close() {
        list.setRenderEffect(null)
        (parent as? ViewGroup)?.removeView(this)
    }

    private fun showMenu() {
        content.removeAllViews()
        // two halves, the clip at the start and the actions at the end (a horizontal LinearLayout follows the layout direction)
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; weightSum = 2f }
        // the held clip lifted, its text scrolled, its time under it
        val left = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(8f).toInt(), 0, dp(8f).toInt(), 0) }
        val holder = adapter.createViewHolder(list, 0) as ClipboardAdapter.ViewHolder
        holder.setContent(entry)
        val clip = holder.itemView.apply {
            setOnClickListener(null); setOnLongClickListener(null); setOnTouchListener(null)
            isClickable = false; isLongClickable = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            findViewById<TextView>(R.id.clipboard_entry_text_content).apply { // contentScrollInsteadOfClip
                maxLines = Int.MAX_VALUE; ellipsize = null
            }
        }
        val reserve = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f * 2.8f, resources.displayMetrics) + dp(12f)
        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) { // widthIn(max = ItemWidth), the rest for the time
                val w = min(MeasureSpec.getSize(widthSpec), dp(200f).toInt())
                val h = (MeasureSpec.getSize(heightSpec) - reserve).toInt().coerceAtLeast(dp(48f).toInt())
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST))
            }
        }.apply { addView(clip) }
        left.addView(scroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, resources.configuration.locales[0] ?: Locale.getDefault())
        left.addView(TextView(context).apply { // ClipboardItemTimestamp
            text = formatter.format(entry.timeStamp)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(keyText)
            typeface = adapter.itemTypeFace
            gravity = Gravity.CENTER
            setPadding(0, dp(6f).toInt(), 0, 0)
        }, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        row.addView(left, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        // the actions pane, drawn as the clip cards are, at most 280 dp wide (HoldMenu.kt's HoldMenuWidth), centred in its half
        val pane = object : LinearLayout(context) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                val w = min(MeasureSpec.getSize(widthSpec), dp(280f).toInt())
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), heightSpec)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            cardBackground(this)
            setPadding(0, dp(4f).toInt(), 0, dp(4f).toInt())
        }
        pane.addView(popupAction(if (entry.isPinned) R.drawable.ic_clip_keep_off else R.drawable.ic_clip_keep,
            context.getString(if (entry.isPinned) R.string.clip_popup_unpin else R.string.clip_popup_pin), keyText) {
            onTogglePin(); close()
        })
        if (ClipQr.canShow(entry)) pane.addView(popupAction(R.drawable.ic_clip_qr_code, context.getString(R.string.clip_popup_qr), keyText) { showQr() })
        pane.addView(View(context), LinearLayout.LayoutParams(1, dp(8f).toInt()))
        val error = (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).error.toArgb() // Colors has no error role
        pane.addView(popupAction(R.drawable.ic_clip_delete, context.getString(R.string.clip_popup_delete), error) { onDelete(); close() })
        val right = ScrollView(context).apply { isFillViewport = true }
        right.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8f).toInt(), 0, dp(8f).toInt(), 0)
            addView(pane, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        row.addView(right, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        content.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // FlorisBoard's PopupAction: an icon, then its text, here 24 dp and 16 sp, each row 48 dp at least, its content centred;
    // a button for TalkBack, its label read
    private fun popupAction(icon: Int, label: String, color: Int, onClick: () -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(48f).toInt()
        setPadding(dp(12f).toInt(), 0, dp(12f).toInt(), 0)
        isClickable = true
        contentDescription = label
        asButton(this)
        setOnClickListener { onClick() }
        addView(ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(color, PorterDuff.Mode.SRC_IN)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(24f).toInt(), dp(24f).toInt()).apply { marginEnd = dp(12f).toInt() })
        addView(TextView(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(color)
            typeface = adapter.itemTypeFace
            gravity = Gravity.CENTER
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        })
    }

    // AndroidX's way to announce a custom view as a button
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/view/AccessibilityDelegateCompat.java#onInitializeAccessibilityNodeInfo
    private fun asButton(view: View) {
        ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        })
    }

    /** The QR state: the code on a white rounded pane, a close button at the end, a tap anywhere closes. */
    fun showQr() {
        content.removeAllViews()
        val text = entry.text ?: return
        content.addView(QrView(context, text).also { qrView = it }, LayoutParams(1, 1))
        val side = dp(48f).toInt()
        content.addView(ImageView(context).also { closeButton = it }.apply {
            setImageResource(R.drawable.ic_close_rounded)
            colors.setColor(this, ColorType.KEY_ICON)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12f).toInt(), dp(12f).toInt(), dp(12f).toInt(), dp(12f).toInt())
            contentDescription = context.getString(R.string.clip_popup_close)
            asButton(this)
            background = if (glass) GlassKeyDrawable.forCard(context, colors, this).also { it.shape = GlassKeyDrawable.Shape.CIRCLE }
                else GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(this@ClipPopup.colors.get(ColorType.KEY_BACKGROUND)) }
            setOnClickListener { close() }
        }, LayoutParams(side, side))
        content.setOnClickListener { close() }
        content.isClickable = true
    }

    // The pane of a clip card as ClipboardAdapter.ViewHolder.makeCard draws it
    private fun cardBackground(view: View) {
        if (glass) view.background = GlassKeyDrawable.forCard(context, colors, view)
        else { view.setBackgroundResource(adapter.itemBackgroundId); colors.setBackground(view, ColorType.KEY_BACKGROUND) }
    }

    // A square as high as the panel less 16 dp top and bottom, centred; black modules on white, corners 28 dp
    private inner class QrView(context: Context, private val text: String) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var bitmap: Bitmap? = null
        private var side = 0

        init { contentDescription = context.getString(R.string.clip_popup_qr_description) }

        // the square is laid out by the overlay (onLayout), from the panel's real size: a parent measured at most
        // gives no final height at measure time
        // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/view/View.java#onSizeChanged
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            side = min(w, h)
            bitmap = if (side > 0) ClipQr.encodeAsBitmap(text, side) else null
        }

        override fun onDraw(canvas: Canvas) {
            val bmp = bitmap ?: return
            val matrix = Matrix().apply { setScale(side.toFloat() / bmp.width, side.toFloat() / bmp.height) }
            paint.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
            paint.isFilterBitmap = false
            canvas.drawRoundRect(0f, 0f, side.toFloat(), side.toFloat(), dp(28f), dp(28f), paint)
        }
    }

    // The overlay covers the panel above the bottom row as it shows: ClipboardHistoryView.onMeasure fixes the view's size
    // whatever the list measured, so the panel's own measured height (the list's whole content) is not what is seen
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/widget/FrameLayout.java#onMeasure
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val panel = parent as? View
        val bottomRow = (panel?.parent as? View)?.findViewById<View>(R.id.bottom_row_keyboard)
        val shown = if (panel != null && bottomRow != null && bottomRow.height > 0) bottomRow.top - panel.top else -1
        super.onMeasure(widthMeasureSpec,
            if (shown > 0) MeasureSpec.makeMeasureSpec(shown, MeasureSpec.EXACTLY) else heightMeasureSpec)
    }

    // The QR state's two views placed from the overlay's own size: the square as high as the panel less 16 dp top and
    // bottom, centred; the close button 16 dp from the end, centred vertically
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/widget/FrameLayout.java#onLayout
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val w = right - left
        val h = bottom - top
        qrView?.let {
            val side = (h - dp(32f)).toInt().coerceAtLeast(1)
            val x = (w - side) / 2
            val y = (h - side) / 2
            it.layout(x, y, x + side, y + side)
        }
        closeButton?.let {
            val size = dp(48f).toInt()
            val margin = dp(16f).toInt()
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) margin else w - margin - size
            val y = (h - size) / 2
            it.layout(x, y, x + size, y + size)
        }
    }

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}

/** The QR code of a clip's text, zxing's QRCodeEncoder as the encode screen of ZXing's Android app makes it. */
object ClipQr {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()

    /** False for a sensitive clip, a picture, and a text zxing cannot fit (WriterException). */
    fun canShow(entry: ClipboardHistoryEntry) = !entry.isSensitive && entry.filename == null && entry.text != null &&
        matrix(entry.text, 1) != null

    // QRCodeEncoder.encodeAsBitmap: the character set guessed, MultiFormatWriter's QR_CODE with its default quiet zone, the
    // modules black on white; null where the format cannot be written
    // https://raw.githubusercontent.com/zxing/zxing/master/android/src/com/google/zxing/client/android/encode/QRCodeEncoder.java#encodeAsBitmap
    fun encodeAsBitmap(contents: String, dimension: Int): Bitmap? {
        val result = matrix(contents, dimension) ?: return null
        val width = result.width
        val height = result.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) pixels[offset + x] = if (result.get(x, y)) BLACK else WHITE
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    // the part of encodeAsBitmap that makes the matrix
    // https://raw.githubusercontent.com/zxing/zxing/master/android/src/com/google/zxing/client/android/encode/QRCodeEncoder.java#encodeAsBitmap
    fun matrix(contents: String, dimension: Int): BitMatrix? {
        var hints: MutableMap<EncodeHintType, Any>? = null
        val encoding = guessAppropriateEncoding(contents)
        if (encoding != null) {
            hints = EnumMap(EncodeHintType::class.java)
            hints[EncodeHintType.CHARACTER_SET] = encoding
        }
        return try {
            MultiFormatWriter().encode(contents, BarcodeFormat.QR_CODE, dimension, dimension, hints)
        } catch (e: IllegalArgumentException) {
            null // Unsupported format
        } catch (e: WriterException) {
            null // a text too long for a code
        }
    }

    // https://raw.githubusercontent.com/zxing/zxing/master/android/src/com/google/zxing/client/android/encode/QRCodeEncoder.java#guessAppropriateEncoding
    private fun guessAppropriateEncoding(contents: CharSequence): String? {
        // Very crude at the moment
        for (i in contents.indices) if (contents[i].code > 0xFF) return "UTF-8"
        return null
    }
}
