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
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.MediaStore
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CameraAlt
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.CameraUiState
import com.example.camera.CameraUtils
import com.example.camera.CameraViewModel
import com.example.camera.FlashMode
import com.example.camera.SliderMode
import com.example.data.DngSaveResult
import com.example.model.CameraSensorInfo
import com.example.ui.components.CameraSettingsDialog
import com.example.ui.components.ProfileIo
import com.example.ui.components.DmfLoupeView
import com.example.ui.components.FocusIndicatorView
import com.example.ui.components.LensSelectorPills
import com.example.ui.components.ManualControlSliders
import com.example.ui.components.ShutterButton
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground
import com.example.ui.theme.RawSurfaceDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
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
        viewModel.dismissError()
        viewModel.refreshCameras()
        resumeCounter++
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.onSurfaceDestroyed()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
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

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sensorAspectRatio = if (isLandscape) 4f / 3f else 3f / 4f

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
            isShutterVibrationEnabled = uiState.isShutterVibrationEnabled,
            isShutterFlashScreenEnabled = uiState.isShutterFlashScreenEnabled,
            isControlHapticsEnabled = uiState.isControlHapticsEnabled,
            isFocusRingHapticsEnabled = uiState.isFocusRingHapticsEnabled,
            onToggleControlHaptics = { enabled -> viewModel.setControlHapticsEnabled(enabled) },
            onToggleFocusRingHaptics = { enabled -> viewModel.setFocusRingHapticsEnabled(enabled) },
            timerDurationSeconds = uiState.timerDurationSeconds,
            isTimerBeepEnabled = uiState.isTimerBeepEnabled,
            isTimerFlashBlinkEnabled = uiState.isTimerFlashBlinkEnabled,
            bracketingEvStep = uiState.bracketingEvStep,
            onToggleVisibility = { key, visible -> viewModel.toggleCameraVisibility(key, visible) },
            onSelectMaxIso = { iso -> viewModel.setMaxAutoIsoLimit(iso) },
            onSelectAntiBlurShutter = { speedNs -> viewModel.setAntiBlurMinShutterSpeed(speedNs) },
            onSaveProfile = { name -> viewModel.saveLimitsProfile(name) },
            onLoadProfile = { name -> viewModel.loadLimitsProfile(name) },
            onDeleteProfile = { name -> viewModel.deleteLimitsProfile(name) },
            onUpdateProfile = { oldName, newName, limits -> viewModel.updateLimitsProfile(oldName, newName, limits) },
            profileNameExists = { name -> viewModel.controller.profileNameExists(name) },
            nextFreeProfileName = { name -> viewModel.controller.nextFreeProfileName(name) },
            profileIo = ProfileIo(
                appProfiles = uiState.appProfiles,
                activeAppProfileName = uiState.activeAppProfileName,
                saveAppProfile = { name -> viewModel.saveAppProfile(name) },
                loadAppProfile = { name -> viewModel.loadAppProfile(name) },
                renameAppProfile = { old, new -> viewModel.renameAppProfile(old, new) },
                deleteAppProfile = { name -> viewModel.deleteAppProfile(name) },
                appProfileNameExists = { name -> viewModel.controller.appProfileNameExists(name) },
                nextFreeAppProfileName = { name -> viewModel.controller.nextFreeAppProfileName(name) },
                exportLimitsProfile = { name -> viewModel.controller.exportLimitsProfile(name) },
                exportAppProfile = { name -> viewModel.controller.exportAppProfile(name) },
                exportBackup = { viewModel.controller.exportBackup() },
                parseImport = { text -> viewModel.controller.parseImportFile(text) },
                addImportedLimitsProfile = { profile, name -> viewModel.controller.addImportedLimitsProfile(profile, name) },
                addImportedAppProfile = { profile, name -> viewModel.controller.addImportedAppProfile(profile, name) },
                restoreBackup = { backup -> viewModel.controller.restoreBackup(backup) }
            ),
            onResetAllToDefaults = { viewModel.resetAllLimitsToDefault() },
            onLoadQuickPreset = { slot -> viewModel.loadQuickPreset(slot) },
            onSaveQuickPreset = { slot, name -> viewModel.saveQuickPreset(slot, name) },
            onRenameQuickPreset = { slot, name -> viewModel.renameQuickPreset(slot, name) },
            currentLimitsProvider = { viewModel.controller.getCurrentLimits() },
            onToggleShutterVibration = { enabled -> viewModel.setShutterVibrationEnabled(enabled) },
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
            onDismiss = { showSettingsDialog = false }
        )
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (isLandscape) {
            LandscapeCameraLayout(
                uiState = uiState,
                sensorAspectRatio = sensorAspectRatio,
                viewModel = viewModel,
                resumeTrigger = resumeTrigger,
                onOpenSettings = { showSettingsDialog = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PortraitCameraLayout(
                uiState = uiState,
                sensorAspectRatio = sensorAspectRatio,
                viewModel = viewModel,
                resumeTrigger = resumeTrigger,
                onOpenSettings = { showSettingsDialog = true },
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
                        text = "${uiState.timelapseShotCount} snímok",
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
                                text = "Uplynulo: $elapsedText",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Zostáva: $remainingText",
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
                                text = "Uplynulo: $elapsedText",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = if (durationMin > 0) "Zostáva: $remainingText" else "Trvanie: Neobmedzené",
                                color = RawAmber.copy(alpha = 0.85f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 14.dp))

                    Text(
                        text = "Ťukni kdekoľvek pre prebudenie",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Interný Fullscreen prehliadač fotografií
        if (uiState.isFullscreenViewerOpen) {
            FullscreenPhotoViewer(
                saveResult = uiState.fullscreenPhotoResult ?: uiState.lastSavedResult,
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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        TopCameraHud(
            uiState = uiState,
            onOpenSettings = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(44.dp)
                .padding(horizontal = 16.dp)
        )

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
            ViewfinderSurface(
                uiState = uiState,
                sensorAspectRatio = sensorAspectRatio,
                viewModel = viewModel,
                isLandscape = false,
                resumeTrigger = resumeTrigger,
                modifier = Modifier.fillMaxSize()
            )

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
            BottomCameraControls(
                uiState = uiState,
                viewModel = viewModel,
                onLensSelected = { viewModel.onLensSelected(it) },
                onShutterClick = { viewModel.takePicture() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 4.dp)
            )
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
    modifier: Modifier = Modifier
) {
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
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 4.dp)
                    .size(36.dp)
                    .testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Nastavenia",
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
            ViewfinderSurface(
                uiState = uiState,
                sensorAspectRatio = sensorAspectRatio,
                viewModel = viewModel,
                isLandscape = true,
                resumeTrigger = resumeTrigger,
                modifier = Modifier.fillMaxSize()
            )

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

            if (uiState.errorMessage != null) {
                Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)) {
                    ErrorBanner(
                        errorMessage = uiState.errorMessage!!,
                        onDismiss = { viewModel.dismissError() }
                    )
                }
            }
        }

        // Pravý ovládací blok s vrstvou nad (zIndex)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .navigationBarsPadding()
                .zIndex(if (uiState.isShutterModeSelectorOpen) 20f else 0f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Pevný vyhradený slot 44 dp – tlačidlá menu vpravo už nikdy neodskočia
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(44.dp)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 6.dp),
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

                    Text(
                        text = "$isoText • $timeText • $evText",
                        color = if (isAnyLocked) RawAmber else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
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
                    FlatFlashButton(uiState = uiState, viewModel = viewModel)

                    ShutterButton(
                        uiState = uiState,
                        onShutterClick = { viewModel.takePicture() },
                        onSetShutterMode = { viewModel.setShutterMode(it) },
                        onToggleSelector = { viewModel.controller.toggleShutterModeSelector(it) }
                    )

                    GalleryThumbnailButton(
                        lastSavedResult = uiState.lastSavedResult,
                        onClick = { viewModel.controller.openFullscreenViewer() },
                        modifier = Modifier.size(46.dp)
                    )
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
}
@Composable
private fun ViewfinderSurface(
    uiState: CameraUiState,
    sensorAspectRatio: Float,
    viewModel: CameraViewModel,
    isLandscape: Boolean,
    resumeTrigger: Int,
    modifier: Modifier = Modifier
) {
    var boundTextureView by remember { mutableStateOf<TextureView?>(null) }
    var isDmfOpen by remember { mutableStateOf(false) }
    var dmfCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uiState.selectedLens) {
        isDmfOpen = false
        dmfCropBitmap = null
    }

    LaunchedEffect(resumeTrigger) {
        if (resumeTrigger > 0) {
            boundTextureView?.let { tv ->
                if (tv.isAvailable && tv.surfaceTexture != null) {
                    val optimalSize = viewModel.getOptimalPreviewSize(isLandscape)
                    if (optimalSize != null) {
                        tv.surfaceTexture?.setDefaultBufferSize(optimalSize.width, optimalSize.height)
                    }
                    viewModel.onSurfaceAvailable(Surface(tv.surfaceTexture), tv.surfaceTexture)
                }
            }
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

        val isSevereUnderExposed = uiState.isUnderExposureShortcutEnabled &&
                uiState.rawEvDiff <= uiState.underExposureEvThreshold.toDouble()
        var showUnderExposureButton by remember { mutableStateOf(false) }

        LaunchedEffect(isSevereUnderExposed, uiState.underExposureDelaySeconds, isDmfOpen) {
            if (isSevereUnderExposed && !isDmfOpen) {
                delay(uiState.underExposureDelaySeconds * 1000L)
                showUnderExposureButton = true
            } else {
                showUnderExposureButton = false
            }
        }

        val activeFocusPoint = uiState.focusPoint ?: Offset(viewWidthInt / 2f, viewHeightInt / 2f)

        // 1. Matematické ohraničenie: lupa zostáva VŽDY 100 % celá vnútri hľadáčika
        val loupeRadiusPx = with(density) { 90.dp.toPx() }
        val clampedFocusPoint = remember(activeFocusPoint, viewWidthInt, viewHeightInt, loupeRadiusPx) {
            Offset(
                x = activeFocusPoint.x.coerceIn(loupeRadiusPx, maxOf(loupeRadiusPx, viewWidthInt - loupeRadiusPx)),
                y = activeFocusPoint.y.coerceIn(loupeRadiusPx, maxOf(loupeRadiusPx, viewHeightInt - loupeRadiusPx))
            )
        }

        // Živý odber 1:1 výrezu pre lupu s presným pomerom strán a orientáciou z TextureView
        LaunchedEffect(isDmfOpen, clampedFocusPoint, isLandscape) {
            while (isDmfOpen) {
                val tv = boundTextureView
                if (tv != null && tv.isAvailable) {
                    try {
                        // getBitmap() ignoruje transformáciu TextureView: obsah je vždy orientovaný na výšku.
                        // Na šírku preto treba bitmapu s prehodenými rozmermi, inak sa výrez stlačí.
                        val bmpWidth = if (isLandscape) viewHeightInt else viewWidthInt
                        val bmpHeight = if (isLandscape) viewWidthInt else viewHeightInt
                        val fullBmp = tv.getBitmap(bmpWidth, bmpHeight)
                        if (fullBmp != null) {
                            val tvMatrix = Matrix()
                            tv.getTransform(tvMatrix)
                            val invMatrix = Matrix()
                            val pts = floatArrayOf(clampedFocusPoint.x, clampedFocusPoint.y)
                            if (tvMatrix.invert(invMatrix)) {
                                invMatrix.mapPoints(pts)
                            }
                            // Body z netransformovaného zobrazenia (viewWidth x viewHeight) do súradníc bitmapy
                            pts[0] = pts[0] * bmpWidth / viewWidthInt
                            pts[1] = pts[1] * bmpHeight / viewHeightInt

                            val cropSize = 180
                            val left = (pts[0].toInt() - cropSize / 2).coerceIn(0, maxOf(0, fullBmp.width - cropSize))
                            val top = (pts[1].toInt() - cropSize / 2).coerceIn(0, maxOf(0, fullBmp.height - cropSize))

                            val rawCrop = Bitmap.createBitmap(fullBmp, left, top, cropSize, cropSize)
                            if (isLandscape) {
                                val rotMatrix = Matrix().apply { postRotate(270f) }
                                dmfCropBitmap = Bitmap.createBitmap(rawCrop, 0, 0, cropSize, cropSize, rotMatrix, true)
                            } else {
                                dmfCropBitmap = rawCrop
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
                    val optimalSize = viewModel.getOptimalPreviewSize(isLandscape)
                    configureTransform(textureView, viewWidthInt, viewHeightInt, optimalSize, isLandscape)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Keď je lupa zatvorená: bežné zaostrovanie a zámok AE/AF
            if (!isDmfOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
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
                // Keď je lupa otvorená: vrstva zachytí ťuknutie mimo lupy a iba lupu zatvorí (bez preostrenia)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(50f)
                        .pointerInput(Unit) {
                            detectTapGestures {
                                isDmfOpen = false
                            }
                        }
                )
            }

            // Štandardný kruh zaostrenia (zobrazuje sa iba ak nie je otvorená 1:1 lupa)
            if (uiState.showFocusRing && uiState.focusPoint != null && !isDmfOpen) {
                FocusIndicatorView(
                    point = uiState.focusPoint,
                    isAeLocked = uiState.isAeLocked,
                    isAfLocked = uiState.isAfLocked,
                    isFocused = uiState.isFocused,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

            // 180 dp kruhová lupa ukotvená bezpečne vnútri hľadáčika
            if (isDmfOpen) {
                DmfLoupeView(
                    focusPoint = clampedFocusPoint,
                    cropBitmap = dmfCropBitmap,
                    initialFocusDistance = viewModel.controller.getLastFocusDistance(),
                    onAdjustFocus = { delta ->
                        viewModel.controller.adjustManualFocusDistance(delta)
                    },
                    onLimitReached = { viewModel.performFocusLimitTick() },
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

            // Tlačidlo [ 1:1 ] v pravom dolnom rohu (zobrazuje sa IBA pre objektívy s AF – na UW je skryté)
            if (viewModel.controller.hasAutofocus) {
                // Neviditeľná dotyková plocha 72 dp; viditeľné tlačidlo 38 dp ostáva na pôvodnom mieste
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .zIndex(58f)
                        .size(72.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isDmfOpen) {
                                viewModel.controller.lockFocusForManualDmf()
                            }
                            isDmfOpen = !isDmfOpen
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(RawDarkBackground.copy(alpha = 0.75f))
                            .border(1.dp, if (isDmfOpen) RawAmber else Color.White.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "1:1",
                            color = if (isDmfOpen) RawAmber else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Diskrétne tlačidlo inej kamery pri silnej podexpozícii v pravom hornom rohu hľadáčika (štýlovo rovnaké ako 1:1)
            AnimatedVisibility(
                visible = showUnderExposureButton,
                enter = fadeIn(animationSpec = tween(300)) + scaleIn(animationSpec = tween(300), initialScale = 0.8f),
                exit = fadeOut(animationSpec = tween(200)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(58f)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            try {
                                val cameraIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(cameraIntent, "Otvoriť fotoaparát"))
                            } catch (_: Exception) {}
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
                            contentDescription = "Otvoriť inú kameru",
                            tint = RawAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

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

    if (isLandscape) {
        val bufferRect = RectF(0f, 0f, previewH, previewW)
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(viewHeight.toFloat() / previewH, viewWidth.toFloat() / previewW)
        matrix.postScale(scale, scale, centerX, centerY)
        val displayRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            textureView.context.display?.rotation ?: Surface.ROTATION_0
        } else {
            (textureView.context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
        }
        val rotationAngle = if (displayRotation == Surface.ROTATION_270) 90f else 270f
        matrix.postRotate(rotationAngle, centerX, centerY)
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
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CameraExposureInfoBadge(uiState = uiState)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CameraEvBadge(
                evText = uiState.evOffsetFormatted,
                isAnyLocked = uiState.isAnyLocked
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
    modifier: Modifier = Modifier
) {
    Text(
        text = evText,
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
private fun FlatFlashButton(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    if (!uiState.isFlashAvailable) {
        Spacer(modifier = modifier.size(36.dp))
        return
    }

    val icon = when (uiState.flashMode) {
        FlashMode.OFF -> Icons.Default.FlashOff
        FlashMode.ON -> Icons.Default.FlashOn
        FlashMode.AUTO -> Icons.Default.FlashAuto
        FlashMode.TORCH -> Icons.Default.FlashOn
    }
    val isFlashActive = uiState.flashMode != FlashMode.OFF

    Box(
        modifier = modifier
            .size(44.dp)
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

        // Riadok so spúšťou povýšený cez zIndex nad objektívy
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 2.dp)
                .zIndex(if (uiState.isShutterModeSelectorOpen) 30f else 0f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.Center
            ) {
                FlatFlashButton(uiState = uiState, viewModel = viewModel)
            }

            ShutterButton(
                uiState = uiState,
                onShutterClick = onShutterClick,
                onSetShutterMode = { viewModel.setShutterMode(it) },
                onToggleSelector = { viewModel.controller.toggleShutterModeSelector(it) }
            )

            GalleryThumbnailButton(
                lastSavedResult = uiState.lastSavedResult,
                onClick = { viewModel.controller.openFullscreenViewer() },
                modifier = Modifier.size(46.dp)
            )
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
                            } else if (targetDegrees == 180 && bmp.height > bmp.width) {
                                val matrix = Matrix().apply { postRotate(180f) }
                                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                            } else {
                                bmp
                            }
                        } else null
                    }
                } catch (e: Exception) {
                    Log.w("CameraScreen", "Nepodarilo sa načítať thumbnail", e)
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
// INTERNÝ FULLSCREEN PREHLIADAČ SO 100% ZOOMOM (1:1 PIXEL)
// ==========================================
@Composable
private fun FullscreenPhotoViewer(
    saveResult: DngSaveResult?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (saveResult?.uri == null) return
    val context = LocalContext.current
    var fullBitmap by remember(saveResult.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(saveResult.uri) {
        withContext(Dispatchers.IO) {
            try {
                val rotationDegrees = saveResult.orientationDegrees.takeIf { it != 0 } ?: try {
                    context.contentResolver.openInputStream(saveResult.uri)?.use { stream ->
                        val exif = android.media.ExifInterface(stream)
                        val orientation = exif.getAttributeInt(
                            android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL
                        )
                        when (orientation) {
                            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    } ?: 0
                } catch (e: Exception) {
                    Log.w("FullscreenViewer", "Cannot read EXIF orientation", e)
                    0
                }

                val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, saveResult.uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = true
                    }
                } else {
                    context.contentResolver.openInputStream(saveResult.uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }

                fullBitmap = if (decoded != null) {
                    if ((rotationDegrees == 90 || rotationDegrees == 270) && decoded.width > decoded.height) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    } else if (rotationDegrees == 180 && decoded.height > decoded.width) {
                        val matrix = Matrix().apply { postRotate(180f) }
                        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    } else if (rotationDegrees != 0 && (rotationDegrees == 180 || decoded.width > decoded.height)) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    } else {
                        decoded
                    }
                } else {
                    null
                }
            } catch (e: Exception) {
                Log.e("FullscreenViewer", "Chyba dekódovania DNG", e)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        val containerWidth = constraints.maxWidth.toFloat()
        val containerHeight = constraints.maxHeight.toFloat()

        val maxScale = remember(fullBitmap, containerWidth) {
            val bmpW = fullBitmap?.width?.toFloat() ?: 4000f
            maxOf(2.5f, bmpW / containerWidth.coerceAtLeast(1080f))
        }

        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }

        if (fullBitmap != null) {
            Image(
                bitmap = fullBitmap!!.asImageBitmap(),
                contentDescription = "Fullscreen RAW preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(maxScale) {
                        detectTapGestures(
                            onDoubleTap = { tapPos ->
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = maxScale
                                    val centerX = size.width / 2f
                                    val centerY = size.height / 2f
                                    val diffX = (centerX - tapPos.x) * (maxScale - 1f)
                                    val diffY = (centerY - tapPos.y) * (maxScale - 1f)
                                    offset = Offset(diffX, diffY)
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, maxScale)
                            scale = newScale
                            if (newScale > 1f) {
                                val maxOffsetX = (containerWidth * (newScale - 1f)) / 2f
                                val maxOffsetY = (containerHeight * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                    y = (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                )
                            } else {
                                offset = Offset.Zero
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
                text = "Loading RAW photo...",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(RawDarkBackground.copy(alpha = 0.75f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${saveResult.lensLabel} • ISO ${saveResult.iso} • ${saveResult.exposureTimeFormatted} • ${saveResult.evOffsetFormatted}",
                    color = RawAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${saveResult.fileName} (${saveResult.formattedSize})",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(saveResult.uri, "image/x-adobe-dng")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        val editIntent = Intent(Intent.ACTION_EDIT).apply {
                            setDataAndType(saveResult.uri, "image/x-adobe-dng")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        val chooser = Intent.createChooser(viewIntent, "Otvoriť v Lightroome / editore").apply {
                            putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(editIntent))
                        }
                        try {
                            context.startActivity(chooser)
                        } catch (_: Exception) {
                            try {
                                val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(saveResult.uri, "image/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(fallbackIntent, "Otvoriť v editore"))
                            } catch (_: Exception) {}
                        }
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(RawDarkBackground.copy(alpha = 0.75f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Otvoriť v Lightroome",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(RawDarkBackground.copy(alpha = 0.75f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close preview",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}