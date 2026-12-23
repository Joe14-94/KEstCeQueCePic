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
    private const val FLAG_FILE = "PENDING.flag"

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
        // Drapeau : au prochain lancement, l'app affichera CE rapport d'abord
        // (ecran minimaliste sans Compose — voir MainActivity).
        File(dir, FLAG_FILE).writeText("1")
        // Purge : ne garde que les MAX_REPORTS plus récents.
        dir.listFiles()
            ?.filter { it.name != FLAG_FILE }
            ?.sortedByDescending { it.name }
            ?.drop(MAX_REPORTS)
            ?.forEach { it.delete() }
    }

    /** Vrai si un plantage non encore consulté attend. */
    fun hasPendingReport(context: Context): Boolean =
        File(File(context.filesDir, "crash"), FLAG_FILE).exists()

    /** L'utilisateur a vu le rapport : reprise normale au prochain lancement. */
    fun clearPending(context: Context) {
        runCatching { File(File(context.filesDir, "crash"), FLAG_FILE).delete() }
    }

    /** Début du rapport, plus les causes : la vraie origine est souvent plus bas dans la pile. */
    internal fun excerpt(report: String): String {
        val lines = report.lines()
        val causes = lines.drop(MAX_EXCERPT_LINES).withIndex()
            .filter { it.value.startsWith("Caused by") }
            .flatMap { lines.drop(MAX_EXCERPT_LINES + it.index).take(4) }
        return (lines.take(MAX_EXCERPT_LINES) + causes).joinToString("\n")
    }

    /** Extrait du dernier plantage (null si aucun). Pour affichage À propos. */
    fun lastReport(context: Context): String? = runCatching {
        val dir = File(context.filesDir, "crash")
        val last = dir.listFiles()?.maxByOrNull { it.name } ?: return null
        excerpt(last.readText())
    }.getOrNull()
}
