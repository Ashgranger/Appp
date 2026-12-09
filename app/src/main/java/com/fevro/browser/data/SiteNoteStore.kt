package com.fevro.browser.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class PageHighlightClip(
    val id: String = UUID.randomUUID().toString(),
    val quote: String,
    val sourceUrl: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class SiteNoteItem(
    val host: String,
    val body: String = "",
    val highlights: List<PageHighlightClip> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isEmpty: Boolean
        get() = body.isBlank() && highlights.isEmpty()

    val previewLine: String
        get() = body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?: highlights.firstOrNull()?.quote?.let { "“$it”" }
            ?: ""

    companion object {
        const val GLOBAL_HOST = "_global"

        fun normalizeHostKey(rawHost: String?): String {
            val cleaned = rawHost.orEmpty()
                .trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore(':')
                .removePrefix("www.")
            return if (cleaned.isBlank() || cleaned == "start page" || cleaned == "incognito") {
                GLOBAL_HOST
            } else {
                cleaned
            }
        }
    }
}

/**
 * Local JSON store for per-site notes & clipped webpage highlights.
 * Stored inside app-private filesDir — zero storage permissions required.
 */
class SiteNoteStore(private val storageFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "site_notes_v1.json"))

    suspend fun loadNotes(): List<SiteNoteItem> = withContext(Dispatchers.IO) {
        loadNotesSync()
    }

    fun loadNotesSync(): List<SiteNoteItem> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            val raw = storageFile.readText()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val host = obj.optString("host").trim()
                    if (host.isEmpty()) continue
                    val body = obj.optString("body")
                    val updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    val clipsArr = obj.optJSONArray("highlights")
                    val clips = if (clipsArr != null) {
                        buildList(clipsArr.length()) {
                            for (j in 0 until clipsArr.length()) {
                                val c = clipsArr.optJSONObject(j) ?: continue
                                val quote = c.optString("quote").trim()
                                if (quote.isEmpty()) continue
                                add(
                                    PageHighlightClip(
                                        id = c.optString("id").ifBlank { UUID.randomUUID().toString() },
                                        quote = quote,
                                        sourceUrl = c.optString("sourceUrl"),
                                        createdAt = c.optLong("createdAt", updatedAt)
                                    )
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }
                    val item = SiteNoteItem(
                        host = host,
                        body = body,
                        highlights = clips,
                        updatedAt = updatedAt
                    )
                    if (!item.isEmpty) add(item)
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    suspend fun saveNotes(notes: List<SiteNoteItem>) = withContext(Dispatchers.IO) {
        saveNotesSync(notes)
    }

    fun saveNotesSync(notes: List<SiteNoteItem>) {
        runCatching {
            val nonEmpty = notes.filter { !it.isEmpty }.sortedByDescending { it.updatedAt }
            val arr = JSONArray()
            nonEmpty.forEach { note ->
                val obj = JSONObject().apply {
                    put("host", note.host)
                    put("body", note.body)
                    put("updatedAt", note.updatedAt)
                    val clipsArr = JSONArray()
                    note.highlights.take(50).forEach { clip ->
                        clipsArr.put(
                            JSONObject().apply {
                                put("id", clip.id)
                                put("quote", clip.quote)
                                put("sourceUrl", clip.sourceUrl)
                                put("createdAt", clip.createdAt)
                            }
                        )
                    }
                    put("highlights", clipsArr)
                }
                arr.put(obj)
            }
            storageFile.parentFile?.mkdirs()
            val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(storageFile)) {
                storageFile.writeText(arr.toString())
                tmp.delete()
            }
        }
    }

    companion object {
        fun upsertBody(
            existing: List<SiteNoteItem>,
            rawHost: String?,
            body: String,
            nowMs: Long = System.currentTimeMillis()
        ): List<SiteNoteItem> {
            val key = SiteNoteItem.normalizeHostKey(rawHost)
            val current = existing.firstOrNull { it.host == key }
            val updated = (current ?: SiteNoteItem(host = key)).copy(
                body = body,
                updatedAt = nowMs
            )
            return existing.filterNot { it.host == key }
                .let { list -> if (updated.isEmpty) list else listOf(updated) + list }
                .sortedByDescending { it.updatedAt }
        }

        fun addHighlight(
            existing: List<SiteNoteItem>,
            rawHost: String?,
            quote: String,
            sourceUrl: String,
            nowMs: Long = System.currentTimeMillis()
        ): List<SiteNoteItem> {
            val cleanQuote = quote.trim().replace(Regex("\\s+"), " ").take(1200)
            if (cleanQuote.isEmpty()) return existing
            val key = SiteNoteItem.normalizeHostKey(rawHost)
            val current = existing.firstOrNull { it.host == key } ?: SiteNoteItem(host = key)
            val deduped = current.highlights.filterNot { it.quote.equals(cleanQuote, ignoreCase = true) }
            val clip = PageHighlightClip(
                quote = cleanQuote,
                sourceUrl = sourceUrl,
                createdAt = nowMs
            )
            val updated = current.copy(
                highlights = (listOf(clip) + deduped).take(50),
                updatedAt = nowMs
            )
            return (listOf(updated) + existing.filterNot { it.host == key })
                .sortedByDescending { it.updatedAt }
        }

        fun removeHighlight(
            existing: List<SiteNoteItem>,
            rawHost: String?,
            clipId: String,
            nowMs: Long = System.currentTimeMillis()
        ): List<SiteNoteItem> {
            val key = SiteNoteItem.normalizeHostKey(rawHost)
            val current = existing.firstOrNull { it.host == key } ?: return existing
            val updated = current.copy(
                highlights = current.highlights.filterNot { it.id == clipId },
                updatedAt = nowMs
            )
            return existing.filterNot { it.host == key }
                .let { list -> if (updated.isEmpty) list else listOf(updated) + list }
                .sortedByDescending { it.updatedAt }
        }

        fun deleteNote(existing: List<SiteNoteItem>, rawHost: String?): List<SiteNoteItem> {
            val key = SiteNoteItem.normalizeHostKey(rawHost)
            return existing.filterNot { it.host == key }
        }

        /**
         * Builds a safe JS snippet that highlights a clipped quote string on the live webpage
         * and scrolls the first match smoothly into view.
         */
        fun buildHighlightQuoteOnPageJs(quote: String): String {
            val snippet = quote.trim().take(160)
            val quoted = JSONObject.quote(snippet)
            return """
                (function() {
                    try {
                        var needle = $quoted;
                        if (!needle || needle.length < 2) return 'empty';
                        var lowerNeedle = needle.toLowerCase();
                        var walker = document.createTreeWalker(document.body || document.documentElement, NodeFilter.SHOW_TEXT, null);
                        var node;
                        while ((node = walker.nextNode())) {
                            if (!node.nodeValue || !node.parentElement) continue;
                            var tag = node.parentElement.tagName;
                            if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT' || tag === 'MARK') continue;
                            var idx = node.nodeValue.toLowerCase().indexOf(lowerNeedle);
                            if (idx >= 0) {
                                var range = document.createRange();
                                range.setStart(node, idx);
                                range.setEnd(node, Math.min(node.nodeValue.length, idx + needle.length));
                                var mark = document.createElement('mark');
                                mark.setAttribute('data-fevro-highlight', '1');
                                mark.style.background = 'rgba(250, 204, 21, 0.45)';
                                mark.style.color = 'inherit';
                                mark.style.borderRadius = '3px';
                                mark.style.padding = '0 2px';
                                range.surroundContents(mark);
                                mark.scrollIntoView({ behavior: 'smooth', block: 'center' });
                                return 'highlighted';
                            }
                        }
                        return 'not_found';
                    } catch (e) {
                        return 'error';
                    }
                })();
            """.trimIndent()
        }
    }
}
