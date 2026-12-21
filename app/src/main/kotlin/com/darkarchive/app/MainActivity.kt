package com.darkarchive.app

import android.app.AlertDialog
import android.content.Intent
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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var archiveDir: File
    private lateinit var adapter: FileAdapter
    private val allFiles = mutableListOf<File>()

    private lateinit var tvFileCount: TextView
    private lateinit var tvTotalSize: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var etSearch: EditText

    private val pickFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { importFile(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        archiveDir = File(filesDir, "archive").apply { mkdirs() }

        tvFileCount = findViewById(R.id.tvFileCount)
        tvTotalSize = findViewById(R.id.tvTotalSize)
        tvEmpty = findViewById(R.id.tvEmpty)
        etSearch = findViewById(R.id.etSearch)

        val rvFiles = findViewById<RecyclerView>(R.id.rvFiles)
        rvFiles.layoutManager = LinearLayoutManager(this)

        adapter = FileAdapter(
            onOpen = { openFile(it) },
            onShare = { shareFile(it) },
            onRename = { showRenameDialog(it) },
            onDelete = { deleteFile(it) }
        )
        rvFiles.adapter = adapter

        findViewById<Button>(R.id.btnAddFile).setOnClickListener {
            pickFileLauncher.launch("*/*")
        }

        findViewById<Button>(R.id.btnNewNote).setOnClickListener {
            showNewNoteDialog()
        }

        findViewById<Button>(R.id.btnClearAll).setOnClickListener {
            if (allFiles.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Barchasini tozalash")
                .setMessage("Ombor ichidagi barcha fayllar o‘chirilsinmi?")
                .setPositiveButton("Ha") { _, _ ->
                    allFiles.forEach { it.delete() }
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

        refreshFiles()
    }

    private fun importFile(uri: Uri) {
        val name = queryFileName(uri) ?: "file_${System.currentTimeMillis()}"
        val dest = File(archiveDir, name)
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        }
        Toast.makeText(this, "Saqlandi: $name", Toast.LENGTH_SHORT).show()
        refreshFiles()
    }

    private fun queryFileName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun showNewNoteDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etName = EditText(this).apply { hint = "Nomi (masalan: eslatma.txt)" }
        val etBody = EditText(this).apply {
            hint = "Matn..."
            minLines = 4
        }
        container.addView(etName)
        container.addView(etBody)

        AlertDialog.Builder(this)
            .setTitle("Yangi TXT qayd")
            .setView(container)
            .setPositiveButton("Saqlash") { _, _ ->
                var rawName = etName.text.toString().trim()
                if (rawName.isEmpty()) rawName = "qayd_${System.currentTimeMillis()}.txt"
                if (!rawName.contains(".")) rawName += ".txt"
                val file = File(archiveDir, rawName)
                file.writeText(etBody.text.toString())
                refreshFiles()
            }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun showRenameDialog(file: File) {
        val input = EditText(this).apply { setText(file.name) }
        AlertDialog.Builder(this)
            .setTitle("Nomini o‘zgartirish")
            .setView(input)
            .setPositiveButton("Saqlash") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    val target = File(archiveDir, newName)
                    if (file.renameTo(target)) refreshFiles()
                }
            }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun openFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val ext = file.extension.lowercase(Locale.ROOT)
        val mime = when (ext) {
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
            Toast.makeText(this, "O‘chirildi", Toast.LENGTH_SHORT).show()
            refreshFiles()
        }
    }

    private fun refreshFiles() {
        allFiles.clear()
        archiveDir.listFiles()?.sortedByDescending { it.lastModified() }?.let { allFiles.addAll(it) }
        val totalBytes = allFiles.sumOf { it.length() }
        tvFileCount.text = allFiles.size.toString()
        tvTotalSize.text = formatSize(totalBytes)
        applyFilter(etSearch.text.toString())
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase(Locale.ROOT)
        val filtered = if (q.isEmpty()) allFiles else allFiles.filter { it.name.lowercase(Locale.ROOT).contains(q) }
        adapter.submitList(filtered)
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private class FileAdapter(
        private val onOpen: (File) -> Unit,
        private val onShare: (File) -> Unit,
        private val onRename: (File) -> Unit,
        private val onDelete: (File) -> Unit
    ) : RecyclerView.Adapter<FileAdapter.VH>() {

        private val items = mutableListOf<File>()

        fun submitList(newItems: List<File>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_file, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val file = items[position]
            holder.tvName.text = file.name
            holder.tvMeta.text = "${file.length()} bayt"
            holder.itemView.setOnClickListener { onOpen(file) }
            holder.btnShare.setOnClickListener { onShare(file) }
            holder.btnRename.setOnClickListener { onRename(file) }
            holder.btnDelete.setOnClickListener { onDelete(file) }
        }

        override fun getItemCount(): Int = items.size

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tvFileName)
            val tvMeta: TextView = view.findViewById(R.id.tvFileMeta)
            val btnShare: Button = view.findViewById(R.id.btnShare)
            val btnRename: Button = view.findViewById(R.id.btnRename)
            val btnDelete: Button = view.findViewById(R.id.btnDelete)
        }
    }
}
