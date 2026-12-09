package com.fevro.browser.util

import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.SavedCredential
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.util.Locale

data class ImportedBookmark(
    val title: String,
    val url: String,
    val folder: String = "Imported"
)

data class ImportedCredential(
    val host: String,
    val originUrl: String,
    val username: String,
    val password: String
)

/**
 * Pure Kotlin import/export utilities for Chrome & Firefox compatible:
 * - Netscape Bookmark HTML files (`bookmarks.html`)
 * - RFC-4180 Password CSV files (`Chrome`: name,url,username,password; `Firefox`: url,username,password,...)
 */
object ImportExportHelper {

    private val folderHeaderRegex = Regex(
        pattern = """<H3\b[^>]*>(.*?)</H3>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val anchorRegex = Regex(
        pattern = """<A\b([^>]*)>(.*?)</A>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val hrefAttrRegex = Regex(
        pattern = """HREF\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val htmlTagStripRegex = Regex("""<[^>]+>""")
    private val nonWebSchemeRegex = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""")
    private val validHostRegex = Regex("""^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$""")

    const val MAX_IMPORT_FILE_BYTES = 5 * 1024 * 1024 // 5 MB hard cap for imported HTML/CSV files

    /**
     * Reads UTF-8 text from an untrusted user-selected document stream with a strict byte cap
     * to prevent OutOfMemoryError crashes on oversized files. Returns null if the file exceeds [maxBytes].
     */
    fun readUtf8Bounded(inputStream: InputStream, maxBytes: Int = MAX_IMPORT_FILE_BYTES): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = inputStream.read(buf)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun exportBookmarksHtml(bookmarks: List<BookmarkEntity>): String {
        val grouped = bookmarks.groupBy { it.folder.trim().ifBlank { "General" } }
        return buildString {
            appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
            appendLine("<!-- This is an automatically generated file. Compatible with Chrome, Firefox, Edge, and Fevro Browser. -->")
            appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
            appendLine("<TITLE>Fevro Bookmarks</TITLE>")
            appendLine("<H1>Bookmarks</H1>")
            appendLine("<DL><p>")
            grouped.forEach { (folder, items) ->
                val folderTs = (items.minOfOrNull { it.createdAt } ?: System.currentTimeMillis()) / 1000L
                appendLine("    <DT><H3 ADD_DATE=\"$folderTs\">${escapeHtml(folder)}</H3>")
                appendLine("    <DL><p>")
                items.forEach { bookmark ->
                    val addDate = (bookmark.createdAt / 1000L).coerceAtLeast(0L)
                    val safeUrl = escapeHtml(bookmark.url.trim())
                    val safeTitle = escapeHtml(bookmark.title.ifBlank { bookmark.url }.trim())
                    appendLine("        <DT><A HREF=\"$safeUrl\" ADD_DATE=\"$addDate\">$safeTitle</A>")
                }
                appendLine("    </DL><p>")
            }
            appendLine("</DL><p>")
        }
    }

    fun parseBookmarksHtml(html: String): List<ImportedBookmark> {
        if (html.isBlank()) return emptyList()
        val events = mutableListOf<Pair<Int, Any>>()
        folderHeaderRegex.findAll(html).forEach { match ->
            val rawName = stripTags(unescapeHtml(match.groupValues[1])).trim()
            if (rawName.isNotEmpty() && !rawName.equals("Bookmarks", ignoreCase = true)) {
                events.add(match.range.first to FolderEvent(rawName))
            }
        }
        anchorRegex.findAll(html).forEach { match ->
            val attrs = match.groupValues[1]
            val hrefMatch = hrefAttrRegex.find(attrs)
            val rawUrl = hrefMatch?.let { m ->
                m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }
            }?.let(::unescapeHtml)?.trim().orEmpty()
            val rawTitle = stripTags(unescapeHtml(match.groupValues[2])).trim()
            if (isAllowedHttpUrl(rawUrl)) {
                events.add(match.range.first to LinkEvent(title = rawTitle.ifBlank { rawUrl }, url = rawUrl))
            }
        }
        events.sortBy { it.first }

        var currentFolder = "Imported"
        val seenUrls = LinkedHashSet<String>()
        val results = mutableListOf<ImportedBookmark>()
        for ((_, event) in events) {
            when (event) {
                is FolderEvent -> {
                    currentFolder = event.name.take(48)
                }
                is LinkEvent -> {
                    val key = event.url.lowercase(Locale.ROOT)
                    if (seenUrls.add(key)) {
                        results.add(
                            ImportedBookmark(
                                title = event.title.take(180),
                                url = event.url,
                                folder = currentFolder
                            )
                        )
                    }
                }
            }
        }
        return results
    }

    fun exportPasswordsCsv(credentials: List<SavedCredential>): String {
        return buildString {
            appendLine("name,url,username,password")
            credentials.forEach { cred ->
                val name = cred.host.ifBlank { extractHost(cred.originUrl) }
                val url = cred.originUrl.ifBlank { "https://${cred.host}" }
                append(escapeCsvField(name))
                append(',')
                append(escapeCsvField(url))
                append(',')
                append(escapeCsvField(cred.username))
                append(',')
                appendLine(escapeCsvField(cred.password))
            }
        }
    }

    fun parsePasswordsCsv(csv: String): List<ImportedCredential> {
        val cleaned = csv.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return emptyList()
        val rows = parseCsvRows(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (rows.size < 2) return emptyList()

        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val urlIdx = header.indexOfFirst { it == "url" || it == "origin" || it == "website" || it == "hostname" }
        val nameIdx = header.indexOfFirst { it == "name" || it == "title" || it == "site" }
        val userIdx = header.indexOfFirst { it == "username" || it == "user" || it == "login" || it == "email" }
        val passIdx = header.indexOfFirst { it == "password" || it == "pass" }

        if (passIdx < 0 || (urlIdx < 0 && nameIdx < 0)) return emptyList()

        val seenKeys = LinkedHashSet<String>()
        val imported = mutableListOf<ImportedCredential>()
        for (i in 1 until rows.size) {
            val row = rows[i]
            val rawUrl = urlIdx.takeIf { it in row.indices }?.let { row[it].trim() }.orEmpty()
            val rawName = nameIdx.takeIf { it in row.indices }?.let { row[it].trim() }.orEmpty()
            val username = userIdx.takeIf { it in row.indices }?.let { row[it].trim() }.orEmpty()
            val password = passIdx.takeIf { it in row.indices }?.let { row[it] }.orEmpty()
            if (password.isBlank()) continue

            val candidateRaw = rawUrl.ifBlank { rawName }
            if (candidateRaw.isBlank()) continue
            val originUrl = when {
                candidateRaw.startsWith("https://", ignoreCase = true) ||
                    candidateRaw.startsWith("http://", ignoreCase = true) -> candidateRaw
                nonWebSchemeRegex.containsMatchIn(candidateRaw) -> continue
                else -> "https://$candidateRaw"
            }
            val host = extractHost(originUrl)
            if (host.isBlank() || (!validHostRegex.matches(host) && host != "localhost")) continue

            val dedupeKey = "${host.lowercase(Locale.ROOT)}|${username.lowercase(Locale.ROOT)}"
            if (seenKeys.add(dedupeKey)) {
                imported.add(
                    ImportedCredential(
                        host = host,
                        originUrl = originUrl,
                        username = username,
                        password = password
                    )
                )
            }
        }
        return imported
    }

    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }

    private fun escapeCsvField(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    private fun unescapeHtml(text: String): String {
        return text
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }

    private fun stripTags(text: String): String = text.replace(htmlTagStripRegex, "")

    private fun isAllowedHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    private fun extractHost(url: String): String {
        return runCatching {
            val uri = URI(url)
            (uri.host ?: "").lowercase(Locale.ROOT).removePrefix("www.")
        }.getOrDefault("")
    }

    private data class FolderEvent(val name: String)
    private data class LinkEvent(val title: String, val url: String)
}
