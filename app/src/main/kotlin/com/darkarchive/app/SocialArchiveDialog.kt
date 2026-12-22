package com.darkarchive.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.view.Window
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import java.io.File

class SocialArchiveDialog : DialogFragment() {

    private var recorder: MediaRecorder? = null
    private var voiceFile: File? = null
    private var pickedUri: Uri? = null
    private var pickedType: String = "FILE"

    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedType = "FILE"
            Toast.makeText(requireContext(), "Fayl tanlandi", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedType = "VIDEO"
            Toast.makeText(requireContext(), "Video tanlandi", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val d = Dialog(requireContext())
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ctx = requireContext()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D0B14"))
            setPadding(28, 28, 28, 28)
        }

        val active = ProfileVaultManager.currentUser(ctx)
        val profileTv = TextView(ctx).apply {
            text = if (active == null) "Kirish — Local yoki Google akkaunt"
            else "Profil: ${active.username} (${active.provider}) | ID: ${active.id}"
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        root.addView(profileTv)

        val etUser = EditText(ctx).apply { hint = "Username yoki Google email"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        val etPass = EditText(ctx).apply { hint = "Parol (Local uchun)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        root.addView(etUser)
        root.addView(etPass)

        val authRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val btnLocal = Button(ctx).apply {
            text = "Local Kirish/Ochish"
            setOnClickListener {
                val u = etUser.text.toString().trim()
                val p = etPass.text.toString()
                if (u.isEmpty() || p.length < 4) {
                    Toast.makeText(ctx, "Username va kamida 4 belgili parol kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val acc = ProfileVaultManager.loginLocalAccount(ctx, u, p)
                    ?: ProfileVaultManager.saveLocalAccount(ctx, u, p)
                profileTv.text = "Profil: ${acc.username} (LOCAL) | ID: ${acc.id}"
            }
        }
        val btnGoogle = Button(ctx).apply {
            text = "Google"
            setOnClickListener {
                val u = etUser.text.toString().trim().ifEmpty { "google_user@gmail.com" }
                val acc = ProfileVaultManager.loginGoogleAccount(ctx, u)
                profileTv.text = "Profil: ${acc.username} (GOOGLE) | ID: ${acc.id}"
            }
        }
        authRow.addView(btnLocal)
        authRow.addView(btnGoogle)
        root.addView(authRow)

        val etFriendId = EditText(ctx).apply { hint = "Do'st ID (masalan: DA-9F1A2C3B)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        val btnRequest = Button(ctx).apply {
            text = "Do'stlik so'rovi yuborish"
            setOnClickListener {
                val targetId = etFriendId.text.toString().trim().uppercase()
                if (!targetId.startsWith("DA-")) {
                    Toast.makeText(ctx, "To'g'ri ID kiriting", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                saveFriendRequest(ctx, targetId)
                Toast.makeText(ctx, "So'rov yuborildi: $targetId", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(etFriendId)
        root.addView(btnRequest)

        val chatLog = TextView(ctx).apply {
            text = loadChatLog(ctx)
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(12, 12, 12, 12)
        }
        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(chatLog)
        }
        root.addView(scroll)

        val etMsg = EditText(ctx).apply { hint = "Xabar yozing..."; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        root.addView(etMsg)

        val mediaRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val btnFile = Button(ctx).apply { text = "Fayl"; setOnClickListener { pickFileLauncher.launch("*/*") } }
        val btnVideo = Button(ctx).apply { text = "Video"; setOnClickListener { pickVideoLauncher.launch("video/*") } }
        val btnVoice = Button(ctx).apply {
            text = "Ovoz"
            setOnClickListener { toggleVoiceRecord(ctx, chatLog) }
        }
        val btnSend = Button(ctx).apply {
            text = "Yuborish"
            setOnClickListener {
                val me = ProfileVaultManager.currentUser(ctx)?.id ?: "GUEST"
                val to = etFriendId.text.toString().trim().uppercase().ifEmpty { "ALL" }
                val txt = etMsg.text.toString().trim()
                val extra = pickedUri?.toString() ?: voiceFile?.absolutePath ?: ""
                val kind = when {
                    voiceFile != null -> "VOICE"
                    pickedUri != null -> pickedType
                    else -> "TEXT"
                }
                if (txt.isEmpty() && extra.isEmpty()) return@setOnClickListener
                appendChat(ctx, "[$kind] $me -> $to: ${txt.ifEmpty { extra }}")
                chatLog.text = loadChatLog(ctx)
                etMsg.setText("")
                pickedUri = null
                voiceFile = null
            }
        }
        mediaRow.addView(btnFile)
        mediaRow.addView(btnVideo)
        mediaRow.addView(btnVoice)
        mediaRow.addView(btnSend)
        root.addView(mediaRow)

        val w = (resources.displayMetrics.widthPixels * 0.96).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.90).toInt()
        d.setContentView(root, ViewGroup.LayoutParams(w, h))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, h)
        return d
    }

    private fun toggleVoiceRecord(ctx: Context, logView: TextView) {
        if (recorder == null) {
            val outFile = File(ctx.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            recorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            voiceFile = outFile
            Toast.makeText(ctx, "Ovoz yozilyapti... yana bosing", Toast.LENGTH_SHORT).show()
        } else {
            try { recorder?.stop() } catch (_: Exception) {}
            recorder?.release()
            recorder = null
            appendChat(ctx, "[VOICE] Tayyor: ${voiceFile?.name}")
            logView.text = loadChatLog(ctx)
        }
    }

    private fun saveFriendRequest(ctx: Context, targetId: String) {
        val sp = ctx.getSharedPreferences("dark_social_reqs", Context.MODE_PRIVATE)
        val set = sp.getStringSet("out_reqs", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        set.add(targetId)
        sp.edit().putStringSet("out_reqs", set).apply()
    }

    private fun appendChat(ctx: Context, line: String) {
        val sp = ctx.getSharedPreferences("dark_social_chat", Context.MODE_PRIVATE)
        val prev = sp.getString("log", "").orEmpty()
        sp.edit().putString("log", "$prev\n$line").apply()
    }

    private fun loadChatLog(ctx: Context): String =
        ctx.getSharedPreferences("dark_social_chat", Context.MODE_PRIVATE).getString("log", "Chat bo'sh").orEmpty()
}
