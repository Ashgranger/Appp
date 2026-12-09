package com.fevro.browser.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

data class WebArchiveItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val host: String,
    val fileName: String,
    val sizeBytes: Long,
    val savedAt: Long = System.currentTimeMillis()
)

/**
 * App-private .mht web archive store (zero storage permissions).
 * Stores archives strictly under filesDir/web_archives/ with path-traversal protection.
 */
class WebArchiveStore(context: Context) {

    private val archivesDir = File(context.filesDir, "web_archives").apply { mkdirs() }
    private val indexFile = File(archivesDir, "index_v1.json")

    fun allocateArchiveFile(title: String): File {
        archivesDir.mkdirs()
        val safeName = buildSafeArchiveFileName(title)
        return File(archivesDir, safeName)
    }

    fun resolveArchiveFile(fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        val candidate = File(archivesDir, fileName)
        val canonicalDir = runCatching { archivesDir.canonicalPath }.getOrNull() ?: return null
        val canonicalFile = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!canonicalFile.startsWith("$canonicalDir${File.separator}")) return null
        return candidate
    }

    fun loadArchives(): List<WebArchiveItem> {
        if (!indexFile.exists()) return emptyList()
        val raw = runCatching { indexFile.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        val parsed = parseArchivesJson(raw) ?: return emptyList()
        val existing = parsed.filter { item ->
            val f = resolveArchiveFile(item.fileName)
            f != null && f.exists() && f.length() > 0L
        }
        if (existing.size != parsed.size) {
            saveIndex(existing)
        }
        return existing.sortedByDescending { it.savedAt }
    }

    fun registerArchive(title: String, url: String, host: String, file: File): List<WebArchiveItem> {
        val current = loadArchives().toMutableList()
        val item = WebArchiveItem(
            title = title.trim().ifBlank { host.ifBlank { "Saved Page" } }.take(120),
            url = url.trim().take(2048),
            host = host.trim().take(128),
            fileName = file.name,
            sizeBytes = file.length().coerceAtLeast(0L),
            savedAt = System.currentTimeMillis()
        )
        current.add(0, item)
        // Cap archive count to keep internal app storage healthy
        while (current.size > MAX_ARCHIVES) {
            val evicted = current.removeAt(current.lastIndex)
            resolveArchiveFile(evicted.fileName)?.delete()
        }
        saveIndex(current)
        return current
    }

    fun deleteArchive(id: String): List<WebArchiveItem> {
        val current = loadArchives()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            resolveArchiveFile(target.fileName)?.delete()
        }
        val updated = current.filterNot { it.id == id }
        saveIndex(updated)
        return updated
    }

    fun clearAllArchives(): List<WebArchiveItem> {
        loadArchives().forEach { item ->
            resolveArchiveFile(item.fileName)?.delete()
        }
        saveIndex(emptyList())
        return emptyList()
    }

    private fun saveIndex(items: List<WebArchiveItem>) {
        runCatching {
            archivesDir.mkdirs()
            val json = serializeArchivesJson(items)
            val tmp = File(archivesDir, "${indexFile.name}.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeText(json, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        const val MAX_ARCHIVES = 50

        fun buildSafeArchiveFileName(title: String, nowMs: Long = System.currentTimeMillis()): String {
            val slug = title.trim()
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(40)
                .ifBlank { "page" }
            val suffix = (nowMs % 100_000_000L).toString()
            return "${slug}_${suffix}.mht"
        }

        fun formatArchiveSize(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
            return String.format(Locale.US, "%.1f MB", kb / 1024.0)
        }

        fun serializeArchivesJson(items: List<WebArchiveItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("url", item.url)
                        put("host", item.host)
                        put("fileName", item.fileName)
                        put("sizeBytes", item.sizeBytes)
                        put("savedAt", item.savedAt)
                    }
                )
            }
            return JSONObject().put("version", 1).put("archives", arr).toString(2)
        }

        fun parseArchivesJson(rawJson: String): List<WebArchiveItem>? {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
            val arr = root.optJSONArray("archives") ?: return null
            val out = mutableListOf<WebArchiveItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fileName = obj.optString("fileName", "").trim()
                if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
                    continue
                }
                out.add(
                    WebArchiveItem(
                        id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                        title = obj.optString("title", "Saved Page").take(120),
                        url = obj.optString("url", "").take(2048),
                        host = obj.optString("host", "").take(128),
                        fileName = fileName,
                        sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                        savedAt = obj.optLong("savedAt", 0L)
                    )
                )
            }
            return out
        }
    }
}
