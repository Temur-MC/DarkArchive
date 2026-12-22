package com.darkarchive.app

import android.app.Dialog; import android.content.Context; import android.graphics.Color
import android.graphics.drawable.ColorDrawable; import android.os.Bundle; import android.view.*
import android.widget.*; import androidx.fragment.app.DialogFragment

object AppLanguageManager {
    private const val PREFS = "dark_app_prefs"
    fun getLanguage(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", "uz") ?: "uz"
    fun setLanguage(ctx: Context, code: String) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", code).apply()
    fun aiSystemPrompt(ctx: Context) = when (getLanguage(ctx)) {
        "en" -> "Always reply in English."; "ru" -> "Всегда отвечай на русском языке."; else -> "Har doim o'zbek tilida javob ber."
    }
}

class LanguageSettingsDialog : DialogFragment() {
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val ctx = requireContext(); val lang = AppLanguageManager.getLanguage(ctx); val pal = AppThemeManager.current(ctx)
        val activeId = ctx.getSharedPreferences("dark_app_prefs", Context.MODE_PRIVATE).getString("theme_id", "ink_black")
        val scroll = ScrollView(ctx).apply { background = AppThemeManager.surfaceDrawable(pal.bg, pal.stroke, dp(22).toFloat(), 3) }
        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(18)) }
        scroll.addView(root)
        root.addView(TextView(ctx).apply {
            text = if (lang == "en") "Settings" else if (lang == "ru") "Настройки" else "Sozlamalar"
            setTextColor(pal.text); textSize = 18f; gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(12))
        })
        val langRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) } }
        listOf("uz" to "UZ", "en" to "EN", "ru" to "RU").forEachIndexed { i, (code, lbl) ->
            val sel = lang == code
            langRow.addView(Button(ctx).apply {
                text = if (sel) "✓ $lbl" else lbl; setTextColor(if (sel) Color.WHITE else pal.text); textSize = 13f
                background = AppThemeManager.surfaceDrawable(if (sel) pal.accent else pal.card, if (sel) pal.accentStroke else pal.stroke, dp(12).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (i < 2) rightMargin = dp(6) }
                setOnClickListener { AppThemeManager.animatePressSpring(this) { AppLanguageManager.setLanguage(ctx, code); dismiss(); requireActivity().recreate() } }
            })
        }
        root.addView(langRow)
        root.addView(TextView(ctx).apply { text = if (lang == "en") "Themes" else if (lang == "ru") "Темы" else "Mavzular"; setTextColor(pal.muted); textSize = 13f; setPadding(dp(4), 0, 0, dp(8)) })
        AppThemeManager.themes.forEach { t ->
            val sel = t.id == activeId
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = AppThemeManager.surfaceDrawable(if (sel) t.accent else pal.card, if (sel) t.accentStroke else pal.stroke, dp(14).toFloat(), if (sel) 3 else 2)
                setPadding(dp(12), dp(10), dp(12), dp(10)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
                addView(ImageView(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { rightMargin = dp(12) }; setImageDrawable(ThemeSwatchDrawable(t.bg, t.accent, pal.stroke)) })
                addView(TextView(ctx).apply { text = AppThemeManager.labelFor(t, lang); setTextColor(if (sel) Color.WHITE else pal.text); textSize = 14f; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
                addView(TextView(ctx).apply { text = if (sel) "✓" else ""; setTextColor(Color.WHITE); textSize = 15f })
                setOnClickListener { AppThemeManager.animatePressSpring(this) { AppThemeManager.setThemeId(ctx, t.id); dismiss(); requireActivity().recreate() } }
            }
            root.addView(row)
        }
        val w = (resources.displayMetrics.widthPixels * 0.90).toInt(); val h = (resources.displayMetrics.heightPixels * 0.80).toInt()
        AppThemeManager.animateDialogOpen(scroll)
        return Dialog(ctx).apply { requestWindowFeature(Window.FEATURE_NO_TITLE); setContentView(scroll, ViewGroup.LayoutParams(w, h)); window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); window?.setLayout(w, h) }
    }
}
