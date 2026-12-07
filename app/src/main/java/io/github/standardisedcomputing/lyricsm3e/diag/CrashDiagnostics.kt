package io.github.standardisedcomputing.lyricsm3e.diag

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/** One breadcrumb: a timestamped, PII-free diagnostic note (see DEBUGGING.md). */
data class Breadcrumb(
    val timestampEpochMs: Long,
    val tag: String,
    val message: String,
)

/** Bounded ring buffer; synchronized because crash handlers run on any thread. */
class BreadcrumbBuffer(
    private val maxSize: Int = 100,
) {
    private val entries = ArrayDeque<Breadcrumb>()

    @Synchronized
    fun add(breadcrumb: Breadcrumb) {
        entries.addLast(breadcrumb)
        while (entries.size > maxSize) entries.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<Breadcrumb> = entries.toList()
}

data class CrashReport(
    val timestampEpochMs: Long,
    val appId: String,
    val versionName: String?,
    val versionCode: Long,
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidVersion: String?,
    val sdkInt: Int,
    val threadName: String,
    val throwable: Throwable,
    val breadcrumbs: List<Breadcrumb> = emptyList(),
)

object CrashReportFormatter {

    fun format(report: CrashReport): String {
        val stackTrace = StringWriter().also { writer ->
            PrintWriter(writer).use { report.throwable.printStackTrace(it) }
        }.toString()
        return buildString {
            appendLine("=== Lyrics M3E crash report ===")
            appendLine("timestamp: ${Instant.ofEpochMilli(report.timestampEpochMs)}")
            appendLine("app: ${report.appId} ${report.versionName ?: "?"} (${report.versionCode})")
            appendLine("device: ${report.deviceManufacturer} ${report.deviceModel}")
            appendLine("android: ${report.androidVersion ?: "?"} (SDK ${report.sdkInt})")
            appendLine("thread: ${report.threadName}")
            appendLine()
            appendLine("--- exception ---")
            appendLine(stackTrace.trimEnd())
            appendLine()
            appendLine("--- breadcrumbs (oldest first) ---")
            if (report.breadcrumbs.isEmpty()) {
                appendLine("(none)")
            } else {
                report.breadcrumbs.forEach { breadcrumb ->
                    appendLine(
                        "${Instant.ofEpochMilli(breadcrumb.timestampEpochMs)} " +
                            "[${breadcrumb.tag}] ${breadcrumb.message}",
                    )
                }
            }
        }
    }
}

object CrashFileStore {

    const val CRASH_DIR_NAME = "crashes"
    const val LATEST_FILE_NAME = "latest_crash.txt"

    fun write(
        directory: File,
        report: CrashReport,
    ): File {
        directory.mkdirs()
        val content = CrashReportFormatter.format(report)
        val file = File(directory, "crash_${report.timestampEpochMs}.txt")
        file.writeText(content)
        File(directory, LATEST_FILE_NAME).writeText(content)
        return file
    }

    fun list(directory: File): List<File> =
        directory.listFiles { file -> file.name.startsWith("crash_") && file.name.endsWith(".txt") }
            ?.sortedByDescending { it.name }
            .orEmpty()

    fun readLatest(directory: File): String? =
        File(directory, LATEST_FILE_NAME).takeIf { it.exists() }?.readText()
}
