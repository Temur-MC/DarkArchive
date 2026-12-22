package com.darkarchive.app

import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class DarkAiAssistantDialog(
    private val apiKeyProvider: () -> String,
    private val archiveContextProvider: () -> String,
    private val onOpenFileByQuery: (String) -> Unit
) : DialogFragment(), TextToSpeech.OnInitListener {

    private data class ChatMsg(val role: String, val text: String)

    private val messages = mutableListOf<ChatMsg>()
    private val io = Executors.newSingleThreadExecutor()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voiceReplyEnabled = true
    private var attachedFrameBase64: String? = null

    private lateinit var chatContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var inputEdit: EditText
    private lateinit var previewBadge: TextView

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotEmpty()) {
            inputEdit.setText(spoken)
            sendMessage(spoken)
        }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            attachedFrameBase64 = bitmapToBase64Jpeg(bitmap)
            previewBadge.text = "Kadr biriktirildi (kamera)"
            previewBadge.visibility = android.view.View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(requireContext(), this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("uz", "UZ"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.ENGLISH
            }
            ttsReady = true
        }
    }

    // Lang: AppLanguageManager.aiSystemPrompt(requireContext())
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = Dialog(requireContext())
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0A10"))
            setPadding(28, 28, 28, 28)
        }

        val header = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val titleTv = TextView(requireContext()).apply {
            text = "DARK AI • LIVE"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val ttsToggle = Button(requireContext()).apply {
            text = "OVOZ: ON"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#241B3D"))
            setOnClickListener {
                voiceReplyEnabled = !voiceReplyEnabled
                text = if (voiceReplyEnabled) "OVOZ: ON" else "OVOZ: OFF"
                if (!voiceReplyEnabled) tts?.stop()
            }
        }
        val closeBtn = Button(requireContext()).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { dismiss() }
        }
        header.addView(titleTv)
        header.addView(ttsToggle)
        header.addView(closeBtn)
        root.addView(header)

        previewBadge = TextView(requireContext()).apply {
            setTextColor(Color.parseColor("#C4B5FD"))
            setBackgroundColor(Color.parseColor("#1D1633"))
            setPadding(16, 8, 16, 8)
            visibility = android.view.View.GONE
            setOnClickListener {
                attachedFrameBase64 = null
                visibility = android.view.View.GONE
            }
        }
        root.addView(previewBadge)

        scrollView = ScrollView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        chatContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(chatContainer)
        root.addView(scrollView)

        inputEdit = EditText(requireContext()).apply {
            hint = "Xohlagan savol yozing yoki fayl so‘rang..."
            setHintTextColor(Color.parseColor("#8E86A8"))
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(AppThemeManager.current(context).card); cornerRadius = 40f; setStroke(2, Color.parseColor("#332952")) }
            setPadding(20, 18, 20, 18)
        }
        root.addView(inputEdit)

        val actions = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 14, 0, 0)
        }
        val micBtn = Button(requireContext()).apply {
            text = "Mikrofon"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E1930"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { startVoiceInput() }
        }
        val camBtn = Button(requireContext()).apply {
            text = "Video/Kadr"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E1930"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { cameraLauncher.launch(null) }
        }
        val sendBtn = Button(requireContext()).apply {
            text = "Yuborish"
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(AppThemeManager.current(context).accent); cornerRadius = 999f }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val txt = inputEdit.text.toString().trim()
                if (txt.isNotEmpty() || attachedFrameBase64 != null) {
                    inputEdit.setText("")
                    sendMessage(txt.ifEmpty { "Kameradagi narsani tushuntir." })
                }
            }
        }
        actions.addView(micBtn)
        actions.addView(camBtn)
        actions.addView(sendBtn)
        root.addView(actions)

        addBubble(
            "ai",
            "Salom! Men Dark Archive AI’man. Fayllaringiz haqida so‘rashingiz, oddiy suhbatlashishingiz, mikrofon yoki kamera kadri yuborishingiz mumkin."
        )

        dialog.setContentView(
            root,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.88).toInt()
            )
        )
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.parseColor("#0B0A10")))
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.heightPixels * 0.88).toInt()
        )
        return dialog
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Gapiring...")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "Ovozli aniqlash mavjud emas", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendMessage(userText: String) {
        addBubble("user", userText)
        messages.add(ChatMsg("user", userText))

        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            addBubble("ai", "Avval AI KEY kiriting.")
            return
        }

        val frameB64 = attachedFrameBase64
        attachedFrameBase64 = null
        previewBadge.visibility = android.view.View.GONE

        val loadingBubble = addBubble("ai", "O‘ylayapman...")
        val archiveCtx = archiveContextProvider()

        io.execute {
            val reply = try {
                callGemini(apiKey, archiveCtx, userText, frameB64)
            } catch (e: Exception) {
                "Xato: ${e.message ?: "ulanish muammosi"}"
            }
            activity?.runOnUiThread {
                loadingBubble.text = reply
                messages.add(ChatMsg("ai", reply))
                if (voiceReplyEnabled && ttsReady) {
                    tts?.speak(reply.take(400), TextToSpeech.QUEUE_FLUSH, null, "ai_reply")
                }
                if (reply.contains("[OPEN_FILE:", ignoreCase = true)) {
                    val q = reply.substringAfter("[OPEN_FILE:").substringBefore("]").trim()
                    if (q.isNotEmpty()) onOpenFileByQuery(q)
                }
            }
        }
    }

    private fun callGemini(apiKey: String, context: String, prompt: String, frameBase64: String?): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true
        }

        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(
                JSONObject().put(
                    "text",
                    "Sen Dark Archive ichidagi aqlli yordamchisan. O‘zbek tilida tabiiy, qisqa va foydali javob ber. " +
                        "Foydalanuvchi fayl ochishni so‘rasa, oxirida [OPEN_FILE: kalit_soz] qo‘sh. " +
                        "Arxiv konteksti:\n$context"
                )
            )
        )

        val contents = JSONArray()
        messages.takeLast(8).forEach { m ->
            contents.put(
                JSONObject()
                    .put("role", if (m.role == "user") "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
            )
        }

        val currentParts = JSONArray().put(JSONObject().put("text", prompt))
        if (frameBase64 != null) {
            currentParts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", frameBase64)
                )
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", currentParts))

        val body = JSONObject()
            .put("system_instruction", systemInstruction)
            .put("contents", contents)

        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
            .bufferedReader().use { it.readText() }
        conn.disconnect()

        if (code !in 200..299) return "API xatosi ($code): ${raw.take(200)}"

        val json = JSONObject(raw)
        val candidates = json.optJSONArray("candidates") ?: return "Javob bo‘sh."
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return "Javob topilmadi."
        return parts.optJSONObject(0)?.optString("text", "").orEmpty().ifEmpty { "Javob bo‘sh." }
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun addBubble(role: String, text: String): TextView {
        val isUser = role == "user"
        val tv = TextView(requireContext()).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(20, 14, 20, 14)
            setBackgroundColor(Color.parseColor(if (isUser) "#5B21B6" else "#161322"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (isUser) Gravity.END else Gravity.START
                bottomMargin = 12
            }
        }
        chatContainer.addView(tv)
        scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
        return tv
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
