package fr.kestcequecepic.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import fr.kestcequecepic.core.ReleaseInfo
import java.util.Locale

/** Fenêtre « Nouvelle version disponible » (vérification GitHub opt-in). */
@Composable
fun UpdateDialog(
    release: ReleaseInfo,
    installedVersion: String,
    onDismiss: (ignoreThisVersion: Boolean) -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { onDismiss(false) },
        title = { Text("Nouvelle version ${release.versionName}") },
        text = {
            Column {
                Text(
                    release.title,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    "Installée : $installedVersion" +
                        (release.apkSizeBytes?.let { " · APK : %.0f Mo".format(Locale.FRANCE, it / 1e6) } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF7FD4A8),
                )
                Text(
                    "La page de la version s'ouvre dans votre navigateur : téléchargez " +
                        "l'APK puis installez-le par-dessus (favoris et réglages conservés).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)))
                }
                onDismiss(false)
            }) { Text("Télécharger") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDismiss(true) }) { Text("Ignorer") }
                TextButton(onClick = { onDismiss(false) }) { Text("Plus tard") }
            }
        },
    )
}
