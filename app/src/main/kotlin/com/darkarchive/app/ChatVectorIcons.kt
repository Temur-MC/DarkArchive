package com.darkarchive.app

import android.graphics.*
import android.graphics.drawable.Drawable

class MicIconDrawable(private val color: Int = Color.WHITE) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val cx = w / 2f
        val stroke = (minOf(w, h) * 0.09f).coerceAtLeast(2f)
        p.strokeWidth = stroke

        val pillW = w * 0.34f
        val pillTop = h * 0.18f
        val pillBottom = h * 0.62f
        c.drawRoundRect(cx - pillW / 2f, pillTop, cx + pillW / 2f, pillBottom, pillW / 2f, pillW / 2f, p)

        val arcW = w * 0.56f
        c.drawArc(cx - arcW / 2f, h * 0.34f, cx + arcW / 2f, h * 0.74f, 0f, 180f, false, p)
        c.drawLine(cx, h * 0.74f, cx, h * 0.87f, p)
        c.drawLine(cx - w * 0.18f, h * 0.87f, cx + w * 0.18f, h * 0.87f, p)
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class CameraIconDrawable(private val color: Int = Color.WHITE) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val stroke = (minOf(w, h) * 0.085f).coerceAtLeast(2f)
        p.strokeWidth = stroke

        val left = w * 0.14f
        val right = w * 0.86f
        val top = h * 0.30f
        val bottom = h * 0.80f
        c.drawRoundRect(left, top, right, bottom, w * 0.14f, w * 0.14f, p)

        c.drawLine(w * 0.34f, top, w * 0.42f, h * 0.20f, p)
        c.drawLine(w * 0.42f, h * 0.20f, w * 0.58f, h * 0.20f, p)
        c.drawLine(w * 0.58f, h * 0.20f, w * 0.66f, top, p)

        c.drawCircle(w / 2f, (top + bottom) / 2f, minOf(w, h) * 0.15f, p)
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class ClipIconDrawable(private val color: Int = Color.WHITE) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        p.strokeWidth = (minOf(w, h) * 0.085f).coerceAtLeast(2f)
        c.save()
        c.rotate(-42f, w / 2f, h / 2f)
        c.drawRoundRect(w * 0.34f, h * 0.16f, w * 0.66f, h * 0.84f, w * 0.16f, w * 0.16f, p)
        c.drawLine(w * 0.5f, h * 0.30f, w * 0.5f, h * 0.72f, p)
        c.restore()
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class SendIconDrawable(private val color: Int = Color.WHITE) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        p.strokeWidth = (minOf(w, h) * 0.09f).coerceAtLeast(2f)
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.50f)
            lineTo(w * 0.84f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.80f)
            lineTo(w * 0.50f, h * 0.56f)
            close()
        }
        c.drawPath(path, p)
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class GearIconDrawable(private val color: Int = Color.WHITE) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val rOuter = minOf(w, h) * 0.24f
        val rInner = minOf(w, h) * 0.10f
        p.strokeWidth = (minOf(w, h) * 0.085f).coerceAtLeast(2f)

        c.drawCircle(cx, cy, rOuter, p)
        c.drawCircle(cx, cy, rInner, p)
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val x1 = cx + (Math.cos(angle) * (rOuter + p.strokeWidth * 0.4f)).toFloat()
            val y1 = cy + (Math.sin(angle) * (rOuter + p.strokeWidth * 0.4f)).toFloat()
            val x2 = cx + (Math.cos(angle) * (rOuter + p.strokeWidth * 1.5f)).toFloat()
            val y2 = cy + (Math.sin(angle) * (rOuter + p.strokeWidth * 1.5f)).toFloat()
            c.drawLine(x1, y1, x2, y2, p)
        }
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
