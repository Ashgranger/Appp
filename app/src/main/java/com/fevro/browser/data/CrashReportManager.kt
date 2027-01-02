package com.fevro.browser.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.webkit.WebViewCompat
import com.fevro.browser.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class CrashReportKind(val label: String) {
    APP_CRASH("App Crash"),
    RENDERER_CRASH("Renderer Crash"),
    ANR("App Not Responding"),
    NON_FATAL("Non-Fatal"),
    DIAGNOSTIC("Diagnostic");

    companion object {
        fun fromNameOrDefault(raw: String?): CrashReportKind {
            return entries.firstOrNull { it.name == raw } ?: APP_CRASH
        }
    }
}

data class CrashReport(
    val id: String,
    val timestamp: Long,
    val kind: CrashReportKind,
    val exceptionClass: String,
    val message: String,
    val stackTrace: String,
    val threadName: String,
    val screenContext: String,
    val appVersion: String,
    val appVersionCode: Int,
    val androidVersion: String,
    val deviceModel: String,
    val userNote: String = "",
    val uploaded: Boolean = false,
    val acknowledged: Boolean = false
)

object CrashReportSanitizer {
    private val urlPattern = Regex("""(?i)\b(?:https?|ftp|file|content)://[^\s"'<>)\]]+""")
    private val emailPattern = Regex("""[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}""")
    private val secretParamPattern = Regex("""(?i)\b(token|password|passwd|pwd|secret|apikey|api_key|auth|authorization|cookie|session|bearer)\s*[:=]\s*[^\s,&;'"}\]]+""")

    fun sanitizeText(raw: String?, maxLength: Int): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = urlPattern.replace(raw, "[redacted-url]")
        cleaned = emailPattern.replace(cleaned, "[redacted-email]")
        cleaned = secretParamPattern.replace(cleaned) { match ->
            "${match.groupValues[1]}=[redacted]"
        }
        return cleaned.trim().take(maxLength)
    }

    fun sanitizeScreenContext(raw: String?): String {
        val cleaned = raw.orEmpty()
            .trim()
            .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
            .take(MAX_SCREEN_CONTEXT_LEN)
        return cleaned.ifBlank { "unknown" }
    }

    fun generateReportId(): String {
        val raw = UUID.randomUUID().toString().replace("-", "")
        return "cr_$raw"
    }

    const val MAX_EXCEPTION_CLASS_LEN = 200
    const val MAX_MESSAGE_LEN = 1000
    const val MAX_STACK_TRACE_LEN = 12_000
    const val MAX_THREAD_NAME_LEN = 128
    const val MAX_SCREEN_CONTEXT_LEN = 64
    const val MAX_USER_NOTE_LEN = 1000
}

/**
 * Privacy-first local crash & diagnostic capture manager for Fevro Browser.
 * - Installs a global Thread.UncaughtExceptionHandler at process startup.
 * - Captures uncaught crashes, WebView renderer crashes, Android 11+ system exit/ANR traces,
 *   non-fatal errors, and on-demand diagnostic snapshots.
 * - Strictly redacts URLs, emails, and auth tokens; never records Incognito browsing data.
 */
object CrashReportManager {

    private const val TAG = "CrashReportManager"
    private const val PREFS_NAME = "fevro_crash_reporter_v1"
    private const val KEY_ENABLED = "crash_reporting_enabled"
    private const val KEY_LAST_EXIT_TS = "last_imported_exit_ts"
    private const val REPORTS_DIR_NAME = "crash_reports"
    private const val EXPORTS_DIR_NAME = "exports"
    private const val MAX_STORED_REPORTS = 30

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var isInstalled: Boolean = false

    @Volatile
    private var reportingEnabled: Boolean = true

    @Volatile
    private var lastScreenContext: String = "launch"

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val lock = Any()

    private val _reportsFlow = MutableStateFlow<List<CrashReport>>(emptyList())
    val reportsFlow: StateFlow<List<CrashReport>> = _reportsFlow.asStateFlow()

    private val _pendingRecoveryReport = MutableStateFlow<CrashReport?>(null)
    val pendingRecoveryReport: StateFlow<CrashReport?> = _pendingRecoveryReport.asStateFlow()

    @Volatile
    var onCrashRecorded: ((kind: CrashReportKind, didCrash: Boolean) -> Unit)? = null

    fun install(context: Context) {
        synchronized(lock) {
            val ctx = context.applicationContext
            appContext = ctx
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            reportingEnabled = prefs.getBoolean(KEY_ENABLED, true)

            if (!isInstalled) {
                previousHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    handleUncaughtException(ctx, thread, throwable)
                    previousHandler?.uncaughtException(thread, throwable)
                }
                isInstalled = true
            }

            if (reportingEnabled) {
                importHistoricalSystemExitsLocked(ctx)
            }
            reloadReportsLocked(ctx)
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            reportingEnabled = enabled
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putBoolean(KEY_ENABLED, enabled)
                ?.apply()
            if (!enabled) {
                _pendingRecoveryReport.value = null
            } else {
                appContext?.let { reloadReportsLocked(it) }
            }
        }
    }

    fun isEnabled(): Boolean = reportingEnabled

    fun setLastScreenContext(screenName: String) {
        lastScreenContext = CrashReportSanitizer.sanitizeScreenContext(screenName)
    }

    fun recordNonFatal(throwable: Throwable, contextLabel: String = lastScreenContext): CrashReport? {
        val ctx = appContext ?: return null
        if (!reportingEnabled) return null
        return synchronized(lock) {
            val report = buildThrowableReport(
                kind = CrashReportKind.NON_FATAL,
                threadName = Thread.currentThread().name,
                throwable = throwable,
                screenContext = contextLabel,
                acknowledged = true
            )
            persistReportLocked(ctx, report)
            reloadReportsLocked(ctx)
            report
        }
    }

    fun recordRendererCrash(
        didCrash: Boolean,
        rendererPriorityAtExit: Int? = null
    ): CrashReport? {
        val ctx = appContext ?: return null
        if (!reportingEnabled) return null
        return synchronized(lock) {
            val reason = if (didCrash) {
                "WebView renderer process crashed unexpectedly"
            } else {
                "WebView renderer process was terminated by Android (low memory)"
            }
            val trace = buildString {
                appendLine("WebView RenderProcessGone")
                appendLine("didCrash=$didCrash")
                if (rendererPriorityAtExit != null) {
                    appendLine("rendererPriorityAtExit=$rendererPriorityAtExit")
                }
                appendLine("screenContext=${CrashReportSanitizer.sanitizeScreenContext(lastScreenContext)}")
                appendLine("webViewPackage=${resolveWebViewVersion(ctx)}")
                appendLine(buildMemorySummary())
            }.trim()

            val report = CrashReport(
                id = CrashReportSanitizer.generateReportId(),
                timestamp = System.currentTimeMillis(),
                kind = CrashReportKind.RENDERER_CRASH,
                exceptionClass = if (didCrash) "WebViewRendererCrash" else "WebViewRendererKilled",
                message = reason,
                stackTrace = CrashReportSanitizer.sanitizeText(trace, CrashReportSanitizer.MAX_STACK_TRACE_LEN),
                threadName = Thread.currentThread().name.ifBlank { "main" }.take(CrashReportSanitizer.MAX_THREAD_NAME_LEN),
                screenContext = CrashReportSanitizer.sanitizeScreenContext(lastScreenContext),
                appVersion = BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32),
                appVersionCode = BuildConfig.VERSION_CODE.coerceAtLeast(1),
                androidVersion = buildAndroidVersion(),
                deviceModel = buildDeviceModel(),
                acknowledged = true
            )
            persistReportLocked(ctx, report)
            reloadReportsLocked(ctx)
            runCatching { onCrashRecorded?.invoke(CrashReportKind.RENDERER_CRASH, didCrash) }
            report
        }
    }

    fun recordDiagnosticSnapshot(
        context: Context,
        openTabsCount: Int,
        activeRuleCount: Int,
        isOnline: Boolean,
        note: String = ""
    ): CrashReport {
        val ctx = context.applicationContext
        appContext = ctx
        return synchronized(lock) {
            val summary = buildString {
                appendLine("Fevro Browser Diagnostic Snapshot")
                appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("OS: ${buildAndroidVersion()}")
                appendLine("Device: ${buildDeviceModel()}")
                appendLine("WebView: ${resolveWebViewVersion(ctx)}")
                appendLine("Screen: ${CrashReportSanitizer.sanitizeScreenContext(lastScreenContext)}")
                appendLine("Open tabs: $openTabsCount")
                appendLine("Shield rules loaded: $activeRuleCount")
                appendLine("Network online: $isOnline")
                appendLine(buildMemorySummary())
            }.trim()

            val report = CrashReport(
                id = CrashReportSanitizer.generateReportId(),
                timestamp = System.currentTimeMillis(),
                kind = CrashReportKind.DIAGNOSTIC,
                exceptionClass = "DiagnosticSnapshot",
                message = "Manual browser health and WebView diagnostic report",
                stackTrace = CrashReportSanitizer.sanitizeText(summary, CrashReportSanitizer.MAX_STACK_TRACE_LEN),
                threadName = Thread.currentThread().name.ifBlank { "main" }.take(CrashReportSanitizer.MAX_THREAD_NAME_LEN),
                screenContext = CrashReportSanitizer.sanitizeScreenContext(lastScreenContext),
                appVersion = BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32),
                appVersionCode = BuildConfig.VERSION_CODE.coerceAtLeast(1),
                androidVersion = buildAndroidVersion(),
                deviceModel = buildDeviceModel(),
                userNote = CrashReportSanitizer.sanitizeText(note, CrashReportSanitizer.MAX_USER_NOTE_LEN),
                acknowledged = true
            )
            persistReportLocked(ctx, report)
            reloadReportsLocked(ctx)
            report
        }
    }

    fun markUploaded(reportId: String, userNote: String? = null) {
        val ctx = appContext ?: return
        synchronized(lock) {
            val current = _reportsFlow.value.firstOrNull { it.id == reportId } ?: return
            val updated = current.copy(
                uploaded = true,
                acknowledged = true,
                userNote = if (userNote != null) {
                    CrashReportSanitizer.sanitizeText(userNote, CrashReportSanitizer.MAX_USER_NOTE_LEN)
                } else {
                    current.userNote
                }
            )
            persistReportLocked(ctx, updated)
            reloadReportsLocked(ctx)
        }
    }

    fun acknowledgeReport(reportId: String) {
        val ctx = appContext ?: return
        synchronized(lock) {
            val current = _reportsFlow.value.firstOrNull { it.id == reportId } ?: return
            if (!current.acknowledged) {
                persistReportLocked(ctx, current.copy(acknowledged = true))
                reloadReportsLocked(ctx)
            }
        }
    }

    fun deleteReport(reportId: String) {
        val ctx = appContext ?: return
        synchronized(lock) {
            runCatching { reportFile(ctx, reportId).delete() }
            reloadReportsLocked(ctx)
        }
    }

    fun clearAllReports() {
        val ctx = appContext ?: return
        synchronized(lock) {
            runCatching {
                reportsDir(ctx).listFiles()?.forEach { file ->
                    if (file.isFile) file.delete()
                }
                exportsDir(ctx).listFiles()?.forEach { file ->
                    if (file.isFile) file.delete()
                }
            }
            _reportsFlow.value = emptyList()
            _pendingRecoveryReport.value = null
        }
    }

    fun formatAsShareableText(report: CrashReport): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        return buildString {
            appendLine("=== Fevro Browser Crash Report ===")
            appendLine("Report ID: ${report.id}")
            appendLine("Type: ${report.kind.label}")
            appendLine("Timestamp: ${dateFmt.format(Date(report.timestamp))}")
            appendLine("App Version: ${report.appVersion} (${report.appVersionCode})")
            appendLine("OS: ${report.androidVersion}")
            appendLine("Device: ${report.deviceModel}")
            appendLine("Thread: ${report.threadName}")
            appendLine("Screen: ${report.screenContext}")
            appendLine("Status: ${if (report.uploaded) "Sent" else "Saved locally"}")
            if (report.userNote.isNotBlank()) {
                appendLine("User Note: ${report.userNote}")
            }
            appendLine()
            appendLine("Exception: ${report.exceptionClass}")
            if (report.message.isNotBlank()) {
                appendLine("Summary: ${report.message}")
            }
            appendLine()
            appendLine("Details / Stack Trace:")
            appendLine(report.stackTrace)
        }
    }

    fun writeShareableReportFile(context: Context, report: CrashReport): File? {
        return runCatching {
            val dir = exportsDir(context.applicationContext)
            val safeId = report.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "fevro_crash_$safeId.txt")
            file.writeText(formatAsShareableText(report), Charsets.UTF_8)
            file
        }.onFailure { err ->
            Log.e(TAG, "Unable to write exportable crash report file", err)
        }.getOrNull()
    }

    private fun handleUncaughtException(context: Context, thread: Thread, throwable: Throwable) {
        if (!reportingEnabled) return
        runCatching {
            synchronized(lock) {
                val report = buildThrowableReport(
                    kind = CrashReportKind.APP_CRASH,
                    threadName = thread.name,
                    throwable = throwable,
                    screenContext = lastScreenContext,
                    acknowledged = false
                )
                persistReportLocked(context, report)
            }
            runCatching { onCrashRecorded?.invoke(CrashReportKind.APP_CRASH, true) }
        }
    }

    private fun buildThrowableReport(
        kind: CrashReportKind,
        threadName: String,
        throwable: Throwable,
        screenContext: String,
        acknowledged: Boolean
    ): CrashReport {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val rawTrace = sw.toString().ifBlank { "${throwable.javaClass.name}: ${throwable.message.orEmpty()}" }
        val sanitizedTrace = CrashReportSanitizer.sanitizeText(
            rawTrace,
            CrashReportSanitizer.MAX_STACK_TRACE_LEN
        ).ifBlank { "No stack trace available" }

        val exceptionClass = throwable.javaClass.name
            .ifBlank { "Throwable" }
            .take(CrashReportSanitizer.MAX_EXCEPTION_CLASS_LEN)

        val message = CrashReportSanitizer.sanitizeText(
            throwable.localizedMessage ?: throwable.message ?: "",
            CrashReportSanitizer.MAX_MESSAGE_LEN
        )

        return CrashReport(
            id = CrashReportSanitizer.generateReportId(),
            timestamp = System.currentTimeMillis(),
            kind = kind,
            exceptionClass = exceptionClass,
            message = message,
            stackTrace = sanitizedTrace,
            threadName = threadName.ifBlank { "unknown" }.take(CrashReportSanitizer.MAX_THREAD_NAME_LEN),
            screenContext = CrashReportSanitizer.sanitizeScreenContext(screenContext),
            appVersion = BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32),
            appVersionCode = BuildConfig.VERSION_CODE.coerceAtLeast(1),
            androidVersion = buildAndroidVersion(),
            deviceModel = buildDeviceModel(),
            acknowledged = acknowledged
        )
    }

    private fun importHistoricalSystemExitsLocked(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        Api30ExitHistory.import(context)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private object Api30ExitHistory {
        fun import(context: Context) {
            runCatching {
                val activityManager = context.getSystemService(ActivityManager::class.java) ?: return
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastProcessedTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
                val existingReports = readAllReportsLocked(context)

                val exits = activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                var maxSeenTs = lastProcessedTs

                for (exit in exits) {
                    val exitTs = exit.timestamp
                    if (exitTs <= lastProcessedTs) continue
                    if (exitTs > maxSeenTs) maxSeenTs = exitTs

                    val kind = when (exit.reason) {
                        ApplicationExitInfo.REASON_ANR -> CrashReportKind.ANR
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> CrashReportKind.APP_CRASH
                        ApplicationExitInfo.REASON_CRASH -> CrashReportKind.APP_CRASH
                        else -> continue
                    }

                    // Skip if our JVM uncaught handler already persisted a report within 6 seconds of this exit
                    val alreadyCaptured = existingReports.any { existing ->
                        kotlin.math.abs(existing.timestamp - exitTs) < 6_000L
                    }
                    if (alreadyCaptured) continue

                    val traceExcerpt = runCatching {
                        exit.traceInputStream?.bufferedReader()?.use { reader ->
                            val sb = StringBuilder()
                            val buf = CharArray(2048)
                            var remaining = CrashReportSanitizer.MAX_STACK_TRACE_LEN
                            while (remaining > 0) {
                                val read = reader.read(buf, 0, minOf(buf.size, remaining))
                                if (read <= 0) break
                                sb.append(buf, 0, read)
                                remaining -= read
                            }
                            sb.toString()
                        }
                    }.getOrNull().orEmpty()

                    val title = when (exit.reason) {
                        ApplicationExitInfo.REASON_ANR -> "SystemANR"
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> "NativeProcessCrash"
                        else -> "SystemProcessCrash"
                    }
                    val description = CrashReportSanitizer.sanitizeText(
                        exit.description ?: "Process exited with status ${exit.status}",
                        CrashReportSanitizer.MAX_MESSAGE_LEN
                    )
                    val fullTrace = CrashReportSanitizer.sanitizeText(
                        traceExcerpt.ifBlank {
                            "System exit reason=${exit.reason}, status=${exit.status}, importance=${exit.importance}, pssKb=${exit.pss}, rssKb=${exit.rss}\n$description"
                        },
                        CrashReportSanitizer.MAX_STACK_TRACE_LEN
                    ).ifBlank { "System exit reason=${exit.reason}" }

                    val report = CrashReport(
                        id = CrashReportSanitizer.generateReportId(),
                        timestamp = exitTs,
                        kind = kind,
                        exceptionClass = title,
                        message = description,
                        stackTrace = fullTrace,
                        threadName = "system",
                        screenContext = "system_exit",
                        appVersion = BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32),
                        appVersionCode = BuildConfig.VERSION_CODE.coerceAtLeast(1),
                        androidVersion = buildAndroidVersion(),
                        deviceModel = buildDeviceModel(),
                        acknowledged = kind != CrashReportKind.APP_CRASH && kind != CrashReportKind.ANR
                    )
                    persistReportLocked(context, report)
                }

                if (maxSeenTs > lastProcessedTs) {
                    prefs.edit().putLong(KEY_LAST_EXIT_TS, maxSeenTs).apply()
                }
            }
        }
    }

    private fun reportsDir(context: Context): File {
        return File(context.filesDir, REPORTS_DIR_NAME).apply { mkdirs() }
    }

    private fun exportsDir(context: Context): File {
        return File(reportsDir(context), EXPORTS_DIR_NAME).apply { mkdirs() }
    }

    private fun reportFile(context: Context, id: String): File {
        val safeName = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(reportsDir(context), "$safeName.json")
    }

    private fun persistReportLocked(context: Context, report: CrashReport) {
        val obj = JSONObject().apply {
            put("id", report.id)
            put("timestamp", report.timestamp)
            put("kind", report.kind.name)
            put("exceptionClass", report.exceptionClass)
            put("message", report.message)
            put("stackTrace", report.stackTrace)
            put("threadName", report.threadName)
            put("screenContext", report.screenContext)
            put("appVersion", report.appVersion)
            put("appVersionCode", report.appVersionCode)
            put("androidVersion", report.androidVersion)
            put("deviceModel", report.deviceModel)
            put("userNote", report.userNote)
            put("uploaded", report.uploaded)
            put("acknowledged", report.acknowledged)
        }
        val file = reportFile(context, report.id)
        file.writeText(obj.toString(), Charsets.UTF_8)
        pruneOldReportsLocked(context)
    }

    private fun pruneOldReportsLocked(context: Context) {
        val files = reportsDir(context)
            .listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        if (files.size > MAX_STORED_REPORTS) {
            files.drop(MAX_STORED_REPORTS).forEach { runCatching { it.delete() } }
        }
    }

    private fun readAllReportsLocked(context: Context): List<CrashReport> {
        val files = reportsDir(context)
            .listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val obj = JSONObject(file.readText(Charsets.UTF_8))
                CrashReport(
                    id = obj.optString("id").ifBlank { file.nameWithoutExtension },
                    timestamp = obj.optLong("timestamp", file.lastModified()),
                    kind = CrashReportKind.fromNameOrDefault(obj.optString("kind")),
                    exceptionClass = obj.optString("exceptionClass", "UnknownException"),
                    message = obj.optString("message", ""),
                    stackTrace = obj.optString("stackTrace", "No stack trace"),
                    threadName = obj.optString("threadName", "main"),
                    screenContext = obj.optString("screenContext", "unknown"),
                    appVersion = obj.optString("appVersion", BuildConfig.VERSION_NAME),
                    appVersionCode = obj.optInt("appVersionCode", BuildConfig.VERSION_CODE).coerceAtLeast(1),
                    androidVersion = obj.optString("androidVersion", buildAndroidVersion()),
                    deviceModel = obj.optString("deviceModel", buildDeviceModel()),
                    userNote = obj.optString("userNote", ""),
                    uploaded = obj.optBoolean("uploaded", false),
                    acknowledged = obj.optBoolean("acknowledged", true)
                )
            }.getOrNull()
        }.sortedByDescending { it.timestamp }
    }

    private fun reloadReportsLocked(context: Context) {
        val reports = readAllReportsLocked(context)
        _reportsFlow.value = reports
        _pendingRecoveryReport.value = if (reportingEnabled) {
            reports.firstOrNull { !it.acknowledged && (it.kind == CrashReportKind.APP_CRASH || it.kind == CrashReportKind.ANR) }
        } else {
            null
        }
    }

    private fun buildAndroidVersion(): String {
        val release = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "?"
        return "Android $release (API ${Build.VERSION.SDK_INT})".take(64)
    }

    private fun buildDeviceModel(): String {
        val mfg = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val combined = if (model.startsWith(mfg, ignoreCase = true)) model else "$mfg $model".trim()
        return combined.ifBlank { "Android Device" }.take(96)
    }

    private fun resolveWebViewVersion(context: Context): String {
        return runCatching {
            val pkg = WebViewCompat.getCurrentWebViewPackage(context)
            if (pkg != null) "${pkg.packageName} ${pkg.versionName}" else "Unknown"
        }.getOrDefault("Unknown")
    }

    private fun buildMemorySummary(): String {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val maxMb = rt.maxMemory() / (1024L * 1024L)
        return "JVM heap: ${usedMb}MB / ${maxMb}MB"
    }
}
