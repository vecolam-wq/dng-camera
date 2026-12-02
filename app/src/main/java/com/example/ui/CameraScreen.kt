package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.Size
import android.view.Surface
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.SideEffect
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorMatrix
import android.graphics.Paint
import kotlin.math.pow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.ShutterMode
import com.example.camera.CameraUiState
import com.example.camera.IdleStage
import com.example.camera.FONT_SIZE_SCALES
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import com.example.camera.DistanceCalibrationSession
import com.example.ui.components.DistanceCalibrationPanel
import com.example.ui.components.LocalAppFontScale
import com.example.ui.components.SettingsButton
import com.example.ui.components.AppDialog
import com.example.ui.components.ExposureSimulation
import com.example.camera.LensRemap
import com.example.ui.components.verticalSliderSlotWidth
import com.example.camera.SelfTimer
import com.example.camera.CameraUtils
import com.example.camera.CameraViewModel
import com.example.camera.FlashMode
import com.example.camera.SliderMode
import com.example.camera.CameraDiagnostics
import com.example.data.DngPreviewCache
import com.example.data.DngSaveResult
import com.example.model.CameraSensorInfo
import com.example.ui.components.CameraSettingsDialog
import com.example.ui.components.LensIo
import com.example.ui.components.ProfileIo
import com.example.ui.components.DmfLoupeView
import com.example.ui.components.FocusIndicatorView
import com.example.ui.components.LensSelectorPills
import com.example.ui.components.ManualControlSliders
import com.example.ui.components.ShutterButton
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground
import com.example.ui.theme.RawSurfaceDark
import com.example.ui.theme.RawSurfaceVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private const val BRIGHTNESS_FLOOR_APPLY_LUX = 30f
private const val BRIGHTNESS_FLOOR_RELEASE_LUX = 80f
/** Jas stlmenej obrazovky pri nečinnosti. */
private const val IDLE_DIM_BRIGHTNESS = 0.02f

/** Voľba veľkosti písma platí pre celú aplikáciu, aj pre nastavenia a lupu (dialógy dedia LocalDensity). */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val fontStep by viewModel.uiState.collectAsStateWithLifecycle()
    val scale = FONT_SIZE_SCALES.getOrElse(fontStep.fontSizeStep) { 1f }
    // Otáčanie obrazovky z nastavení; orientácia fotky sa ráta zvlášť zo senzora polohy, nezávisle od tohto
    val activity = LocalContext.current as? android.app.Activity
    LaunchedEffect(fontStep.screenRotation) {
        activity?.requestedOrientation = when (fontStep.screenRotation) {
            1 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * scale),
        LocalAppFontScale provides scale
    ) {
        if (fontStep.isRawUnsupported) NoRawScreen(modifier) else CameraScreenContent(viewModel, modifier)
    }
}

/** Objektív zo zálohy dostane náhradný snímač; kalibráciu prenesie iba na pokyn (platí len pre ten istý telefón). */
@Composable
private fun LensRemapDialog(
    remap: LensRemap,
    onKeepCalibration: () -> Unit,
    onWithoutCalibration: () -> Unit,
    onLater: () -> Unit
) {
    AppDialog(onDismissRequest = onLater) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(RawSurfaceDark)
                .padding(18.dp)
        ) {
            Text("Lens ${remap.label}: new sensor", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                "Sensor ${remap.fromId} from the restored settings isn't available here. ${remap.label} will use sensor ${remap.toId}" +
                    (if (remap.toDescription.isNotEmpty()) " (${remap.toDescription})" else "") + " instead. Its limits and presets stay.",
                color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Keep the closest focus and the distance calibration only if the settings come from this same phone. On another model they would show wrong distances.",
                color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SettingsButton(
                    onClick = onWithoutCalibration,
                    colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
                    modifier = Modifier.weight(1f)
                ) { Text("Other phone", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                SettingsButton(
                    onClick = onKeepCalibration,
                    colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                    modifier = Modifier.weight(1f)
                ) { Text("Same phone", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Same phone keeps the calibration, other phone starts without it.",
                color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp, lineHeight = 14.sp
            )
        }
    }
}

/** Telefón nedáva aplikáciám RAW: vysvetlenie namiesto prázdneho hľadáčika. */
@Composable
private fun NoRawScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = RawAmber, modifier = Modifier.size(40.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("RAW is not available", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "This phone does not give apps RAW (DNG) images from any of its cameras, so DNG Camera cannot take photos here. " +
                "Some phones allow RAW only in their own camera app, or only after a system update.",
            color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(RawSurfaceVariant)
                .clickable {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        putExtra(Intent.EXTRA_TEXT, CameraDiagnostics.getLogContent(context))
                        type = "text/plain"
                    }
                    try { context.startActivity(Intent.createChooser(send, "Share diagnostics log")) } catch (_: Exception) {}
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text("Share diagnostics log", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CameraScreenContent(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current

    val uiStateForBrightness by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = context as? android.app.Activity

    val minBrightness = uiStateForBrightness.viewfinderMinBrightness
    val brightnessLocked = uiStateForBrightness.isViewfinderBrightnessLocked
    val idleStage = uiStateForBrightness.idleStage
    // Snímač svetla beží iba s aplikáciou na obrazovke
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    DisposableEffect(minBrightness, brightnessLocked, isResumed, idleStage) {
        // Uspatá kamera nechá obrazovku zhasnúť podľa systému
        view.keepScreenOn = idleStage != IdleStage.ASLEEP
        val noOverride = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        fun setBrightness(value: Float) {
            activity?.window?.attributes = activity?.window?.attributes?.apply { screenBrightness = value }
        }
        setBrightness(
            when {
                idleStage != IdleStage.ACTIVE -> IDLE_DIM_BRIGHTNESS
                minBrightness > 0f -> minBrightness
                else -> noOverride
            }
        )

        // Spodná hranica: Android nevie „minimum“ k automatickému jasu. Preto sa hodnota drží len v tme,
        // na svetle sa vráti systémový automatický jas. Dve prahové hodnoty bránia blikaniu na rozhraní.
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val lightSensor = sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT)
        var floorActive = true
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val lux = event.values[0]
                val shouldHold = if (floorActive) lux < BRIGHTNESS_FLOOR_RELEASE_LUX else lux < BRIGHTNESS_FLOOR_APPLY_LUX
                if (shouldHold != floorActive) {
                    floorActive = shouldHold
                    setBrightness(if (shouldHold) minBrightness else noOverride)
                }
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        val useFloor = isResumed && idleStage == IdleStage.ACTIVE && minBrightness > 0f && !brightnessLocked && lightSensor != null
        if (useFloor) {
            sensorManager.registerListener(listener, lightSensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose {
            if (useFloor) sensorManager.unregisterListener(listener)
            view.keepScreenOn = false
            setBrightness(noOverride)
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (isGranted) viewModel.refreshCameras()
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var resumeCounter by remember { mutableIntStateOf(0) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumed()
        viewModel.dismissError()
        viewModel.refreshCameras()
        viewModel.checkLastSavedResultExists()
        resumeCounter++
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.onSurfaceDestroyed()
        viewModel.onAppPaused()
    }

    // Uspatie: kamera a snímače sa vypnú ako pri odchode z aplikácie, zobudenie ich otvorí znova
    var wasAsleep by remember { mutableStateOf(false) }
    LaunchedEffect(idleStage) {
        val isAsleep = idleStage == IdleStage.ASLEEP
        if (isAsleep && !wasAsleep) {
            viewModel.onSurfaceDestroyed()
            viewModel.controller.onAppPaused()
        } else if (!isAsleep && wasAsleep) {
            viewModel.controller.onAppResumed()
            resumeCounter++
        }
        wasAsleep = isAsleep
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            // Každý dotyk odloží stlmenie; udalosť sa iba sleduje, nespotrebuje
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        viewModel.controller.onUserActivity()
                    }
                }
            }
    ) {
        if (hasCameraPermission) {
            CameraContent(
                viewModel = viewModel,
                resumeTrigger = resumeCounter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CameraPermissionPlaceholder(
                onRequestPermission = {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun CameraPermissionPlaceholder(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(RawDarkBackground)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(RawSurfaceDark),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Camera,
                    contentDescription = null,
                    tint = RawAmber,
                    modifier = Modifier.size(40.dp)
                )
            }

            Text(
                text = stringResource(R.string.camera_permission_required),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.camera_permission_rationale),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RawAmber,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("grant_camera_permission_button")
            ) {
                Text(
                    text = stringResource(R.string.grant_permission),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CameraContent(
    viewModel: CameraViewModel,
    resumeTrigger: Int,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSettingsDialog by remember { mutableStateOf(false) }
    // Dotyky v nastaveniach idú do iného okna; kým sú otvorené, stlmenie sa odkladá
    LaunchedEffect(showSettingsDialog) {
        while (showSettingsDialog) {
            viewModel.controller.onUserActivity()
            delay(10_000L)
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sensorAspectRatio = if (isLandscape) 4f / 3f else 3f / 4f

    uiState.pendingLensRemap?.let { remap ->
        LensRemapDialog(
            remap = remap,
            onKeepCalibration = { viewModel.controller.applyLensRemap(keepCalibration = true) },
            onWithoutCalibration = { viewModel.controller.applyLensRemap(keepCalibration = false) },
            onLater = { viewModel.controller.postponeLensRemap() }
        )
    }

    if (showSettingsDialog) {
        CameraSettingsDialog(
            lenses = uiState.availableLenses,
            selectedLens = uiState.selectedLens,
            onSelectLensForLimits = { lens -> viewModel.onLensSelected(lens) },
            currentMaxIso = uiState.maxAutoIsoLimit,
            currentAntiBlurShutterNs = uiState.antiBlurMinShutterSpeedNs,
            savedProfiles = uiState.savedProfiles,
            activeProfileName = uiState.activeProfileName,
            quickPresets = uiState.quickPresets,
            activeQuickPresetSlot = uiState.activeQuickPresetSlot,
            isShutterSoundEnabled = uiState.isShutterSoundEnabled,
            isModeNameOverlayEnabled = uiState.isModeNameOverlayEnabled,
            onToggleModeNameOverlay = { viewModel.setModeNameOverlayEnabled(it) },
            isShutterFlashScreenEnabled = uiState.isShutterFlashScreenEnabled,
            isControlHapticsEnabled = uiState.isControlHapticsEnabled,
            isFocusRingHapticsEnabled = uiState.isFocusRingHapticsEnabled,
            onToggleControlHaptics = { enabled -> viewModel.setControlHapticsEnabled(enabled) },
            onToggleFocusRingHaptics = { enabled -> viewModel.setFocusRingHapticsEnabled(enabled) },
            timerDurationSeconds = uiState.timerDurationSeconds,
            isTimerBeepEnabled = uiState.isTimerBeepEnabled,
            isTimerFlashBlinkEnabled = uiState.isTimerFlashBlinkEnabled,
            bracketingEvStep = uiState.bracketingEvStep,
            burstCount = uiState.burstCount,
            onChangeBurstCount = { viewModel.controller.setBurstCount(it) },
            focusBracketStepMultiplier = uiState.focusBracketStepMultiplier,
            onChangeFocusBracketStep = { m -> viewModel.controller.setFocusBracketStepMultiplier(m) },
            currentFocusStepProvider = { viewModel.controller.currentFocusBracketStep() },
            onToggleVisibility = { key, visible -> viewModel.toggleCameraVisibility(key, visible) },
            onSelectMaxIso = { iso -> viewModel.setMaxAutoIsoLimit(iso) },
            onSelectAntiBlurShutter = { speedNs -> viewModel.setAntiBlurMinShutterSpeed(speedNs) },
            onSaveProfile = { name -> viewModel.saveLimitsProfile(name) },
            onLoadProfile = { name -> viewModel.loadLimitsProfile(name) },
            onDeleteProfile = { name -> viewModel.deleteLimitsProfile(name) },
            onUpdateProfile = { oldName, newName, limits -> viewModel.updateLimitsProfile(oldName, newName, limits) },
            profileNameExists = { name -> viewModel.controller.profileNameExists(name) },
            nextFreeProfileName = { name -> viewModel.controller.nextFreeProfileName(name) },
            lensIo = LensIo(
                entries = { viewModel.controller.getLensEntries() },
                scan = { viewModel.controller.scanSensors() },
                specForId = { id -> viewModel.controller.sensorSpecForId(id) },
                update = { entry -> viewModel.controller.updateLensEntry(entry) },
                add = { sensor, label -> viewModel.controller.addLens(sensor, label) },
                remove = { key -> viewModel.controller.removeLens(key) },
                resetToAuto = { viewModel.controller.resetLensesToAuto() },
                calibrate = { key, slot ->
                    showSettingsDialog = false
                    viewModel.controller.startDistanceCalibration(key, slot)
                }
            ),
            profileIo = ProfileIo(
                exportLimitsProfile = { name -> viewModel.controller.exportLimitsProfile(name) },
                exportBackup = { viewModel.controller.exportBackup() },
                parseImport = { text -> viewModel.controller.parseImportFile(text) },
                addImportedLimitsProfile = { profile, name -> viewModel.controller.addImportedLimitsProfile(profile, name) },
                restoreBackup = { backup -> viewModel.controller.restoreBackup(backup) }
            ),
            onResetAllToDefaults = { viewModel.resetAllLimitsToDefault() },
            onLoadQuickPreset = { slot -> viewModel.loadQuickPreset(slot) },
            onSaveQuickPreset = { slot, name -> viewModel.saveQuickPreset(slot, name) },
            onRenameQuickPreset = { slot, name -> viewModel.renameQuickPreset(slot, name) },
            currentLimitsProvider = { viewModel.controller.getCurrentLimits() },
            onToggleShutterSound = { enabled -> viewModel.setShutterSoundEnabled(enabled) },
            onToggleShutterFlashScreen = { enabled -> viewModel.setShutterFlashScreenEnabled(enabled) },
            onChangeTimerDuration = { sec -> viewModel.controller.setTimerDurationSeconds(sec) },
            onToggleTimerBeep = { enabled -> viewModel.controller.setTimerBeepEnabled(enabled) },
            onToggleTimerFlashBlink = { enabled -> viewModel.controller.setTimerFlashBlinkEnabled(enabled) },
            onChangeBracketingEvStep = { step -> viewModel.controller.setBracketingEvStep(step) },
            timelapseIntervalSeconds = uiState.timelapseIntervalSeconds,
            timelapseDurationMinutes = uiState.timelapseDurationMinutes,
            storageAvailableFormatted = uiState.storageAvailableFormatted,
            isUnderExposureShortcutEnabled = uiState.isUnderExposureShortcutEnabled,
            underExposureEvThreshold = uiState.underExposureEvThreshold,
            underExposureDelaySeconds = uiState.underExposureDelaySeconds,
            onToggleUnderExposureShortcut = { enabled -> viewModel.setUnderExposureShortcutEnabled(enabled) },
            onChangeUnderExposureEvThreshold = { threshold -> viewModel.setUnderExposureEvThreshold(threshold) },
            onChangeUnderExposureDelaySeconds = { sec -> viewModel.setUnderExposureDelaySeconds(sec) },
            onChangeTimelapseInterval = { sec -> viewModel.controller.setTimelapseInterval(sec) },
            onChangeTimelapseDuration = { mins -> viewModel.controller.setTimelapseDuration(mins) },
            minIso = uiState.minIso,
            minExposureTimeNs = uiState.minExposureTimeNs,
            exposureCalibrationEv = uiState.exposureCalibrationEv,
            onChangeExposureCalibrationEv = { viewModel.controller.setExposureCalibrationEv(it) },
            isZslEnabled = uiState.isZslEnabled,
            onToggleZsl = { viewModel.controller.setZslEnabled(it) },
            isShadingModeOff = uiState.isShadingModeOff,
            onToggleShadingModeOff = { viewModel.controller.setShadingModeOff(it) },
            viewfinderMinBrightness = uiState.viewfinderMinBrightness,
            idleSleepSeconds = uiState.idleSleepSeconds,
            onChangeIdleSleepSeconds = { viewModel.controller.setIdleSleepSeconds(it) },
            fontSizeStep = uiState.fontSizeStep,
            screenRotation = uiState.screenRotation,
            onChangeScreenRotation = { viewModel.controller.setScreenRotation(it) },
            shakeWarning = uiState.shakeWarning,
            onChangeShakeWarning = { viewModel.controller.setShakeWarning(it) },
            exposureDisplay = uiState.exposureDisplay,
            onChangeExposureDisplay = { viewModel.controller.setExposureDisplay(it) },
            onChangeFontSizeStep = { viewModel.controller.setFontSizeStep(it) },
            isViewfinderBrightnessLocked = uiState.isViewfinderBrightnessLocked,
            onToggleViewfinderBrightnessLock = { viewModel.controller.setViewfinderBrightnessLocked(it) },
            underExposureAutoIso = uiState.underExposureAutoIso,
            onChangeUnderExposureAutoIso = { viewModel.controller.setUnderExposureAutoIso(it) },
            onChangeViewfinderMinBrightness = { viewModel.controller.setViewfinderMinBrightness(it) },
            onSwapQuickPresets = { slotA, slotB -> viewModel.swapQuickPresets(slotA, slotB) },
            onDismiss = { showSettingsDialog = false }
        )
    }

    // movableContentOf v remember by inak navždy držal hodnoty z prvého vykreslenia
    val latestUiState by rememberUpdatedState(uiState)
    val latestResumeTrigger by rememberUpdatedState(resumeTrigger)
    // Tlačidlo 1:1 je mimo hľadáčika, stav lupy preto žije tu
    var isDmfOpen by remember { mutableStateOf(false) }
    val onToggleDmf = {
        if (!isDmfOpen) viewModel.controller.holdFocusForLoupe()
        isDmfOpen = !isDmfOpen
    }

    // Kalibrácia sa robí v lupe: otvorí sa sama, keď už beží kamera, a počas kalibrácie sa nedá zavrieť
    val isCalibrating = uiState.distanceCalibration != null
    LaunchedEffect(isCalibrating, uiState.selectedLens?.uniqueKey) {
        if (!isCalibrating) return@LaunchedEffect
        var waitedMs = 0
        while (!viewModel.controller.isPreviewActive() && waitedMs < 3000) {
            delay(100)
            waitedMs += 100
        }
        delay(300)
        when {
            isDmfOpen -> Unit
            viewModel.controller.isPreviewActive() -> {
                CameraDiagnostics.log("CALIBRATION", "Opening the loupe")
                onToggleDmf()
            }
            else -> CameraDiagnostics.log("CALIBRATION", "Camera not ready, loupe not opened")
        }
    }
    // Po kalibrácii sa lupa zavrie, zaostrenie ostane
    var wasCalibrating by remember { mutableStateOf(false) }
    LaunchedEffect(isCalibrating) {
        if (wasCalibrating && !isCalibrating) isDmfOpen = false
        wasCalibrating = isCalibrating
    }
    BackHandler(enabled = uiState.distanceCalibration != null) {
        viewModel.controller.cancelDistanceCalibration()
    }
    val viewfinderSlot = remember {
        movableContentOf { lpLandscape: Boolean, lpAspect: Float ->
            ViewfinderSurface(
                uiState = latestUiState,
                sensorAspectRatio = lpAspect,
                viewModel = viewModel,
                isLandscape = lpLandscape,
                resumeTrigger = latestResumeTrigger,
                isDmfOpen = isDmfOpen,
                onCloseDmf = { if (latestUiState.distanceCalibration == null) isDmfOpen = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (isLandscape) {
            LandscapeCameraLayout(
                uiState = uiState,
                sensorAspectRatio = sensorAspectRatio,
                viewModel = viewModel,
                resumeTrigger = resumeTrigger,
                onOpenSettings = { showSettingsDialog = true },
                isDmfOpen = isDmfOpen,
                onToggleDmf = onToggleDmf,
                viewfinderContent = { viewfinderSlot(true, sensorAspectRatio) },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PortraitCameraLayout(
                uiState = uiState,
                sensorAspectRatio = sensorAspectRatio,
                viewModel = viewModel,
                resumeTrigger = resumeTrigger,
                onOpenSettings = { showSettingsDialog = true },
                isDmfOpen = isDmfOpen,
                onToggleDmf = onToggleDmf,
                viewfinderContent = { viewfinderSlot(false, sensorAspectRatio) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Eco OLED Blackout overlay počas aktívneho časozberu (s orientáciou, batériou a časom)
        if (uiState.isTimelapseOledDimmed) {
            val context = LocalContext.current
            val batteryManager = remember(context) { context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager }
            var batteryPct by remember { mutableIntStateOf(batteryManager?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1) }

            val startTimeMs = remember(uiState.isTimelapseRunning) { System.currentTimeMillis() }
            var elapsedSec by remember { mutableStateOf(0L) }

            LaunchedEffect(uiState.isTimelapseRunning) {
                while (uiState.isTimelapseRunning) {
                    elapsedSec = maxOf(0L, (System.currentTimeMillis() - startTimeMs) / 1000L)
                    batteryManager?.let {
                        batteryPct = it.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    }
                    delay(1000L)
                }
            }

            fun formatDuration(seconds: Long): String {
                val h = seconds / 3600
                val m = (seconds % 3600) / 60
                val s = seconds % 60
                return if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
                else String.format(Locale.US, "%02d:%02d", m, s)
            }

            val durationMin = uiState.timelapseDurationMinutes
            val remainingText = if (durationMin > 0) {
                val totalSec = durationMin * 60L
                val remSec = maxOf(0L, totalSec - elapsedSec)
                formatDuration(remSec)
            } else {
                "∞"
            }
            val elapsedText = formatDuration(elapsedSec)
            val batteryText = if (batteryPct >= 0) "🔋 $batteryPct %" else ""

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { viewModel.controller.wakeTimelapseDimmed() }
                    .testTag("timelapse_oled_blackout"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 10.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "TIMELAPSE ACTIVE",
                            color = RawAmber.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.sp
                        )
                        if (batteryText.isNotEmpty()) {
                            Text(
                                text = "•  $batteryText",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Text(
                        text = "${uiState.timelapseShotCount} shots",
                        color = Color.White,
                        fontSize = if (isLandscape) 26.sp else 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    if (isLandscape) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Elapsed: $elapsedText",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Remaining: $remainingText",
                                color = RawAmber.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Elapsed: $elapsedText",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = if (durationMin > 0) "Remaining: $remainingText" else "Duration: unlimited",
                                color = RawAmber.copy(alpha = 0.85f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 14.dp))

                    Text(
                        text = "Tap anywhere to wake the screen",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Interný Fullscreen prehliadač fotografií
        if (uiState.idleStage == IdleStage.ASLEEP) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        viewModel.controller.onUserActivity()
                    }
                    .testTag("idle_sleep_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Camera is sleeping · Tap to wake",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        if (uiState.isFullscreenViewerOpen) {
            FullscreenPhotoViewer(
                saveResult = uiState.fullscreenPhotoResult ?: uiState.lastSavedResult,
                sessionPhotos = uiState.sessionPhotos,
                onClose = { viewModel.controller.closeFullscreenViewer() }
            )
        }
    }
}

@Composable
private fun PortraitCameraLayout(
    uiState: CameraUiState,
    sensorAspectRatio: Float,
    viewModel: CameraViewModel,
    resumeTrigger: Int,
    onOpenSettings: () -> Unit,
    isDmfOpen: Boolean,
    onToggleDmf: () -> Unit,
    viewfinderContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val presetPlacement = rememberPresetStripPlacement(activePresetName(uiState))
        Box(modifier = Modifier.fillMaxWidth()) {
            TopCameraHud(
                uiState = uiState,
                onOpenSettings = onOpenSettings,
                onSelectPreset = { viewModel.loadQuickPreset(it) },
                presetNameInRow = presetPlacement == PresetStripPlacement.IN_ROW,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
            PresetNameStrip(uiState, presetPlacement, onSelectPreset = { viewModel.loadQuickPreset(it) })
        }

        if (uiState.errorMessage != null) {
            ErrorBanner(
                errorMessage = uiState.errorMessage!!,
                onDismiss = { viewModel.dismissError() }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            viewfinderContent()

            if (uiState.activeSlider != SliderMode.NONE || uiState.isShutterModeSelectorOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures {
                                viewModel.toggleSlider(SliderMode.NONE)
                                viewModel.controller.toggleShutterModeSelector(false)
                            }
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            contentAlignment = Alignment.Center
        ) {
            ManualControlSliders(
                uiState = uiState,
                onSetManualIso = { viewModel.setManualIso(it) },
                onUnlockIso = { viewModel.unlockIso() },
                onSetManualExposureTime = { viewModel.setManualExposureTime(it) },
                onUnlockExposureTime = { viewModel.unlockExposureTime() },
                isVertical = false
            )
        }

        // Spodný ovládací blok s vrstvou nad (zIndex)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .zIndex(if (uiState.isShutterModeSelectorOpen) 20f else 0f),
            contentAlignment = Alignment.Center
        ) {
            val calibrationSession = uiState.distanceCalibration
            if (calibrationSession != null) {
                CalibrationPanelFor(calibrationSession, viewModel, isDmfOpen, onToggleDmf, Modifier.fillMaxSize())
            } else {
                BottomCameraControls(
                    uiState = uiState,
                    viewModel = viewModel,
                    isDmfOpen = isDmfOpen,
                    onToggleDmf = onToggleDmf,
                    onLensSelected = { viewModel.onLensSelected(it) },
                    onShutterClick = { viewModel.takePicture() },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LandscapeCameraLayout(
    uiState: CameraUiState,
    sensorAspectRatio: Float,
    viewModel: CameraViewModel,
    resumeTrigger: Int,
    onOpenSettings: () -> Unit,
    isDmfOpen: Boolean,
    onToggleDmf: () -> Unit,
    viewfinderContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Tlačidlo nastavení vľavo
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(44.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            // Pod pásom stavovej lišty aj keď je skrytá: niektoré systémy (MagicOS) tam po spustení ukážu pás,
            // ktorý zachytí ťuknutie
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .padding(top = statusBarHeightIgnoringVisibility())
                    .padding(top = 4.dp)
                    .size(36.dp)
                    .testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Čistý hľadáčik bez akéhokoľvek susedného medziboxu
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(4f / 3f)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            viewfinderContent()

            if (uiState.activeSlider != SliderMode.NONE || uiState.isShutterModeSelectorOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures {
                                viewModel.toggleSlider(SliderMode.NONE)
                                viewModel.controller.toggleShutterModeSelector(false)
                            }
                        }
                )
            }
        }

        // Pravý ovládací blok s vrstvou nad (zIndex)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .navigationBarsPadding()
                .zIndex(if (uiState.isShutterModeSelectorOpen) 20f else 0f)
        ) {
        val calibrationSession = uiState.distanceCalibration
        if (calibrationSession != null) {
            CalibrationPanelFor(calibrationSession, viewModel, isDmfOpen, onToggleDmf, Modifier.fillMaxSize().statusBarsPadding())
        } else {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Pevný vyhradený slot (44 dp, pri väčšom písme širší) – tlačidlá menu vpravo už nikdy neodskočia
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(verticalSliderSlotWidth())
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                ManualControlSliders(
                    uiState = uiState,
                    onSetManualIso = { viewModel.setManualIso(it) },
                    onUnlockIso = { viewModel.unlockIso() },
                    onSetManualExposureTime = { viewModel.setManualExposureTime(it) },
                    onUnlockExposureTime = { viewModel.unlockExposureTime() },
                    isVertical = true
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 1.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Názov presetu úplne hore v paneli (v páse stavovej lišty), expozícia pod ním ostáva na svojom mieste
                val landscapePresetName = activePresetName(uiState)
                val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                Box(modifier = Modifier.fillMaxWidth()) {
                if (landscapePresetName != null) {
                    ActivePresetLabel(uiState, onSelectPreset = { viewModel.loadQuickPreset(it) }, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.TopCenter))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (landscapePresetName != null) maxOf(statusTop + 6.dp, 30.dp) else statusTop + 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isAnyLocked = uiState.isAnyLocked
                    val isoText = when {
                        uiState.isIsoLocked -> "ISO ${uiState.manualIso}"
                        uiState.iso != null -> "ISO ${uiState.iso}"
                        else -> "ISO --"
                    }
                    val timeText = when {
                        uiState.isExposureTimeLocked && uiState.manualExposureTimeNs != null -> CameraUtils.formatExposureSeconds(uiState.manualExposureTimeNs!!)
                        uiState.exposureTimeNs != null -> CameraUtils.formatExposureSeconds(uiState.exposureTimeNs!!)
                        else -> "--"
                    }
                    val evText = uiState.evOffsetFormatted

                    // Jeden riadok, kým sa aktuálne hodnoty zmestia, inak EV pod ním.
                    val exposureStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    val textMeasurer = rememberTextMeasurer()
                    val exposureColor = if (isAnyLocked) RawAmber else Color.White
                    BoxWithConstraints(contentAlignment = Alignment.Center) {
                        val oneLineText = "$isoText • $timeText • $evText"
                        // Písmo je neproporcionálne, šírka závisí iba od počtu znakov
                        val oneLineWidth = remember(textMeasurer, exposureStyle, oneLineText.length) {
                            textMeasurer.measure(oneLineText, exposureStyle, maxLines = 1, softWrap = false).size.width
                        }
                        val oneLine = oneLineWidth <= constraints.maxWidth
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val evColor = if (isEvOutOfRange(uiState)) EvWarningRed else exposureColor
                            Text(
                                text = if (oneLine) {
                                    buildAnnotatedString {
                                        append("$isoText • $timeText • ")
                                        withStyle(SpanStyle(color = evColor)) { append(evText) }
                                    }
                                } else AnnotatedString("$isoText • $timeText"),
                                color = exposureColor,
                                style = exposureStyle,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (!oneLine) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(text = evText, color = evColor, style = exposureStyle, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlatIsoButton(uiState = uiState, viewModel = viewModel)
                    FlatExposureTimeButton(uiState = uiState, viewModel = viewModel)
                    FlatAutoButton(uiState = uiState, viewModel = viewModel)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .zIndex(if (uiState.isShutterModeSelectorOpen) 30f else 0f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SelfTimerButton(uiState = uiState, viewModel = viewModel)
                        FlatFlashButton(uiState = uiState, viewModel = viewModel)
                    }

                    ShutterButton(
                        uiState = uiState,
                        onShutterClick = {
                            viewModel.takePicture()
                        },
                        onSetShutterMode = { mode ->
                            performDeviceHaptic(context, uiState.isControlHapticsEnabled)
                            viewModel.controller.setShutterMode(mode)
                        },
                        onToggleSelector = { viewModel.controller.toggleShutterModeSelector(it) }
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LoupeButton(
                            isAvailable = viewModel.controller.hasAutofocus,
                            isOpen = isDmfOpen,
                            onToggle = onToggleDmf
                        )
                        GalleryThumbnailButton(
                            lastSavedResult = uiState.lastSavedResult,
                            onClick = { viewModel.controller.openFullscreenViewer() },
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LensSelectorPills(
                        lenses = uiState.availableLenses,
                        selectedLens = uiState.selectedLens,
                        onSelectLens = { viewModel.onLensSelected(it) }
                    )
                }
            }
        }
        }

        if (uiState.errorMessage != null) {
            Box(modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)) {
                ErrorBanner(
                    errorMessage = uiState.errorMessage!!,
                    onDismiss = { viewModel.dismissError() }
                )
            }
        }
        }
    }
}
@Composable
private fun ViewfinderSurface(
    uiState: CameraUiState,
    sensorAspectRatio: Float,
    viewModel: CameraViewModel,
    isLandscape: Boolean,
    resumeTrigger: Int,
    isDmfOpen: Boolean,
    onCloseDmf: () -> Unit,
    modifier: Modifier = Modifier
) {
    var boundTextureView by remember { mutableStateOf<TextureView?>(null) }
    var dmfCropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var customLoupeOffset by remember { mutableStateOf<Offset?>(null) }
    var surfaceGeneration by remember { mutableIntStateOf(0) }

    // Otočenie o 180° nepošle zmenu konfigurácie (rozmery ostávajú), rotáciu preto sleduje DisplayListener
    val viewfinderContext = LocalContext.current
    val displayManager = remember(viewfinderContext) {
        viewfinderContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    }
    var displayRotation by remember {
        mutableIntStateOf(displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0)
    }
    DisposableEffect(displayManager) {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    displayManager.getDisplay(displayId)?.let { displayRotation = it.rotation }
                }
            }
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
        }
        displayManager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { displayManager.unregisterDisplayListener(listener) }
    }

    LaunchedEffect(uiState.selectedLens) {
        onCloseDmf()
        dmfCropBitmap = null
        customLoupeOffset = null
    }

    LaunchedEffect(isDmfOpen) {
        if (!isDmfOpen) customLoupeOffset = null
    }

    // Po návrate do aplikácie nemusí byť TextureView hneď dostupný (Honor) a bez nového kreslenia by sa
    // kamera už neotvorila. Skúšame opakovane; ak nepríde, vytvoríme nový TextureView ako pri otočení.
    LaunchedEffect(resumeTrigger) {
        if (resumeTrigger <= 0) return@LaunchedEffect
        repeat(30) { attempt ->
            if (viewModel.controller.hasPreviewSurface()) return@LaunchedEffect
            val tv = boundTextureView
            if (tv != null && tv.isAvailable && tv.surfaceTexture != null) {
                val optimalSize = viewModel.getOptimalPreviewSize(isLandscape)
                if (optimalSize != null) {
                    tv.surfaceTexture?.setDefaultBufferSize(optimalSize.width, optimalSize.height)
                }
                CameraDiagnostics.log("RESUME", "TextureView available after ${attempt * 100} ms, opening the camera")
                viewModel.onSurfaceAvailable(Surface(tv.surfaceTexture), tv.surfaceTexture)
                return@LaunchedEffect
            }
            tv?.invalidate()
            delay(100)
        }
        if (!viewModel.controller.hasPreviewSurface()) {
            CameraDiagnostics.log("RESUME", "TextureView still unavailable after 3 s, creating a new one")
            surfaceGeneration++
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val containerWidthPx = constraints.maxWidth.toFloat()
        val containerHeightPx = constraints.maxHeight.toFloat()
        if (containerWidthPx <= 0f || containerHeightPx <= 0f) return@BoxWithConstraints

        val containerRatio = containerWidthPx / containerHeightPx
        val (targetWidthPx, targetHeightPx) = if (containerRatio > sensorAspectRatio) {
            Pair(containerHeightPx * sensorAspectRatio, containerHeightPx)
        } else {
            Pair(containerWidthPx, containerWidthPx / sensorAspectRatio)
        }

        val context = LocalContext.current
        val density = LocalDensity.current
        val targetWidthDp = with(density) { targetWidthPx.toDp() }
        val targetHeightDp = with(density) { targetHeightPx.toDp() }

        val viewWidthInt = targetWidthPx.toInt()
        val viewHeightInt = targetHeightPx.toInt()

        val showLowLightShortcut = rememberLowLightShortcut(uiState, isDmfOpen)
        val showShakeWarning = rememberShakeWarning(uiState, isDmfOpen)

        val activeFocusPoint = uiState.focusPoint ?: Offset(viewWidthInt / 2f, viewHeightInt / 2f)
        // Lupa zaberá rovnaký diel hľadáčika na každom telefóne (na S23 180 dp), na jemnejšom displeji je preto väčšia;
        // výrez rastie spolu s ňou, takže zväčšenie ostáva rovnaké
        val loupeDiameterPx = maxOf(with(density) { 180.dp.toPx() }, LOUPE_VIEWFINDER_FRACTION * minOf(viewWidthInt, viewHeightInt))
        val loupeRadiusPx = loupeDiameterPx / 2f
        val loupeCropPx = (loupeDiameterPx / density.density).roundToInt()

        val clampedFocusPoint = remember(activeFocusPoint, viewWidthInt, viewHeightInt, loupeRadiusPx) {
            Offset(
                x = activeFocusPoint.x.coerceIn(loupeRadiusPx, maxOf(loupeRadiusPx, viewWidthInt - loupeRadiusPx)),
                y = activeFocusPoint.y.coerceIn(loupeRadiusPx, maxOf(loupeRadiusPx, viewHeightInt - loupeRadiusPx))
            )
        }

        // Aktuálny stred lupy (buď bod po zaostrení, alebo pozícia ručne posunutá dlhým podržaním)
        val effectiveLoupePoint = customLoupeOffset ?: clampedFocusPoint

        // Živý odber pre lupu naviazaný na skutočné natočenie a presúvaný stred
        LaunchedEffect(isDmfOpen, effectiveLoupePoint, loupeCropPx) {
            while (isDmfOpen) {
                val tv = boundTextureView
                if (tv != null && tv.isAvailable) {
                    try {
                        val rawBmp = tv.bitmap
                        if (rawBmp != null) {
                            val transformMatrix = Matrix()
                            tv.getTransform(transformMatrix)
                            val displayBmp = if (!transformMatrix.isIdentity) {
                                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, transformMatrix, true)
                            } else {
                                rawBmp
                            }

                            val scaleX = displayBmp.width.toFloat() / viewWidthInt.toFloat()
                            val scaleY = displayBmp.height.toFloat() / viewHeightInt.toFloat()

                            val bmpCenterX = (effectiveLoupePoint.x * scaleX).toInt()
                            val bmpCenterY = (effectiveLoupePoint.y * scaleY).toInt()

                            val cropSize = loupeCropPx
                            val left = (bmpCenterX - cropSize / 2).coerceIn(0, maxOf(0, displayBmp.width - cropSize))
                            val top = (bmpCenterY - cropSize / 2).coerceIn(0, maxOf(0, displayBmp.height - cropSize))

                            dmfCropBitmap = Bitmap.createBitmap(displayBmp, left, top, cropSize, cropSize)
                            if (displayBmp != rawBmp) {
                                rawBmp.recycle()
                            }
                        }
                    } catch (_: Exception) {}
                }
                delay(40)
            }
        }

        Box(
            modifier = Modifier
                .size(targetWidthDp, targetHeightDp)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            key(surfaceGeneration) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        boundTextureView = this
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                val optimalSize = viewModel.getOptimalPreviewSize(isLandscape)
                                if (optimalSize != null) {
                                    surface.setDefaultBufferSize(optimalSize.width, optimalSize.height)
                                }
                                configureTransform(this@apply, width, height, optimalSize, isLandscape)
                                viewModel.onSurfaceAvailable(Surface(surface), surface)
                            }

                            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                                val optimalSize = viewModel.getOptimalPreviewSize(isLandscape)
                                configureTransform(this@apply, width, height, optimalSize, isLandscape)
                            }

                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                viewModel.onSurfaceDestroyed()
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                        }
                    }
                },
                update = { textureView ->
                    boundTextureView = textureView
                    // Čítanie stavu zaručí nový prepočet pri každej zmene rotácie displeja
                    @Suppress("UNUSED_VARIABLE") val rotationForTransform = displayRotation
                    val optimalSize = viewModel.getOptimalPreviewSize(isLandscape)
                    configureTransform(textureView, viewWidthInt, viewHeightInt, optimalSize, isLandscape)
                },
                modifier = Modifier.fillMaxSize()
            )
            }

            // Simulácia expozície: v automatike je náhľad vždy „správne“ svetlý, fotka však môže byť pre limity tmavšia
            // (alebo pri ručnej hodnote svetlejšia). Obraz hľadáčika sa prepočíta o odchýlku fotky v lineárnom svetle
            // (sRGB -> lineárne × 2^EV -> sRGB), svetlá sa pri zosvetlení prepália. Lupa ostáva bez úpravy na ostrenie.
            val previewIsAuto = !uiState.isAeLocked && !(uiState.manualIso != null && uiState.manualExposureTimeNs != null)
            val simulationEv = if (uiState.exposureDisplay.simulateInViewfinder && previewIsAuto) {
                ExposureSimulation.shiftEv(uiState.evDiffValue.toFloat(), uiState.selectedLens)
            } else 0f

            // Kým automatika telefónu hľadá expozíciu, mení sa jas náhľadu aj odchýlka; simulácia drží poslednú
            // ustálenú hodnotu, inak by obraz preblikával
            var steadySimulationEv by remember { mutableStateOf(simulationEv) }
            if (!uiState.isAeSearching || simulationEv == 0f) steadySimulationEv = simulationEv
            val animatedEv by animateFloatAsState(targetValue = steadySimulationEv, animationSpec = tween(400), label = "exposureSimulation")
            // Hodnoty animácie sa sledujú cez snapshotFlow: čítanie iba vnútri SideEffect Compose nesleduje a efekt by
            // ostal visieť (napr. pri zámku, keď sa nič iné neprekresľuje)
            val currentTextureView = boundTextureView
            LaunchedEffect(currentTextureView) {
                val tv = currentTextureView ?: return@LaunchedEffect
                snapshotFlow { animatedEv }
                    .distinctUntilChanged { old, new -> abs(old - new) < 0.02f && (new != 0f || old == 0f) }
                    .collect { ev -> ExposureSimulation.applyToView(tv, ev) }
            }

            // Keď je lupa zatvorená: bežné zaostrovanie a zámok AE/AF
            if (!isDmfOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(viewWidthInt, viewHeightInt) {
                            detectTapGestures(
                                onTap = { offset ->
                                    viewModel.onTapToFocus(offset.x, offset.y, viewWidthInt, viewHeightInt)
                                },
                                onLongPress = { offset ->
                                    viewModel.onLongPressLock(offset.x, offset.y, viewWidthInt, viewHeightInt)
                                }
                            )
                        }
                )
            } else {
                // Keď je lupa otvorená: vrstva zachytí ťuknutie mimo lupy a zatvorí ju
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(50f)
                        .pointerInput(Unit) {
                            detectTapGestures { onCloseDmf() }
                        }
                )
            }

            // Štandardný kruh zaostrenia (zobrazuje sa iba ak nie je otvorená lupa)
            if (uiState.showFocusRing && uiState.focusPoint != null && !isDmfOpen) {
                FocusIndicatorView(
                    point = uiState.focusPoint,
                    state = uiState.focusRingState,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

            // 180 dp kruhová lupa s podporou plynulého presúvania dlhým podržaním
            if (isDmfOpen) {
                DmfLoupeView(
                    loupeSize = with(density) { loupeDiameterPx.toDp() },
                    exposureSimulationEv = animatedEv,
                    focusPoint = effectiveLoupePoint,
                    cropBitmap = dmfCropBitmap,
                    initialFocusDistance = viewModel.controller.getLastFocusDistance(),
                    onAdjustFocus = { delta ->
                        viewModel.controller.adjustManualFocusDistance(delta)
                    },
                    onLimitReached = { viewModel.performFocusLimitTick() },
                    onMoveLoupe = { delta ->
                        val current = customLoupeOffset ?: clampedFocusPoint
                        val newX = (current.x + delta.x).coerceIn(loupeRadiusPx, maxOf(loupeRadiusPx, viewWidthInt - loupeRadiusPx))
                        val newY = (current.y + delta.y).coerceIn(loupeRadiusPx, maxOf(loupeRadiusPx, viewHeightInt - loupeRadiusPx))
                        customLoupeOffset = Offset(newX, newY)
                    },
                    onTapRefocus = {
                        viewModel.onRefocusAtLoupe(effectiveLoupePoint.x, effectiveLoupePoint.y, viewWidthInt, viewHeightInt)
                    },
                    onLongPressLock = {
                        viewModel.onLongPressLock(effectiveLoupePoint.x, effectiveLoupePoint.y, viewWidthInt, viewHeightInt)
                    },
                    ringState = uiState.focusRingState,
                    focusCalibration = uiState.selectedLens?.focusCalibration ?: 1,
                    equivalentMm = uiState.selectedLens?.equivalentMm ?: 24f,
                    distanceCalibration = uiState.selectedLens?.distanceCalibration.orEmpty(),
                    lensFocusDiopters = uiState.lensFocusDiopters,
                    maxFocusDiopters = viewModel.controller.getMaxFocusDistance(),
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

            // Výnimka z čistého hľadáčika: v šere si ju treba všimnúť a v nastaveniach sa dá vypnúť
            LowLightShortcutButton(
                visible = showLowLightShortcut,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(58f)
            )
            // Pod ikonou slabého svetla: čas je dlhší, než sa dá bezpečne udržať v ruke
            ShakeWarningButton(
                visible = showShakeWarning,
                onClick = { viewModel.controller.applyShakeFix() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 48.dp)
                    .zIndex(58f)
            )

            // Po zmene režimu spúšte krátko jeho názov dole v hľadáčiku (vypína sa v nastaveniach, karta Modes)
            ModeNameFlash(
                mode = uiState.shutterMode,
                enabled = uiState.isModeNameOverlayEnabled,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .zIndex(57f)
            )

            if (uiState.exposureCountdownText != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(RawDarkBackground.copy(alpha = 0.85f))
                        .border(1.5.dp, RawAmber, CircleShape)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = uiState.exposureCountdownText!!,
                        color = RawAmber,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (uiState.isFlashActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                )
            }
        }
    }
}

private fun configureTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    previewSize: Size?,
    isLandscape: Boolean
) {
    if (viewWidth <= 0 || viewHeight <= 0) return
    val matrix = Matrix()
    val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
    val centerX = viewRect.centerX()
    val centerY = viewRect.centerY()

    val previewW = previewSize?.width?.toFloat() ?: 1440f
    val previewH = previewSize?.height?.toFloat() ?: 1080f

    val displayRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        textureView.context.display?.rotation ?: Surface.ROTATION_0
    } else {
        @Suppress("DEPRECATION")
        (textureView.context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
    }

    if (displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270) {
        val bufferRect = RectF(0f, 0f, previewH, previewW)
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(viewHeight.toFloat() / previewH, viewWidth.toFloat() / previewW)
        matrix.postScale(scale, scale, centerX, centerY)
        val rotationAngle = if (displayRotation == Surface.ROTATION_270) 90f else 270f
        matrix.postRotate(rotationAngle, centerX, centerY)
    } else if (displayRotation == Surface.ROTATION_180) {
        matrix.postRotate(180f, centerX, centerY)
    } else {
        matrix.reset()
    }
    textureView.setTransform(matrix)
}

@Composable
private fun ErrorBanner(
    errorMessage: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFB91C1C))
            .clickable { onDismiss() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = errorMessage,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun TopCameraHud(
    uiState: CameraUiState,
    onOpenSettings: () -> Unit,
    onSelectPreset: (Int) -> Unit,
    presetNameInRow: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CameraExposureInfoBadge(uiState = uiState)

        // Bez miesta nad riadkom (široký výrez): názov presetu v strede medzi ISO a EV
        if (presetNameInRow) {
            ActivePresetLabel(uiState, onSelectPreset = onSelectPreset, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = TextAlign.Center)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CameraEvBadge(
                evText = uiState.evOffsetFormatted,
                isAnyLocked = uiState.isAnyLocked,
                isOutOfRange = isEvOutOfRange(uiState)
            )

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(36.dp).testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** Výška stavovej lišty aj vtedy, keď je skrytá (z okna; bez experimentálneho API Compose). */
@Composable
private fun statusBarHeightIgnoringVisibility(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    val px = androidx.core.view.ViewCompat.getRootWindowInsets(view)
        ?.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
    return with(density) { px.toDp() }
}

/** Fotka bude od merania tmavšia alebo svetlejšia viac, ako dovoľuje hranica z nastavení. */
private fun isEvOutOfRange(uiState: CameraUiState): Boolean =
    abs(uiState.evDiffValue) > uiState.exposureDisplay.warningThresholdEv + 0.05

private val EvWarningRed = Color(0xFFFF3B30)

/** Priemer lupy ako diel kratšej strany hľadáčika: na S23 presne pôvodných 180 dp z 384 dp. */
private const val LOUPE_VIEWFINDER_FRACTION = 0.469f

/** Názov aktívneho presetu, alebo null, keď žiadny nie je aktívny. */
private fun activePresetName(uiState: CameraUiState): String? =
    uiState.activeQuickPresetSlot?.let { slot -> uiState.quickPresets.find { it.slot == slot }?.name }?.takeIf { it.isNotBlank() }

private fun shutterModeLabel(mode: ShutterMode): String = when (mode) {
    ShutterMode.NORMAL -> "Single shot"
    ShutterMode.BURST -> "Burst"
    ShutterMode.BRACKETING -> "Exposure bracketing"
    ShutterMode.FOCUS_BRACKETING -> "Focus bracketing"
    ShutterMode.TIMELAPSE -> "Timelapse"
}

/** Názov režimu spúšte na 1,5 s po jeho zmene (nie pri štarte aplikácie ani pri otočení). */
@Composable
private fun ModeNameFlash(mode: ShutterMode, enabled: Boolean, modifier: Modifier = Modifier) {
    var shownMode by remember { mutableStateOf<ShutterMode?>(null) }
    var lastMode by remember { mutableStateOf(mode) }
    LaunchedEffect(mode) {
        if (mode == lastMode) return@LaunchedEffect
        lastMode = mode
        if (!enabled) return@LaunchedEffect
        shownMode = mode
        delay(1500)
        shownMode = null
    }
    AnimatedVisibility(
        visible = shownMode != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(400)),
        modifier = modifier
    ) {
        Text(
            text = shutterModeLabel(shownMode ?: lastMode),
            color = RawAmber,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

private val PRESET_TOUCH_EXPAND_H = 14.dp
private val PRESET_TOUCH_EXPAND_V = 12.dp

/**
 * Plocha pre dotyk presahuje prvok o [horizontal]/[vertical] na každú stranu, rozmer a poloha prvku
 * v rozložení ostávajú rovnaké. Vnútri zväčšenej plochy treba obsah odsadiť rovnakým `padding`.
 */
private fun Modifier.expandedTouchArea(horizontal: Dp, vertical: Dp, touch: Modifier): Modifier =
    this
        .layout { measurable, constraints ->
            val h = horizontal.roundToPx()
            val v = vertical.roundToPx()
            val placeable = measurable.measure(constraints.offset(2 * h, 2 * v))
            layout((placeable.width - 2 * h).coerceAtLeast(0), (placeable.height - 2 * v).coerceAtLeast(0)) {
                placeable.place(-h, -v)
            }
        }
        .then(touch)
        .padding(horizontal = horizontal, vertical = vertical)

/**
 * Jantárový názov presetu; sivý, keď ručné ISO alebo čas S preset nahrádzajú.
 * Ťuknutie (aj dlhé podržanie) otvorí bublinu s uloženými (neprázdnymi) presetmi; výber preset prepne a bublinu zavrie.
 */
@Composable
private fun ActivePresetLabel(
    uiState: CameraUiState,
    onSelectPreset: (Int) -> Unit,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    fontSize: TextUnit = 12.sp
) {
    val name = activePresetName(uiState) ?: return
    val overridden = uiState.manualIso != null || uiState.manualExposureTimeNs != null
    val filled = uiState.quickPresets.filter { it.limits.isNotEmpty() }.sortedBy { it.slot }
    val haptic = LocalHapticFeedback.current
    var pickerOpen by remember { mutableStateOf(false) }
    var labelHeight by remember { mutableIntStateOf(0) }
    val hasChoices = filled.isNotEmpty()
    Box(
        modifier = modifier
            .onSizeChanged { labelHeight = it.height }
            .expandedTouchArea(PRESET_TOUCH_EXPAND_H, PRESET_TOUCH_EXPAND_V, touch = Modifier.pointerInput(hasChoices) {
                detectTapGestures(
                    onTap = { if (hasChoices) pickerOpen = true },
                    onLongPress = {
                        if (hasChoices) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            pickerOpen = true
                        }
                    }
                )
            })
    ) {
        Text(
            text = name,
            color = if (overridden) Color.White.copy(alpha = 0.45f) else RawAmber,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = if (textAlign != null) Modifier.fillMaxWidth() else Modifier
        )
        if (pickerOpen) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, labelHeight + with(LocalDensity.current) { 6.dp.roundToPx() }),
                onDismissRequest = { pickerOpen = false },
                properties = PopupProperties(focusable = true)
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1C1C1E))
                        .width(IntrinsicSize.Max)
                        .padding(vertical = 4.dp)
                ) {
                    filled.forEach { preset ->
                        val isActive = preset.slot == uiState.activeQuickPresetSlot
                        Text(
                            text = preset.name.ifBlank { "Preset ${preset.slot}" },
                            color = if (isActive) RawAmber else Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickerOpen = false
                                    if (!isActive) onSelectPreset(preset.slot)
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

private enum class PresetStripPlacement { NONE, LEFT, RIGHT, IN_ROW }

private val PRESET_STRIP_RIGHT_GAP = 48.dp

/**
 * Kde na výšku ukázať názov presetu bez posunu hľadáčika: v páse nad riadkom ISO (miesto stavovej lišty a výrezu
 * kamery) na strane, kde telefón nehlási výrez. Ak sa tam nezmestí (široký výrez, nízky pás), v strede riadku ISO.
 */
@Composable
private fun rememberPresetStripPlacement(name: String?): PresetStripPlacement {
    if (name == null) return PresetStripPlacement.NONE
    val density = LocalDensity.current
    val view = LocalView.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val screenWidthPx = view.width.takeIf { it > 0 } ?: view.resources.displayMetrics.widthPixels
    val measurer = rememberTextMeasurer()
    val textWidthPx = remember(name, density, measurer) {
        measurer.measure(name, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace), maxLines = 1).size.width
    }
    val needHeightPx = with(density) { 14.dp.toPx() }
    if (topInsetPx < needHeightPx) return PresetStripPlacement.IN_ROW
    val cutouts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        view.rootWindowInsets?.displayCutout?.boundingRects.orEmpty().filter { it.top <= topInsetPx }
    } else emptyList()
    val marginPx = with(density) { 16.dp.toPx() }
    val leftFree = (cutouts.minOfOrNull { it.left } ?: screenWidthPx) - marginPx * 2
    // Vpravo hore kreslí Android zelenú bodku „kamera sa používa“, preto vpravo väčší odstup
    val rightFree = screenWidthPx - (cutouts.maxOfOrNull { it.right } ?: 0) - marginPx - with(density) { PRESET_STRIP_RIGHT_GAP.toPx() }
    return when {
        leftFree >= textWidthPx -> PresetStripPlacement.LEFT
        rightFree >= textWidthPx -> PresetStripPlacement.RIGHT
        else -> PresetStripPlacement.IN_ROW
    }
}

@Composable
private fun BoxScope.PresetNameStrip(uiState: CameraUiState, placement: PresetStripPlacement, onSelectPreset: (Int) -> Unit) {
    if (placement != PresetStripPlacement.LEFT && placement != PresetStripPlacement.RIGHT) return
    val density = LocalDensity.current
    val stripHeight = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }
    Box(
        modifier = Modifier
            .align(if (placement == PresetStripPlacement.LEFT) Alignment.TopStart else Alignment.TopEnd)
            .height(stripHeight)
            .padding(start = 16.dp, end = if (placement == PresetStripPlacement.RIGHT) PRESET_STRIP_RIGHT_GAP else 16.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        ActivePresetLabel(uiState, onSelectPreset = onSelectPreset)
    }
}

@Composable
fun CameraExposureInfoBadge(
    uiState: CameraUiState,
    modifier: Modifier = Modifier
) {
    val isAnyLocked = uiState.isAnyLocked

    val isoText = when {
        uiState.isIsoLocked -> "ISO ${uiState.manualIso}"
        uiState.iso != null -> "ISO ${uiState.iso}"
        else -> "ISO --"
    }

    val timeText = when {
        uiState.isExposureTimeLocked && uiState.manualExposureTimeNs != null -> CameraUtils.formatExposureSeconds(uiState.manualExposureTimeNs!!)
        uiState.exposureTimeNs != null -> CameraUtils.formatExposureSeconds(uiState.exposureTimeNs!!)
        else -> "--"
    }

    Text(
        text = "$isoText • $timeText",
        color = if (isAnyLocked) RawAmber else Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

@Composable
fun CameraEvBadge(
    evText: String,
    isAnyLocked: Boolean,
    isOutOfRange: Boolean = false,
    modifier: Modifier = Modifier
) {
    Text(
        text = evText,
        color = when {
            isOutOfRange -> EvWarningRed
            isAnyLocked -> RawAmber
            else -> Color.White
        },
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

@Composable
private fun FlatIsoButton(uiState: CameraUiState, viewModel: CameraViewModel) {
    val isLocked = uiState.isIsoLocked
    val isActiveSlider = uiState.activeSlider == SliderMode.ISO
    val tintColor = if (isLocked) RawAmber else Color.White.copy(alpha = 0.85f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = { viewModel.toggleSlider(SliderMode.ISO) },
                    onLongPress = { viewModel.unlockIso() }
                )
            }
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("iso_lock_button")
    ) {
        Text(
            text = "ISO",
            color = tintColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.width(3.dp))
        Box(
            modifier = Modifier.size(13.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLocked || isActiveSlider) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "ISO Lock",
                    tint = if (isLocked) RawAmber else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun FlatExposureTimeButton(uiState: CameraUiState, viewModel: CameraViewModel) {
    val isLocked = uiState.isExposureTimeLocked
    val isActiveSlider = uiState.activeSlider == SliderMode.EXPOSURE_TIME
    val tintColor = if (isLocked) RawAmber else Color.White.copy(alpha = 0.85f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = { viewModel.toggleSlider(SliderMode.EXPOSURE_TIME) },
                    onLongPress = { viewModel.unlockExposureTime() }
                )
            }
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("exposure_time_button")
    ) {
        Text(
            text = "S",
            color = tintColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.width(3.dp))
        Box(
            modifier = Modifier.size(13.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLocked || isActiveSlider) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Shutter Lock",
                    tint = if (isLocked) RawAmber else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun FlatAutoButton(uiState: CameraUiState, viewModel: CameraViewModel) {
    val isPureAuto = !uiState.isAnyLocked && !uiState.isAeLocked

    Text(
        text = "AUTO",
        color = if (isPureAuto) RawAmber else Color.White.copy(alpha = 0.45f),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .clickable { viewModel.resetAllToAuto() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("auto_reset_button")
    )
}

@Composable
private fun CalibrationPanelFor(
    session: DistanceCalibrationSession,
    viewModel: CameraViewModel,
    isDmfOpen: Boolean,
    onToggleDmf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val controller = viewModel.controller
    DistanceCalibrationPanel(
        session = session,
        readReportedDpt = { if (controller.isPreviewActive()) controller.getLastFocusDistance() else null },
        onSavePoint = { cm -> controller.saveCalibrationStep(cm) },
        onSkip = { controller.skipCalibrationStep() },
        onCancel = { controller.cancelDistanceCalibration() },
        onRedo = { controller.redoDistanceCalibration() },
        onFinish = { controller.finishDistanceCalibration() },
        modifier = modifier
    )
}

/** V šere ukáže skratku až po nastavenom čase a nikdy nie pri otvorenej lupe. */
@Composable
private fun rememberLowLightShortcut(uiState: CameraUiState, isDmfOpen: Boolean): Boolean {
    // V čistom Auto je EV stále okolo nuly, šero sa tam spozná podľa vysokého ISO
    val isSevereUnderExposed = CameraUtils.isLowLightShortcutNeeded(
        isEnabled = uiState.isUnderExposureShortcutEnabled,
        evDiff = uiState.rawEvDiff,
        evThreshold = uiState.underExposureEvThreshold,
        iso = uiState.iso,
        isoThreshold = uiState.underExposureAutoIso,
        isManualExposure = uiState.manualIso != null || uiState.manualExposureTimeNs != null
    )
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(isSevereUnderExposed, uiState.underExposureDelaySeconds, isDmfOpen) {
        if (isSevereUnderExposed && !isDmfOpen) {
            delay(uiState.underExposureDelaySeconds * 1000L)
            isVisible = true
        } else {
            isVisible = false
        }
    }
    return isVisible
}

/**
 * Ikona roztrasenia: čas fotky je dlhší než bezpečný čas z ruky pre tento objektív. Ručný alebo zamknutý čas
 * sa berie do úvahy iba so zapnutou voľbou v nastaveniach. Ukáže sa po krátkej chvíli, aby neblikala.
 */
@Composable
private fun rememberShakeWarning(uiState: CameraUiState, isDmfOpen: Boolean): Boolean {
    val settings = uiState.shakeWarning
    val lens = uiState.selectedLens
    val isFixedTime = uiState.manualExposureTimeNs != null || uiState.isAeLocked
    val shotNs = uiState.manualExposureTimeNs ?: uiState.exposureTimeNs
    val safeNs = lens?.let { CameraUtils.safeHandheldNs(it.equivalentMm, it.hasOis, settings.toleranceHalfStops) } ?: 0L
    val tooLong = settings.enabled && safeNs > 0L && shotNs != null && shotNs > safeNs * 105 / 100 &&
        (!isFixedTime || settings.includeManual) && !isDmfOpen && uiState.distanceCalibration == null
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(tooLong) {
        if (tooLong) {
            delay(600)
            isVisible = true
        } else {
            isVisible = false
        }
    }
    return isVisible
}

@Composable
private fun ShakeWarningButton(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val currentOnClick by rememberUpdatedState(onClick)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(300)) + scaleIn(animationSpec = tween(300), initialScale = 0.8f),
        exit = fadeOut(animationSpec = tween(200)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { currentOnClick() }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(RawDarkBackground.copy(alpha = 0.75f))
                    .border(1.5.dp, ShakeRed, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Vibration,
                    contentDescription = "Shutter time too long to hold by hand, switch to a safer preset",
                    tint = ShakeRed,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

private val ShakeRed = Color(0xFFFF3B30)

/**
 * Ponúkne ostatné fotoaparáty v telefóne a spustí vybraný ako z plochy (posledný objektív a režim).
 * Požiadavka „odfoť fotku“ by napr. GCam otvorila s prednou kamerou alebo otočeným hľadáčikom.
 */
private fun openOtherCameraApp(context: Context) {
    try {
        val pm = context.packageManager
        val launchIntents = pm.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pm.getLaunchIntentForPackage(it) }
        when (launchIntents.size) {
            0 -> context.startActivity(
                Intent.createChooser(
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    "Open camera app"
                )
            )
            1 -> context.startActivity(launchIntents.first())
            else -> context.startActivity(
                Intent.createChooser(launchIntents.first(), "Open camera app")
                    .putExtra(Intent.EXTRA_INITIAL_INTENTS, launchIntents.drop(1).toTypedArray())
            )
        }
    } catch (_: Exception) {}
}

/** Diskrétne tlačidlo inej kamery pri silnej podexpozícii. */
@Composable
private fun LowLightShortcutButton(visible: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(300)) + scaleIn(animationSpec = tween(300), initialScale = 0.8f),
        exit = fadeOut(animationSpec = tween(200)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    openOtherCameraApp(context)
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(RawDarkBackground.copy(alpha = 0.75f))
                    .border(1.dp, RawAmber.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Open another camera app",
                    tint = RawAmber,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** Lupa 1:1 pri spúšti. Objektív bez ostrenia ju nemá, miesto však ostáva, aby sa rad neposúval. */
@Composable
private fun LoupeButton(
    isAvailable: Boolean,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isAvailable) {
        Spacer(modifier = modifier.size(46.dp))
        return
    }
    // Dotyková plocha je väčšia než viditeľný krúžok
    Box(
        modifier = modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggle)
            .testTag("loupe_button"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(RawDarkBackground.copy(alpha = 0.75f))
                .border(1.dp, if (isOpen) RawAmber else Color.White.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "1:1",
                color = if (isOpen) RawAmber else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** Samospúšť: ťuknutie OFF → custom → 2s → 5s → 10s → OFF, dlhé podržanie OFF. */
@Composable
private fun SelfTimerButton(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val isOn = uiState.selfTimer != SelfTimer.OFF
    val seconds = uiState.selfTimer.seconds(uiState.timerDurationSeconds)
    Box(
        modifier = modifier
            .height(38.dp)
            .widthIn(min = 38.dp)
            .clip(RoundedCornerShape(19.dp))
            .then(
                if (isOn) Modifier
                    .background(RawAmber.copy(alpha = 0.14f))
                    .border(1.5.dp, RawAmber, RoundedCornerShape(19.dp))
                else Modifier
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { viewModel.cycleSelfTimer() },
                    onLongPress = { viewModel.turnOffSelfTimer() }
                )
            }
            .padding(horizontal = if (isOn) 6.dp else 0.dp)
            .testTag("self_timer_button"),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = if (isOn) "Self-timer ${seconds}s" else "Self-timer off",
                tint = if (isOn) RawAmber else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(if (isOn) 16.dp else 22.dp)
            )
            if (isOn) {
                Text(
                    text = "${seconds}s",
                    color = RawAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun FlatFlashButton(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    if (!uiState.isFlashAvailable) {
        Spacer(modifier = modifier.size(38.dp))
        return
    }

    val icon = when (uiState.flashMode) {
        FlashMode.OFF -> Icons.Default.FlashOff
        FlashMode.ON -> Icons.Default.FlashOn
        FlashMode.TORCH -> Icons.Default.FlashOn
        else -> Icons.Default.FlashOff
    }
    val isFlashActive = uiState.flashMode != FlashMode.OFF

    Box(
        modifier = modifier
            .size(38.dp)
            .pointerInput(uiState.flashMode) {
                detectTapGestures(
                    onTap = { viewModel.cycleFlashMode() },
                    onLongPress = { viewModel.turnOffFlash() }
                )
            }
            .testTag("flash_button"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Flash: ${uiState.flashMode}",
            tint = if (isFlashActive) RawAmber else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(24.dp)
        )

        if (uiState.flashMode == FlashMode.TORCH) {
            Text(
                text = "F",
                color = RawAmber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = 4.dp)
            )
        }
    }
}

@Composable
private fun BottomCameraControls(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    isDmfOpen: Boolean,
    onToggleDmf: () -> Unit,
    onLensSelected: (CameraSensorInfo) -> Unit,
    onShutterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlatIsoButton(uiState = uiState, viewModel = viewModel)
            FlatExposureTimeButton(uiState = uiState, viewModel = viewModel)
            FlatAutoButton(uiState = uiState, viewModel = viewModel)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 2.dp)
                .zIndex(if (uiState.isShutterModeSelectorOpen) 30f else 0f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.width(96.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SelfTimerButton(uiState = uiState, viewModel = viewModel)
                FlatFlashButton(uiState = uiState, viewModel = viewModel)
            }

            val context = LocalContext.current
            ShutterButton(
                uiState = uiState,
                onShutterClick = {
                    viewModel.takePicture()
                },
                onSetShutterMode = { mode ->
                    performDeviceHaptic(context, uiState.isControlHapticsEnabled)
                    viewModel.controller.setShutterMode(mode)
                },
                onToggleSelector = { viewModel.controller.toggleShutterModeSelector(it) }
            )

            Row(
                modifier = Modifier.width(96.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
            ) {
                LoupeButton(
                    isAvailable = viewModel.controller.hasAutofocus,
                    isOpen = isDmfOpen,
                    onToggle = onToggleDmf
                )
                GalleryThumbnailButton(
                    lastSavedResult = uiState.lastSavedResult,
                    onClick = { viewModel.controller.openFullscreenViewer() },
                    modifier = Modifier.size(46.dp)
                )
            }
        }

        LensSelectorPills(
            lenses = uiState.availableLenses,
            selectedLens = uiState.selectedLens,
            onSelectLens = onLensSelected,
            isCapturing = uiState.isCapturing || uiState.isTimelapseRunning || uiState.isBurstRunning,
            modifier = Modifier.padding(bottom = 2.dp)
        )
    }
}

@Composable
private fun GalleryThumbnailButton(
    lastSavedResult: DngSaveResult?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var thumbnailBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val scaleAnim = remember { Animatable(1f) }

    LaunchedEffect(lastSavedResult?.uri) {
        val uri = lastSavedResult?.uri
        if (uri != null) {
            scaleAnim.snapTo(0.72f)
            scaleAnim.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            withContext(Dispatchers.IO) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val bmp = context.contentResolver.loadThumbnail(uri, Size(160, 160), null)
                        val targetDegrees = lastSavedResult.orientationDegrees
                        thumbnailBitmap = if (bmp != null) {
                            if ((targetDegrees == 90 || targetDegrees == 270) && bmp.width > bmp.height) {
                                val matrix = Matrix().apply { postRotate(targetDegrees.toFloat()) }
                                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                            } else if (targetDegrees == 180) {
                                // Systém miniatúru DNG podľa EXIF neotáča; pri 180° sa podľa tvaru rozlíšiť nedá, otáča sa vždy
                                val matrix = Matrix().apply { postRotate(180f) }
                                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                            } else {
                                bmp
                            }
                        } else null
                    }
                } catch (e: Exception) {
                    Log.w("CameraScreen", "Failed to load the thumbnail", e)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .size(46.dp)
            .scale(scaleAnim.value)
            .clip(CircleShape)
            .background(RawSurfaceDark)
            .clickable { onClick() }
            .testTag("gallery_shortcut_button"),
        contentAlignment = Alignment.Center
    ) {
        if (thumbnailBitmap != null) {
            Image(
                bitmap = thumbnailBitmap!!.asImageBitmap(),
                contentDescription = "Open photo preview",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = "Open photo preview",
                tint = if (lastSavedResult != null) RawAmber else Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

// ==========================================
// INTERNÝ FULLSCREEN PREHLIADAČ: 100% OSTRÝ OBRAZ NA KLIK / DVOJKLIK (BEZ ROZMAZANIA)
// ==========================================
@Composable
private fun FullscreenPhotoViewer(
    saveResult: DngSaveResult?,
    sessionPhotos: List<DngSaveResult>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (saveResult?.uri == null) return
    val context = LocalContext.current
    // Zoznam sa zafixuje pri otvorení, nová fotka by inak posunula strany pod prstom
    val photos = remember { sessionPhotos.filter { it.uri != null }.ifEmpty { listOf(saveResult) } }
    val pagerState = rememberPagerState(
        initialPage = photos.indexOfFirst { it.uri == saveResult.uri }.coerceAtLeast(0)
    ) { photos.size }
    var isZoomed by remember { mutableStateOf(false) }
    val current = photos[pagerState.currentPage.coerceIn(photos.indices)]
    val pageLabel = if (photos.size > 1) " · ${pagerState.currentPage + 1}/${photos.size}" else ""

    // Zatvorenie gestom späť z okraja obrazovky
    BackHandler(onBack = onClose)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        // Prvá strana je najnovšia fotka, potiahnutím doľava sa ide na staršie
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isZoomed,
            key = { photos[it].uri.toString() },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            FullscreenPhotoPage(
                photo = photos[page],
                onZoomChanged = { isZoomed = it },
                onFileMissing = {
                    Toast.makeText(context, "The file no longer exists in storage", Toast.LENGTH_SHORT).show()
                    if (photos.size == 1) onClose()
                }
            )
        }

        // Horná lišta s detailmi expozície a tlačidlami
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RawDarkBackground.copy(alpha = 0.75f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${current.lensLabel} • ISO ${current.iso} • ${current.exposureTimeFormatted} • ${current.evOffsetFormatted}",
                    color = RawAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${current.fileName} (${current.formattedSize})$pageLabel",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ViewerRoundButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Back to camera",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                ViewerRoundButton(
                    onClick = {
                        val uri = current.uri
                        val mimeType = "image/x-adobe-dng"

                        val editIntent = Intent(Intent.ACTION_EDIT).apply {
                            setDataAndType(uri, mimeType)
                            clipData = android.content.ClipData.newRawUri("DNG", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }

                        val lrSendIntent = Intent(Intent.ACTION_SEND).apply {
                            setPackage("com.adobe.lrmobile")
                            type = mimeType
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = android.content.ClipData.newRawUri("DNG", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }

                        val chooser = Intent.createChooser(editIntent, "Open in editor (Lightroom, Snapseed…)").apply {
                            putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(lrSendIntent))
                        }

                        try {
                            context.startActivity(chooser)
                        } catch (e: Exception) {
                            Log.e("CameraScreen", "Failed to open the RAW editor", e)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Open in editor",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/** Okrúhle tlačidlo prehliadača: kruh má presne svoju veľkosť, susedné kruhy sa neprekrývajú. */
@Composable
private fun ViewerRoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(RawDarkBackground.copy(alpha = 0.75f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Jedna fotka prehliadača. Pri pôvodnej veľkosti necháva pohyb jedným prstom na prechod medzi fotkami. */
@Composable
private fun FullscreenPhotoPage(
    photo: DngSaveResult,
    onZoomChanged: (Boolean) -> Unit,
    onFileMissing: () -> Unit
) {
    val context = LocalContext.current
    var fullBitmap by remember(photo.uri) { mutableStateOf<Bitmap?>(null) }
    var isMissing by remember(photo.uri) { mutableStateOf(false) }

    // Najprv rýchly náhľad z cache, inak plné dekódovanie DNG (a uloženie pre ďalšie otvorenie)
    LaunchedEffect(photo.uri) {
        withContext(Dispatchers.IO) {
            val startTotal = System.currentTimeMillis()
            try {
                val cached = DngPreviewCache.loadCached(context, photo)
                val bitmap = cached ?: DngPreviewCache.decodeFull(context, photo)
                if (bitmap != null) {
                    CameraDiagnostics.log(
                        "PREVIEW_BENCHMARK",
                        "Preview loaded (${if (cached != null) "cache" else "DNG"}): ${System.currentTimeMillis() - startTotal} ms | size=${bitmap.width}x${bitmap.height}"
                    )
                    fullBitmap = bitmap
                    if (cached == null) DngPreviewCache.store(context, photo, bitmap)
                } else {
                    withContext(Dispatchers.Main) {
                        isMissing = true
                        onFileMissing()
                    }
                }
            } catch (e: Exception) {
                Log.e("FullscreenViewer", "Failed to load the full preview", e)
                CameraDiagnostics.log("PREVIEW_ERROR", "Failed to load preview: ${e.message}")
                withContext(Dispatchers.Main) {
                    isMissing = true
                    onFileMissing()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val containerWidth = constraints.maxWidth.toFloat()
        val containerHeight = constraints.maxHeight.toFloat()

        // 100% natívna mierka: 1 pixel snímača = presne 1 pixel displeja (čistá ostrosť)
        val fullResolutionScale = remember(fullBitmap, containerWidth, containerHeight) {
            val bmp = fullBitmap
            if (bmp != null && containerWidth > 0f && containerHeight > 0f) {
                val scaleX = containerWidth / bmp.width.toFloat()
                val scaleY = containerHeight / bmp.height.toFloat()
                val fitScale = minOf(scaleX, scaleY)
                if (fitScale > 0f) (1f / fitScale).coerceIn(1.5f, 3.5f) else 2.5f
            } else {
                2.5f
            }
        }

        // Maximálny zoom je zastavený presne na 100% ostrosti (žiadne digitálne rozmazanie)
        val maxScale = fullResolutionScale
        val targetScale = fullResolutionScale

        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val isZoomed = scale > 1f

        LaunchedEffect(isZoomed) { onZoomChanged(isZoomed) }

        if (fullBitmap != null) {
            Image(
                bitmap = fullBitmap!!.asImageBitmap(),
                contentDescription = "Fullscreen RAW preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    // Jedno spracovanie dotyku: ťuknutie hneď prepne zväčšenie (bez čakania na dvojklik),
                    // posun jedným prstom pri zväčšení posúva fotku, inak patrí prechodu na ďalšiu fotku
                    .pointerInput(targetScale, maxScale, containerWidth, containerHeight) {
                        fun clampOffset(value: Offset, forScale: Float): Offset {
                            val maxOffsetX = (containerWidth * (forScale - 1f)) / 2f
                            val maxOffsetY = (containerHeight * (forScale - 1f)) / 2f
                            return Offset(value.x.coerceIn(-maxOffsetX, maxOffsetX), value.y.coerceIn(-maxOffsetY, maxOffsetY))
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val slop = viewConfiguration.touchSlop
                            var travel = Offset.Zero
                            var moved = false
                            var multiTouch = false
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } > 1) multiTouch = true
                                val pan = event.calculatePan()
                                travel += pan
                                if (!moved && (multiTouch || travel.getDistance() > slop)) moved = true
                                if (moved && (multiTouch || scale > 1f)) {
                                    val newScale = (scale * event.calculateZoom()).coerceIn(1f, maxScale)
                                    scale = newScale
                                    offset = if (newScale > 1f) clampOffset(offset + pan, newScale) else Offset.Zero
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })

                            if (!moved && !multiTouch) {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = targetScale
                                    val diff = Offset(
                                        (size.width / 2f - down.position.x) * (targetScale - 1f),
                                        (size.height / 2f - down.position.y) * (targetScale - 1f)
                                    )
                                    offset = clampOffset(diff, targetScale)
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        } else {
            Text(
                text = if (isMissing) "The file no longer exists in storage" else "Loading preview…",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** Priame zopnutie hardvérového motorčeka, ktoré funguje aj na Motorole a čistom Androide. */
private fun performDeviceHaptic(context: Context, isEnabled: Boolean) {
    if (!isEnabled) return
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(15L)
            }
        }
    } catch (_: Exception) {}
}