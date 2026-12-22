package com.darkarchive.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.view.Window
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import java.io.File

class FriendsChatDialog : DialogFragment() {

    private var selectedFriendId: String = "DA-DEMO01"
    private var recorder: MediaRecorder? = null
    private var voiceFile: File? = null
    private var pickedUri: Uri? = null
    private var pickedKind: String = "FILE"

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { pickedUri = uri; pickedKind = "FILE"; toast("Fayl biriktirildi") }
    }
    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { pickedUri = uri; pickedKind = "VIDEO"; toast("Video biriktirildi") }
    }

    private fun toast(msg: String) = Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()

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
            setPadding(24, 24, 24, 24)
        }

        val activeFriendTv = TextView(ctx).apply {
            text = "Do'stlar — Chat tanlang"
            setTextColor(Color.WHITE); textSize = 16f; setPadding(0, 0, 0, 12)
        }
        root.addView(activeFriendTv)

        val friendsBar = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val friendsScroll = HorizontalScrollView(ctx).apply { addView(friendsBar) }
        root.addView(friendsScroll)

        val chatLog = TextView(ctx).apply {
            setTextColor(Color.parseColor("#E6E1F5")); textSize = 13f; setPadding(14, 14, 14, 14)
        }
        val msgScroll = ScrollView(ctx).apply {
            background = bg("#13101D", "#261F3D")
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = 12; bottomMargin = 12
            }
            addView(chatLog)
        }
        root.addView(msgScroll)

        val friends = loadFriends(ctx)
        if (friends.isNotEmpty()) selectedFriendId = friends.first().first
        friends.forEach { (id, label) ->
            val chip = Button(ctx).apply {
                text = label
                setTextColor(Color.WHITE); textSize = 12f
                background = bg("#1E1833", "#6C3BFF", 18f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 92).apply { rightMargin = 10 }
                setOnClickListener {
                    selectedFriendId = id
                    activeFriendTv.text = "Chat: $label ($id)"
                    chatLog.text = loadChat(ctx, id)
                }
            }
            friendsBar.addView(chip)
        }
        activeFriendTv.text = "Chat: $selectedFriendId"
        chatLog.text = loadChat(ctx, selectedFriendId)

        val etMsg = EditText(ctx).apply {
            hint = "Xabar yozing..."
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952"); setPadding(18, 16, 18, 16)
        }
        root.addView(etMsg)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 10 }
        }
        fun miniBtn(label: String, weight: Float = 1f, onClick: () -> Unit) = Button(ctx).apply {
            text = label; setTextColor(Color.WHITE); textSize = 11f; maxLines = 1
            background = bg("#1E1833", "#4C3B82")
            layoutParams = LinearLayout.LayoutParams(0, 104, weight).apply { rightMargin = 6 }
            setOnClickListener { onClick() }
        }

        row.addView(miniBtn("FAYL") { pickFile.launch("*/*") })
        row.addView(miniBtn("VIDEO") { pickVideo.launch("video/*") })
        row.addView(miniBtn("OVOZ") { toggleVoice(ctx, chatLog) })
        row.addView(Button(ctx).apply {
            text = "YUBOR"
            setTextColor(Color.WHITE); textSize = 11f; maxLines = 1
            background = bg("#6C3BFF", "#936BFF")
            layoutParams = LinearLayout.LayoutParams(0, 104, 1.15f)
            setOnClickListener {
                val me = ProfileVaultManager.currentUser(ctx)?.id ?: "GUEST"
                val txt = etMsg.text.toString().trim()
                val media = voiceFile?.name ?: pickedUri?.lastPathSegment ?: ""
                val kind = when { voiceFile != null -> "VOICE"; pickedUri != null -> pickedKind; else -> "TEXT" }
                if (txt.isEmpty() && media.isEmpty()) return@setOnClickListener
                appendChat(ctx, selectedFriendId, "[$kind] $me: ${txt.ifEmpty { media }}")
                chatLog.text = loadChat(ctx, selectedFriendId)
                etMsg.setText(""); voiceFile = null; pickedUri = null
            }
        })
        root.addView(row)

        val w = (resources.displayMetrics.widthPixels * 0.96).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.88).toInt()
        d.setContentView(root, ViewGroup.LayoutParams(w, h))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, h)
        return d
    }

    private fun toggleVoice(ctx: Context, log: TextView) {
        if (recorder == null) {
            val f = File(ctx.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            recorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(f.absolutePath); prepare(); start()
            }
            voiceFile = f; toast("Ovoz yozilyapti...")
        } else {
            try { recorder?.stop() } catch (_: Exception) {}
            recorder?.release(); recorder = null
            appendChat(ctx, selectedFriendId, "[VOICE] Tayyor: ${voiceFile?.name}")
            log.text = loadChat(ctx, selectedFriendId)
        }
    }

    private fun loadFriends(ctx: Context): List<Pair<String, String>> {
        val set = ctx.getSharedPreferences("dark_social_friends", Context.MODE_PRIVATE).getStringSet("list", emptySet()).orEmpty()
        val parsed = set.mapNotNull {
            val p = it.split("|")
            if (p.size >= 2) p[0] to p[1] else null
        }
        return parsed.ifEmpty { listOf("DA-DEMO01" to "Demo Do'st") }
    }

    private fun appendChat(ctx: Context, friendId: String, line: String) {
        val sp = ctx.getSharedPreferences("dark_social_dm_$friendId", Context.MODE_PRIVATE)
        val prev = sp.getString("log", "").orEmpty()
        sp.edit().putString("log", "$prev\n$line").apply()
    }

    private fun loadChat(ctx: Context, friendId: String): String =
        ctx.getSharedPreferences("dark_social_dm_$friendId", Context.MODE_PRIVATE).getString("log", "Xabarlar yo'q").orEmpty()
}
