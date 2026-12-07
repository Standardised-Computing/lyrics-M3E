package io.github.standardisedcomputing.lyricsm3e.diag

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import java.io.File
import kotlin.system.exitProcess

/**
 * Local-only crash diagnostics for developers/agents (docs/DEBUGGING.md).
 *
 * Installs an uncaught-exception handler that writes a report (stack trace,
 * device/app versions, recent breadcrumbs) to `files/crashes/` and then
 * delegates to the previous handler. Nothing is uploaded anywhere: there
 * is no analytics or backend in this app.
 *
 * Breadcrumb rule: short, PII-free event notes only (tags, outcome classes,
 * error codes). Never breadcrumb track titles, lyrics text, notification
 * content, or anything user-identifying.
 */
class CrashReporter(
    context: Context,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
) {
    private val appContext = context.applicationContext
    private val breadcrumbs = BreadcrumbBuffer()

    @Volatile
    private var installed = false

    fun breadcrumb(tag: String, message: String) {
        val safeMessage = message.replace('\n', ' ').take(MAX_MESSAGE_LENGTH)
        breadcrumbs.add(Breadcrumb(nowEpochMs(), tag, safeMessage))
    }

    fun install(): CrashReporter {
        if (installed) return this
        installed = true
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrashReport(thread, error) }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
        breadcrumb("app", "process started")
        return this
    }

    private fun writeCrashReport(thread: Thread, error: Throwable) {
        val version = runCatching {
            val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            info.versionName to info.longVersionCode
        }.getOrDefault(null to 0L)
        val report = CrashReport(
            timestampEpochMs = nowEpochMs(),
            appId = appContext.packageName,
            versionName = version.first,
            versionCode = version.second,
            deviceManufacturer = Build.MANUFACTURER ?: "unknown",
            deviceModel = Build.MODEL ?: "unknown",
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            threadName = thread.name,
            throwable = error,
            breadcrumbs = breadcrumbs.snapshot(),
        )
        CrashFileStore.write(File(appContext.filesDir, CrashFileStore.CRASH_DIR_NAME), report)
    }

    private companion object {
        const val MAX_MESSAGE_LENGTH = 300
    }
}
