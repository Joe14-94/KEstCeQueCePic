package fr.kestcequecepic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.kestcequecepic.data.AppVersion

/**
 * « Quoi de neuf » : presente automatiquement les ameliorations d'une version
 * nouvellement installee (changelog embarque — aucun reseau requis).
 */
@Composable
fun WhatsNewDialog(
    version: AppVersion,
    isFirstInstall: Boolean,
    onDismiss: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isFirstInstall) {
                    "Bienvenue dans KEstCeQueCePic"
                } else {
                    "KEstCeQueCePic a été mis à jour"
                },
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "Version ${version.versionName} · ${version.date}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF7FD4A8),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    version.headline,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                version.improvements.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    ) {
                        Text("•  ", color = Color(0xFF7FD4A8))
                        Text(item, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Continuer") }
        },
        dismissButton = {
            TextButton(onClick = onOpenHistory) { Text("Historique complet") }
        },
    )
}
