package com.gebetabirr.ethiopia.presentation.screens.qibla

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.util.QiblaCalculator
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Angular window (degrees) within which the phone counts as "facing the Qibla". */
private const val ALIGNMENT_TOLERANCE_DEGREES = 3f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QiblaScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val locationManager = remember(context) {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }
    var locationPermissionGranted by remember(context) {
        mutableStateOf(hasLocationPermission(context))
    }
    var location by remember { mutableStateOf<Location?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }
    var locationLoading by remember { mutableStateOf(false) }
    var locationUnavailable by remember { mutableStateOf(false) }
    var locationRequestId by remember { mutableIntStateOf(0) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        locationPermissionGranted = hasLocationPermission(context)
        permissionDenied = !locationPermissionGranted
        if (locationPermissionGranted) locationRequestId++
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedNow = hasLocationPermission(context)
                if (grantedNow != locationPermissionGranted) {
                    locationPermissionGranted = grantedNow
                    permissionDenied = !grantedNow
                    if (grantedNow) {
                        locationRequestId++
                    } else {
                        location = null
                        locationLoading = false
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestLocation() {
        if (hasLocationPermission(context)) {
            locationPermissionGranted = true
            permissionDenied = false
            locationRequestId++
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    val displayRotation = LocalView.current.display?.rotation ?: Surface.ROTATION_0
    val compass = rememberCompassHeading(context, displayRotation)
    val magneticHeading = compass.first
    val compassAccuracy = compass.second
    val qiblaBearing = remember(location?.latitude, location?.longitude) {
        location?.let { QiblaCalculator.bearingDegrees(it.latitude, it.longitude).toFloat() }
    }
    val distanceKm = remember(location?.latitude, location?.longitude) {
        location?.let { QiblaCalculator.distanceToKaabaKm(it.latitude, it.longitude) }
    }
    val declination = remember(location?.latitude, location?.longitude, location?.altitude) {
        location?.let {
            GeomagneticField(
                it.latitude.toFloat(),
                it.longitude.toFloat(),
                it.altitude.toFloat(),
                System.currentTimeMillis()
            ).declination
        } ?: 0f
    }
    val trueHeading = magneticHeading?.let { normalizeDegrees(it + declination) }
    val signedTurn = if (qiblaBearing != null && trueHeading != null) {
        QiblaCalculator.shortestTurnDegrees(
            from = trueHeading.toDouble(),
            to = qiblaBearing.toDouble()
        ).toFloat()
    } else {
        null
    }
    val isAligned = signedTurn != null && abs(signedTurn) <= ALIGNMENT_TOLERANCE_DEGREES

    // A single confirmation tick each time the phone lands on the Qibla.
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(isAligned) {
        if (isAligned) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(locationLoading, locationRequestId) {
        if (locationLoading) {
            delay(20_000L)
            if (locationLoading) {
                locationLoading = false
                if (location == null) locationUnavailable = true
            }
        }
    }

    DisposableEffect(locationManager, locationPermissionGranted, locationRequestId) {
        var listener: LocationListener? = null
        if (locationPermissionGranted && locationManager != null) {
            locationLoading = true
            locationUnavailable = false
            val fineGranted = hasFineLocationPermission(context)
            val enabledProviders = try {
                locationManager.getProviders(true)
            } catch (_: SecurityException) {
                emptyList()
            }
            val usableForCached = enabledProviders
            val usableForUpdates = enabledProviders.filter { provider ->
                provider != LocationManager.PASSIVE_PROVIDER &&
                    (fineGranted || provider != LocationManager.GPS_PROVIDER)
            }
            val cachedLocation = usableForCached
                .mapNotNull { provider ->
                    try {
                        locationManager.getLastKnownLocation(provider)
                    } catch (_: SecurityException) {
                        null
                    }
                }
                .maxByOrNull { it.time }
            if (cachedLocation != null) {
                location = cachedLocation
                locationLoading = false
            }

            if (usableForUpdates.isEmpty()) {
                if (cachedLocation == null) {
                    locationLoading = false
                    locationUnavailable = true
                }
            } else {
                val locationListener = object : LocationListener {
                    override fun onLocationChanged(newLocation: Location) {
                        location = newLocation
                        locationLoading = false
                        locationUnavailable = false
                        try {
                            locationManager.removeUpdates(this)
                        } catch (_: SecurityException) {
                            // Permission may have been revoked while the update was in flight.
                        }
                    }

                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                    @Deprecated("Deprecated by Android")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                }
                listener = locationListener
                var requestedAny = false
                usableForUpdates.forEach { provider ->
                    try {
                        locationManager.requestLocationUpdates(
                            provider,
                            4_000L,
                            0f,
                            locationListener,
                            Looper.getMainLooper()
                        )
                        requestedAny = true
                    } catch (_: SecurityException) {
                        // A provider may require a more precise grant than the user allowed.
                    } catch (_: IllegalArgumentException) {
                        // A provider can disappear between enumeration and registration.
                    }
                }
                if (!requestedAny && cachedLocation == null) {
                    locationLoading = false
                    locationUnavailable = true
                } else if (cachedLocation == null) {
                    locationLoading = true
                }
            }
        } else {
            locationLoading = false
        }
        onDispose {
            listener?.let { activeListener ->
                try {
                    locationManager?.removeUpdates(activeListener)
                } catch (_: SecurityException) {
                    // Permission may have been revoked as the screen was leaving.
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.qibla_title),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.qibla_topbar_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val currentLocation = location
            if (currentLocation == null) {
                LocationPermissionCard(
                    hasLocationPermission = locationPermissionGranted,
                    permissionDenied = permissionDenied,
                    isLoading = locationLoading,
                    locationUnavailable = locationUnavailable,
                    onRequestLocation = { requestLocation() },
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                        )
                    }
                )
            } else {
                val bearing = normalizeDegrees(qiblaBearing ?: 0f)
                val roundedBearing = bearing.roundToInt() % 360
                val dialDescription = if (trueHeading != null) {
                    context.getString(
                        R.string.qibla_bearing_from_north,
                        roundedBearing,
                        cardinalDirection(bearing)
                    )
                } else {
                    context.getString(R.string.qibla_sensor_unavailable)
                }

                QiblaCompassHero(
                    headingDegrees = trueHeading,
                    qiblaBearingDegrees = bearing,
                    distanceKm = distanceKm,
                    isAligned = isAligned,
                    dialContentDescription = dialDescription
                )

                QiblaGuidanceBanner(
                    turnDegrees = signedTurn,
                    isAligned = isAligned,
                    sensorAvailable = trueHeading != null
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QiblaMetricTile(
                        label = stringResource(R.string.qibla_metric_heading).uppercase(),
                        value = trueHeading?.let { "${normalizeDegrees(it).roundToInt() % 360}°" } ?: "—",
                        caption = trueHeading?.let { cardinalDirection(it) },
                        modifier = Modifier.weight(1f)
                    )
                    QiblaMetricTile(
                        label = stringResource(R.string.qibla_metric_compass).uppercase(),
                        value = compassAccuracyLabel(compassAccuracy),
                        caption = stringResource(
                            if (compassAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
                                R.string.qibla_metric_calibrate
                            } else {
                                R.string.qibla_metric_sensor
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    QiblaMetricTile(
                        label = stringResource(R.string.qibla_metric_gps).uppercase(),
                        value = stringResource(
                            R.string.qibla_accuracy_meters,
                            currentLocation.accuracy.roundToInt()
                        ),
                        caption = stringResource(R.string.qibla_metric_location),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (compassAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
                    QiblaHintRow(
                        text = stringResource(R.string.qibla_compass_hint),
                        icon = Icons.Rounded.Info,
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                } else if (currentLocation.accuracy > 60f) {
                    QiblaHintRow(
                        text = stringResource(R.string.qibla_location_accuracy_hint),
                        icon = Icons.Rounded.LocationOn
                    )
                }

                OutlinedButton(
                    onClick = { requestLocation() },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        Icons.Rounded.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.qibla_refresh))
                }

                Text(
                    text = stringResource(R.string.qibla_privacy_footer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun compassAccuracyLabel(accuracy: Int): String = stringResource(
    when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.qibla_accuracy_high
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.qibla_accuracy_medium
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.qibla_accuracy_low
        else -> R.string.qibla_accuracy_uncalibrated
    }
)

@Composable
private fun LocationPermissionCard(
    hasLocationPermission: Boolean,
    permissionDenied: Boolean,
    isLoading: Boolean,
    locationUnavailable: Boolean,
    onRequestLocation: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val iconScale by animateFloatAsState(
        targetValue = if (isLoading) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "qibla-location-icon"
    )
    val palette = qiblaCompassPalette()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier
                    .size(76.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(20.dp)
                        .size(36.dp)
                )
            }
            Text(
                stringResource(R.string.qibla_location_needed_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.qibla_location_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp
                )
                Text(
                    stringResource(R.string.qibla_location_fetching),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.gold
                )
            } else if (permissionDenied) {
                Text(
                    stringResource(R.string.qibla_permission_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            } else if (locationUnavailable) {
                Text(
                    stringResource(R.string.qibla_location_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onRequestLocation,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    Icons.Rounded.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    stringResource(
                        if (hasLocationPermission) R.string.qibla_refresh
                        else R.string.qibla_enable_location
                    )
                )
            }
            if (permissionDenied) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.qibla_open_settings))
                }
            }
        }
    }
}

@Composable
private fun rememberCompassHeading(context: Context, displayRotation: Int): Pair<Float?, Int> {
    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    var magneticHeading by remember { mutableStateOf<Float?>(null) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_UNRELIABLE) }

    DisposableEffect(sensorManager, displayRotation) {
        val manager = sensorManager
        if (manager == null) {
            onDispose { }
        } else {
            val rotationVector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val magneticField = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            val gravity = FloatArray(3)
            val geomagnetic = FloatArray(3)

            fun publishHeading(rotationMatrix: FloatArray) {
                val remappedMatrix = FloatArray(9)
                val axes = when (displayRotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                val matrix = if (
                    SensorManager.remapCoordinateSystem(rotationMatrix, axes.first, axes.second, remappedMatrix)
                ) remappedMatrix else rotationMatrix
                val orientation = FloatArray(3)
                SensorManager.getOrientation(matrix, orientation)
                val degrees = Math.toDegrees(orientation[0].toDouble()).toFloat()
                magneticHeading = normalizeDegrees(degrees)
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            val rotationMatrix = FloatArray(9)
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                            publishHeading(rotationMatrix)
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            event.values.copyInto(gravity, endIndex = minOf(event.values.size, gravity.size))
                            if (rotationVector == null && magneticField != null) {
                                val rotationMatrix = FloatArray(9)
                                val inclinationMatrix = FloatArray(9)
                                if (SensorManager.getRotationMatrix(rotationMatrix, inclinationMatrix, gravity, geomagnetic)) {
                                    publishHeading(rotationMatrix)
                                }
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            event.values.copyInto(geomagnetic, endIndex = minOf(event.values.size, geomagnetic.size))
                            if (rotationVector == null && accelerometer != null) {
                                val rotationMatrix = FloatArray(9)
                                val inclinationMatrix = FloatArray(9)
                                if (SensorManager.getRotationMatrix(rotationMatrix, inclinationMatrix, gravity, geomagnetic)) {
                                    publishHeading(rotationMatrix)
                                }
                            }
                        }
                    }
                    accuracy = event.accuracy
                }

                override fun onAccuracyChanged(sensor: Sensor?, sensorAccuracy: Int) {
                    accuracy = sensorAccuracy
                }
            }

            if (rotationVector != null) {
                manager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_UI)
            } else {
                accelerometer?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
                magneticField?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            }
            onDispose { manager.unregisterListener(listener) }
        }
    }
    return magneticHeading to accuracy
}

private fun hasLocationPermission(context: Context): Boolean =
    hasFineLocationPermission(context) ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun hasFineLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
