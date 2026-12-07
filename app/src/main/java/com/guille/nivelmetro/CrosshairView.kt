package com.guille.nivelmetro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Cruz de puntería en el centro de la cámara. */
class CrosshairView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK; strokeWidth = 5 * d; style = Paint.Style.STROKE
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF3B30"); strokeWidth = 2.5f * d; style = Paint.Style.STROKE
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val s = 28 * d
        val g = 6 * d
        for (p in listOf(shadow, line)) {
            c.drawLine(cx - s, cy, cx - g, cy, p)
            c.drawLine(cx + g, cy, cx + s, cy, p)
            c.drawLine(cx, cy - s, cx, cy - g, p)
            c.drawLine(cx, cy + g, cx, cy + s, p)
            c.drawCircle(cx, cy, 2 * d, p)
        }
    }
}
