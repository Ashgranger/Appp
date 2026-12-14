package com.fevro.browser.data

import android.content.Context
import com.fevro.browser.viewmodel.TabGroupColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class WorkspaceIcon(val label: String) {
    PERSONAL("Personal"),
    WORK("Work"),
    RESEARCH("Research"),
    DEV("Code"),
    SHOPPING("Shopping"),
    MEDIA("Media"),
    TRAVEL("Travel"),
    STAR("Favorites")
}

data class BrowserWorkspace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val color: TabGroupColor = TabGroupColor.COBALT,
    val icon: WorkspaceIcon = WorkspaceIcon.PERSONAL,
    val isDefault: Boolean = false,
    val autoSuspendOnSwitch: Boolean = false,
    val defaultHomeUrl: String = ""
) {
    companion object {
        const val DEFAULT_ID = "default"
        val DEFAULT = BrowserWorkspace(
            id = DEFAULT_ID,
            name = "Personal",
            color = TabGroupColor.COBALT,
            icon = WorkspaceIcon.PERSONAL,
            isDefault = true,
            autoSuspendOnSwitch = false,
            defaultHomeUrl = ""
        )
    }
}

/**
 * Persistent local store for named Browser Workspaces (Personal, Work, Research, Dev, etc.).
 * Stored inside app-private filesDir — zero permissions required.
 */
class WorkspaceStore(private val storageFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "workspaces_v1.json"))

    suspend fun loadWorkspaces(): List<BrowserWorkspace> = withContext(Dispatchers.IO) {
        loadWorkspacesSync()
    }

    fun loadWorkspacesSync(): List<BrowserWorkspace> {
        if (!storageFile.exists()) return listOf(BrowserWorkspace.DEFAULT)
        return runCatching {
            val raw = storageFile.readText()
            if (raw.isBlank()) return listOf(BrowserWorkspace.DEFAULT)
            val arr = JSONArray(raw)
            val loaded = buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val color = runCatching {
                        TabGroupColor.valueOf(obj.optString("color", TabGroupColor.COBALT.name))
                    }.getOrDefault(TabGroupColor.COBALT)
                    val icon = runCatching {
                        WorkspaceIcon.valueOf(obj.optString("icon", WorkspaceIcon.PERSONAL.name))
                    }.getOrDefault(WorkspaceIcon.PERSONAL)
                    val autoSuspendOnSwitch = obj.optBoolean("autoSuspendOnSwitch", false)
                    val defaultHomeUrl = normalizeWorkspaceUrl(obj.optString("defaultHomeUrl", ""))
                    add(
                        BrowserWorkspace(
                            id = id,
                            name = name.take(24),
                            color = color,
                            icon = icon,
                            isDefault = id == BrowserWorkspace.DEFAULT_ID,
                            autoSuspendOnSwitch = autoSuspendOnSwitch,
                            defaultHomeUrl = defaultHomeUrl
                        )
                    )
                }
            }
            ensureDefaultPresent(loaded)
        }.getOrDefault(listOf(BrowserWorkspace.DEFAULT))
    }

    suspend fun saveWorkspaces(workspaces: List<BrowserWorkspace>) = withContext(Dispatchers.IO) {
        saveWorkspacesSync(workspaces)
    }

    fun saveWorkspacesSync(workspaces: List<BrowserWorkspace>) {
        runCatching {
            val normalized = ensureDefaultPresent(workspaces)
            val arr = JSONArray()
            normalized.forEach { ws ->
                arr.put(
                    JSONObject().apply {
                        put("id", ws.id)
                        put("name", ws.name)
                        put("color", ws.color.name)
                        put("icon", ws.icon.name)
                        put("autoSuspendOnSwitch", ws.autoSuspendOnSwitch)
                        put("defaultHomeUrl", ws.defaultHomeUrl)
                    }
                )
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
        fun normalizeWorkspaceUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                trimmed.take(200)
            } else if (trimmed.contains('.') && !trimmed.contains(' ')) {
                "https://${trimmed.take(192)}"
            } else {
                ""
            }
        }

        fun ensureDefaultPresent(list: List<BrowserWorkspace>): List<BrowserWorkspace> {
            val hasDefault = list.any { it.id == BrowserWorkspace.DEFAULT_ID }
            return if (hasDefault) {
                list.map { if (it.id == BrowserWorkspace.DEFAULT_ID) it.copy(isDefault = true) else it.copy(isDefault = false) }
            } else {
                listOf(BrowserWorkspace.DEFAULT) + list.map { it.copy(isDefault = false) }
            }
        }

        fun createWorkspace(
            existing: List<BrowserWorkspace>,
            name: String,
            color: TabGroupColor,
            icon: WorkspaceIcon = WorkspaceIcon.PERSONAL,
            autoSuspendOnSwitch: Boolean = false,
            defaultHomeUrl: String = ""
        ): Pair<List<BrowserWorkspace>, BrowserWorkspace?> {
            val clean = name.trim().take(24)
            if (clean.isEmpty()) return ensureDefaultPresent(existing) to null
            val created = BrowserWorkspace(
                id = UUID.randomUUID().toString(),
                name = clean,
                color = color,
                icon = icon,
                isDefault = false,
                autoSuspendOnSwitch = autoSuspendOnSwitch,
                defaultHomeUrl = normalizeWorkspaceUrl(defaultHomeUrl)
            )
            return (ensureDefaultPresent(existing) + created) to created
        }

        fun updateWorkspace(
            existing: List<BrowserWorkspace>,
            id: String,
            name: String,
            color: TabGroupColor,
            icon: WorkspaceIcon,
            autoSuspendOnSwitch: Boolean? = null,
            defaultHomeUrl: String? = null
        ): List<BrowserWorkspace> {
            val clean = name.trim().take(24)
            return ensureDefaultPresent(
                existing.map { ws ->
                    if (ws.id == id) {
                        ws.copy(
                            name = clean.ifEmpty { ws.name },
                            color = color,
                            icon = icon,
                            autoSuspendOnSwitch = autoSuspendOnSwitch ?: ws.autoSuspendOnSwitch,
                            defaultHomeUrl = if (defaultHomeUrl != null) normalizeWorkspaceUrl(defaultHomeUrl) else ws.defaultHomeUrl
                        )
                    } else {
                        ws
                    }
                }
            )
        }

        fun deleteWorkspace(existing: List<BrowserWorkspace>, id: String): List<BrowserWorkspace> {
            if (id == BrowserWorkspace.DEFAULT_ID) return ensureDefaultPresent(existing)
            return ensureDefaultPresent(existing.filterNot { it.id == id })
        }
    }
}
