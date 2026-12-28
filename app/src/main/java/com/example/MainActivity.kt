package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.CompassSensorTracker
import com.example.service.GpsLocationTracker
import com.example.service.VoiceAlertManager
import com.example.ui.TrafficAlertScreen
import com.example.ui.theme.MapCanhBaoTheme
import com.example.viewmodel.TrafficAlertViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: TrafficAlertViewModel by viewModels()
    private lateinit var voiceAlertManager: VoiceAlertManager
    private lateinit var gpsLocationTracker: GpsLocationTracker
    private lateinit var compassSensorTracker: CompassSensorTracker

    private val isInPipModeState = mutableStateOf(false)
    private val skipSplashOnShareState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        voiceAlertManager = VoiceAlertManager(this)
        gpsLocationTracker = GpsLocationTracker(this)
        compassSensorTracker = CompassSensorTracker(this)
        viewModel.onHardwareCompassAvailability(compassSensorTracker.hasHardwareCompass)
        isInPipModeState.value =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isInPipMode by isInPipModeState
            val skipSplashOnShare by skipSplashOnShareState

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                viewModel.onLocationPermissionResult(granted)
            }

            // Zero-permission Android Storage Access Framework JSON Export/Import
            val exportJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                runCatching {
                    val json = viewModel.buildExportJson()
                    contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(json)
                    } ?: error("Cannot open output stream")
                }.fold(
                    onSuccess = {
                        viewModel.showToastMessage(
                            getString(R.string.backup_export_success, uiState.customAlertPoints.size)
                        )
                    },
                    onFailure = {
                        viewModel.showToastMessage(getString(R.string.backup_io_error))
                    }
                )
            }

            val importJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Cannot open input stream")
                }.fold(
                    onSuccess = { rawJson ->
                        viewModel.importCustomPointsFromJson(rawJson)
                    },
                    onFailure = {
                        viewModel.showToastMessage(getString(R.string.backup_io_error))
                    }
                )
            }

            // Check & request runtime location permissions once on launch
            LaunchedEffect(Unit) {
                if (gpsLocationTracker.hasLocationPermission()) {
                    viewModel.onLocationPermissionResult(true)
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }

            // Collect live GPS updates when permission is granted
            LaunchedEffect(uiState.hasLocationPermission) {
                if (uiState.hasLocationPermission) {
                    gpsLocationTracker.locationUpdates().collect { location ->
                        viewModel.onRealLocationUpdate(location)
                    }
                }
            }

            // Collect hardware compass sensor updates when available and enabled
            LaunchedEffect(uiState.compassSensorEnabled, uiState.hasHardwareCompass) {
                if (uiState.compassSensorEnabled && uiState.hasHardwareCompass) {
                    compassSensorTracker.headingUpdates().collect { headingDegrees ->
                        viewModel.onHardwareCompassHeading(headingDegrees)
                    }
                }
            }

            // Configure Android 12+ auto-enter PiP seamlessly
            LaunchedEffect(uiState.preferences.autoPipEnabled) {
                updateAutoPipParams(uiState.preferences.autoPipEnabled)
            }

            // Screen Wake Lock: keep screen awake while driving when enabled
            LaunchedEffect(uiState.preferences.keepScreenOn) {
                if (uiState.preferences.keepScreenOn) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Speak Vietnamese voice announcements + danger beep with cooldown
            LaunchedEffect(uiState.pendingVoiceAnnouncement) {
                val announcement = uiState.pendingVoiceAnnouncement ?: return@LaunchedEffect
                val shouldBeep = announcement.playDangerBeep && uiState.preferences.beepAlertsEnabled
                if (uiState.preferences.voiceAlertsEnabled) {
                    voiceAlertManager.speakWithCooldown(
                        alertKey = announcement.key,
                        message = announcement.message,
                        playBeep = shouldBeep
                    )
                } else if (shouldBeep) {
                    voiceAlertManager.playDangerBeep()
                }
                viewModel.consumeVoiceAnnouncement()
            }

            // Show transient Vietnamese toast notifications
            LaunchedEffect(uiState.pendingToastMessage) {
                val message = uiState.pendingToastMessage ?: return@LaunchedEffect
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                viewModel.consumeToast()
            }

            MapCanhBaoTheme(darkTheme = uiState.isDarkMapEffective) {
                TrafficAlertScreen(
                    uiState = uiState,
                    isInPipMode = isInPipMode,
                    skipInitialSplash = skipSplashOnShare,
                    viewModel = viewModel,
                    onRequestLocationPermission = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onEnterPipMode = { triggerPictureInPicture() },
                    onExportCustomPoints = {
                        exportJsonLauncher.launch("map_canh_bao_points.json")
                    },
                    onImportCustomPoints = {
                        importJsonLauncher.launch(arrayOf("application/json", "text/plain"))
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(incomingIntent: Intent?) {
        if (incomingIntent == null) return
        if ((incomingIntent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return

        when (incomingIntent.action) {
            Intent.ACTION_SEND -> {
                if (incomingIntent.type?.startsWith("text/") == true) {
                    val sharedText = incomingIntent.getStringExtra(Intent.EXTRA_TEXT)
                    val subject = incomingIntent.getStringExtra(Intent.EXTRA_SUBJECT)
                    if (!sharedText.isNullOrBlank() || !subject.isNullOrBlank()) {
                        skipSplashOnShareState.value = true
                        viewModel.handleSharedLocationIntent(
                            sharedText = sharedText,
                            subject = subject,
                            dataUri = null
                        )
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val dataUri = incomingIntent.dataString
                if (!dataUri.isNullOrBlank()) {
                    skipSplashOnShareState.value = true
                    viewModel.handleSharedLocationIntent(
                        sharedText = null,
                        subject = null,
                        dataUri = dataUri
                    )
                }
            }
        }
    }

    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(3, 4))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updateAutoPipParams(autoEnter: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            buildPipParams(autoEnter)?.let { setPictureInPictureParams(it) }
        }
    }

    private fun triggerPictureInPicture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = buildPipParams(viewModel.uiState.value.preferences.autoPipEnabled)
            if (params != null) {
                enterPictureInPictureMode(params)
            }
        } else {
            Toast.makeText(
                this,
                getString(R.string.toast_pip_unsupported),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            viewModel.uiState.value.preferences.autoPipEnabled
        ) {
            triggerPictureInPicture()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::voiceAlertManager.isInitialized) {
            voiceAlertManager.shutdown()
        }
    }
}
