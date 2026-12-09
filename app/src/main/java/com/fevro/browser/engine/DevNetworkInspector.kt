package com.fevro.browser.engine

import java.util.UUID

enum class DevNetworkResourceType(val label: String) {
    DOCUMENT("Doc"),
    SCRIPT("JS"),
    STYLESHEET("CSS"),
    IMAGE("Img"),
    MEDIA("Media"),
    FONT("Font"),
    XHR("XHR"),
    OTHER("Other")
}

enum class DevNetworkOutcome(val label: String) {
    ALLOWED("Allowed"),
    BLOCKED_TRACKER("Blocked"),
    BLOCKED_SCHEME("Forbidden")
}

data class DevNetworkEntry(
    val id: String = UUID.randomUUID().toString(),
    val method: String = "GET",
    val url: String,
    val host: String,
    val path: String,
    val resourceType: DevNetworkResourceType,
    val outcome: DevNetworkOutcome,
    val isThirdParty: Boolean,
    val reason: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

object DevNetworkClassifier {

    fun classifyResourceType(url: String, isMainFrame: Boolean, acceptHeader: String? = null): DevNetworkResourceType {
        if (isMainFrame) return DevNetworkResourceType.DOCUMENT
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()
        val accept = acceptHeader.orEmpty().lowercase()

        return when {
            cleanPath.endsWith(".js") || cleanPath.endsWith(".mjs") || cleanPath.endsWith(".cjs") ->
                DevNetworkResourceType.SCRIPT
            cleanPath.endsWith(".css") || accept.contains("text/css") ->
                DevNetworkResourceType.STYLESHEET
            cleanPath.endsWith(".png") || cleanPath.endsWith(".jpg") || cleanPath.endsWith(".jpeg") ||
                cleanPath.endsWith(".webp") || cleanPath.endsWith(".gif") || cleanPath.endsWith(".svg") ||
                cleanPath.endsWith(".ico") || cleanPath.endsWith(".avif") || accept.startsWith("image/") ->
                DevNetworkResourceType.IMAGE
            cleanPath.endsWith(".mp4") || cleanPath.endsWith(".webm") || cleanPath.endsWith(".m3u8") ||
                cleanPath.endsWith(".mpd") || cleanPath.endsWith(".mp3") || cleanPath.endsWith(".ogg") ||
                cleanPath.endsWith(".m4a") || cleanPath.endsWith(".ts") ->
                DevNetworkResourceType.MEDIA
            cleanPath.endsWith(".woff2") || cleanPath.endsWith(".woff") || cleanPath.endsWith(".ttf") ||
                cleanPath.endsWith(".otf") ->
                DevNetworkResourceType.FONT
            cleanPath.contains("/api/") || cleanPath.contains("/graphql") || cleanPath.endsWith(".json") ||
                accept.contains("application/json") ->
                DevNetworkResourceType.XHR
            else -> DevNetworkResourceType.OTHER
        }
    }

    fun isThirdParty(requestHost: String, pageHost: String?): Boolean {
        val req = requestHost.trim().lowercase().removePrefix("www.")
        val page = pageHost.orEmpty().trim().lowercase().removePrefix("www.")
        if (req.isEmpty() || page.isEmpty()) return false
        if (req == page) return false
        val reqRoot = registrableDomain(req)
        val pageRoot = registrableDomain(page)
        return reqRoot != pageRoot
    }

    private fun registrableDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else host
    }

    fun buildCurlCommand(entry: DevNetworkEntry): String {
        val escapedUrl = entry.url.replace("'", "'\\''")
        return "curl -X ${entry.method.uppercase()} '$escapedUrl'"
    }

    fun extractDisplayPath(url: String): String {
        val withoutScheme = url.substringAfter("://", url)
        val slashIdx = withoutScheme.indexOf('/')
        return if (slashIdx >= 0) withoutScheme.substring(slashIdx).ifBlank { "/" } else "/"
    }
}
