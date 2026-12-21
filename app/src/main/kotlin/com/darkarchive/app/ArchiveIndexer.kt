package com.darkarchive.app

import android.content.Context
import android.net.Uri
import java.util.Locale

data class IndexedEntry(
    val name: String,
    val playlist: String,
    val sizeBytes: Long,
    val uriString: String,
    val ext: String
)

fun ArchiveIndexer.buildPromptContext(context: Context, currentPlaylist: String): String {
    val entries = scan(context, currentPlaylist)
    if (entries.isEmpty()) return "Arxiv bo'sh (0 ta fayl). Pleylist: $currentPlaylist."
    val total = entries.sumOf { it.sizeBytes }
    val list = entries.take(30).joinToString("\n") { "- ${it.name} [${it.playlist}, ${it.sizeBytes} B]" }
    return "Pleylist: $currentPlaylist | Fayllar: ${entries.size} | Hajm: $total B\n$list"
}
