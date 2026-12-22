package com.darkarchive.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var archiveDir: File
    private lateinit var thumbsDir: File
    private lateinit var adapter: FileAdapter

    private val allFiles = mutableListOf<File>()
    private val playlists = mutableSetOf("Barchasi")
    private var fileToPlaylist = mutableMapOf<String, String>()
    private var selectedPlaylist = "Barchasi"

    private var pendingFileUri: Uri? = null
    private var pendingCoverUri: Uri? = null
    private var pendingCustomName: String = ""
    private var pendingPlaylistName: String = "Barchasi"
    private var dialogCoverPreview: ImageView? = null
    private var dialogNameInput: EditText? = null

    private lateinit var tvFileCount: TextView
    private lateinit var tvTotalSize: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var tvActivePlaylist: TextView
    private lateinit var etSearch: EditText
    private lateinit var playlistChips: LinearLayout

    private val pickFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            pendingFileUri = it
            val defaultName = queryFileName(it) ?: "file_${System.currentTimeMillis()}"
            dialogNameInput?.setText(defaultName)
        }
    }

    private val pickCoverLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            pendingCoverUri = it
            dialogCoverPreview?.setImageURI(it)
        }
    }

    
    private fun applyThemeAndLang() {
        val theme = AppThemeManager.current(this)
        window.decorView.setBackgroundColor(theme.bg)
        findViewById<android.view.View>(android.R.id.content)?.setBackgroundColor(theme.bg)
        val lang = AppLanguageManager.getLanguage(this)
        findViewById<android.widget.Button>(R.id.btnAskAi)?.text = when (lang) {
            "en" -> "GOOGLE AI"
            "ru" -> "GOOGLE AI"
            else -> "GOOGLE AI"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyThemeAndLang()
        setContentView(R.layout.activity_main)

        val settingsDock = android.widget.LinearLayout(this).apply {
            id = android.view.View.generateViewId()
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            val t = AppThemeManager.current(this@MainActivity)
            background = AppThemeManager.surfaceDrawable(t.card, t.accentStroke, 36f, 2)
            setPadding(24, 16, 24, 16)
            addView(android.widget.TextView(this@MainActivity).apply {
                text = "⚙"
                setTextColor(t.text)
                textSize = 20f
                gravity = android.view.Gravity.CENTER
            })
            addView(android.widget.TextView(this@MainActivity).apply {
                text = when (AppLanguageManager.getLanguage(this@MainActivity)) {
                    "en" -> "Settings"; "ru" -> "Настройки"; else -> "Sozlamalar"
                }
                setTextColor(t.text)
                textSize = 10f
                gravity = android.view.Gravity.CENTER
            })
            setOnClickListener {
                AppThemeManager.animatePressSpring(this) {
                    LanguageSettingsDialog().show(supportFragmentManager, "LanguageSettingsDialog")
                }
            }
        }
        val lpDock = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
            setMargins(36, 0, 0, 44)
        }
        addContentView(settingsDock, lpDock)
        settingsDock.bringToFront()

        archiveDir = File(filesDir, "archive").apply { mkdirs() }
        thumbsDir = File(filesDir, "thumbs").apply { mkdirs() }
        loadMeta()

        tvFileCount = findViewById(R.id.tvFileCount)
        tvTotalSize = findViewById(R.id.tvTotalSize)
        tvEmpty = findViewById(R.id.tvEmpty)
        tvActivePlaylist = findViewById(R.id.tvActivePlaylist)
        etSearch = findViewById(R.id.etSearch)
        playlistChips = findViewById(R.id.playlistChips)

        val rvFiles = findViewById<RecyclerView>(R.id.rvFiles)
        rvFiles.layoutManager = LinearLayoutManager(this)

        adapter = FileAdapter(emptyList()) { item ->
            try {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    setDataAndType(android.net.Uri.parse(item.uriString), "*/*")
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(intent)
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, item.title, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        rvFiles.adapter = adapter

        findViewById<Button>(R.id.btnAddFile).setOnClickListener { showImportDialog() }
        findViewById<Button>(R.id.btnNewPlaylist).setOnClickListener { showNewPlaylistDialog() }
        
        val logoIds = listOf("ivLogo", "imgLogo", "ivArchiveIcon", "archiveIcon", "btnProfile", "ivProfile")
        var hooked = false
        for (name in logoIds) {
            val resId = resources.getIdentifier(name, "id", packageName)
            if (resId != 0) {
                findViewById<android.view.View>(resId)?.setOnClickListener { openProfileDialog() }
                hooked = true
                break
            }
        }
        if (!hooked) {
            val rootView = findViewById<android.view.ViewGroup>(android.R.id.content)
            rootView?.post {
                fun findFirstImage(v: android.view.View): android.widget.ImageView? {
                    if (v is android.widget.ImageView) return v
                    if (v is android.view.ViewGroup) {
                        for (i in 0 until v.childCount) {
                            val r = findFirstImage(v.getChildAt(i))
                            if (r != null) return r
                        }
                    }
                    return null
                }
                findFirstImage(rootView)?.setOnClickListener { openProfileDialog() }
            }
        }

        
        val fabChat = android.widget.Button(this).apply {
            text = "CHAT"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 12f
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppThemeManager.current(this@MainActivity).accent)
                cornerRadius = 56f
                setStroke(3, android.graphics.Color.parseColor("#A78BFA"))
            }
            setOnClickListener {
                FriendsChatDialog().show(supportFragmentManager, "FriendsChatDialog")
            }
        }
        val lp = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            132
        ).apply {
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.END
            setMargins(0, 0, 42, 56)
        }
        addContentView(fabChat, lp)

        findViewById<Button>(R.id.btnAskAi).setOnClickListener { showGoogleAiDialog() }
        findViewById<Button>(R.id.btnAiKey).setOnClickListener { showApiKeyDialog() }

        findViewById<Button>(R.id.btnClearAll).setOnClickListener {
            if (allFiles.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                .setTitle("Barchasini tozalash")
                .setMessage("Ombor ichidagi barcha fayllar o‘chirilsinmi?")
                .setPositiveButton("Ha") { _, _ ->
                    allFiles.forEach { it.delete() }
                    thumbsDir.listFiles()?.forEach { it.delete() }
                    fileToPlaylist.clear()
                    saveMeta()
                    refreshFiles()
                }
                .setNegativeButton("Bekor", null)
                .show()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        renderPlaylistChips()
        refreshFiles()
    }

    private fun showImportDialog() {
        pendingFileUri = null
        pendingCoverUri = null
        pendingPlaylistName = if (selectedPlaylist == "Barchasi") "Barchasi" else selectedPlaylist

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }

        val btnPickFile = Button(this).apply { text = "1. Faylni tanlash (majburiy)" }
        val etName = EditText(this).apply { hint = "2. Fayl nomi (masalan: dark_mod.zip)" }
        val etList = EditText(this).apply {
            hint = "3. Pleylist nomi"
            setText(pendingPlaylistName)
        }
        val btnPickCover = Button(this).apply { text = "4. Rasm qo‘shish (ixtiyoriy)" }
        val ivPreview = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(180, 180).apply { topMargin = 16 }
            scaleType = ImageView.ScaleType.CENTER_CROP
        }

        dialogNameInput = etName
        dialogCoverPreview = ivPreview

        btnPickFile.setOnClickListener { pickFileLauncher.launch("*/*") }
        btnPickCover.setOnClickListener { pickCoverLauncher.launch("image/*") }

        box.addView(btnPickFile)
        box.addView(etName)
        box.addView(etList)
        box.addView(btnPickCover)
        box.addView(ivPreview)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
            .setTitle("Dark Archive’ga yuklash")
            .setView(box)
            .setPositiveButton("Saqlash") { _, _ ->
                val srcUri = pendingFileUri
                if (srcUri == null) {
                    Toast.makeText(this, "Avval fayl tanlang", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val rawName = etName.text.toString().trim()
                val origExt = queryFileName(srcUri)?.substringAfterLast('.', "") ?: ""
                val finalName = when {
                    rawName.isEmpty() -> queryFileName(srcUri) ?: "file_${System.currentTimeMillis()}"
                    !rawName.contains(".") && origExt.isNotEmpty() -> "$rawName.$origExt"
                    else -> rawName
                }
                val listName = etList.text.toString().trim().ifEmpty { "Barchasi" }
                playlists.add(listName)

                val dest = File(archiveDir, finalName)
                contentResolver.openInputStream(srcUri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }

                pendingCoverUri?.let { coverUri ->
                    val thumbFile = File(thumbsDir, "${finalName}.jpg")
                    contentResolver.openInputStream(coverUri)?.use { input ->
                        val bmp = BitmapFactory.decodeStream(input)
                        bmp?.let {
                            FileOutputStream(thumbFile).use { out ->
                                it.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                            }
                        }
                    }
                }

                fileToPlaylist[finalName] = listName
                saveMeta()
                renderPlaylistChips()
                refreshFiles()
                Toast.makeText(this, "Saqlandi: $finalName", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun showNewPlaylistDialog() {
        val input = EditText(this).apply { hint = "Pleylist nomi (masalan: Modlar)" }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
            .setTitle("Yangi pleylist")
            .setView(input)
            .setPositiveButton("Yaratish") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    playlists.add(name)
                    selectedPlaylist = name
                    saveMeta()
                    renderPlaylistChips()
                    refreshFiles()
                }
            }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun showAssignPlaylistDialog(file: File) {
        val list = playlists.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
            .setTitle("${file.name} — pleylist tanlang")
            .setItems(list) { _, which ->
                fileToPlaylist[file.name] = list[which]
                saveMeta()
                refreshFiles()
            }
            .show()
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences("dark_archive_prefs", Context.MODE_PRIVATE)
        val input = EditText(this).apply {
            hint = "Gemini API key (AIza...)"
            setText(prefs.getString("gemini_key", "") ?: "")
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
            .setTitle("Google AI (Gemini) API kalit")
            .setView(input)
            .setPositiveButton("Saqlash") { _, _ ->
                prefs.edit().putString("gemini_key", input.text.toString().trim()).apply()
                Toast.makeText(this, "API kalit saqlandi", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun showGoogleAiDialog() {
        val apiKey = getSharedPreferences("dark_archive_prefs", Context.MODE_PRIVATE).getString("gemini_key", "").orEmpty()
        val indexed = ArchiveIndexer.scan(this, "Barchasi")
        DarkAiAssistantDialog(
            apiKeyProvider = { apiKey },
            archiveContextProvider = { ArchiveIndexer.buildPromptContext(this, "Barchasi") },
            onOpenFileByQuery = { query ->
                val found = ArchiveIndexer.findBestMatch(indexed, query)
                if (found != null) {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(found.uriString), "*/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(intent)
                    } catch (_: Exception) {
                        etSearch.setText(query)
            Toast.makeText(this, "Qidiruv: $query", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    etSearch.setText(query)
            Toast.makeText(this, "Qidiruv: $query", Toast.LENGTH_SHORT).show()
                }
            }
        ).show(supportFragmentManager, "DarkAiAssistantDialog")
    }

    private fun askGeminiForFile(apiKey: String, query: String) {
        val catalog = allFiles.joinToString("\n") { f ->
            val pl = fileToPlaylist[f.name] ?: "Barchasi"
            "- file: ${f.name} | playlist: $pl"
        }
        val prompt = """
            Sen Dark Archive fayl ombori yordamchisisan.
            Foydalanuvchi so'rovi: "$query"
            Mavjud fayllar va pleylistlar:
            $catalog

            Eng mos fayl nomini (faqat bitta aniq nomni) va qisqa izohni qaytar.
            Agar pleylist nomi so'ralgan bo'lsa, o'sha pleylistdagi fayllarni sanab o't.
        """.trimIndent()

        Toast.makeText(this, "Google AI tekshirmoqda...", Toast.LENGTH_SHORT).show()

        thread {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    doOutput = true
                }

                val body = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    ))
                }

                OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()) }

                val responseText = conn.inputStream.bufferedReader().use { it.readText() }
                val answer = JSONObject(responseText)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?: "Javob topilmadi"

                runOnUiThread {
                    val matched = allFiles.firstOrNull { answer.contains(it.name, ignoreCase = true) }
                    val builder = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                        .setTitle("Google AI natijasi")
                        .setMessage(answer.trim())
                        .setPositiveButton("Yopish", null)

                    if (matched != null) {
                        etSearch.setText(matched.name)
                        builder.setNeutralButton("Faylni ochish") { _, _ -> openFile(matched) }
                    }
                    builder.show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "AI xato: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun renderPlaylistChips() {
        playlistChips.removeAllViews()
        tvActivePlaylist.text = "Pleylist: $selectedPlaylist"
        for (name in playlists) {
            val chip = Button(this).apply {
                text = name
                textSize = 12f
                setPadding(24, 6, 24, 6)
                background = getDrawable(if (name == selectedPlaylist) R.drawable.bg_btn_neon else R.drawable.bg_card_dark)
                setTextColor(getColor(R.color.text_primary))
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 88).apply {
                    rightMargin = 12
                }
                layoutParams = lp
                setOnClickListener {
                    selectedPlaylist = name
                    renderPlaylistChips()
                    refreshFiles()
                }
            }
            playlistChips.addView(chip)
        }
    }

    private fun queryFileName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) return cursor.getString(idx)
        }
        return uri.lastPathSegment
    }

    private fun openFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val mime = when (file.extension.lowercase(Locale.ROOT)) {
            "txt", "log", "json" -> "text/plain"
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, "Faylni ochish"))
        } catch (_: Exception) {
            Toast.makeText(this, "Bu faylni ochish uchun mos ilova topilmadi", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Faylni ulashish"))
    }

    private fun deleteFile(file: File) {
        if (file.delete()) {
            File(thumbsDir, "${file.name}.jpg").delete()
            fileToPlaylist.remove(file.name)
            saveMeta()
            refreshFiles()
            Toast.makeText(this, "O‘chirildi", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshFiles() {
        allFiles.clear()
        archiveDir.listFiles()?.sortedByDescending { it.lastModified() }?.let { allFiles.addAll(it) }
        tvFileCount.text = allFiles.size.toString()
        tvTotalSize.text = formatSize(allFiles.sumOf { it.length() })
        applyFilter(etSearch.text.toString())
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase(Locale.ROOT)
        val byList = if (selectedPlaylist == "Barchasi") {
            allFiles
        } else {
            allFiles.filter { (fileToPlaylist[it.name] ?: "Barchasi").equals(selectedPlaylist, ignoreCase = true) }
        }
        val filtered = if (q.isEmpty()) {
            byList
        } else {
            byList.filter { f ->
                val pl = fileToPlaylist[f.name] ?: "Barchasi"
                f.name.lowercase(Locale.ROOT).contains(q) || pl.lowercase(Locale.ROOT).contains(q)
            }
        }
        adapter.submitList(filtered.map { f -> ArchiveItem(id = f.absolutePath, title = f.name, uriString = android.net.Uri.fromFile(f).toString()) })
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun loadMeta() {
        val prefs = getSharedPreferences("dark_archive_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("meta_json", null) ?: return
        try {
            val obj = JSONObject(raw)
            val listArr = obj.optJSONArray("playlists")
            if (listArr != null) {
                for (i in 0 until listArr.length()) playlists.add(listArr.getString(i))
            }
            val mapObj = obj.optJSONObject("map")
            if (mapObj != null) {
                val keys = mapObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    fileToPlaylist[k] = mapObj.getString(k)
                }
            }
        } catch (_: Exception) {}
    }

    private fun saveMeta() {
        val prefs = getSharedPreferences("dark_archive_prefs", Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("playlists", JSONArray(playlists.toList()))
            put("map", JSONObject(fileToPlaylist as Map<*, *>))
        }
        prefs.edit().putString("meta_json", obj.toString()).apply()
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }


data class ArchiveItem(
    val id: String,
    val title: String,
    val playlist: String = "General",
    val uriString: String,
    val coverUriString: String? = null
)

class FileAdapter(
    private var items: List<ArchiveItem>,
    private val onClick: (ArchiveItem) -> Unit
) : androidx.recyclerview.widget.RecyclerView.Adapter<FileAdapter.VH>() {

    class VH(val view: android.view.View) :
        androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
        val title: android.widget.TextView = view.findViewById(android.R.id.text1)
        val subtitle: android.widget.TextView = view.findViewById(android.R.id.text2)
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): VH {
        val view = android.view.LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_2, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        holder.subtitle.text = item.playlist
        holder.view.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<ArchiveItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}

    private fun openProfileDialog() {
        SocialArchiveDialog().show(supportFragmentManager, "SocialArchiveDialog")
    }

    private fun styleArchiveDialog(
        dialog: android.app.AlertDialog,
        titleText: String,
        bodyContainer: android.widget.LinearLayout,
        positiveLabel: String,
        onPositive: () -> Unit
    ) {
        val theme = AppThemeManager.current(this)
        val d = resources.displayMetrics.density
        val padH = (20 * d).toInt()
        val padV = (18 * d).toInt()

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            background = AppThemeManager.surfaceDrawable(theme.card, theme.accentStroke, 22f * d, 3)
            setPadding(padH, padV, padH, (14 * d).toInt())
        }

        root.addView(android.widget.TextView(this).apply {
            text = titleText
            setTextColor(theme.text)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, (12 * d).toInt())
        })

        // Ichidagi EditText va Button larni mavzuga moslash
        fun tintChildren(v: android.view.View) {
            when (v) {
                is android.widget.EditText -> {
                    v.setTextColor(theme.text)
                    v.setHintTextColor(theme.muted)
                    v.background = AppThemeManager.surfaceDrawable(theme.bg, theme.stroke, 12f * d, 2)
                    v.setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                }
                is android.widget.Button -> {
                    v.setTextColor(theme.text)
                    v.background = AppThemeManager.surfaceDrawable(theme.bg, theme.accentStroke, 12f * d, 2)
                    v.setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                }
                is android.view.ViewGroup -> {
                    for (i in 0 until v.childCount) tintChildren(v.getChildAt(i))
                }
            }
        }
        tintChildren(bodyContainer)

        root.addView(bodyContainer, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val actions = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, (16 * d).toInt(), 0, 0)
        }

        val btnCancel = android.widget.TextView(this).apply {
            text = "BEKOR"
            setTextColor(theme.muted)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            setOnClickListener { AppThemeManager.animatePressSpring(it) { dialog.dismiss() } }
        }

        val btnOk = android.widget.TextView(this).apply {
            text = positiveLabel
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = AppThemeManager.surfaceDrawable(theme.accent, theme.accentStroke, 12f * d, 2)
            setPadding((18 * d).toInt(), (10 * d).toInt(), (18 * d).toInt(), (10 * d).toInt())
            setOnClickListener { AppThemeManager.animatePressSpring(it) { onPositive(); dialog.dismiss() } }
        }

        actions.addView(btnCancel)
        actions.addView(android.widget.Space(this).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams((10 * d).toInt(), 1)
        })
        actions.addView(btnOk)
        root.addView(actions)

        dialog.setView(root)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.setOnShowListener {
            dialog.window?.decorView?.let { AppThemeManager.animateDialogOpen(it) }
        }
    }

}
