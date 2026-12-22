package com.darkarchive.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.ViewGroup
import android.view.Window
import android.widget.*
import androidx.fragment.app.DialogFragment

class SocialArchiveDialog : DialogFragment() {

    private fun bg(fill: String, stroke: String, r: Float = 14f): GradientDrawable {
        val d = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            cornerRadius = r * d
            setStroke(2, Color.parseColor(stroke))
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val d = Dialog(requireContext())
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ctx = requireContext()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = bg("#0D0B14", "#2E254B", 20f)
            setPadding(28, 28, 28, 28)
        }

        val active = ProfileVaultManager.currentUser(ctx)
        val statusTv = TextView(ctx).apply {
            text = if (active == null) "Kirish — Local yoki Google akkaunt"
            else "Profil: ${active.username} (${active.provider})\nID: ${active.id}"
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(0, 0, 0, 16)
        }
        root.addView(statusTv)

        val etUser = EditText(ctx).apply {
            hint = "Username yoki Google email"
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952"); setPadding(20, 18, 20, 18)
        }
        val etPass = EditText(ctx).apply {
            hint = "Parol (Local uchun)"
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952"); setPadding(20, 18, 20, 18)
        }
        root.addView(etUser)
        root.addView(space(ctx))
        root.addView(etPass)
        root.addView(space(ctx))

        val authRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val btnLocal = Button(ctx).apply {
            text = "LOCAL KIRISH"
            setTextColor(Color.WHITE); background = bg("#5B21B6", "#7C3AED")
            layoutParams = LinearLayout.LayoutParams(0, 110, 1f).apply { rightMargin = 8 }
            setOnClickListener {
                val u = etUser.text.toString().trim()
                val p = etPass.text.toString()
                if (u.isEmpty() || p.length < 4) {
                    Toast.makeText(ctx, "Username va kamida 4 belgili parol kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val acc = ProfileVaultManager.loginLocalAccount(ctx, u, p)
                    ?: ProfileVaultManager.saveLocalAccount(ctx, u, p)
                statusTv.text = "Profil: ${acc.username} (LOCAL)\nID: ${acc.id}"
            }
        }
        val btnGoogle = Button(ctx).apply {
            text = "GOOGLE"
            setTextColor(Color.WHITE); background = bg("#1C172D", "#4C3B82")
            layoutParams = LinearLayout.LayoutParams(0, 110, 1f)
            setOnClickListener {
                val u = etUser.text.toString().trim().ifEmpty { "user@gmail.com" }
                val acc = ProfileVaultManager.loginGoogleAccount(ctx, u)
                statusTv.text = "Profil: ${acc.username} (GOOGLE)\nID: ${acc.id}"
            }
        }
        authRow.addView(btnLocal); authRow.addView(btnGoogle)
        root.addView(authRow)
        root.addView(space(ctx))

        val etFriendId = EditText(ctx).apply {
            hint = "Do'st ID (masalan: DA-9F1A2C3B)"
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952"); setPadding(20, 18, 20, 18)
        }
        val btnReq = Button(ctx).apply {
            text = "DO'STLIK SO'ROVI YUBORISH"
            setTextColor(Color.WHITE); background = bg("#241B3D", "#6C3BFF")
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 112).apply { topMargin = 12 }
            setOnClickListener {
                val target = etFriendId.text.toString().trim().uppercase()
                if (!target.startsWith("DA-")) {
                    Toast.makeText(ctx, "DA- bilan boshlanuvchi ID kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                addFriend(ctx, target)
                Toast.makeText(ctx, "Do'stlar ro'yxatiga qo'shildi: $target", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(etFriendId); root.addView(btnReq)

        val w = (resources.displayMetrics.widthPixels * 0.94).toInt()
        d.setContentView(root, ViewGroup.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        return d
    }

    private fun space(ctx: Context) = LinearLayout(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, 12)
    }

    private fun addFriend(ctx: Context, friendId: String) {
        val sp = ctx.getSharedPreferences("dark_social_friends", Context.MODE_PRIVATE)
        val set = sp.getStringSet("list", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        set.add("$friendId|Do'st ($friendId)")
        sp.edit().putStringSet("list", set).apply()
    }
}
