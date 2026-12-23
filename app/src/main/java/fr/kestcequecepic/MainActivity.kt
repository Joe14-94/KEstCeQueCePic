package fr.kestcequecepic

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import fr.kestcequecepic.core.CrashJournal
import fr.kestcequecepic.ui.KApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Boîte noire : si le lancement précédent a planté, on affiche SON
        // RAPPORT AVANT TOUT — écran minimaliste sans Compose (incassable),
        // pour que le plantage soit lisible et rapportable sans adb.
        if (CrashJournal.hasPendingReport(this)) {
            showPendingCrashReport()
            return
        }

        // Icônes système CLAIRES : l'app est toujours sombre. Le mode automatique les
        // mettait en noir sur fond sombre quand le téléphone est en thème clair.
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        setContent {
            KApp()
        }
    }

    private fun showPendingCrashReport() {
        val report = CrashJournal.lastReport(this) ?: "(rapport vide)"

        val title = TextView(this).apply {
            text = "KEstCeQueCePic a rencontré un problème au lancement précédent.\n\n" +
                "VOUS POUVEZ AIDER : copiez le texte ci-dessous (appui long) et " +
                "rapportez-le — il contient la cause exacte du plantage.\n"
            setTextColor(0xFF7FD4A8.toInt())
            setPadding(48, 48, 48, 24)
            textSize = 15f
        }

        val reportText = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            text = report
            setTextColor(0xFFE2EDE9.toInt())
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(48, 24, 48, 48)
        }

        val button = Button(this).apply {
            text = "Continuer quand même"
            setOnClickListener {
                CrashJournal.clearPending(this@MainActivity)
                recreate()
            }
        }

        val scroll = ScrollView(this).apply {
            addView(reportText)
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1418.toInt())
            addView(title)
            addView(
                scroll,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f,
                ),
            )
            addView(
                button,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { gravity = Gravity.BOTTOM },
            )
        }

        setContentView(layout)
    }
}
