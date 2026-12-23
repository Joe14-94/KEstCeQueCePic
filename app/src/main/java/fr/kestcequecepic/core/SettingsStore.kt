package fr.kestcequecepic.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    val CALIB_AZ_OFFSET_DEG = floatPreferencesKey("calib_az_offset_deg") // calibration par repere connu
    val CALIB_EL_OFFSET_DEG = floatPreferencesKey("calib_el_offset_deg") // idem, axe vertical
    val NAME_LANGUAGE = intPreferencesKey("name_language") // 0 = local, 1 = francais
    val BARO_ALTITUDE = booleanPreferencesKey("baro_altitude") // active par defaut si capteur
    val SHOW_SADDLES = booleanPreferencesKey("show_saddles") // afficher les cols
    val PACE_FLAT_KMH = floatPreferencesKey("pace_flat_kmh")
    val PACE_UP_MPH = floatPreferencesKey("pace_up_mph")
    val PACE_DOWN_MPH = floatPreferencesKey("pace_down_mph")
    val PACE_TERRAIN = floatPreferencesKey("pace_terrain_factor")
    val PACE_ETA_TECHNICAL = booleanPreferencesKey("pace_eta_technical")
    val SHOW_TRAILS = booleanPreferencesKey("show_trails") // surimpression des sentiers
    val PERMISSIONS_ASKED = booleanPreferencesKey("permissions_asked")
    val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
    val FAVORITES_JSON = stringPreferencesKey("favorites_json")
    val UPDATE_CHECK = booleanPreferencesKey("update_check") // opt-in, desactive par defaut
    val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag") // « ignorer cette version »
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
    calibAzOffsetDeg: Double? = null,
    calibElOffsetDeg: Double? = null,
    nameLanguage: Int? = null,
    useBaroAltitude: Boolean? = null,
    showSaddles: Boolean? = null,
    paceFlatKmh: Double? = null,
    paceUpMph: Double? = null,
    paceDownMph: Double? = null,
    paceTerrain: Double? = null,
    etaOnTechnical: Boolean? = null,
    showTrails: Boolean? = null,
) {
    settingsStore.edit { p ->
        labelDensity?.let { p[SettingsKeys.LABEL_DENSITY] = it }
        keepScreenOn?.let { p[SettingsKeys.KEEP_SCREEN_ON] = it }
        maxBrightness?.let { p[SettingsKeys.MAX_BRIGHTNESS] = it }
        compassOffsetDeg?.let { p[SettingsKeys.COMPASS_OFFSET_DEG] = it.toFloat() }
        calibAzOffsetDeg?.let { p[SettingsKeys.CALIB_AZ_OFFSET_DEG] = it.toFloat() }
        calibElOffsetDeg?.let { p[SettingsKeys.CALIB_EL_OFFSET_DEG] = it.toFloat() }
        nameLanguage?.let { p[SettingsKeys.NAME_LANGUAGE] = it }
        useBaroAltitude?.let { p[SettingsKeys.BARO_ALTITUDE] = it }
        showSaddles?.let { p[SettingsKeys.SHOW_SADDLES] = it }
        paceFlatKmh?.let { p[SettingsKeys.PACE_FLAT_KMH] = it.toFloat() }
        paceUpMph?.let { p[SettingsKeys.PACE_UP_MPH] = it.toFloat() }
        paceDownMph?.let { p[SettingsKeys.PACE_DOWN_MPH] = it.toFloat() }
        paceTerrain?.let { p[SettingsKeys.PACE_TERRAIN] = it.toFloat() }
        etaOnTechnical?.let { p[SettingsKeys.PACE_ETA_TECHNICAL] = it }
        showTrails?.let { p[SettingsKeys.SHOW_TRAILS] = it }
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
            // Une entrée abîmée est sautée : avant, elle vidait toute la liste, et
            // l'ajout suivant enregistrait cette liste vide.
            val point = runCatching {
                val o = array.getJSONObject(i)
                FavPoint(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    latDeg = o.getDouble("lat"),
                    lonDeg = o.getDouble("lon"),
                    eleM = o.optInt("ele", 0),
                    custom = o.optBoolean("custom", false),
                )
            }.getOrNull()
            if (point != null) add(point)
        }
    }
}.getOrDefault(emptyList())
