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

object ArchiveIndexer {
    fun scan(context: Context, currentPlaylist: String = "Barchasi"): List<IndexedEntry> {
        val out = mutableListOf<IndexedEntry>()
        listOfNotNull(context.filesDir, context.getExternalFilesDir(null)).forEach { root ->
            if (root.exists()) {
                root.walkTopDown().maxDepth(4).filter { it.isFile && !it.name.startsWith(".") }.forEach { f ->
                    val pl = f.parentFile?.name?.takeIf { it.isNotBlank() } ?: currentPlaylist
                    out.add(
                        IndexedEntry(
                            f.name,
                            pl,
                            f.length(),
                            Uri.fromFile(f).toString(),
                            f.extension.lowercase(Locale.ROOT)
                        )
                    )
                }
            }
        }
        return out.distinctBy { "${it.playlist}:${it.name}" }
    }

    fun buildPromptContext(context: Context, currentPlaylist: String): String {
        val entries = scan(context, currentPlaylist)
        if (entries.isEmpty()) return "Arxiv bo'sh (0 ta fayl). Pleylist: $currentPlaylist."
        val total = entries.sumOf { it.sizeBytes }
        val list = entries.take(30).joinToString("\n") { "- ${it.name} [${it.playlist}, ${it.sizeBytes} B]" }
        return "Pleylist: $currentPlaylist | Fayllar: ${entries.size} | Hajm: $total B\n$list"
    }

    fun findBestMatch(entries: List<IndexedEntry>, query: String): IndexedEntry? {
        val q = query.lowercase(Locale.ROOT).trim()
        if (q.isEmpty()) return null
        return entries.firstOrNull { it.name.lowercase(Locale.ROOT) == q }
            ?: entries.firstOrNull { it.name.lowercase(Locale.ROOT).contains(q) }
            ?: entries.firstOrNull {
                val words = q.split(" ", "_", "-", ".").filter { w -> w.length >= 2 }
                words.any { w -> it.name.lowercase(Locale.ROOT).contains(w) || it.playlist.lowercase(Locale.ROOT).contains(w) }
            }
    }
}
