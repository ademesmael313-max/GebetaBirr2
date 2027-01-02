package com.gebetabirr.ethiopia.presentation.theme

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val MAX_SNAPSHOT_BYTES = 24L * 1024L * 1024L
private const val TRANSITION_TARGET_APPLY_TIMEOUT_MILLIS = 1_200L

internal class ThemeTransitionActions internal constructor(
    val selectThemeMode: (String, Offset, Rect?, (String) -> Unit) -> Boolean,
    val cancel: () -> Unit
)

internal val LocalThemeTransitionActions = staticCompositionLocalOf<ThemeTransitionActions?> {
    null
}

/**
 * Adds a temporary, in-memory old-frame overlay above [content]. Only a user action can create
 * that overlay; changes from the system theme flow directly through the normal theme composition.
 */
@Composable
internal fun ThemeTransitionHost(
    themeMode: String,
    content: @Composable () -> Unit
) {
    val rootView = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val systemIsDark = isSystemInDarkTheme()
    val oldBackground = androidx.compose.material3.MaterialTheme.colorScheme.background
    val motion = LocalGebetaMotionScheme.current
    val controller = remember { ThemeTransitionController() }

    val latestThemeMode = rememberUpdatedState(themeMode)
    val latestSystemIsDark = rememberUpdatedState(systemIsDark)
    val latestBackground = rememberUpdatedState(oldBackground)
    val latestMotion = rememberUpdatedState(motion)
    var previousSystemIsDark by remember { mutableStateOf(systemIsDark) }

    LaunchedEffect(systemIsDark) {
        if (previousSystemIsDark != systemIsDark) {
            controller.cancel()
            previousSystemIsDark = systemIsDark
        }
    }

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) controller.cancel()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.dispose()
        }
    }

    val actions = remember(controller, rootView, context) {
        ThemeTransitionActions(
            selectThemeMode = { requestedMode, originOnScreen, switchBoundsOnScreen, persistMode ->
                val normalizedMode = normalizeThemeMode(requestedMode)
                val decision = decideThemeTransition(
                    currentMode = latestThemeMode.value,
                    requestedMode = normalizedMode,
                    systemIsDark = latestSystemIsDark.value,
                    animationsEnabled = latestMotion.value.animationsEnabled,
                    transitionAlreadyRunning = controller.hasActiveTransition
                )

                when (decision) {
                    ThemeTransitionDecision.IGNORE_WHILE_RUNNING -> false
                    ThemeTransitionDecision.APPLY_INSTANTLY -> {
                        persistMode(normalizedMode)
                        true
                    }
                    ThemeTransitionDecision.START_ORGANIC_INK_WIPE -> {
                        val fromDark = resolveThemeAppearance(
                            latestThemeMode.value,
                            latestSystemIsDark.value
                        ) == ThemeAppearance.DARK
                        val toDark = resolveThemeAppearance(
                            normalizedMode,
                            latestSystemIsDark.value
                        ) == ThemeAppearance.DARK
                        val started = controller.start(
                            targetMode = normalizedMode,
                            snapshot = captureView(rootView, context),
                            center = originOnScreen.toRootOffset(rootView),
                            switchBounds = switchBoundsOnScreen?.toRootRect(rootView),
                            fallbackColor = latestBackground.value,
                            fromDark = fromDark,
                            toDark = toDark
                        )
                        if (started) persistMode(normalizedMode)
                        started
                    }
                }
            },
            cancel = controller::cancel
        )
    }

    val transition = controller.transition
    val targetModeApplied = transition?.let {
        normalizeThemeMode(themeMode) == it.targetMode
    } ?: false

    CompositionLocalProvider(LocalThemeTransitionActions provides actions) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            if (transition != null) {
                ThemeTransitionOverlay(
                    transition = transition,
                    targetModeApplied = targetModeApplied,
                    motion = motion,
                    controller = controller
                )
            }
        }
    }
}

@Composable
private fun ThemeTransitionOverlay(
    transition: ThemeTransitionLayer,
    targetModeApplied: Boolean,
    motion: GebetaMotionScheme,
    controller: ThemeTransitionController
) {
    // The wipe owns one monotonically increasing progress value. It is sampled only by Canvas.
    val progress = remember(transition.id) { Animatable(0f) }

    DisposableEffect(transition, controller) {
        controller.onOverlayAttached(transition)
        onDispose { controller.onOverlayDisposed(transition) }
    }

    LaunchedEffect(transition.id, targetModeApplied, motion.systemAnimatorDurationScale) {
        if (!motion.animationsEnabled) {
            controller.finish(transition.id)
            return@LaunchedEffect
        }

        if (!targetModeApplied) {
            delay(TRANSITION_TARGET_APPLY_TIMEOUT_MILLIS)
            controller.finish(transition.id)
            return@LaunchedEffect
        }

        val scaledDuration = (transition.durationMillis * motion.systemAnimatorDurationScale)
            .roundToInt()
            .coerceAtLeast(1)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = scaledDuration,
                easing = LinearEasing
            )
        )
        controller.finish(transition.id)
    }

    val image = remember(transition.id, transition.snapshot) {
        transition.snapshot?.asImageBitmap()
    }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val currentProgress = progress.value.coerceIn(0f, 1f)
        val bitmapImage = image
        if (bitmapImage == null) {
            drawRect(transition.fallbackColor, alpha = 1f - currentProgress)
            clearSwitchFromOverlay(transition.switchBounds)
            return@Canvas
        }

        drawImage(
            image = bitmapImage,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        )

        val centerX = transition.center.x.coerceIn(0f, size.width)
        val centerY = transition.center.y.coerceIn(0f, size.height)
        val center = Offset(centerX, centerY)
        val farthestRadius = farthestCornerRadius(
            width = size.width,
            height = size.height,
            centerX = centerX,
            centerY = centerY
        ) + 1f
        val elapsedMillis = currentProgress * transition.durationMillis
        val baseRadius = farthestRadius * themeInkGrowthProgress(
            elapsedMillis = elapsedMillis,
            durationMillis = transition.durationMillis,
            fromDark = transition.fromDark
        )

        if (baseRadius > 0f) {
            drawCircle(
                color = Color.Transparent,
                radius = baseRadius,
                center = center,
                blendMode = BlendMode.Clear
            )
            transition.shape.bumps.forEach { bump ->
                val edgeDistance = baseRadius * bump.radialFactor
                val bumpCenter = Offset(
                    x = center.x + bump.unitX * edgeDistance,
                    y = center.y + bump.unitY * edgeDistance
                )
                drawCircle(
                    color = Color.Transparent,
                    radius = baseRadius * bump.radiusFactor,
                    center = bumpCenter,
                    blendMode = BlendMode.Clear
                )
            }
        }

        val dropletTravel = themeInkDropletTravelProgress(
            elapsedMillis = elapsedMillis,
            fromDark = transition.fromDark
        )
        val dropletScale = themeInkDropletScale(elapsedMillis)
        if (dropletScale > 0f) {
            transition.shape.droplets.forEach { droplet ->
                val distanceFactor = droplet.startDistanceFactor +
                    (droplet.endDistanceFactor - droplet.startDistanceFactor) * dropletTravel
                val distance = farthestRadius * distanceFactor
                val dropletCenter = Offset(
                    x = center.x + droplet.unitX * distance,
                    y = center.y + droplet.unitY * distance
                )
                drawCircle(
                    color = Color.Transparent,
                    radius = farthestRadius * droplet.radiusFactor * dropletScale,
                    center = dropletCenter,
                    blendMode = BlendMode.Clear
                )
            }
        }

        // Clearing this small rounded region leaves the real control live and legible above ink.
        clearSwitchFromOverlay(transition.switchBounds)
    }
}

private fun DrawScope.clearSwitchFromOverlay(bounds: Rect?) {
    if (bounds == null) return
    val left = bounds.left.coerceIn(0f, size.width)
    val top = bounds.top.coerceIn(0f, size.height)
    val right = bounds.right.coerceIn(left, size.width)
    val bottom = bounds.bottom.coerceIn(top, size.height)
    val width = right - left
    val height = bottom - top
    if (width <= 0f || height <= 0f) return

    drawRoundRect(
        color = Color.Transparent,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2f),
        blendMode = BlendMode.Clear
    )
}

private fun Offset.toRootOffset(rootView: View): Offset {
    val screenX = x.takeIf(Float::isFinite) ?: return Offset(
        rootView.width / 2f,
        rootView.height / 2f
    )
    val screenY = y.takeIf(Float::isFinite) ?: return Offset(
        rootView.width / 2f,
        rootView.height / 2f
    )
    val rootLocationOnScreen = IntArray(2)
    rootView.getLocationOnScreen(rootLocationOnScreen)
    return Offset(
        x = screenX - rootLocationOnScreen[0],
        y = screenY - rootLocationOnScreen[1]
    )
}

private fun Rect.toRootRect(rootView: View): Rect? {
    if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) return null
    val rootLocationOnScreen = IntArray(2)
    rootView.getLocationOnScreen(rootLocationOnScreen)
    return Rect(
        left = left - rootLocationOnScreen[0],
        top = top - rootLocationOnScreen[1],
        right = right - rootLocationOnScreen[0],
        bottom = bottom - rootLocationOnScreen[1]
    )
}

private fun captureView(view: View, context: Context): Bitmap? {
    val width = view.width
    val height = view.height
    if (!view.isAttachedToWindow || width <= 0 || height <= 0) return null

    val bytesNeeded = width.toLong() * height.toLong() * 4L
    if (bytesNeeded <= 0L || bytesNeeded > MAX_SNAPSHOT_BYTES) return null

    val activityManager = try {
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    } catch (_: RuntimeException) {
        return null
    }
    if (activityManager?.isLowRamDevice == true) return null
    if (activityManager != null) {
        val memoryInfo = ActivityManager.MemoryInfo()
        try {
            activityManager.getMemoryInfo(memoryInfo)
        } catch (_: RuntimeException) {
            return null
        }
        if (memoryInfo.lowMemory || memoryInfo.availMem < bytesNeeded * 2L) return null
    }

    var bitmap: Bitmap? = null
    return try {
        val capturedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap = capturedBitmap
        val canvas = AndroidCanvas(capturedBitmap)
        canvas.drawColor(android.graphics.Color.TRANSPARENT)
        view.draw(canvas)
        capturedBitmap
    } catch (_: RuntimeException) {
        bitmap?.recycle()
        null
    } catch (_: OutOfMemoryError) {
        bitmap?.recycle()
        null
    }
}

private class ThemeTransitionController {
    private val generation = ThemeTransitionGeneration()

    var transition by mutableStateOf<ThemeTransitionLayer?>(null)
        private set

    val hasActiveTransition: Boolean
        get() = transition != null

    fun start(
        targetMode: String,
        snapshot: Bitmap?,
        center: Offset,
        switchBounds: Rect?,
        fallbackColor: Color,
        fromDark: Boolean,
        toDark: Boolean
    ): Boolean {
        if (transition != null) {
            snapshot?.let { if (!it.isRecycled) it.recycle() }
            return false
        }

        val id = generation.start()
        transition = ThemeTransitionLayer(
            id = id,
            targetMode = targetMode,
            snapshot = snapshot,
            center = center,
            switchBounds = switchBounds,
            fallbackColor = fallbackColor,
            fromDark = fromDark,
            toDark = toDark
        )
        return true
    }

    fun cancel() {
        generation.invalidate()
        val oldTransition = transition
        transition = null
        if (oldTransition != null && !oldTransition.overlayAttached) {
            oldTransition.release()
        }
    }

    fun finish(id: Long) {
        if (!generation.isCurrent(id)) return
        val active = transition ?: return
        if (active.id != id) return
        transition = null
        generation.invalidate()
        if (!active.overlayAttached) active.release()
    }

    fun onOverlayAttached(overlay: ThemeTransitionLayer) {
        if (transition?.id == overlay.id) overlay.overlayAttached = true
    }

    fun onOverlayDisposed(overlay: ThemeTransitionLayer) {
        overlay.overlayAttached = false
        overlay.release()
    }

    fun dispose() {
        val active = transition
        transition = null
        generation.invalidate()
        active?.release()
    }
}

private class ThemeTransitionLayer(
    val id: Long,
    val targetMode: String,
    val snapshot: Bitmap?,
    val center: Offset,
    val switchBounds: Rect?,
    val fallbackColor: Color,
    val fromDark: Boolean,
    val toDark: Boolean
) {
    val durationMillis: Int = if (snapshot == null) {
        THEME_CAPTURE_FALLBACK_CROSSFADE_MILLIS
    } else {
        themeTransitionDurationMillis(toDark = toDark)
    }
    val shape: ThemeInkSplashShape = createThemeInkSplashShape(id)

    var overlayAttached: Boolean = false
    private var released: Boolean = false

    fun release() {
        if (released) return
        released = true
        snapshot?.let { if (!it.isRecycled) it.recycle() }
    }
}
