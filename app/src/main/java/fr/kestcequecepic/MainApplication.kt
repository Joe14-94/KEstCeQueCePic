package fr.kestcequecepic

import android.app.Application
import fr.kestcequecepic.core.CrashJournal

/** Point d'entrée processus : installe le journal de plantage local. */
class MainApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashJournal.install(this)
    }
}
