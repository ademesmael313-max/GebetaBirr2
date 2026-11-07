package com.gebetabirr.ethiopia.presentation.screens.qibla

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.util.QiblaCalculator
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val relativeBearing = if (qiblaBearing != null && trueHeading != null) {
        normalizeDegrees(qiblaBearing - trueHeading)
    } else {
        null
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
                title = { Text(stringResource(R.string.qibla_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.qibla_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (location == null) {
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
                val displayBearing = bearing.roundToInt() % 360
                val direction = cardinalDirection(bearing)
                val dialDescription = if (relativeBearing != null) {
                    context.getString(
                        R.string.qibla_bearing_from_north,
                        displayBearing,
                        direction
                    )
                } else {
                    context.getString(R.string.qibla_sensor_unavailable)
                }

                QiblaCompassCard(
                    trueHeading = trueHeading,
                    qiblaBearingDegrees = displayBearing,
                    qiblaDirection = direction,
                    compassAngle = relativeBearing ?: bearing,
                    contentDescription = dialDescription
                )
                QiblaGuidanceCard(relativeBearing)

                if (location.accuracy > 0f) {
                    LocationAccuracyCard(location.accuracy.roundToInt())
                }
                if (magneticHeading != null && compassAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
                    CompassCalibrationCard()
                }

                OutlinedButton(
                    onClick = { requestLocation() },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.qibla_refresh))
                }
            }
        }
    }
}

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
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 220f),
        label = "qibla-location-icon"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(72.dp).graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(18.dp).size(36.dp)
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
                    color = MaterialTheme.colorScheme.primary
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
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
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
private fun QiblaCompassCard(
    trueHeading: Float?,
    qiblaBearingDegrees: Int,
    qiblaDirection: String,
    compassAngle: Float,
    contentDescription: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.qibla_compass_heading),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        stringResource(
                            if (trueHeading != null) R.string.qibla_arrow_instruction
                            else R.string.qibla_sensor_unavailable
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (trueHeading != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Spacer(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                stringResource(R.string.qibla_live_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val dialSize = maxWidth.coerceAtMost(304.dp)
                Surface(
                    modifier = Modifier.size(dialSize),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                ) {}
                QiblaCompass(
                    trueHeading = trueHeading,
                    relativeBearing = compassAngle,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(dialSize - 12.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                CompassMetric(
                    label = stringResource(R.string.qibla_bearing_label),
                    value = "$qiblaBearingDegrees° · $qiblaDirection",
                    modifier = Modifier.weight(1f)
                )
                CompassMetric(
                    label = stringResource(R.string.qibla_heading_label),
                    value = trueHeading?.let { "${normalizeDegrees(it).roundToInt() % 360}°" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CompassMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(180)) + slideInVertically(
                        animationSpec = tween(220),
                        initialOffsetY = { height -> height / 5 }
                    )) togetherWith (fadeOut(animationSpec = tween(120)) + slideOutVertically(
                        animationSpec = tween(180),
                        targetOffsetY = { height -> -height / 5 }
                    ))
                },
                label = "qibla-metric-value"
            ) { animatedValue ->
                Text(
                    animatedValue,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QiblaGuidanceCard(relativeBearing: Float?) {
    val normalizedBearing = relativeBearing?.let(::normalizeDegrees)
    val roundedTurn = normalizedBearing?.roundToInt()?.rem(360)
    val isFacingQibla = normalizedBearing?.let { it <= 4f || it >= 356f } == true
    val message = when {
        normalizedBearing == null -> stringResource(R.string.qibla_sensor_unavailable)
        isFacingQibla -> stringResource(R.string.qibla_facing)
        normalizedBearing != null && normalizedBearing <= 180f ->
            stringResource(R.string.qibla_turn_right, roundedTurn ?: 0)
        else -> stringResource(R.string.qibla_turn_left, 360 - (roundedTurn ?: 0))
    }
    val containerColor = when {
        isFacingQibla -> MaterialTheme.colorScheme.primaryContainer
        normalizedBearing == null -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val foregroundColor = when {
        isFacingQibla -> MaterialTheme.colorScheme.onPrimaryContainer
        normalizedBearing == null -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = foregroundColor.copy(alpha = 0.10f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = foregroundColor,
                    modifier = Modifier.padding(10.dp).size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.qibla_guidance_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = foregroundColor.copy(alpha = 0.75f)
                )
                AnimatedContent(
                    targetState = message,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(220)) + slideInVertically(
                            animationSpec = tween(260),
                            initialOffsetY = { height -> height / 6 }
                        )) togetherWith (fadeOut(animationSpec = tween(150)) + slideOutVertically(
                            animationSpec = tween(180),
                            targetOffsetY = { height -> -height / 6 }
                        ))
                    },
                    label = "qibla-guidance"
                ) { animatedMessage ->
                    Text(
                        animatedMessage,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = foregroundColor
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationAccuracyCard(accuracyMeters: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                stringResource(R.string.qibla_location_accuracy, accuracyMeters),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompassCalibrationCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Text(
            stringResource(R.string.qibla_compass_hint),
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun QiblaCompass(
    trueHeading: Float?,
    relativeBearing: Float?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val animatedHeading = rememberCompassAngle(trueHeading)
    val animatedBearing = rememberCompassAngle(relativeBearing)
    val backgroundColor = MaterialTheme.colorScheme.surfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer
    val ringColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.58f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textColor = MaterialTheme.colorScheme.onSurface
    val qiblaColor = MaterialTheme.colorScheme.secondary
    val centerColor = MaterialTheme.colorScheme.primary
    val pulseTransition = rememberInfiniteTransition(label = "qibla-needle-pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "qibla-pulse"
    )

    Canvas(
        modifier = modifier.semantics { this.contentDescription = contentDescription }
    ) {
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.445f
        val pixelPulse = 10.dp.toPx() * pulseProgress
        drawCircle(
            color = centerColor.copy(alpha = (1f - pulseProgress) * 0.18f),
            radius = radius + pixelPulse,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    surfaceColor,
                    primaryContainerColor.copy(alpha = 0.82f),
                    backgroundColor
                ),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        drawCircle(ringColor, radius = radius, center = center, style = Stroke(width = 1.5.dp.toPx()))

        rotate(-animatedHeading, pivot = center) {
            for (tick in 0 until 72) {
                val degrees = tick * 5f
                val radians = Math.toRadians((degrees - 90f).toDouble())
                val outer = radius - 8.dp.toPx()
                val length = when {
                    tick % 6 == 0 -> 20.dp.toPx()
                    tick % 2 == 0 -> 13.dp.toPx()
                    else -> 7.dp.toPx()
                }
                val startRadius = outer - length
                val start = androidx.compose.ui.geometry.Offset(
                    center.x + (cos(radians) * startRadius).toFloat(),
                    center.y + (sin(radians) * startRadius).toFloat()
                )
                val end = androidx.compose.ui.geometry.Offset(
                    center.x + (cos(radians) * outer).toFloat(),
                    center.y + (sin(radians) * outer).toFloat()
                )
                drawLine(
                    color = if (tick % 6 == 0) textColor else tickColor,
                    start = start,
                    end = end,
                    strokeWidth = if (tick % 6 == 0) 2.dp.toPx() else 1.dp.toPx()
                )
            }

            val labelRadius = radius - 39.dp.toPx()
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor.toArgb()
                textAlign = Paint.Align.CENTER
                textSize = 15.dp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val nativeCanvas = drawContext.canvas.nativeCanvas
            listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f).forEach { (label, degrees) ->
                val radians = Math.toRadians((degrees - 90f).toDouble())
                val x = center.x + (cos(radians) * labelRadius).toFloat()
                val y = center.y + (sin(radians) * labelRadius).toFloat() + labelPaint.textSize / 3f
                nativeCanvas.drawText(label, x, y, labelPaint)
            }
        }

        if (relativeBearing != null) {
            rotate(animatedBearing, pivot = center) {
                val tipY = center.y - radius + 27.dp.toPx()
                val shaftEndY = tipY + 26.dp.toPx()
                val arrowTip = androidx.compose.ui.geometry.Offset(center.x, tipY)
                drawCircle(
                    color = qiblaColor.copy(alpha = (1f - pulseProgress) * 0.32f),
                    radius = (8.dp + 10.dp * pulseProgress).toPx(),
                    center = arrowTip,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawLine(
                    color = qiblaColor,
                    start = center,
                    end = androidx.compose.ui.geometry.Offset(center.x, shaftEndY),
                    strokeWidth = 5.dp.toPx()
                )
                val arrowHead = Path().apply {
                    moveTo(center.x, tipY)
                    lineTo(center.x - 14.dp.toPx(), shaftEndY + 12.dp.toPx())
                    lineTo(center.x + 14.dp.toPx(), shaftEndY + 12.dp.toPx())
                    close()
                }
                drawPath(arrowHead, qiblaColor)
            }
        }
        drawCircle(centerColor, radius = 8.dp.toPx(), center = center)
        drawCircle(backgroundColor, radius = 3.dp.toPx(), center = center)
    }
}

@Composable
private fun rememberCompassAngle(targetAngle: Float?): Float {
    val angle = remember { Animatable(targetAngle ?: 0f) }
    LaunchedEffect(targetAngle) {
        if (targetAngle != null) {
            val delta = shortestAngleDelta(angle.value, targetAngle)
            angle.animateTo(
                targetValue = angle.value + delta,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 220f
                )
            )
        }
    }
    return angle.value
}

private fun shortestAngleDelta(from: Float, to: Float): Float {
    val normalizedFrom = normalizeDegrees(from)
    val normalizedTo = normalizeDegrees(to)
    return ((normalizedTo - normalizedFrom + 540f) % 360f) - 180f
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

private fun normalizeDegrees(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f

private fun cardinalDirection(degrees: Float): String {
    val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = ((degrees + 22.5f) / 45f).toInt() % directions.size
    return directions[index]
}
