package com.darkarchive.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class FriendsChatDialog : DialogFragment() {

    private var selectedFriendId: String = "DA-DEMO01"
    private var recorder: MediaRecorder? = null
    private var voiceFile: File? = null
    private var isRecordingVoice = false
    private var holdModeCam = false // false = MIC, true = CAM
    private var holdTriggered = false
    private var pendingHoldRunnable: Runnable? = null

    private lateinit var chatListBox: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var etMsg: EditText
    private lateinit var actionHoldBtn: Button

    private val requestMicPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceHold(requireContext())
        else Toast.makeText(requireContext(), "Mikrofon ruxsati berilmadi", Toast.LENGTH_SHORT).show()
    }

    private val requestCamPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCircleVideo(requireContext())
        else Toast.makeText(requireContext(), "Kamera ruxsati berilmadi", Toast.LENGTH_SHORT).show()
    }

    private val recordVideoResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val uri = res.data?.data
        if (uri != null) {
            addMessage(requireContext(), "VIDEO_CIRCLE", "Dumaloq video xabar", uri.toString(), seen = false)
            renderChat()
        }
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment ?: "fayl"
            addMessage(requireContext(), "FILE", name, uri.toString(), seen = false)
            renderChat()
        }
    }

    private val captureVideo = registerForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        if (ok) {
            val uri = pendingVideoUri
            if (uri != null) {
                addMessage(requireContext(), "VIDEO_CIRCLE", "Dumaloq video xabar", uri.toString(), seen = false)
                renderChat()
            }
        }
    }

    private var pendingVideoUri: Uri? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun bg(fill: String, stroke: String, r: Float = 16f): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            cornerRadius = r * resources.displayMetrics.density
            setStroke(2, Color.parseColor(stroke))
        }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val d = Dialog(requireContext())
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ctx = requireContext()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = bg("#0D0B14", "#2E254B", 20f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        val activeFriendTv = TextView(ctx).apply {
            text = "Chat: Demo Do'st (DA-DEMO01)"
            setTextColor(Color.WHITE); textSize = 15f
        }
        root.addView(activeFriendTv)

        val friendsBar = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val friendsScroll = HorizontalScrollView(ctx).apply {
            addView(friendsBar)
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(friendsScroll)

        chatListBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        chatScroll = ScrollView(ctx).apply {
            background = bg("#13101D", "#261F3D", 14f)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                bottomMargin = dp(10)
            }
            addView(chatListBox)
        }
        root.addView(chatScroll)

        val friends = loadFriends(ctx)
        if (friends.isNotEmpty()) selectedFriendId = friends.first().first
        friends.forEach { (id, label) ->
            val chip = Button(ctx).apply {
                text = label
                setTextColor(Color.WHITE); textSize = 11f
                background = bg("#1E1833", "#6C3BFF", 16f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    rightMargin = dp(8)
                }
                setOnClickListener {
                    selectedFriendId = id
                    activeFriendTv.text = "Chat: $label ($id)"
                    markAllSeen(ctx, id)
                    renderChat()
                }
            }
            friendsBar.addView(chip)
        }

        val composer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnFile = Button(ctx).apply {
            text = ""
            foreground = ClipIconDrawable(Color.WHITE).apply { setBounds(24, 24, 112, 112) }
            background = bg("#1E1833", "#4C3B82", 14f)
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(48)).apply { rightMargin = dp(6) }
            setOnClickListener { pickFile.launch("*/*") }
        }

        etMsg = EditText(ctx).apply {
            hint = "Xabar yozing..."
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#8A82A6"))
            background = bg("#161322", "#332952", 14f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    refreshHoldButtonLabel()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }

        actionHoldBtn = Button(ctx).apply {
            text = ""
            background = bg("#2A85FF", "#5AA2FF", 999f)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnTouchListener { _, ev -> handleComposerTouch(ctx, ev) }
        }

        composer.addView(btnFile)
        composer.addView(etMsg)
        composer.addView(actionHoldBtn)
        root.addView(composer)

        markAllSeen(ctx, selectedFriendId)
        renderChat()

        val w = (resources.displayMetrics.widthPixels * 0.96).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.90).toInt()
        d.setContentView(root, ViewGroup.LayoutParams(w, h))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, h)
        return d
    }

    private fun refreshHoldButtonLabel() {
        val hasText = etMsg.text.toString().trim().isNotEmpty()
        val pad = dp(11)
        val size = actionHoldBtn.layoutParams?.width?.takeIf { it > 0 } ?: dp(48)
        val icon: Drawable = when {
            hasText -> SendIconDrawable(Color.WHITE)
            holdModeCam -> CameraIconDrawable(Color.WHITE)
            else -> MicIconDrawable(Color.WHITE)
        }
        icon.setBounds(pad, pad, size - pad, size - pad)
        actionHoldBtn.text = ""
        actionHoldBtn.foreground = icon
        actionHoldBtn.background = bg(
            if (hasText) "#6C3BFF" else "#2A85FF",
            if (hasText) "#936BFF" else "#63A8FF",
            999f
        )
    }

    private fun handleComposerTouch(ctx: Context, ev: MotionEvent): Boolean {
        val hasText = etMsg.text.toString().trim().isNotEmpty()
        if (hasText) {
            if (ev.action == MotionEvent.ACTION_UP) {
                val txt = etMsg.text.toString().trim()
                etMsg.setText("")
                addMessage(ctx, "TEXT", txt, "", seen = false)
                renderChat()
            }
            return true
        }

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                holdTriggered = false
                pendingHoldRunnable?.let { actionHoldBtn.removeCallbacks(it) }
                val r = Runnable {
                    holdTriggered = true
                    if (!holdModeCam) startVoiceHold(ctx) else launchCircleVideo(ctx)
                }
                pendingHoldRunnable = r
                actionHoldBtn.postDelayed(r, 260)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pendingHoldRunnable?.let { actionHoldBtn.removeCallbacks(it) }
                pendingHoldRunnable = null
                if (isRecordingVoice) {
                    stopVoiceHold(ctx)
                } else if (!holdTriggered && ev.action == MotionEvent.ACTION_UP) {
                    holdModeCam = !holdModeCam
                    refreshHoldButtonLabel()
                    Toast.makeText(
                        ctx,
                        if (holdModeCam) "Kamera rejimi (bosib turing)" else "Mikrofon rejimi (bosib turing)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                holdTriggered = false
                return true
            }
        }
        return false
    }

    private fun launchCircleVideo(ctx: Context) {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestCamPerm.launch(android.Manifest.permission.CAMERA)
            return
        }
        try {
            val intent = android.content.Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0)
                putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
            }
            recordVideoResult.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(ctx, "Kamera ilovasi topilmadi yoki bloklangan", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createRecorder(ctx: Context): MediaRecorder {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            MediaRecorder(ctx)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun startVoiceHold(ctx: Context) {
        if (isRecordingVoice) return
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestMicPerm.launch(android.Manifest.permission.RECORD_AUDIO)
            return
        }
        val dir = ProfileVaultManager.persistentVaultDir(ProfileVaultManager.currentUser(ctx)?.id ?: "GUEST")
        val f = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        recorder = createRecorder(ctx).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(f.absolutePath)
            prepare()
            start()
        }
        voiceFile = f
        isRecordingVoice = true
        Toast.makeText(ctx, "Ovoz yozilyapti...", Toast.LENGTH_SHORT).show()
    }

    private fun stopVoiceHold(ctx: Context) {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        isRecordingVoice = false
        val f = voiceFile
        voiceFile = null
        if (f != null && f.exists()) {
            addMessage(ctx, "VOICE", "Ovozli xabar (${f.name})", Uri.fromFile(f).toString(), seen = false)
            renderChat()
        }
    }

    private fun renderChat() {
        val ctx = requireContext()
        chatListBox.removeAllViews()
        val arr = loadMessages(ctx, selectedFriendId)
        if (arr.length() == 0) {
            chatListBox.addView(TextView(ctx).apply {
                text = "Xabarlar yo'q"; setTextColor(Color.parseColor("#8A82A6"))
            })
            return
        }

        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val type = item.optString("type", "TEXT")
            val text = item.optString("text", "")
            val uriStr = item.optString("uri", "")
            val seen = item.optBoolean("seen", false)
            val check = if (seen) "✓✓" else "✓"

            val bubble = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = bg("#241B3D", "#6C3BFF", 16f)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.END
                    bottomMargin = dp(8)
                }
            }

            if (type == "VIDEO_CIRCLE" && uriStr.isNotEmpty()) {
                val size = dp(170)
                val video = VideoView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        bottomMargin = dp(6)
                    }
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setOval(0, 0, view.width, view.height)
                        }
                    }
                    clipToOutline = true
                    setVideoURI(Uri.parse(uriStr))
                    setOnPreparedListener { mp -> mp.isLooping = true; start() }
                }
                bubble.addView(video)
            }

            val meta = TextView(ctx).apply {
                this.text = "$text   $check"
                setTextColor(Color.WHITE)
                textSize = 13f
            }
            bubble.addView(meta)
            chatListBox.addView(bubble)
        }
        chatScroll.post { chatScroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun addMessage(ctx: Context, type: String, text: String, uri: String, seen: Boolean) {
        val arr = loadMessages(ctx, selectedFriendId)
        arr.put(JSONObject().apply {
            put("type", type)
            put("text", text)
            put("uri", uri)
            put("seen", seen)
        })
        ctx.getSharedPreferences("dark_social_msgs_$selectedFriendId", Context.MODE_PRIVATE)
            .edit().putString("items", arr.toString()).apply()
    }

    private fun markAllSeen(ctx: Context, friendId: String) {
        val arr = loadMessages(ctx, friendId)
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.put("seen", true)
        }
        ctx.getSharedPreferences("dark_social_msgs_$friendId", Context.MODE_PRIVATE)
            .edit().putString("items", arr.toString()).apply()
    }

    private fun loadMessages(ctx: Context, friendId: String): JSONArray {
        val raw = ctx.getSharedPreferences("dark_social_msgs_$friendId", Context.MODE_PRIVATE)
            .getString("items", "[]").orEmpty()
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    private fun loadFriends(ctx: Context): List<Pair<String, String>> {
        val set = ctx.getSharedPreferences("dark_social_friends", Context.MODE_PRIVATE)
            .getStringSet("list", emptySet()).orEmpty()
        val parsed = set.mapNotNull {
            val p = it.split("|")
            if (p.size >= 2) p[0] to p[1] else null
        }
        // Demo Do'st sinov uchun vaqtincha saqlanadi
        return parsed.ifEmpty { listOf("DA-DEMO01" to "Demo Do'st") }
    }
}
