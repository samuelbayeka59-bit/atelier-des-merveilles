package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Looper
import android.os.Process
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

class AtelierApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (!isCrashProcess(base)) {
            installCrashHandler(base)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!isCrashProcess(this)) {
            installCrashHandler(this)
        }
    }

    private fun isCrashProcess(context: Context): Boolean = runCatching {
        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        processName?.endsWith(":crash") == true
    }.getOrDefault(false)

    private fun installCrashHandler(context: Context) {
        val current = Thread.getDefaultUncaughtExceptionHandler()
        if (current is AtelierCrashHandler) return
        Thread.setDefaultUncaughtExceptionHandler(
            AtelierCrashHandler(applicationContextOrBase = context, previous = current)
        )
    }

    private class AtelierCrashHandler(
        private val applicationContextOrBase: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {

        @Volatile
        private var handlingFatalCrash = false

        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            val isMainThread = runCatching {
                Looper.getMainLooper()?.thread === thread
            }.getOrDefault(true)
            val uiStarted = isMainUiStarted

            val report = buildReport(thread, isMainThread, uiStarted, throwable)
            Log.e(TAG, report)

            // Non-main background thread after UI started (e.g. AdMob / GMS / WorkManager / TTS):
            // record the error and keep the game alive instead of killing the process.
            if (!isMainThread && uiStarted) {
                runCatching {
                    val dir = applicationContextOrBase.filesDir
                    if (dir != null) {
                        File(dir, BG_ERROR_FILE).writeText(report.take(12_000))
                    }
                }
                return
            }

            if (handlingFatalCrash) {
                previous?.uncaughtException(thread, throwable)
                return
            }
            handlingFatalCrash = true

            runCatching {
                val dir = applicationContextOrBase.filesDir
                if (dir != null) {
                    File(dir, CRASH_FILE).writeText(report.take(16_000))
                }
            }

            val launched = runCatching {
                val intent = Intent(applicationContextOrBase, StartupCrashActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
                    putExtra(StartupCrashActivity.EXTRA_REPORT, report.take(12_000))
                }
                applicationContextOrBase.startActivity(intent)
                true
            }.getOrDefault(false)

            if (launched) {
                runCatching { Thread.sleep(250L) }
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } else {
                previous?.uncaughtException(thread, throwable)
            }
        }

        private fun buildReport(
            thread: Thread,
            isMainThread: Boolean,
            uiStarted: Boolean,
            throwable: Throwable
        ): String {
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            throwable.printStackTrace(pw)
            pw.flush()
            return buildString {
                appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.SUPPORTED_ABIS.joinToString()})")
                appendLine("Thread: ${thread.name} (main=$isMainThread, uiStarted=$uiStarted)")
                appendLine("Error: ${throwable::class.java.name}: ${throwable.message}")
                appendLine()
                append(sw.toString())
            }
        }
    }

    companion object {
        private const val TAG = "AtelierCrashGuard"
        const val CRASH_FILE = "last_crash.txt"
        const val BG_ERROR_FILE = "last_bg_error.txt"
        const val SAFE_MODE_FILE = "safe_mode.flag"

        @Volatile
        var isMainUiStarted: Boolean = false
            private set

        fun markUiStarted() {
            isMainUiStarted = true
        }

        fun isSafeModeEnabled(context: Context): Boolean = runCatching {
            val file = File(context.filesDir, SAFE_MODE_FILE)
            if (!file.exists()) return@runCatching false
            val lastUpdateMs = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            }.getOrDefault(0L)
            if (lastUpdateMs > 0L && file.lastModified() < lastUpdateMs) {
                file.delete()
                false
            } else {
                true
            }
        }.getOrDefault(false)

        fun setSafeModeEnabled(context: Context, enabled: Boolean) {
            runCatching {
                val file = File(context.filesDir, SAFE_MODE_FILE)
                if (enabled) {
                    file.writeText("1")
                } else if (file.exists()) {
                    file.delete()
                }
            }
        }
    }
}
