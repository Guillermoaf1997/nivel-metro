package com.guille.nivelmetro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.abs
import kotlin.math.min

/**
 * Dibuja el nivel. Dos modos automáticos:
 *  - Plano (móvil tumbado): burbuja circular con ángulos X / Y.
 *  - Canto (móvil de pie): tubo horizontal con el ángulo respecto a la vertical/horizontal.
 */
class LevelView(context: Context) : View(context) {

    var flat = true
    var angleX = 0f        // grados (modo plano)
    var angleY = 0f        // grados (modo plano)
    var angleEdge = 0f     // grados (modo canto)
    var leveled = false

    private val d = resources.displayMetrics.density
    private val bg = Paint().apply { color = Color.parseColor("#1F2933") }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3 * d; color = Color.parseColor("#9AA5B1")
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#323F4B") }
    private val bubble = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 44 * d; isFakeBoldText = true
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD2D9"); textAlign = Paint.Align.CENTER; textSize = 18 * d
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        bubble.color = if (leveled) Color.parseColor("#3EBD5D") else Color.parseColor("#F5B700")
        val cx = width / 2f
        if (flat) drawFlat(c, cx) else drawEdge(c, cx)
    }

    private fun drawFlat(c: Canvas, cx: Float) {
        val cy = height * 0.42f
        val r = min(width, height) * 0.38f
        c.drawCircle(cx, cy, r, fill)
        c.drawCircle(cx, cy, r, ring)
        c.drawCircle(cx, cy, r * 0.12f, ring)
        c.drawLine(cx - r, cy, cx + r, cy, ring)
        c.drawLine(cx, cy - r, cx, cy + r, ring)

        // 10° = borde del círculo
        val k = r / 10f
        var bx = angleX * k
        var by = -angleY * k
        val dist = Math.hypot(bx.toDouble(), by.toDouble()).toFloat()
        val maxD = r * 0.88f
        if (dist > maxD) { bx = bx / dist * maxD; by = by / dist * maxD }
        c.drawCircle(cx + bx, cy + by, r * 0.11f, bubble)

        c.drawText("X %.1f°   Y %.1f°".format(abs(angleX), abs(angleY)), cx, cy + r + 70 * d, text)
        c.drawText("Modo plano", cx, cy - r - 24 * d, small)
    }

    private fun drawEdge(c: Canvas, cx: Float) {
        val cy = height * 0.40f
        val w = width * 0.82f
        val h = 64 * d
        val tube = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        c.drawRoundRect(tube, h / 2, h / 2, fill)
        c.drawRoundRect(tube, h / 2, h / 2, ring)
        val mark = h * 0.75f
        c.drawLine(cx - mark, cy - h / 2, cx - mark, cy + h / 2, ring)
        c.drawLine(cx + mark, cy - h / 2, cx + mark, cy + h / 2, ring)

        // 5° = extremo del tubo
        val k = (w / 2 - h / 2) / 5f
        val bx = (angleEdge * k).coerceIn(-(w / 2 - h / 2), w / 2 - h / 2)
        c.drawCircle(cx + bx, cy, h * 0.38f, bubble)

        c.drawText("%.1f°".format(abs(angleEdge)), cx, cy + h + 80 * d, text)
        c.drawText("Modo canto (apoya un lado del móvil)", cx, cy - h - 24 * d, small)
    }
}
