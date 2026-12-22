package com.darkarchive.app

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import java.io.File

class SocialArchiveDialog : DialogFragment() {

    private var currentAvatarPath: String = ""
    private var avatarViewRef: ImageView? = null
    private var nameTvRef: TextView? = null
    private var idTvRef: TextView? = null
    private var infoCardRef: TextView? = null
    private var editSectionRef: LinearLayout? = null

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val ctx = requireContext()
            val ownerId = ProfileVaultManager.currentUser(ctx)?.id ?: "GUEST"
            val savedPath = ProfileVaultManager.importAvatarToVault(ctx, ownerId, uri)
            if (savedPath != null) {
                currentAvatarPath = savedPath
                val cur = ProfileVaultManager.currentUser(ctx)
                if (cur != null) {
                    ProfileVaultManager.saveProfileDetails(
                        ctx, cur.id, cur.nickname, savedPath, cur.birthDate, cur.bio
                    )
                }
                refreshAvatarView()
                Toast.makeText(ctx, "Profil rasmi saqlandi", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, "Rasmni saqlab bo'lmadi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun bg(fill: String, stroke: String, r: Float = 16f): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            cornerRadius = r * resources.displayMetrics.density
            setStroke(2, Color.parseColor(stroke))
        }

    private fun refreshAvatarView() {
        val iv = avatarViewRef ?: return
        val f = File(currentAvatarPath)
        if (currentAvatarPath.isNotEmpty() && f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) {
                iv.setImageBitmap(bmp)
                iv.background = null
                return
            }
        }
        iv.setImageDrawable(null)
        iv.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#1D1830"))
            setStroke(2, Color.parseColor("#3E3266"))
        }
    }

    private fun openPhotoViewer(ctx: Context) {
        val f = File(currentAvatarPath)
        if (currentAvatarPath.isEmpty() || !f.exists()) {
            pickAvatar.launch("image/*")
            return
        }
        val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return

        val viewer = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }

        val img = ImageView(ctx).apply {
            setImageBitmap(bmp)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(img)

        val topBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(18), dp(12), dp(12))
            setBackgroundColor(Color.parseColor("#88000000"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }
        val btnBack = Button(ctx).apply {
            text = "←"
            setTextColor(Color.WHITE); textSize = 18f
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { viewer.dismiss() }
        }
        val spacer = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        val btnMenu = Button(ctx).apply {
            text = "⋮"
            setTextColor(Color.WHITE); textSize = 20f
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                val md = Dialog(ctx)
                md.requestWindowFeature(Window.FEATURE_NO_TITLE)
                val box = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = bg("#161322", "#3B2F63", 16f)
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                }
                val btnSaveGal = Button(ctx).apply {
                    text = "Galereyaga saqlash"
                    setTextColor(Color.WHITE); gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    background = bg("#1E1833", "#332952", 12f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply { bottomMargin = dp(8) }
                    setOnClickListener {
                        md.dismiss()
                        val ok = ProfileVaultManager.saveImageToGallery(ctx, currentAvatarPath)
                        Toast.makeText(ctx, if (ok) "Galereyaga saqlandi" else "Saqlashda xato", Toast.LENGTH_SHORT).show()
                    }
                }
                val btnDel = Button(ctx).apply {
                    text = "O'chirish"
                    setTextColor(Color.parseColor("#FF6B81")); gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    background = bg("#1E1833", "#332952", 12f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46))
                    setOnClickListener {
                        md.dismiss()
                        val ownerId = ProfileVaultManager.currentUser(ctx)?.id ?: "GUEST"
                        ProfileVaultManager.clearAvatar(ctx, ownerId)
                        currentAvatarPath = ""
                        refreshAvatarView()
                        viewer.dismiss()
                        Toast.makeText(ctx, "Rasm o'chirildi", Toast.LENGTH_SHORT).show()
                    }
                }
                box.addView(btnSaveGal); box.addView(btnDel)
                val mw = (resources.displayMetrics.widthPixels * 0.72).toInt()
                md.setContentView(box, ViewGroup.LayoutParams(mw, ViewGroup.LayoutParams.WRAP_CONTENT))
                md.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                md.window?.setLayout(mw, ViewGroup.LayoutParams.WRAP_CONTENT)
                md.show()
            }
        }
        topBar.addView(btnBack); topBar.addView(spacer); topBar.addView(btnMenu)
        root.addView(topBar)

        viewer.setContentView(root)
        viewer.show()
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.decorView?.let { AppThemeManager.animateDialogOpen(it) }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val d = Dialog(requireContext())
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ctx = requireContext()

        val scroll = ScrollView(ctx).apply {
            background = bg("#0D0B14", "#2E254B", 22f)
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(22), dp(18), dp(22))
        }
        scroll.addView(root)

        val active = ProfileVaultManager.currentUser(ctx)
        currentAvatarPath = active?.avatarPath.orEmpty()

        val avatarView = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(104), dp(104)).apply { bottomMargin = dp(10) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            clipToOutline = true
            setOnClickListener { openPhotoViewer(ctx) }
        }
        avatarViewRef = avatarView
        refreshAvatarView()
        root.addView(avatarView)

        val nameTv = TextView(ctx).apply {
            text = active?.nickname?.ifEmpty { active.username } ?: "Kirish"
            setTextColor(Color.WHITE); textSize = 20f; gravity = Gravity.CENTER
        }
        val idTv = TextView(ctx).apply {
            text = if (active == null) "Local yoki Google akkaunt" else "onlayn • ${active.id}"
            setTextColor(Color.parseColor("#9B92BC")); textSize = 13f; gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(14))
        }
        nameTvRef = nameTv; idTvRef = idTv
        root.addView(nameTv); root.addView(idTv)

        val actionsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }
        fun actionCard(title: String, onClick: () -> Unit) = Button(ctx).apply {
            text = title; setTextColor(Color.WHITE); textSize = 11f
            background = bg("#181428", "#342959", 14f)
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) }
            setOnClickListener { onClick() }
        }
        val editSection = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        editSectionRef = editSection

        actionsRow.addView(actionCard("Rasm belgilash") { pickAvatar.launch("image/*") })
        actionsRow.addView(actionCard("Tahrirlash") {
            editSection.visibility = if (editSection.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        val btnClose = actionCard("Yopish") { d.dismiss() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f)
        }
        actionsRow.addView(btnClose)
        root.addView(actionsRow)

        val infoCard = TextView(ctx).apply {
            text = formatInfoCard(active)
            setTextColor(Color.parseColor("#E6E1F5")); textSize = 13f
            background = bg("#151123", "#2B2247", 14f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        infoCardRef = infoCard
        root.addView(infoCard)

        fun input(hintText: String, initial: String = "", isPass: Boolean = false) = EditText(ctx).apply {
            hint = hintText; setText(initial)
            if (isPass) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952", 12f)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }

        val etUser = input("Username yoki Google email", active?.username.orEmpty())
        val etPass = input("Parol (Local uchun)", isPass = true)
        editSection.addView(etUser); editSection.addView(etPass)

        val authRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val btnLocal = Button(ctx).apply {
            text = "LOCAL KIRISH"; setTextColor(Color.WHITE); background = bg("#5B21B6", "#7C3AED", 12f)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(6) }
            setOnClickListener {
                val u = etUser.text.toString().trim()
                val p = etPass.text.toString()
                if (u.isEmpty() || p.length < 4) {
                    Toast.makeText(ctx, "Username va kamida 4 belgili parol kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val acc = ProfileVaultManager.loginLocalAccount(ctx, u, p)
                    ?: ProfileVaultManager.saveLocalAccount(ctx, u, p)
                currentAvatarPath = acc.avatarPath
                syncUi(acc)
            }
        }
        val btnGoogle = Button(ctx).apply {
            text = "GOOGLE"; setTextColor(Color.WHITE); background = bg("#1C172D", "#4C3B82", 12f)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
            setOnClickListener {
                val u = etUser.text.toString().trim().ifEmpty { "user@gmail.com" }
                val acc = ProfileVaultManager.loginGoogleAccount(ctx, u)
                currentAvatarPath = acc.avatarPath
                syncUi(acc)
            }
        }
        authRow.addView(btnLocal); authRow.addView(btnGoogle)
        editSection.addView(authRow)

        val etNick = input("Nickname (ixtiyoriy)", active?.nickname.orEmpty())
        val etBirth = input("Tug'ilgan sana (ixtiyoriy)", active?.birthDate.orEmpty())
        val etBio = input("Bio (ixtiyoriy)", active?.bio.orEmpty())
        editSection.addView(etNick); editSection.addView(etBirth); editSection.addView(etBio)

        val btnSave = Button(ctx).apply {
            text = "SAQLASH"; setTextColor(Color.WHITE); background = bg("#241B3D", "#6C3BFF", 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
            setOnClickListener {
                val cur = ProfileVaultManager.currentUser(ctx) ?: return@setOnClickListener
                ProfileVaultManager.saveProfileDetails(
                    ctx, cur.id, etNick.text.toString(), currentAvatarPath, etBirth.text.toString(), etBio.text.toString()
                )
                val updated = ProfileVaultManager.currentUser(ctx) ?: return@setOnClickListener
                syncUi(updated)
                editSection.visibility = View.GONE
                Toast.makeText(ctx, "Profil saqlandi", Toast.LENGTH_SHORT).show()
            }
        }
        editSection.addView(btnSave)
        root.addView(editSection)

        val etFriendId = input("Do'st ID (masalan: DA-9F1A2C3B)")
        val btnReq = Button(ctx).apply {
            text = "DO'STLIK SO'ROVI YUBORISH"; setTextColor(Color.WHITE); background = bg("#241B3D", "#6C3BFF", 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply { bottomMargin = dp(6) }
            setOnClickListener {
                val target = etFriendId.text.toString().trim().uppercase()
                if (!target.startsWith("DA-")) {
                    Toast.makeText(ctx, "DA- bilan boshlanuvchi ID kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                addFriend(ctx, target)
                Toast.makeText(ctx, "Do'st qo'shildi: $target", Toast.LENGTH_SHORT).show()
            }
        }
        val btnBlock = Button(ctx).apply {
            text = "ID NI BLOKLASH / OCHISH"; setTextColor(Color.WHITE); background = bg("#3B1219", "#EF4444", 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
            setOnClickListener {
                val target = etFriendId.text.toString().trim().uppercase()
                if (!target.startsWith("DA-")) {
                    Toast.makeText(ctx, "DA- bilan boshlanuvchi ID kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val next = !ProfileVaultManager.isBlocked(ctx, target)
                ProfileVaultManager.setBlocked(ctx, target, next)
                Toast.makeText(ctx, if (next) "$target bloklandi" else "$target ochildi", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(btnReq); root.addView(btnBlock)

        val w = (resources.displayMetrics.widthPixels * 0.95).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.90).toInt()
        d.setContentView(scroll, ViewGroup.LayoutParams(w, h))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, h)
        return d
    }

    private fun syncUi(user: UserProfile) {
        nameTvRef?.text = user.nickname.ifEmpty { user.username }
        idTvRef?.text = "onlayn • ${user.id}"
        infoCardRef?.text = formatInfoCard(user)
        refreshAvatarView()
    }

    private fun formatInfoCard(user: UserProfile?): String {
        if (user == null) return "Akkountga kirmagansiz."
        return buildString {
            append("@${user.username}  —  Username\n")
            if (user.nickname.isNotEmpty()) append("${user.nickname}  —  Nickname\n")
            if (user.bio.isNotEmpty()) append("${user.bio}  —  Bio\n")
            if (user.birthDate.isNotEmpty()) append("${user.birthDate}  —  Tug'ilgan sana\n")
            append("${user.id}  —  ID")
        }.trim()
    }

    private fun addFriend(ctx: Context, friendId: String) {
        val sp = ctx.getSharedPreferences("dark_social_friends", Context.MODE_PRIVATE)
        val set = sp.getStringSet("list", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        set.add("$friendId|Demo Do'st")
        sp.edit().putStringSet("list", set).apply()
    }
}
