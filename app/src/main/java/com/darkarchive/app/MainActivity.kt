package com.darkarchive.app

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var lvFiles: ListView
    private lateinit var archiveDir: File

    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { saveFileToArchive(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        archiveDir = File(filesDir, "dark_vault")
        if (!archiveDir.exists()) archiveDir.mkdirs()

        tvStatus = findViewById(R.id.tvStatus)
        lvFiles = findViewById(R.id.lvFiles)
        val btnAddFile = findViewById<Button>(R.id.btnAddFile)

        btnAddFile.setOnClickListener {
            pickFileLauncher.launch(arrayOf("*/*"))
        }

        refreshFileList()
    }

    private fun saveFileToArchive(uri: Uri) {
        val fileName = getFileName(uri) ?: "file_${System.currentTimeMillis()}"
        val destFile = File(archiveDir, fileName)
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            Toast.makeText(this, "Saqlandi: $fileName", Toast.LENGTH_SHORT).show()
            refreshFileList()
        } catch (e: Exception) {
            Toast.makeText(this, "Xatolik: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun getFileName(uri: Uri): String? {
        var name: String? = null
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex != -1) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    private fun refreshFileList() {
        val files = archiveDir.listFiles()?.map { it.name } ?: emptyList()
        tvStatus.text = "Saqlangan fayllar: ${files.size}"
        lvFiles.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, files)
    }
}
