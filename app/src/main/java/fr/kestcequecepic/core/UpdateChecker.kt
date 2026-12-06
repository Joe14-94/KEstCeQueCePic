package fr.kestcequecepic.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Version publiée sur GitHub (dernière release non brouillon, non pré-release). */
data class ReleaseInfo(
    val tag: String,          // « v0.7.2 »
    val versionName: String,  // « 0.7.2 »
    val title: String,
    val pageUrl: String,      // page de la release (lien ouvert dans le navigateur)
    val apkSizeBytes: Long?,  // taille de l'APK joint, si présent
)

/**
 * Vérification de nouvelle version — OPT-IN (désactivée par défaut).
 *
 * Une seule requête HTTPS GET anonyme vers l'API publique GitHub Releases :
 * aucun identifiant, aucune position, aucune donnée de l'appareil n'est envoyée
 * (en-têtes réduits au strict minimum). Rien ne se télécharge ni ne s'installe
 * tout seul : l'utilisateur est seulement prévenu et ouvre la page s'il le veut.
 */
object UpdateChecker {
    const val LATEST_RELEASE_API =
        "https://api.github.com/repos/Joe14-94/KEstCeQueCePic/releases/latest"

    /** Intervalle minimal entre deux vérifications automatiques. */
    const val AUTO_INTERVAL_MS = 24L * 3600 * 1000

    /** Bloquant (réseau) : appeler depuis Dispatchers.IO. */
    fun fetchLatest(): ReleaseInfo {
        val conn = URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "KEstCeQueCePic-update-check")
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) error("HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseRelease(body)
        } finally {
            conn.disconnect()
        }
    }

    fun parseRelease(json: String): ReleaseInfo {
        val o = JSONObject(json)
        val tag = o.getString("tag_name")
        val assets = o.optJSONArray("assets")
        var apkSize: Long? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkSize = a.optLong("size").takeIf { it > 0 }
                    break
                }
            }
        }
        return ReleaseInfo(
            tag = tag,
            versionName = tag.trimStart('v', 'V'),
            title = o.optString("name").ifBlank { tag },
            pageUrl = o.optString("html_url").ifBlank { "https://github.com/Joe14-94/KEstCeQueCePic/releases" },
            apkSizeBytes = apkSize,
        )
    }

    /** « v0.7.10 » -> [0, 7, 10] ; suffixes (-beta…) ignorés. */
    fun parseVersion(v: String): List<Int> =
        v.trim().trimStart('v', 'V')
            .substringBefore('-').substringBefore('+').substringBefore(' ')
            .split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** Vrai si [remote] est strictement plus récente que [installed] (comparaison numérique). */
    fun isNewer(remote: String, installed: String): Boolean {
        val r = parseVersion(remote)
        val l = parseVersion(installed)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}
