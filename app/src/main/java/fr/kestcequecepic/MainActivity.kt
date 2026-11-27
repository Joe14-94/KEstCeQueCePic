package fr.kestcequecepic

/*
 * KEstCeQueCePic — identifiez les sommets autour de vous, 100 % hors-ligne.
 * Copyright (C) 2026 Joe14-94
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version. See the LICENSE file.
 *
 * Données des sommets : © Les contributeurs OpenStreetMap (ODbL).
 */

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import fr.kestcequecepic.ui.KApp
import fr.kestcequecepic.ui.KApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KApp()
        }
    }
}
