package fr.kestcequecepic.core

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal de plantage 100 % LOCAL : capture la pile d'appel de tout plantage
 * dans filesDir/crash/, garde les 3 derniers. Lisible dans À propos —
 * l'utilisateur peut le rapporter sans adb ni connexion.
 */
object CrashJournal {

    private const val MAX_REPORTS = 3
    private const val MAX_EXCERPT_LINES = 25

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { write(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun write(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, "crash").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "crash_$stamp.txt")
        val trace = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()
        file.writeText(
            """
            |date: $stamp
            |thread: ${thread.name}
            |version: ${runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrDefault("?")}
            |android: ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.MODEL})
            |$trace
            """.trimMargin(),
        )
        // Purge : ne garde que les MAX_REPORTS plus récents.
        dir.listFiles()
            ?.sortedByDescending { it.name }
            ?.drop(MAX_REPORTS)
            ?.forEach { it.delete() }
    }

    /** Extrait du dernier plantage (null si aucun). Pour affichage À propos. */
    fun lastReport(context: Context): String? = runCatching {
        val dir = File(context.filesDir, "crash")
        val last = dir.listFiles()?.maxByOrNull { it.name } ?: return null
        last.readText().lineSequence().take(MAX_EXCERPT_LINES).joinToString("\n")
    }.getOrNull()
}
