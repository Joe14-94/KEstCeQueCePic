package fr.kestcequecepic.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.kestcequecepic.data.FavPoint
import org.json.JSONArray
import org.json.JSONObject

/** Stockage local des reglages (DataStore, fichier prive, hors-ligne). */
val Context.settingsStore by preferencesDataStore(name = "settings")

object SettingsKeys {
    val MANUAL_ENABLED = booleanPreferencesKey("manual_enabled")
    val MANUAL_LAT = doublePreferencesKey("manual_lat")
    val MANUAL_LON = doublePreferencesKey("manual_lon")
    val MANUAL_ALT_M = floatPreferencesKey("manual_alt_m")
    val LABEL_DENSITY = intPreferencesKey("label_density") // 0 peu, 1 normal, 2 beaucoup
    val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val MAX_BRIGHTNESS = booleanPreferencesKey("max_brightness")
    val COMPASS_OFFSET_DEG = floatPreferencesKey("compass_offset_deg")
    val NAME_LANGUAGE = intPreferencesKey("name_language") // 0 = local, 1 = francais
    val BARO_ALTITUDE = booleanPreferencesKey("baro_altitude") // active par defaut si capteur
    val PERMISSIONS_ASKED = booleanPreferencesKey("permissions_asked")
    val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
    val FAVORITES_JSON = stringPreferencesKey("favorites_json")
}

/** Enregistre la position manuelle (ou desactive son usage). */
suspend fun Context.setManualPosition(enabled: Boolean, lat: Double, lon: Double, altM: Float) {
    settingsStore.edit { p ->
        p[SettingsKeys.MANUAL_ENABLED] = enabled
        p[SettingsKeys.MANUAL_LAT] = lat
        p[SettingsKeys.MANUAL_LON] = lon
        p[SettingsKeys.MANUAL_ALT_M] = altM
    }
}

/** Met a jour les reglages d'interface (valeur null = inchangee). */
suspend fun Context.setUiSettings(
    labelDensity: Int? = null,
    keepScreenOn: Boolean? = null,
    maxBrightness: Boolean? = null,
    compassOffsetDeg: Double? = null,
    nameLanguage: Int? = null,
    useBaroAltitude: Boolean? = null,
) {
    settingsStore.edit { p ->
        labelDensity?.let { p[SettingsKeys.LABEL_DENSITY] = it }
        keepScreenOn?.let { p[SettingsKeys.KEEP_SCREEN_ON] = it }
        maxBrightness?.let { p[SettingsKeys.MAX_BRIGHTNESS] = it }
        compassOffsetDeg?.let { p[SettingsKeys.COMPASS_OFFSET_DEG] = it.toFloat() }
        nameLanguage?.let { p[SettingsKeys.NAME_LANGUAGE] = it }
        useBaroAltitude?.let { p[SettingsKeys.BARO_ALTITUDE] = it }
    }
}

/** Serialisation des favoris/waypoints (org.json, embarque dans Android). */
fun favoritesToJson(points: List<FavPoint>): String {
    val array = JSONArray()
    for (p in points) {
        array.put(
            JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("lat", p.latDeg)
                .put("lon", p.lonDeg)
                .put("ele", p.eleM)
                .put("custom", p.custom),
        )
    }
    return array.toString()
}

fun favoritesFromJson(json: String): List<FavPoint> = runCatching {
    val array = JSONArray(json)
    buildList {
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            add(
                FavPoint(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    latDeg = o.getDouble("lat"),
                    lonDeg = o.getDouble("lon"),
                    eleM = o.optInt("ele", 0),
                    custom = o.optBoolean("custom", false),
                ),
            )
        }
    }
}.getOrDefault(emptyList())

suspend fun Context.setFavoritesJson(json: String) {
    settingsStore.edit { p -> p[SettingsKeys.FAVORITES_JSON] = json }
}
