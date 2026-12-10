package com.iparsan.maprog.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** Marcador dibujado con un emoji (evita usar iconos con derechos de terceros). */
class EmojiDrawable(context: Context, private val emoji: String) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val size = (30 * density).toInt()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000; style = Paint.Style.STROKE; strokeWidth = 1.5f * density }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17 * density; textAlign = Paint.Align.CENTER }

    // Se dibuja en el centro de sus «bounds»: el mapa coloca ahí el marcador.
    // (Antes se dibujaba en la esquina (0,0) y el marcador salía arriba a la izquierda del mapa.)
    override fun draw(canvas: Canvas) {
        val b = bounds
        val cx = b.exactCenterX(); val cy = b.exactCenterY()
        val r = minOf(b.width(), b.height()).takeIf { it > 0 }?.div(2f) ?: (size / 2f)
        canvas.drawCircle(cx, cy, r - density, bg)
        canvas.drawCircle(cx, cy, r - density, border)
        val y = cy - (text.descent() + text.ascent()) / 2
        canvas.drawText(emoji, cx, y, text)
    }
    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Punto azul de "tu posición". */
class DotDrawable(private val color: Int, density: Float = android.content.res.Resources.getSystem().displayMetrics.density) : Drawable() {
    private val size = (26 * density).toInt() // en dp, para que se vea igual en cualquier pantalla
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = (color and 0x00FFFFFF) or 0x40000000 }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    // Centrado en sus «bounds» (donde el mapa sitúa tu posición), no en la esquina del mapa
    override fun draw(canvas: Canvas) {
        val b = bounds
        val cx = b.exactCenterX(); val cy = b.exactCenterY()
        val r = minOf(b.width(), b.height()).takeIf { it > 0 }?.div(2f) ?: (size / 2f)
        canvas.drawCircle(cx, cy, r, halo)
        canvas.drawCircle(cx, cy, r * 0.45f, white)
        canvas.drawCircle(cx, cy, r * 0.33f, dot)
    }
    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
