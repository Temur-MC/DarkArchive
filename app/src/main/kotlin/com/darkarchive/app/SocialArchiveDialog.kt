package com.darkarchive.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment

class SocialArchiveDialog : DialogFragment() {

    private var pickedAvatarUri: String = ""
    private var avatarViewRef: ImageView? = null

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            pickedAvatarUri = uri.toString()
            avatarViewRef?.setImageURI(uri)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun bg(fill: String, stroke: String, r: Float = 14f): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            cornerRadius = r * resources.displayMetrics.density
            setStroke(2, Color.parseColor(stroke))
        }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val d = Dialog(requireContext())
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ctx = requireContext()

        val scroll = ScrollView(ctx).apply {
            background = bg("#0D0B14", "#2E254B", 20f)
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        scroll.addView(root)

        val active = ProfileVaultManager.currentUser(ctx)
        pickedAvatarUri = active?.avatarUri.orEmpty()

        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        val avatarView = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply { rightMargin = dp(12) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.parseColor("#1E1833"))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            clipToOutline = true
            if (pickedAvatarUri.isNotEmpty()) {
                try { setImageURI(Uri.parse(pickedAvatarUri)) } catch (_: Exception) {}
            }
            setOnClickListener { pickAvatar.launch("image/*") }
        }
        avatarViewRef = avatarView

        val statusTv = TextView(ctx).apply {
            val titleName = active?.nickname?.ifEmpty { active.username }
            text = if (active == null) "Kirish — Local yoki Google akkaunt"
            else "Profil: $titleName (${active.provider})\nID: ${active.id}"
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        headerRow.addView(avatarView)
        headerRow.addView(statusTv)
        root.addView(headerRow)

        fun input(hintText: String, initial: String = "", isPass: Boolean = false) = EditText(ctx).apply {
            hint = hintText
            setText(initial)
            if (isPass) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952")
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }

        val etUser = input("Username yoki Google email", active?.username.orEmpty())
        val etPass = input("Parol (Local uchun)", isPass = true)
        root.addView(etUser)
        root.addView(etPass)

        val authRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        val btnLocal = Button(ctx).apply {
            text = "LOCAL KIRISH"
            setTextColor(Color.WHITE); background = bg("#5B21B6", "#7C3AED")
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) }
            setOnClickListener {
                val u = etUser.text.toString().trim()
                val p = etPass.text.toString()
                if (u.isEmpty() || p.length < 4) {
                    Toast.makeText(ctx, "Username va kamida 4 belgili parol kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val acc = ProfileVaultManager.loginLocalAccount(ctx, u, p)
                    ?: ProfileVaultManager.saveLocalAccount(ctx, u, p)
                statusTv.text = "Profil: ${acc.nickname.ifEmpty { acc.username }} (LOCAL)\nID: ${acc.id}"
            }
        }
        val btnGoogle = Button(ctx).apply {
            text = "GOOGLE"
            setTextColor(Color.WHITE); background = bg("#1C172D", "#4C3B82")
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
            setOnClickListener {
                val u = etUser.text.toString().trim().ifEmpty { "user@gmail.com" }
                val acc = ProfileVaultManager.loginGoogleAccount(ctx, u)
                statusTv.text = "Profil: ${acc.nickname.ifEmpty { acc.username }} (GOOGLE)\nID: ${acc.id}"
            }
        }
        authRow.addView(btnLocal); authRow.addView(btnGoogle)
        root.addView(authRow)

        val etNick = input("Nickname (ixtiyoriy)", active?.nickname.orEmpty())
        val etBirth = input("Tug'ilgan sana (ixtiyoriy, masalan: 15.05.2005)", active?.birthDate.orEmpty())
        val etBio = input("Bio (ixtiyoriy)", active?.bio.orEmpty())
        root.addView(etNick); root.addView(etBirth); root.addView(etBio)

        val btnSaveProfile = Button(ctx).apply {
            text = "PROFILNI SAQLASH"
            setTextColor(Color.WHITE); background = bg("#241B3D", "#6C3BFF")
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { bottomMargin = dp(12) }
            setOnClickListener {
                val cur = ProfileVaultManager.currentUser(ctx)
                if (cur == null) {
                    Toast.makeText(ctx, "Avval akkauntga kiring", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                ProfileVaultManager.saveProfileDetails(
                    ctx, cur.id, etNick.text.toString(), pickedAvatarUri, etBirth.text.toString(), etBio.text.toString()
                )
                val shownName = etNick.text.toString().trim().ifEmpty { cur.username }
                statusTv.text = "Profil: $shownName (${cur.provider})\nID: ${cur.id}"
                Toast.makeText(ctx, "Profil saqlandi", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(btnSaveProfile)

        val etFriendId = input("Do'st ID (masalan: DA-9F1A2C3B)")
        val btnReq = Button(ctx).apply {
            text = "DO'STLIK SO'ROVI YUBORISH"
            setTextColor(Color.WHITE); background = bg("#241B3D", "#6C3BFF")
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { bottomMargin = dp(6) }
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
        val btnBlock = Button(ctx).apply {
            text = "ID NI BLOKLASH / OCHISH"
            setTextColor(Color.WHITE); background = bg("#3B1219", "#EF4444")
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
            setOnClickListener {
                val target = etFriendId.text.toString().trim().uppercase()
                if (!target.startsWith("DA-")) {
                    Toast.makeText(ctx, "DA- bilan boshlanuvchi ID kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val nextBlocked = !ProfileVaultManager.isBlocked(ctx, target)
                ProfileVaultManager.setBlocked(ctx, target, nextBlocked)
                Toast.makeText(ctx, if (nextBlocked) "$target bloklandi" else "$target blokdan chiqarildi", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(btnReq); root.addView(btnBlock)

        val w = (resources.displayMetrics.widthPixels * 0.94).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.88).toInt()
        d.setContentView(scroll, ViewGroup.LayoutParams(w, h))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, h)
        return d
    }

    private fun addFriend(ctx: Context, friendId: String) {
        val sp = ctx.getSharedPreferences("dark_social_friends", Context.MODE_PRIVATE)
        val set = sp.getStringSet("list", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        set.add("$friendId|Do'st ($friendId)")
        sp.edit().putStringSet("list", set).apply()
    }
}
