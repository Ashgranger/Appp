package com.fevro.browser.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

enum class UserScriptType(val label: String) {
    CSS("CSS"),
    JS("JavaScript")
}

data class UserScriptRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val hostPattern: String = "*",
    val type: UserScriptType = UserScriptType.CSS,
    val code: String,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

/**
 * Pure-Kotlin host matcher, injection script builder, and local JSON persistence
 * for per-site Custom CSS & Userscripts.
 */
class UserScriptStore(context: Context) {

    private val storeFile = File(context.filesDir, "fevro_userscripts_v1.json")

    fun loadRules(): List<UserScriptRule> {
        if (!storeFile.exists()) {
            val defaults = builtInPresets()
            saveRules(defaults)
            return defaults
        }
        val raw = runCatching { storeFile.readText(Charsets.UTF_8) }.getOrNull()
        val parsed = raw?.let { parseRulesJson(it) }
        if (parsed == null) {
            val defaults = builtInPresets()
            saveRules(defaults)
            return defaults
        }
        // Ensure built-in presets exist if upgraded
        val existingIds = parsed.mapTo(HashSet()) { it.id }
        val missingBuiltIns = builtInPresets().filter { it.id !in existingIds }
        return if (missingBuiltIns.isEmpty()) parsed else (parsed + missingBuiltIns).also { saveRules(it) }
    }

    fun saveRules(rules: List<UserScriptRule>) {
        runCatching {
            val json = serializeRulesJson(rules)
            val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(json, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        const val MAX_CODE_CHARS = 16_384

        fun builtInPresets(): List<UserScriptRule> = listOf(
            UserScriptRule(
                id = "builtin_unlock_selection",
                name = "Unlock Text Selection & Copy",
                hostPattern = "*",
                type = UserScriptType.CSS,
                code = "* { -webkit-user-select: text !important; user-select: text !important; }",
                enabled = false,
                isBuiltIn = true
            ),
            UserScriptRule(
                id = "builtin_hide_sticky_bars",
                name = "Hide Sticky Headers & Banners",
                hostPattern = "*",
                type = UserScriptType.CSS,
                code = "header[style*='fixed'], header[style*='sticky'], .sticky-header, .fixed-banner { position: static !important; }",
                enabled = false,
                isBuiltIn = true
            ),
            UserScriptRule(
                id = "builtin_high_contrast_links",
                name = "Underline & Highlight Links",
                hostPattern = "*",
                type = UserScriptType.CSS,
                code = "a[href] { text-decoration: underline !important; text-underline-offset: 2px !important; }",
                enabled = false,
                isBuiltIn = true
            ),
            UserScriptRule(
                id = "builtin_expand_details",
                name = "Auto-Expand Collapsed Details",
                hostPattern = "*",
                type = UserScriptType.JS,
                code = "document.querySelectorAll('details:not([open])').forEach(d => d.setAttribute('open', ''));",
                enabled = false,
                isBuiltIn = true
            )
        )

        /**
         * Matches host patterns:
         * - "*" matches every http/https host
         * - "*.example.com" matches "example.com" and any subdomain "a.example.com"
         * - "example.com" matches "example.com" or "www.example.com"
         * - Comma-separated lists like "github.com, *.wikipedia.org" are supported.
         */
        fun matchesHost(pattern: String, rawHost: String): Boolean {
            val host = rawHost.trim().lowercase(Locale.US).trimEnd('.')
            if (host.isEmpty()) return false
            val tokens = pattern.split(",").map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return false
            for (rawToken in tokens) {
                if (rawToken == "*") return true
                val cleaned = rawToken
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .substringBefore("/")
                    .trimEnd('.')
                if (cleaned.startsWith("*.")) {
                    val suffix = cleaned.removePrefix("*.")
                    if (suffix.isNotEmpty() && (host == suffix || host.endsWith(".$suffix"))) {
                        return true
                    }
                } else if (cleaned.isNotEmpty()) {
                    if (host == cleaned || host.removePrefix("www.") == cleaned.removePrefix("www.")) {
                        return true
                    }
                }
            }
            return false
        }

        /**
         * Builds a single safe IIFE script injecting all enabled CSS & JS rules matching [host].
         * Returns null if no rules match.
         */
        fun buildInjectionScript(rules: List<UserScriptRule>, host: String): String? {
            val matching = rules.filter { it.enabled && it.code.isNotBlank() && matchesHost(it.hostPattern, host) }
            if (matching.isEmpty()) return null

            val cssCombined = matching
                .filter { it.type == UserScriptType.CSS }
                .joinToString("\n") { it.code.take(MAX_CODE_CHARS) }
            val jsRules = matching.filter { it.type == UserScriptType.JS }

            val sb = StringBuilder()
            sb.append("(function(){")
            if (cssCombined.isNotBlank()) {
                val cssLiteral = JSONObject.quote(cssCombined)
                sb.append(
                    "try{" +
                        "var s=document.getElementById('__fevro_user_css');" +
                        "if(!s){s=document.createElement('style');s.id='__fevro_user_css';(document.head||document.documentElement).appendChild(s);}" +
                        "s.textContent=$cssLiteral;" +
                        "}catch(e){}"
                )
            }
            jsRules.forEach { rule ->
                sb.append("try{")
                sb.append(rule.code.take(MAX_CODE_CHARS))
                sb.append("}catch(e){console.warn('[Fevro UserScript] '+(e&&e.message?e.message:e));}")
            }
            sb.append("})();")
            return sb.toString()
        }

        fun serializeRulesJson(rules: List<UserScriptRule>): String {
            val arr = JSONArray()
            rules.forEach { rule ->
                arr.put(
                    JSONObject().apply {
                        put("id", rule.id)
                        put("name", rule.name.take(80))
                        put("hostPattern", rule.hostPattern.take(200))
                        put("type", rule.type.name)
                        put("code", rule.code.take(MAX_CODE_CHARS))
                        put("enabled", rule.enabled)
                        put("isBuiltIn", rule.isBuiltIn)
                    }
                )
            }
            return JSONObject().put("version", 1).put("rules", arr).toString(2)
        }

        fun parseRulesJson(rawJson: String): List<UserScriptRule>? {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
            val arr = root.optJSONArray("rules") ?: return null
            val out = mutableListOf<UserScriptRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                val name = obj.optString("name", "").trim().take(80)
                val code = obj.optString("code", "").take(MAX_CODE_CHARS)
                if (name.isEmpty() || code.isBlank()) continue
                val hostPattern = obj.optString("hostPattern", "*").trim().ifBlank { "*" }.take(200)
                val type = runCatching { UserScriptType.valueOf(obj.optString("type", "CSS")) }
                    .getOrDefault(UserScriptType.CSS)
                out.add(
                    UserScriptRule(
                        id = id,
                        name = name,
                        hostPattern = hostPattern,
                        type = type,
                        code = code,
                        enabled = obj.optBoolean("enabled", true),
                        isBuiltIn = obj.optBoolean("isBuiltIn", false)
                    )
                )
            }
            return out
        }
    }
}
