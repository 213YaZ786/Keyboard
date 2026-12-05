// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.internal

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.toArgb
import helium314.keyboard.latin.ui.glass.GlassLook

/**
 * The keyboard's ground: the look's ground colour with the soft halos of the ambient light.
 *
 * Port of drawGround (Modules glass/Glass.kt, held by the app as latin/ui/glass/Glass.kt) to a View's
 * Drawable: the ground filled, then each halo as a radial gradient (android.graphics.RadialGradient,
 * https://developer.android.com/reference/android/graphics/RadialGradient) from its colour to
 * transparent, centred at (x * width, y * height) with radius radius * width.
 *
 * Keyboard: with [topRadius] above zero (the keyboard frame in the Glass style, as iOS 26's glass sheet) the top
 * corners are rounded and the ground is a path (android.graphics.Path.addRoundRect with radii,
 * https://developer.android.com/reference/android/graphics/Path#addRoundRect(android.graphics.RectF,%20float[],%20android.graphics.Path.Direction)),
 * so the window shows through outside the curves. No rim along the edge and no shadow above it since the kit's
 * glass lost both (Suite U19, 2026-12-03).
 */
class GlassGroundDrawable(private val look: GlassLook, private val topRadius: Float = 0f, private val density: Float = 1f) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private var gradients: List<RadialGradient> = emptyList()

    // The gradients depend on the bounds only (drawGround's centre and radius).
    override fun onBoundsChange(bounds: Rect) {
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        gradients = if (width <= 0f || height <= 0f) emptyList() else look.halos.map { halo ->
            RadialGradient(
                bounds.left + halo.x * width, bounds.top + halo.y * height, maxOf(halo.radius * width, 1f),
                halo.color.toArgb(), halo.color.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP
            )
        }
        shape.reset()
        if (topRadius > 0f && width > 0f && height > 0f) {
            val r = minOf(topRadius, width / 2f, height)
            shape.addRoundRect(RectF(bounds), floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        if (topRadius <= 0f) {
            paint.shader = null
            paint.color = look.ground.toArgb()
            canvas.drawRect(bounds, paint)
            for (gradient in gradients) {
                paint.shader = gradient
                canvas.drawRect(bounds, paint)
            }
            paint.shader = null
            return
        }
        paint.shader = null
        paint.color = look.ground.toArgb()
        canvas.drawPath(shape, paint)
        for (gradient in gradients) {
            paint.shader = gradient
            canvas.drawPath(shape, paint)
        }
        paint.shader = null
    }

    // The ground keeps its own colours: HeliBoard's colour filters, tints and alpha are ignored.
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    override fun setAlpha(alpha: Int) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = if (topRadius > 0f) PixelFormat.TRANSLUCENT else PixelFormat.OPAQUE

    companion object {
        /** Material 3's extra-large corner (shape scale, https://m3.material.io/styles/shape/corner-radius-scale; androidx ShapeTokens.CornerExtraLarge), in dp. */
        const val TOP_RADIUS_DP = 28f
    }
}
