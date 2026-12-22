package com.darkarchive.app

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


data class FriendProfile(
    val id: String,
    val username: String,
    val nickname: String,
    val bio: String,
    val birthday: String = "",
    val online: Boolean = true
)

class FriendsChatDialog : DialogFragment() {

    private var selectedFriendId: String = "DA-DEMO01"
    private var recorder: MediaRecorder? = null
    private var voiceFile: File? = null
    private var isRecordingVoice = false
    private var mediaPlayer: MediaPlayer? = null
    private var playingUri: String? = null
    private var playingBtn: Button? = null
    private var playingSeek: SeekBar? = null
    private val uiHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var seekRunnable: Runnable? = null
    private var holdModeCam = false // false = MIC, true = CAM
    private var holdTriggered = false
    private var pendingHoldRunnable: Runnable? = null

    private lateinit var chatListBox: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var etMsg: EditText
    private lateinit var sendBtn: Button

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

    override fun onStart() {
        super.onStart()
        dialog?.window?.decorView?.let { AppThemeManager.animateDialogOpen(it) }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val d = Dialog(requireContext())
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ctx = requireContext()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = AppThemeManager.surfaceDrawable(AppThemeManager.current(ctx).bg, AppThemeManager.current(ctx).stroke, dp(20).toFloat(), 3)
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
        fun refreshHeaderState(id: String, label: String) {
            val status = ProfileVaultManager.friendPresence(ctx, id)
            val statusText = when (status) {
                "ONLINE" -> "Online"
                "OFFLINE" -> "Offline"
                else -> "Bloklangan"
            }
            activeFriendTv.text = "Chat: $label • $statusText"
        }
        friends.forEach { (id, label) ->
            val status = ProfileVaultManager.friendPresence(ctx, id)
            val dotColor = when (status) {
                "ONLINE" -> "#22C55E"
                "OFFLINE" -> "#EAB308"
                else -> "#EF4444"
            }
            val chipRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = bg("#1E1833", "#6C3BFF", 16f)
                setPadding(dp(10), dp(4), dp(12), dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    rightMargin = dp(8)
                }
                setOnClickListener {
                    if (selectedFriendId == id) {
                        showFriendProfileDialog(FriendProfile(id = selectedFriendId, username = selectedFriendId, nickname = selectedFriendId, bio = "", birthday = "", online = false))
                    } else {
                        selectedFriendId = id
                        refreshHeaderState(id, label)
                        markAllSeen(ctx, id)
                        renderChat()
                    }
                }
                setOnLongClickListener {
                    val nowBlocked = !ProfileVaultManager.isBlocked(ctx, id)
                    ProfileVaultManager.setBlocked(ctx, id, nowBlocked)
                    Toast.makeText(
                        ctx,
                        if (nowBlocked) "$label bloklandi" else "$label blokdan chiqarildi",
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshHeaderState(id, label)
                    renderChat()
                    true
                }
            }
            val dot = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(6) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(dotColor))
                }
            }
            val tv = TextView(ctx).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 11f
            }
            chipRow.addView(dot)
            chipRow.addView(tv)
            friendsBar.addView(chipRow)
        }
        refreshHeaderState(selectedFriendId, friends.firstOrNull()?.second ?: selectedFriendId)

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

        sendBtn = Button(ctx).apply {
            text = ""
            val sendIcon = SendIconDrawable(Color.WHITE).apply {
                val sz = dp(48)
                val pad = dp(11)
                setBounds(pad, pad, sz - pad, sz - pad)
            }
            foreground = sendIcon
            background = bg("#6C3BFF", "#936BFF", 999f)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener {
                if (ProfileVaultManager.isBlocked(ctx, selectedFriendId) || ProfileVaultManager.isBlockedByPeer(ctx, selectedFriendId)) {
                    Toast.makeText(ctx, "Bloklangan", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val txt = etMsg.text.toString().trim()
                if (txt.isEmpty()) return@setOnClickListener
                etMsg.setText("")
                addMessage(ctx, "TEXT", txt, "", seen = false)
                renderChat()
            }
        }

        composer.addView(btnFile)
        composer.addView(etMsg)
        composer.addView(sendBtn)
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
        val size = sendBtn.layoutParams?.width?.takeIf { it > 0 } ?: dp(48)
        val icon: Drawable = when {
            hasText -> SendIconDrawable(Color.WHITE)
            holdModeCam -> CameraIconDrawable(Color.WHITE)
            else -> MicIconDrawable(Color.WHITE)
        }
        icon.setBounds(pad, pad, size - pad, size - pad)
        sendBtn.text = ""
        sendBtn.foreground = icon
        sendBtn.background = bg(
            if (hasText) "#6C3BFF" else "#2A85FF",
            if (hasText) "#936BFF" else "#63A8FF",
            999f
        )
    }

    private fun handleComposerTouch(ctx: Context, ev: MotionEvent): Boolean {
        val hasText = etMsg.text.toString().trim().isNotEmpty()
        if (hasText) {
            if (ev.action == MotionEvent.ACTION_UP) {
                if (ProfileVaultManager.isBlocked(ctx, selectedFriendId) || ProfileVaultManager.isBlockedByPeer(ctx, selectedFriendId)) {
                    Toast.makeText(ctx, "Bu foydalanuvchi bilan yozishish bloklangan", Toast.LENGTH_SHORT).show()
                    return true
                }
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
                pendingHoldRunnable?.let { sendBtn.removeCallbacks(it) }
                val r = Runnable {
                    holdTriggered = true
                    true
                }
                pendingHoldRunnable = r
                sendBtn.postDelayed(r, 260)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pendingHoldRunnable?.let { sendBtn.removeCallbacks(it) }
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

    private fun formatStamp(ms: Long): String {
        if (ms <= 0L) return ""
        return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(ms))
    }

    
    private fun blockedPrefs() = requireContext().getSharedPreferences("dark_chat_prefs", android.content.Context.MODE_PRIVATE)
    private fun isBlocked(id: String): Boolean =
        blockedPrefs().getStringSet("blocked_ids", emptySet())?.contains(id) == true
    private fun toggleBlockFriend(id: String) {
        val set = blockedPrefs().getStringSet("blocked_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!set.add(id)) set.remove(id)
        blockedPrefs().edit().putStringSet("blocked_ids", set).apply()
    }

    private fun showFriendProfileDialog(friend: FriendProfile) {
        val ctx = requireContext()
        val theme = AppThemeManager.current(ctx)
        val d = ctx.resources.displayMetrics.density
        val card = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            background = AppThemeManager.surfaceDrawable(theme.card, theme.accentStroke, 20f * d, 3)
            setPadding((20 * d).toInt(), (18 * d).toInt(), (20 * d).toInt(), (18 * d).toInt())
        }
        card.addView(android.widget.TextView(ctx).apply {
            text = friend.nickname
            setTextColor(theme.text)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        val rows = listOf(
            "ID: ${friend.id}",
            "Username: ${friend.username}",
            "Nickname: ${friend.nickname}",
            "Bio: ${friend.bio}",
            "Tug'ilgan sana: ${friend.birthday.ifBlank { "Kiritilmagan" }}",
            "Holat: ${if (friend.online) "ONLINE" else "OFFLINE"}"
        )
        rows.forEach { line ->
            card.addView(android.widget.TextView(ctx).apply {
                text = line
                setTextColor(theme.muted)
                textSize = 13f
                setPadding(0, (5 * d).toInt(), 0, 0)
            })
        }
        val actionsRow = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, (16 * d).toInt(), 0, 0)
        }
        val btnClose = android.widget.TextView(ctx).apply {
            text = "YOPISH"
            setTextColor(theme.text)
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
        }
        val btnBlock = android.widget.TextView(ctx).apply {
            text = if (isBlocked(friend.id)) "BLOKDAN CHIQARISH" else "BLOKLASH"
            setTextColor(theme.accentStroke)
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
        }
        val dlg = AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
            .setView(card)
            .create()
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        btnClose.setOnClickListener { AppThemeManager.animatePressSpring(it) { dlg.dismiss() } }
        btnBlock.setOnClickListener {
            AppThemeManager.animatePressSpring(it) {
                toggleBlockFriend(friend.id)
                dlg.dismiss()
            }
        }
        actionsRow.addView(btnClose)
        actionsRow.addView(btnBlock)
        card.addView(actionsRow)
        dlg.show()
        dlg.window?.decorView?.let { AppThemeManager.animateDialogOpen(it) }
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
            var text = item.optString("text", "")
            val uriStr = item.optString("uri", "")
            val seen = item.optBoolean("seen", false)
            val check = if (seen) "✓✓" else "✓"

            val msgIndex = i
            val bubble = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = AppThemeManager.surfaceDrawable(AppThemeManager.current(ctx).card, AppThemeManager.current(ctx).accent, dp(16).toFloat(), 2)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.END
                    bottomMargin = dp(8)
                }
                setOnLongClickListener {
                    showMessageActionsDialog(ctx, msgIndex, type, text)
                    true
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
            } else if (type == "VOICE" && uriStr.isNotEmpty()) {
                val playerRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT)
                }
                val durationMs = getAudioDurationMs(ctx, uriStr)
                val btnPlay = Button(ctx).apply {
                    text = if (playingUri == uriStr && mediaPlayer?.isPlaying == true) "⏸" else "▶"
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    background = bg("#2A85FF", "#63A8FF", 999f)
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(8) }
                }
                val seek = SeekBar(ctx).apply {
                    max = if (durationMs > 0) durationMs else 1000
                    progress = 0
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val durTv = TextView(ctx).apply {
                    text = formatDuration(durationMs)
                    setTextColor(Color.parseColor("#D8D2F0"))
                    textSize = 11f
                    setPadding(dp(4), 0, 0, 0)
                }
                btnPlay.setOnClickListener {
                    toggleVoicePlayback(ctx, uriStr, btnPlay, seek, durTv, durationMs)
                }
                seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (fromUser && playingUri == uriStr) {
                            mediaPlayer?.seekTo(progress)
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
                playerRow.addView(btnPlay)
                playerRow.addView(seek)
                playerRow.addView(durTv)
                bubble.addView(playerRow)
            }

            val labelText = if (type == "VOICE") "Ovozli xabar" else text
            val editedTag = if (item.optBoolean("edited", false)) " (tahrirlangan)" else ""
            val meta = TextView(ctx).apply {
                this.text = "$labelText$editedTag   $check"
                setTextColor(Color.WHITE)
                textSize = 12f
                setOnLongClickListener {
                    showMessageActionsDialog(ctx, msgIndex, type, text)
                    true
                }
            }
            bubble.addView(meta)
            chatListBox.addView(bubble)
        }
        chatScroll.post { chatScroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun getAudioDurationMs(ctx: Context, uriStr: String): Int {
        return try {
            val mp = MediaPlayer()
            mp.setDataSource(ctx, Uri.parse(uriStr))
            mp.prepare()
            val d = mp.duration
            mp.release()
            d
        } catch (_: Exception) {
            0
        }
    }

    private fun formatDuration(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val sec = totalSec % 60
        return "%d:%02d".format(m, sec)
    }

    private fun stopVoicePlayback() {
        seekRunnable?.let { uiHandler.removeCallbacks(it) }
        seekRunnable = null
        playingBtn?.text = "▶"
        playingBtn = null
        playingSeek?.progress = 0
        playingSeek = null
        playingUri = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        mediaPlayer?.release()
        mediaPlayer = null
    }

    private fun toggleVoicePlayback(
        ctx: Context,
        uriStr: String,
        btnPlay: Button,
        seek: SeekBar,
        durTv: TextView,
        fallbackDurMs: Int
    ) {
        if (playingUri == uriStr && mediaPlayer?.isPlaying == true) {
            mediaPlayer?.pause()
            btnPlay.text = "▶"
            seekRunnable?.let { uiHandler.removeCallbacks(it) }
            return
        }
        if (playingUri == uriStr && mediaPlayer != null) {
            mediaPlayer?.start()
            btnPlay.text = "⏸"
            startSeekLoop(seek, durTv, fallbackDurMs)
            return
        }
        stopVoicePlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(ctx, Uri.parse(uriStr))
                prepare()
                start()
            }
            mediaPlayer = mp
            playingUri = uriStr
            playingBtn = btnPlay
            playingSeek = seek
            btnPlay.text = "⏸"
            val total = if (mp.duration > 0) mp.duration else fallbackDurMs
            seek.max = if (total > 0) total else 1000
            mp.setOnCompletionListener {
                stopVoicePlayback()
                durTv.text = formatDuration(total)
            }
            startSeekLoop(seek, durTv, total)
        } catch (_: Exception) {
            Toast.makeText(ctx, "Ovozli xabarni ijro etib bo'lmadi", Toast.LENGTH_SHORT).show()
            stopVoicePlayback()
        }
    }

    private fun startSeekLoop(seek: SeekBar, durTv: TextView, totalMs: Int) {
        seekRunnable?.let { uiHandler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                val mp = mediaPlayer ?: return
                if (mp.isPlaying) {
                    val pos = mp.currentPosition
                    seek.progress = pos
                    durTv.text = formatDuration((totalMs - pos).coerceAtLeast(0))
                    uiHandler.postDelayed(this, 150)
                }
            }
        }
        seekRunnable = r
        uiHandler.post(r)
    }

    private fun showMessageActionsDialog(ctx: Context, index: Int, type: String, currentText: String) {
        val options = if (type == "TEXT") arrayOf("Tahrirlash", "O'chirish") else arrayOf("O'chirish")
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = bg("#161322", "#3B2F63", 18f)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        box.addView(TextView(ctx).apply {
            text = "Xabar amallari"
            setTextColor(Color.WHITE); textSize = 16f
            setPadding(0, 0, 0, dp(10))
        })
        options.forEachIndexed { idx, label ->
            val btn = Button(ctx).apply {
                text = label
                setTextColor(if (label == "O'chirish") Color.parseColor("#FF6B81") else Color.WHITE)
                textSize = 14f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                background = bg("#1E1833", "#332952", 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply {
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    d.dismiss()
                    if (type == "TEXT" && idx == 0) {
                        showEditMessageDialog(ctx, index, currentText)
                    } else {
                        deleteMessage(ctx, index)
                        renderChat()
                    }
                }
            }
            box.addView(btn)
        }
        val w = (resources.displayMetrics.widthPixels * 0.84).toInt()
        d.setContentView(box, ViewGroup.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        d.show()
    }

    private fun showEditMessageDialog(ctx: Context, index: Int, currentText: String) {
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = bg("#161322", "#3B2F63", 18f)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        box.addView(TextView(ctx).apply {
            text = "Xabarni tahrirlash"
            setTextColor(Color.WHITE); textSize = 16f
            setPadding(0, 0, 0, dp(10))
        })
        val input = EditText(ctx).apply {
            setText(currentText)
            setTextColor(Color.WHITE)
            background = bg("#0D0B14", "#6C3BFF", 12f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        box.addView(input)
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        val btnCancel = Button(ctx).apply {
            text = "BEKOR"; setTextColor(Color.parseColor("#B8B0D8"))
            background = bg("#1E1833", "#332952", 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)).apply { rightMargin = dp(8) }
            setOnClickListener { d.dismiss() }
        }
        val btnSave = Button(ctx).apply {
            text = "SAQLASH"; setTextColor(Color.WHITE)
            background = bg("#6C3BFF", "#936BFF", 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42))
            setOnClickListener {
                val updated = input.text.toString().trim()
                if (updated.isNotEmpty()) {
                    editMessage(ctx, index, updated)
                    renderChat()
                }
                d.dismiss()
            }
        }
        row.addView(btnCancel); row.addView(btnSave)
        box.addView(row)
        val w = (resources.displayMetrics.widthPixels * 0.88).toInt()
        d.setContentView(box, ViewGroup.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT))
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        d.show()
    }

    private fun editMessage(ctx: Context, index: Int, newText: String) {
        val arr = loadMessages(ctx, selectedFriendId)
        val obj = arr.optJSONObject(index) ?: return
        obj.put("text", newText)
        obj.put("edited", true)
        ctx.getSharedPreferences("dark_social_msgs_$selectedFriendId", Context.MODE_PRIVATE)
            .edit().putString("items", arr.toString()).apply()
    }

    private fun deleteMessage(ctx: Context, index: Int) {
        val arr = loadMessages(ctx, selectedFriendId)
        if (index < 0 || index >= arr.length()) return
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            if (i != index) next.put(arr.opt(i))
        }
        ctx.getSharedPreferences("dark_social_msgs_$selectedFriendId", Context.MODE_PRIVATE)
            .edit().putString("items", next.toString()).apply()
    }

    private fun addMessage(ctx: Context, type: String, text: String, uri: String, seen: Boolean) {
        val arr = loadMessages(ctx, selectedFriendId)
        val now = System.currentTimeMillis()
        arr.put(JSONObject().apply {
            put("type", type)
            put("text", text)
            put("uri", uri)
            put("seen", seen)
            put("sentAt", now)
            put("readAt", if (seen) now else 0L)
        })
        ctx.getSharedPreferences("dark_social_msgs_$selectedFriendId", Context.MODE_PRIVATE)
            .edit().putString("items", arr.toString()).apply()
    }

    private fun markAllSeen(ctx: Context, friendId: String) {
        val arr = loadMessages(ctx, friendId)
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.optBoolean("seen", false)) {
                obj.put("seen", true)
                obj.put("readAt", now)
            }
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

    override fun onDismiss(dialog: android.content.DialogInterface) {
        stopVoicePlayback()
        super.onDismiss(dialog)
    }
}
