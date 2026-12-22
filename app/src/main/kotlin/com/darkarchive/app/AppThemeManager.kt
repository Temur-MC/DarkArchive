package com.darkarchive.app

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View

data class AppThemePalette(
    val id: String, val labelUz: String, val labelEn: String, val labelRu: String,
    val bg: Int, val card: Int, val stroke: Int, val accent: Int,
    val accentStroke: Int, val text: Int, val muted: Int, val isLight: Boolean
)

object AppThemeManager {
    private const val PREFS = "dark_app_prefs"
    private const val KEY_THEME = "theme_id"

    val themes = listOf(
        AppThemePalette("ink_black", "Qora Siyoh", "Ink Black", "Чернильно-чёрный",
            Color.parseColor("#0D0B14"), Color.parseColor("#161322"), Color.parseColor("#332952"),
            Color.parseColor("#6C3BFF"), Color.parseColor("#9F7AEA"), Color.WHITE, Color.parseColor("#9B92BC"), false),
        AppThemePalette("red_black", "Qizil Qora", "Crimson Black", "Красно-чёрный",
            Color.parseColor("#12070A"), Color.parseColor("#210D13"), Color.parseColor("#5C1829"),
            Color.parseColor("#E11D48"), Color.parseColor("#FB7185"), Color.parseColor("#FFF1F2"), Color.parseColor("#FDA4AF"), false),
        AppThemePalette("white_black_glass", "Oq Qora (shaffof)", "White on Black (Glass)", "Белый на чёрном (прозр.)",
            Color.parseColor("#CC0F111A"), Color.parseColor("#A61B1F2E"), Color.parseColor("#80D1D5DB"),
            Color.parseColor("#374151"), Color.parseColor("#F3F4F6"), Color.parseColor("#F9FAFB"), Color.parseColor("#D1D5DB"), false),
        AppThemePalette("black_white_glass", "Qora Oq (shaffof)", "Black on White (Glass)", "Чёрный на белом (прозр.)",
            Color.parseColor("#CCF4F5F8"), Color.parseColor("#B8FFFFFF"), Color.parseColor("#801F2937"),
            Color.parseColor("#111827"), Color.parseColor("#4B5563"), Color.parseColor("#0F172A"), Color.parseColor("#475569"), true),
        AppThemePalette("white_blue", "Oq Ko'k", "White Blue", "Бело-синий",
            Color.parseColor("#EFF6FF"), Color.parseColor("#FFFFFF"), Color.parseColor("#BFDBFE"),
            Color.parseColor("#2563EB"), Color.parseColor("#60A5FA"), Color.parseColor("#0F172A"), Color.parseColor("#475569"), true),
        AppThemePalette("green_white", "Yashil Oq", "Green White", "Зелёно-белый",
            Color.parseColor("#F0FDF4"), Color.parseColor("#FFFFFF"), Color.parseColor("#BBF7D0"),
            Color.parseColor("#16A34A"), Color.parseColor("#4ADE80"), Color.parseColor("#052E16"), Color.parseColor("#3F6212"), true)
    )

    fun current(ctx: Context): AppThemePalette {
        val id = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, "ink_black")
        return themes.firstOrNull { it.id == id } ?: themes.first()
    }

    fun setThemeId(ctx: Context, id: String) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, id).apply()

    fun labelFor(p: AppThemePalette, lang: String) = when (lang) {
        "en" -> p.labelEn; "ru" -> p.labelRu; else -> p.labelUz
    }

    fun surfaceDrawable(fill: Int, stroke: Int, r: Float, sw: Int = 2) = GradientDrawable().apply {
        setColor(fill); cornerRadius = r; setStroke(sw, stroke)
    }

    fun animatePress(v: View, onEnd: (() -> Unit)? = null) {
        v.animate().cancel()
        v.animate().scaleX(0.95f).scaleY(0.95f).alpha(0.88f).setDuration(90).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(130)
                .withEndAction { onEnd?.invoke() }.start()
        }.start()
    }
}

class ThemeSwatchDrawable(private val a: Int, private val b: Int, private val border: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val r = minOf(bounds.width(), bounds.height()) * 0.46f
        val rect = RectF(bounds.exactCenterX() - r, bounds.exactCenterY() - r, bounds.exactCenterX() + r, bounds.exactCenterY() + r)
        p.style = Paint.Style.FILL; p.color = a; c.drawArc(rect, 90f, 180f, true, p)
        p.color = b; c.drawArc(rect, -90f, 180f, true, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = border
        c.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), r, p)
    }
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

    fun animateDialogOpen(view: View) {
        view.alpha = 0f
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(190)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    fun animatePressSpring(view: View, onEnd: (() -> Unit)? = null) {
        view.animate().cancel()
        view.animate()
            .scaleX(0.93f)
            .scaleY(0.93f)
            .alpha(0.86f)
            .setDuration(75)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(170)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.35f))
                    .withEndAction { onEnd?.invoke() }
                    .start()
            }
            .start()
    }

    fun iconCaptionTile(
        ctx: Context,
        icon: Drawable,
        caption: String,
        bgFill: Int,
        border: Int,
        textColor: Int,
        heightDp: Int = 66,
        onClick: () -> Unit
    ): android.widget.LinearLayout {
        val d = ctx.resources.displayMetrics.density
        return android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            background = surfaceDrawable(bgFill, border, 14f * d, 2)
            setPadding((6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt())
            layoutParams = android.widget.LinearLayout.LayoutParams(0, (heightDp * d).toInt(), 1f)
            addView(android.widget.ImageView(ctx).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()).apply {
                    bottomMargin = (4 * d).toInt()
                }
                setImageDrawable(icon)
            })
            addView(android.widget.TextView(ctx).apply {
                text = caption
                setTextColor(textColor)
                textSize = 10f
                gravity = android.view.Gravity.CENTER
                maxLines = 1
            })
            setOnClickListener { animatePressSpring(this, onClick) }
        }
    }
