package fr.kestcequecepic.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.ActivityCompat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.CameraControl
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.kestcequecepic.AppViewModel
import fr.kestcequecepic.DataSource
import fr.kestcequecepic.core.OrientationAngles
import fr.kestcequecepic.core.Position
import fr.kestcequecepic.core.VisibleFov
import fr.kestcequecepic.core.trueAzimuthDeg
import fr.kestcequecepic.core.wrap360
import fr.kestcequecepic.core.SettingsKeys
import fr.kestcequecepic.core.settingsStore
import fr.kestcequecepic.data.PeakSight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * Ecran principal : vue camera avec superposition AR des sommets.
 * - tape sur une etiquette -> fiche detail (coeur pour les favoris) ;
 * - pincer -> zoom (CameraX + superposition recalculee) ;
 * - obturateur -> photo avec etiquettes graves, enregistree en galerie ;
 * - lampe torche pour le usage nuit/bivouac ;
 * l'azimut est corrige de la declinaison magnetique (WMM2025 embarque)
 * et du decalage manuel reglable dans Réglages.
 */
@Composable
fun CameraScreen(
    vm: AppViewModel,
    selectedSight: PeakSight?,
    onSelectSight: (PeakSight?) -> Unit,
    onManualPosition: () -> Unit,
    onAbout: () -> Unit,
    onPeakList: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.CAMERA))
    }
    var locationGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    // Localisation APPROXIMATIVE seule (choix possible depuis Android 12) :
    // le récepteur GPS exige la position exacte, l'app n'aurait donc AUCUNE
    // position — sans explication avant l'audit v0.7.0.
    var showCoarseOnly by remember { mutableStateOf(false) }
    fun coarseOnlyNow(): Boolean =
        !hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        // État RÉEL relu (la réponse ne contient que les permissions demandées).
        cameraGranted = hasPermission(context, Manifest.permission.CAMERA)
        locationGranted = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (coarseOnlyNow()) showCoarseOnly = true
        vm.permissionTick.value++
    }
    // C12 : refus DEFINITIF (ne plus demander) -> on propose d'ouvrir les
    // reglages systeme au lieu de re-demander en boucle.
    var showPermissionSettings by remember { mutableStateOf(false) }
    val activity = context as? Activity
    LaunchedEffect(Unit) {
        val askedBefore =
            context.settingsStore.data.first()[SettingsKeys.PERMISSIONS_ASKED] ?: false
        // Seules les permissions REFUSÉES comptent : l'ancien test déclarait un
        // refus définitif dès que la caméra était… accordée (rationale = faux).
        val denied = buildList {
            if (!cameraGranted) add(Manifest.permission.CAMERA)
            if (!locationGranted) add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        when {
            denied.isEmpty() -> Unit
            askedBefore && coarseOnlyNow() && cameraGranted -> showCoarseOnly = true
            askedBefore && activity != null && denied.any {
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
            } -> showPermissionSettings = true
            else -> {
                launcher.launch(
                    arrayOf(
                        Manifest.permission.CAMERA,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
                context.settingsStore.edit { it[SettingsKeys.PERMISSIONS_ASKED] = true }
            }
        }
    }
    // Retour dans l'app : autorisations peut-être changées dans les réglages
    // Android. Sans relecture, caméra noire et GPS muet jusqu'au redémarrage.
    LifecycleResumeEffect(Unit) {
        val cameraNow = hasPermission(context, Manifest.permission.CAMERA)
        val locationNow = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (locationNow != locationGranted) vm.permissionTick.value++
        cameraGranted = cameraNow
        locationGranted = locationNow
        if (locationNow) showCoarseOnly = false
        if (cameraNow && locationNow) showPermissionSettings = false
        onPauseOrDispose { }
    }
    fun openAppSettings() {
        runCatching {
            context.startActivity(
                Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        }
    }
    if (showCoarseOnly) {
        AlertDialog(
            onDismissRequest = { showCoarseOnly = false },
            title = { Text("Position exacte nécessaire") },
            text = {
                Text(
                    "Vous avez autorisé la localisation approximative (à quelques " +
                        "kilomètres près) : le GPS reste éteint et les sommets ne peuvent " +
                        "pas être placés. Autorisez la « position exacte » — elle ne quitte " +
                        "jamais le téléphone. Sinon, utilisez la " +
                        "position manuelle.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCoarseOnly = false
                        launcher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                ) { Text("Autoriser") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCoarseOnly = false
                        openAppSettings()
                    },
                ) { Text("Réglages") }
            },
        )
    }
    if (showPermissionSettings) {
        AlertDialog(
            onDismissRequest = { showPermissionSettings = false },
            title = { Text("Permissions nécessaires") },
            text = {
                Text(
                    "La caméra est indispensable pour la vue augmentée et la " +
                        "localisation pour positionner les sommets. Elles ont été " +
                        "refusées définitivement : activez-les dans les réglages " +
                        "du téléphone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionSettings = false
                        openAppSettings()
                    },
                ) { Text("Ouvrir les réglages") }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionSettings = false }) { Text("Plus tard") }
            },
        )
    }

    val angles by vm.angles.collectAsStateWithLifecycle()
    val sights by vm.sights.collectAsStateWithLifecycle()
    val horizon by vm.horizon.collectAsStateWithLifecycle()
    val trails by vm.trails.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle()
    val declination by vm.declinationDeg.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val compassDisturbed by vm.compassDisturbed.collectAsStateWithLifecycle()
    val compassNeedsCalibration by vm.compassNeedsCalibration.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val dataSource by vm.dataSource.collectAsStateWithLifecycle()
    val gpsEnabled by vm.gpsEnabled.collectAsStateWithLifecycle()
    val baroAlt by vm.baroAltitudeM.collectAsStateWithLifecycle()
    val powerSave by vm.powerSave.collectAsStateWithLifecycle()
    val wmmExpired by vm.wmmExpired.collectAsStateWithLifecycle()

    val textMeasurer = rememberTextMeasurer()
    val metrics = rememberOverlayMetrics()
    var screenSize by remember { mutableStateOf(IntSize.Zero) }

    // Orientation de l'ecran : suit l'auto-rotation du systeme (portrait et
    // paysage). La rotation declenche le remappage des axes capteurs et le
    // recalcul du FOV (les axes du capteur photo ne sont pas carres).
    val configuration = LocalConfiguration.current
    val displayRotation =
        LocalView.current.display?.rotation ?: Surface.ROTATION_0
    val isLandscape =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    SensorsWhileVisible(vm, withBaroAnchor = true)

    // Reglages ecran : garder allume + luminosite max (restaures en sortie).
    DisposableEffect(settings.keepScreenOn, settings.maxBrightness) {
        val window = (context as? Activity)?.window
        val oldBrightness = window?.attributes?.screenBrightness
        if (settings.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (settings.maxBrightness && window != null) {
            window.attributes = window.attributes.apply { screenBrightness = 1f }
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (settings.maxBrightness && window != null && oldBrightness != null) {
                window.attributes = window.attributes.apply { screenBrightness = oldBrightness }
            }
        }
    }

    // Zoom numerique (CameraX) + lampe torche.
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var sensorPhysW by remember { mutableStateOf(0f) }
    var sensorPhysH by remember { mutableStateOf(0f) }
    var sensorFocal by remember { mutableStateOf(0f) }
    var zoomRatio by remember { mutableStateOf(1f) }
    var maxZoom by remember { mutableStateOf(1f) } // limite réelle, connue à l'ouverture
    var torchOn by remember { mutableStateOf(false) }

    // Rotation d'ecran : rotation cible des captures photo.
    LaunchedEffect(imageCapture, displayRotation) {
        imageCapture?.targetRotation = displayRotation
    }

    // Azimut vrai = azimut magnetique + declinaison (D positive = est) - offsets.
    val trueAzimuth = trueAzimuthDeg(
        angles.azimuthDeg,
        declination,
        settings.compassOffsetDeg,
        settings.calibAzOffsetDeg,
    )
    // Azimut brut SANS offset de calibration (pour la calibration par repère).
    val cameraAzRaw = trueAzimuthDeg(
        angles.azimuthDeg,
        declination,
        settings.compassOffsetDeg,
    )
    // L'offset vertical de calibration décale le tangage : centerEl = -(pitch - calibEl).
    // En panorama, c'est le doigt qui oriente la vue, pas les capteurs.
    val panorama by vm.panorama.collectAsStateWithLifecycle()
    val inPanorama = panorama != null
    val correctedAngles = panorama?.let { OrientationAngles(it.azDeg, -it.elDeg, 0.0) } ?: OrientationAngles(
        trueAzimuth,
        angles.pitchDeg - settings.calibElOffsetDeg,
        angles.rollDeg,
    )
    val reliefLayers = if (inPanorama) vm.reliefLayers.collectAsStateWithLifecycle().value else null

    // FOV REELLEMENT visible a l'ecran : le PreviewView est en FILL_CENTER, il
    // recadre l'image capteur — en portrait on ne voit que ~34% de la largeur
    // de l'image (FOV horizontal visible ~19 deg, pas 62 !). Sans ce calcul,
    // l'overlay est ~3x trop etire horizontalement par rapport a la camera.
    val (effectiveHfovDeg, effectiveVfovDeg) = remember(
        screenSize, isLandscape, sensorPhysW, sensorPhysH, sensorFocal, zoomRatio,
    ) {
        if (screenSize.width == 0 || screenSize.height == 0 || sensorFocal <= 0f) {
            62.0 to 45.0
        } else {
            VisibleFov.compute(
                screenW = screenSize.width.toFloat(),
                screenH = screenSize.height.toFloat(),
                portrait = !isLandscape,
                physW = sensorPhysW,
                physH = sensorPhysH,
                focal = sensorFocal,
                zoomRatio = zoomRatio,
            )
        }
    }
    val panoramaFov = panorama
        ?.takeIf { screenSize.width > 0 && screenSize.height > 0 }
        ?.fovDeg(screenSize.width.toFloat(), screenSize.height.toFloat())
    val shownHfovDeg = panoramaFov?.first ?: effectiveHfovDeg
    val shownVfovDeg = panoramaFov?.second ?: effectiveVfovDeg
    val overlayMetrics = remember(metrics, shownHfovDeg, shownVfovDeg) {
        metrics.copy(hFovDeg = shownHfovDeg, vFovDeg = shownVfovDeg)
    }

    // Fiche « vivante » : si le sommet selectionne est encore visible,
    // on affiche ses donnees les plus recentes.
    val liveSight = selectedSight?.let { sel ->
        sights.firstOrNull { it.peak.id == sel.peak.id } ?: sel
    }
    // Le repère choisi est toujours montré, en premier : venu de la recherche, il
    // peut être hors de la sélection affichée, ou masqué par le relief.
    val pointed = liveSight?.takeIf { position != null }
    val shownSights = remember(sights, pointed) {
        if (pointed == null) sights
        else listOf(pointed) + sights.filter { it.peak.id != pointed.peak.id }
    }
    val isCurrentFavorite = liveSight != null &&
        favorites.any { it.id == liveSight!!.peak.id }

    // ETA + accessibilité calculés à la demande quand une fiche s'ouvre.
    // Remis à zéro d'un repère à l'autre, recalculé tous les 100 m parcourus.
    var etaInfo by remember(liveSight?.peak?.id) { mutableStateOf<AppViewModel.EtaInfo?>(null) }
    LaunchedEffect(liveSight?.peak?.id, liveSight?.let { (it.groundDistKm * 10).roundToInt() }) {
        etaInfo = liveSight?.let { vm.computeEtaFor(it) }
    }

    LaunchedEffect(zoomRatio) {
        cameraControl?.setZoomRatio(zoomRatio)
    }
    LaunchedEffect(torchOn) {
        cameraControl?.enableTorch(torchOn)
    }

    fun capturePhoto() {
        val capture = imageCapture ?: return
        if (screenSize.width == 0 || screenSize.height == 0) return
        val snapAngles = correctedAngles
        val snapSights = sights
        val snapFov = effectiveHfovDeg
        val snapW = screenSize.width.toFloat()
        val snapH = screenSize.height.toFloat()
        val snapHorizon = horizon
        val snapTrails = trails
        val snapMetrics = overlayMetrics
        capture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotation = image.imageInfo.rotationDegrees
                    // Audit : toBitmap() en pleine résolution (50 Mpx) sur le thread
                    // principal = saccades/OOM. On décode sur IO.
                    // Portée du ViewModel : quitter l'écran n'annule plus la photo.
                    vm.viewModelScope.launch(Dispatchers.IO) {
                        val result = runCatching {
                            val bitmap = image.use { it.toBitmap() }
                            PhotoSaver.saveWithOverlay(
                                context = context.applicationContext,
                                photo = bitmap,
                                rotationDegrees = rotation,
                                screenW = snapW,
                                screenH = snapH,
                                angles = snapAngles,
                                hFovDeg = snapFov,
                                vFovDeg = snapMetrics.vFovDeg,
                                sights = snapSights,
                                metrics = snapMetrics,
                                horizonAngles = snapHorizon,
                                trails = snapTrails,
                                rollDeg = snapAngles.rollDeg.toFloat(), // roulis AU DECLENCHEMENT
                            )
                        }.getOrElse { e ->
                            // Mémoire insuffisante comprise : un message, pas un plantage.
                            "Échec de la photo : ${e.message ?: e.javaClass.simpleName}"
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context.applicationContext, result, Toast.LENGTH_LONG).show()
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(
                        context,
                        "Échec de la capture : ${exception.message}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    // pointerInput(Unit) garde pour toujours les valeurs de la PREMIÈRE composition :
    // le tap était testé avec le cap de l'ouverture de l'écran, pas le cap courant.
    val tapAngles by rememberUpdatedState(correctedAngles)
    val tapMetrics by rememberUpdatedState(overlayMetrics)
    val tapSelect by rememberUpdatedState(onSelectSight)
    val tapSights by rememberUpdatedState(shownSights)
    val tapSelectedId by rememberUpdatedState(pointed?.peak?.id)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1418))
            .onSizeChanged { screenSize = it },
    ) {
        // Gestes sur ce calque de FOND seulement : posés sur le parent, ils recevaient
        // aussi les appuis faits sur la fiche, qui se fermait ou changeait de sommet.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gesture, _ ->
                        if (vm.panorama.value != null) {
                            vm.dragPanorama(
                                pan.x, pan.y, gesture,
                                screenSize.width.toFloat(), screenSize.height.toFloat(),
                            )
                        } else {
                            zoomRatio = (zoomRatio * gesture).coerceIn(1f, maxZoom)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        tapSelect(
                            peakAt(
                                tap = tap,
                                w = screenSize.width.toFloat(),
                                h = screenSize.height.toFloat(),
                                centerAz = tapAngles.azimuthDeg,
                                centerEl = -tapAngles.pitchDeg,
                                sights = tapSights,
                                measurer = textMeasurer,
                                m = tapMetrics,
                                rollDeg = tapAngles.rollDeg.toFloat(),
                                selectedId = tapSelectedId,
                            ),
                        )
                    }
                },
        ) {
            if (cameraGranted && !inPanorama) {
                CameraPreview(
                    onReady = { control, physW, physH, focal, capture, cameraMaxZoom ->
                        cameraControl = control
                        // Au-delà de cette limite la caméra refuse le zoom, mais les
                        // étiquettes, elles, s'écartaient quand même.
                        maxZoom = cameraMaxZoom.coerceIn(1f, 8f)
                        // Dimensions physiques REELLES du capteur (mm, paysage) :
                        // servent au calcul du FOV visible apres recadrage FILL_CENTER.
                        sensorPhysW = physW
                        sensorPhysH = physH
                        sensorFocal = focal
                        imageCapture = capture
                        // Caméra rouverte (retour du panorama) : elle repart à ×1.
                        control?.setZoomRatio(zoomRatio)
                    },
                )
            }
            PeakOverlay(
                angles = correctedAngles,
                sights = shownSights,
                textMeasurer = textMeasurer,
                metrics = overlayMetrics,
                horizon = horizon,
                trails = trails,
                selectedId = pointed?.peak?.id,
                reliefLayers = reliefLayers,
            )
        }
        val guide = pointed?.let { target ->
            peakGuide(
                w = screenSize.width.toFloat(),
                h = screenSize.height.toFloat(),
                hFovDeg = overlayMetrics.hFovDeg,
                vFovDeg = overlayMetrics.vFovDeg,
                centerAzDeg = correctedAngles.azimuthDeg,
                centerElDeg = -correctedAngles.pitchDeg,
                rollDeg = correctedAngles.rollDeg,
                azDeg = target.azDeg,
                elDeg = target.elDeg,
            )
        }
        // Panorama : la vue se tourne seule vers le repère choisi dans la liste.
        LaunchedEffect(pointed?.peak?.id, inPanorama, screenSize) {
            if (inPanorama && guide != null && pointed != null) vm.aimPanorama(pointed.azDeg, pointed.elDeg)
        }
        if (guide != null && pointed != null) PeakGuideChip(guide, pointed.displayName, isLandscape)
        StatusOverlay(
            position = position,
            locationGranted = locationGranted,
            gpsEnabled = gpsEnabled,
            // Le panorama n'utilise pas la boussole : ses alertes n'y ont pas de sens.
            compassDisturbed = compassDisturbed && !inPanorama,
            compassNeedsCalibration = compassNeedsCalibration && !inPanorama,
            dataSource = dataSource,
            hasOrientationSensor = vm.hasOrientationSensor || inPanorama,
            hasAbsoluteNorth = vm.hasAbsoluteNorth || inPanorama,
            compassBlocked = vm.compassBlocked && !inPanorama,
            cameraAzDeg = if (position != null) correctedAngles.azimuthDeg else null,
            isLandscape = isLandscape,
            powerSave = powerSave,
            wmmExpired = wmmExpired,
            onManualPosition = onManualPosition,
            onAbout = onAbout,
            onPeakList = onPeakList,
            onSettings = onSettings,
        )
        val shownZoom = panorama?.zoom ?: zoomRatio
        if (shownZoom > 1.01f) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 72.dp),
                color = Color(0xCC0F1B20),
                contentColor = Color(0xFFE2EDE9),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    "zoom ×%.1f".format(shownZoom),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        liveSight?.let { sel ->
            val altSource = when {
                position?.isManual == true -> "manuelle"
                settings.baroAltitude && baroAlt != null -> "barométrique"
                else -> "GPS"
            }
            // Élévation courante de la visée (avant correction de calibration).
            val cameraElDeg = -angles.pitchDeg
            // En paysage, la fiche occupe la moitié gauche : le centre de visée et
            // la moitié droite de la vue restent libres.
            val sheetWidth = if (isLandscape) Modifier.fillMaxWidth(0.5f) else Modifier
            PeakDetailSheet(
                sight = sel,
                myAltM = position?.altM ?: 0.0,
                myAltSource = altSource,
                cameraAzDeg = if (position != null) correctedAngles.azimuthDeg else null,
                canCalibrate = !inPanorama,
                onViewFromHere = {
                    vm.viewFrom(sel.peak.latDeg, sel.peak.lonDeg, sel.peak.eleM.toDouble(), sel.displayName)
                    onSelectSight(null)
                },
                cameraElDeg = cameraElDeg,
                calibAzOffsetDeg = settings.calibAzOffsetDeg,
                calibElOffsetDeg = settings.calibElOffsetDeg,
                etaInfo = etaInfo,
                favorite = isCurrentFavorite,
                onToggleFavorite = { vm.toggleFavorite(sel.peak, sel.displayName) },
                onCalibrate = {
                    vm.calibrateOnSight(sel, cameraAzRaw, cameraElDeg)
                    Toast.makeText(
                        context,
                        "Calibration enregistrée sur « ${sel.displayName} »",
                        Toast.LENGTH_LONG,
                    ).show()
                },
                onDismiss = { onSelectSight(null) },
                maxHeight = (configuration.screenHeightDp * if (isLandscape) 0.7f else 0.45f).dp,
                modifier = Modifier
                    .align(if (isLandscape) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(sheetWidth),
            )
        }
        // Fiche ouverte : ces boutons se dessinaient par-dessus, et un appui en bas
        // de la fiche prenait une photo.
        if (liveSight == null) {
            if (inPanorama) {
                PanoramaBar(
                    placeName = panorama?.placeName,
                    simulated = position?.isManual == true,
                    onCamera = { vm.leavePanorama() },
                    onBackToGps = { vm.backToGps() },
                )
            } else {
                PillButton(
                    text = "Panorama",
                    onClick = {
                        torchOn = false // la caméra se ferme, la lampe avec elle
                        vm.enterPanorama(correctedAngles.azimuthDeg, -correctedAngles.pitchDeg)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 20.dp),
                )
            }
        }
        if (cameraGranted && liveSight == null && !inPanorama) {
            // Lampe torche (usage nuit / bivouac)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = 20.dp)
                    .size(48.dp),
                color = Color(0x66000000),
                shape = CircleShape,
            ) {
                IconButton(onClick = { torchOn = !torchOn }, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                        contentDescription = "Lampe torche",
                        tint = if (torchOn) Color(0xFFFFC178) else Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            // Obturateur : photo avec etiquettes graves
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .size(58.dp),
                color = Color(0x66000000),
                shape = CircleShape,
            ) {
                IconButton(onClick = { capturePhoto() }, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        Icons.Filled.PhotoCamera,
                        contentDescription = "Photographier la vue avec les étiquettes",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        color = Color(0xCC0F1B20),
        contentColor = Color(0xFFE2EDE9),
        shape = RoundedCornerShape(24.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Bas de l'écran en panorama : lieu simulé, retour au GPS ou à la caméra. */
@Composable
private fun BoxScope.PanoramaBar(
    placeName: String?,
    simulated: Boolean,
    onCamera: () -> Unit,
    onBackToGps: () -> Unit,
) {
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            color = Color(0xCC0F1B20),
            contentColor = Color(0xFFE2EDE9),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                if (placeName != null) "Vue depuis $placeName" else "Glissez le doigt pour tourner",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (simulated) PillButton("Revenir au GPS", onBackToGps)
            PillButton("Caméra", onCamera)
        }
    }
}

/** Pastille au bord de l'écran : de quel côté tourner pour trouver le repère choisi. */
@Composable
private fun BoxScope.PeakGuideChip(guide: PeakGuide, name: String, isLandscape: Boolean) {
    // En paysage, la moitié gauche est occupée par la fiche.
    val leftX = if (isLandscape) 0.15f else -1f
    val midX = if (isLandscape) 0.5f else 0f
    val (alignment, text) = when (guide.side) {
        GuideSide.LEFT -> BiasAlignment(leftX, -0.4f) to "←  ${guide.deg}°"
        GuideSide.RIGHT -> BiasAlignment(1f, -0.4f) to "${guide.deg}°  →"
        GuideSide.UP -> BiasAlignment(midX, -0.4f) to "↑  ${guide.deg}°"
        GuideSide.DOWN -> BiasAlignment(midX, -0.4f) to "↓  ${guide.deg}°"
    }
    Surface(
        modifier = Modifier
            .align(alignment)
            .padding(horizontal = 12.dp)
            .widthIn(max = 180.dp),
        color = Color(0xE6FFC178),
        contentColor = Color(0xFF1B1200),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text, style = MaterialTheme.typography.titleMedium)
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/**
 * Apercu camera arriere via CameraX. Signale le controle de zoom, le FOV
 * horizontal reel du capteur pour CHACUNE des orientations (le capteur n'est
 * pas carre), et le cas ImageCapture des la liaison.
 */
/**
 * Dimensions physiques REELLES du capteur (mm, paysage) + focale (mm), pour le
 * calcul du FOV visible (FILL_CENTER). (0, 0, 0) si indisponible.
 * Fonction dédiée : l'opt-in Camera2 posé sur le composable ne couvrait pas le
 * lambda d'addListener (4 erreurs lint UnsafeOptInUsageError).
 */
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
private fun readSensorGeometry(cameraInfo: androidx.camera.core.CameraInfo): Triple<Float, Float, Float> =
    runCatching {
        val info = Camera2CameraInfo.from(cameraInfo)
        val focal = info.getCameraCharacteristic(
            CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS,
        )?.firstOrNull() ?: 0f
        val sensor = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        Triple(sensor?.width ?: 0f, sensor?.height ?: 0f, focal)
    }.getOrDefault(Triple(0f, 0f, 0f))

@Composable
private fun CameraPreview(
    onReady: (CameraControl?, Float, Float, Float, ImageCapture?, Float) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    // AUTONOMIE : la camera se detache quand on quitte cet ecran — sinon
    // le capteur photo et le flux preview restent actifs sur Réglages/À propos.
    val closed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    DisposableEffect(Unit) {
        onDispose {
            closed.set(true)
            runCatching { boundProvider?.unbindAll() }
        }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

    LaunchedEffect(Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                // Aperçu déjà quitté : ne pas rallumer la caméra derrière un autre écran.
                if (!closed.get()) runCatching {
                    val provider = providerFuture.get()
                    boundProvider = provider
                    val preview = Preview.Builder()
                        .build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture,
                    )

                    // Dimensions physiques REELLES du capteur (mm, paysage) +
                    // focale (mm) — servent au calcul du FOV visible (FILL_CENTER).
                    val (physW, physH, focal) = readSensorGeometry(camera.cameraInfo)
                    val cameraMaxZoom = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                    onReady(camera.cameraControl, physW, physH, focal, imageCapture, cameraMaxZoom)
                    android.util.Log.i(
                        "KEstCeQueCePic.CAM",
                        "physW=$physW physH=$physH focal=$focal mm",
                    )
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }
}

/** Avertissements du bandeau, identiques en portrait et en paysage. */
private fun statusNotices(
    dataSource: DataSource,
    powerSave: Boolean,
    wmmExpired: Boolean,
    compassBlocked: Boolean,
    compassDisturbed: Boolean,
    compassNeedsCalibration: Boolean,
    noMagneticNorth: Boolean,
): List<String> = buildList {
    // Les plus graves d'abord : en paysage, seules deux lignes sont affichées.
    if (compassBlocked) {
        add(
            "BOUSSOLE BLOQUÉE PAR LE SYSTÈME — vérifiez la tuile " +
                "« Capteurs désactivés » et l'économiseur de batterie, " +
                "puis rouvrez cet écran",
        )
    }
    when (dataSource) {
        DataSource.PREPARING_EUROPE -> add("préparation des sommets d'Europe…")
        DataSource.DEMO -> add(
            "BASE D'EUROPE ILLISIBLE : une soixantaine de repères de secours seulement — " +
                "libérez de l'espace de stockage puis relancez l'application",
        )
        DataSource.EUROPE -> Unit
    }
    if (noMagneticNorth) add("nord non magnétique — calibrez manuellement")
    if (compassNeedsCalibration) add("boussole à calibrer : décrivez un 8 avec le téléphone")
    if (compassDisturbed) add("boussole perturbée")
    if (powerSave) add("mode éco batterie (<15 %) : capteurs ralentis")
    if (wmmExpired) add("modèle magnétique WMM au-delà de 2030 — précision réduite")
}

/** Bandeau d'etat en haut de l'ecran : position, altitude, cap, actions. */
@Composable
private fun StatusOverlay(
    position: Position?,
    locationGranted: Boolean,
    gpsEnabled: Boolean,
    compassDisturbed: Boolean,
    compassNeedsCalibration: Boolean,
    dataSource: DataSource,
    hasOrientationSensor: Boolean,
    hasAbsoluteNorth: Boolean,
    compassBlocked: Boolean,
    cameraAzDeg: Double?,
    isLandscape: Boolean,
    powerSave: Boolean,
    wmmExpired: Boolean,
    onManualPosition: () -> Unit,
    onAbout: () -> Unit,
    onPeakList: () -> Unit,
    onSettings: () -> Unit,
) {
    val notices = statusNotices(
        dataSource, powerSave, wmmExpired, compassBlocked, compassDisturbed, compassNeedsCalibration,
        noMagneticNorth = position != null && hasOrientationSensor && !hasAbsoluteNorth,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp, start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLandscape) {
            // PAYSAGE : pilule compacte (une ligne, plus les alertes) — les noms de sommets
            // passent derrière et restent lisibles.
            Surface(
                color = Color(0xCC0F1B20),
                contentColor = Color(0xFFE2EDE9),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(
                        text = statusText(
                            position, locationGranted, gpsEnabled,
                            hasOrientationSensor, hasAbsoluteNorth, cameraAzDeg,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    if (notices.isNotEmpty()) {
                        Text(
                            notices.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFC178),
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            // PORTRAIT : bloc complet (titre, position, avis).
            Surface(
                color = Color(0xCC0F1B20),
                contentColor = Color(0xFFE2EDE9),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(
                        "KEstCeQueCePic",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF7FD4A8),
                    )
                    Text(
                        text = statusText(
                            position, locationGranted, gpsEnabled,
                            hasOrientationSensor, hasAbsoluteNorth, cameraAzDeg,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (notices.isNotEmpty()) {
                        Text(
                            notices.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFC178),
                        )
                    }
                }
            }
        }
        if (compassDisturbed || compassNeedsCalibration) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = if (compassNeedsCalibration) {
                    "Boussole à calibrer"
                } else {
                    "Champ magnétique perturbé"
                },
                tint = Color(0xFFFFC178),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        IconButton(onClick = onPeakList) {
            Icon(
                Icons.AutoMirrored.Filled.List,
                contentDescription = "Liste et recherche",
                tint = Color(0xFFE2EDE9),
            )
        }
        IconButton(onClick = onManualPosition) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = "Position manuelle",
                tint = Color(0xFFE2EDE9),
            )
        }
        IconButton(onClick = onSettings) {
            Icon(
                Icons.Filled.Settings,
                contentDescription = "Réglages",
                tint = Color(0xFFE2EDE9),
            )
        }
        IconButton(onClick = onAbout) {
            Icon(
                Icons.Filled.Info,
                contentDescription = "À propos",
                tint = Color(0xFFE2EDE9),
            )
        }
    }
}

private fun statusText(
    position: Position?,
    locationGranted: Boolean,
    gpsEnabled: Boolean,
    hasOrientationSensor: Boolean,
    hasAbsoluteNorth: Boolean,
    cameraAzDeg: Double?,
): String = when {
    position == null && !locationGranted ->
        "Sans localisation — définissez une position manuelle (icône crayon)"
    position == null && !gpsEnabled ->
        "GPS désactivé — activez la localisation dans les réglages du téléphone"
    position == null ->
        "Recherche de position GPS… (premier fix hors-ligne : ~1-2 min à ciel ouvert)"
    !hasOrientationSensor ->
        "Capteur de rotation absent sur cet appareil — position sans orientation"
    else -> {
        val source = if (position.isManual) "Position manuelle" else "GPS"
        val alt =
            if (position.altM > 1.0) {
                " · alt. ${fmtInt(position.altM.roundToInt())} m"
            } else {
                ""
            }
        val heading = cameraAzDeg?.let { " · cap ${"%.0f".format(it)}°" } ?: ""
        "$source · ${fmtCoord(position.latDeg, "N", "S")} · ${fmtCoord(position.lonDeg, "E", "O")}$alt$heading"
    }
}
