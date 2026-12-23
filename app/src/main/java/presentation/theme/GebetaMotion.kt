package com.gebetabirr.ethiopia.presentation.theme

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt

/**
 * Motion tokens for the app's Material 3 1.2.1 theme. That pinned Material version predates
 * MaterialExpressiveTheme and MotionScheme, so this local scheme supplies the same two useful
 * categories: spring-driven spatial motion and monotonic, no-overshoot effects.
 */
@Immutable
class GebetaMotionScheme internal constructor(
    val systemAnimatorDurationScale: Float
) {
    val animationsEnabled: Boolean
        get() = systemAnimatorDurationScale > 0f

    /** Movement, size, offsets, expansion, indicators, and sheet transforms. */
    fun <T> fastSpatial(): FiniteAnimationSpec<T> = spatial(
        dampingRatio = 0.86f,
        stiffness = 760f
    )

    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = spatial(
        dampingRatio = 0.82f,
        stiffness = 420f
    )

    fun <T> slowSpatial(): FiniteAnimationSpec<T> = spatial(
        dampingRatio = 0.88f,
        stiffness = 300f
    )

    /** Opacity, fades, tints, and state colors. Tweens remain within their endpoint values. */
    fun <T> fastEffects(delayMillis: Int = 0): FiniteAnimationSpec<T> =
        effects(durationMillis = 140, delayMillis = delayMillis)

    fun <T> defaultEffects(delayMillis: Int = 0): FiniteAnimationSpec<T> =
        effects(durationMillis = 190, delayMillis = delayMillis)

    fun <T> slowEffects(delayMillis: Int = 0): FiniteAnimationSpec<T> =
        effects(durationMillis = 320, delayMillis = delayMillis)

    private fun <T> spatial(
        dampingRatio: Float,
        stiffness: Float
    ): FiniteAnimationSpec<T> = if (animationsEnabled) {
        spring(dampingRatio = dampingRatio, stiffness = stiffness)
    } else {
        snap()
    }

    private fun <T> effects(
        durationMillis: Int,
        delayMillis: Int
    ): FiniteAnimationSpec<T> = if (animationsEnabled) {
        tween(
            durationMillis = (durationMillis * systemAnimatorDurationScale)
                .roundToInt()
                .coerceAtLeast(1),
            delayMillis = (delayMillis.coerceAtLeast(0) * systemAnimatorDurationScale)
                .roundToInt()
                .coerceAtLeast(0),
            easing = FastOutSlowInEasing
        )
    } else {
        snap()
    }
}

val LocalGebetaMotionScheme = staticCompositionLocalOf {
    GebetaMotionScheme(systemAnimatorDurationScale = 1f)
}

/** Installs the local fallback and tracks changes to Android's animator duration scale. */
@Composable
fun ProvideGebetaMotionScheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val durationScale = rememberSystemAnimatorDurationScale(context)
    val scheme = remember(durationScale) { GebetaMotionScheme(durationScale) }
    CompositionLocalProvider(LocalGebetaMotionScheme provides scheme, content = content)
}

@Composable
fun <T> fastSpatial(): FiniteAnimationSpec<T> =
    LocalGebetaMotionScheme.current.fastSpatial<T>()

@Composable
fun <T> defaultSpatial(): FiniteAnimationSpec<T> =
    LocalGebetaMotionScheme.current.defaultSpatial<T>()

@Composable
fun <T> slowSpatial(): FiniteAnimationSpec<T> =
    LocalGebetaMotionScheme.current.slowSpatial<T>()

@Composable
fun <T> fastEffects(delayMillis: Int = 0): FiniteAnimationSpec<T> =
    LocalGebetaMotionScheme.current.fastEffects<T>(delayMillis)

@Composable
fun <T> defaultEffects(delayMillis: Int = 0): FiniteAnimationSpec<T> =
    LocalGebetaMotionScheme.current.defaultEffects<T>(delayMillis)

@Composable
fun <T> slowEffects(delayMillis: Int = 0): FiniteAnimationSpec<T> =
    LocalGebetaMotionScheme.current.slowEffects<T>(delayMillis)

@Composable
fun isGebetaMotionEnabled(): Boolean = LocalGebetaMotionScheme.current.animationsEnabled

@Composable
private fun rememberSystemAnimatorDurationScale(context: Context): Float {
    val scale = remember(context) { mutableStateOf(readAnimatorDurationScale(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale.value = readAnimatorDurationScale(context)
            }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        resolver.registerContentObserver(uri, false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return scale.value
}

private fun readAnimatorDurationScale(context: Context): Float = runCatching {
    val configuredScale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    )
    val scale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !ValueAnimator.areAnimatorsEnabled()
    ) {
        0f
    } else {
        configuredScale
    }
    if (scale.isFinite()) scale.coerceAtLeast(0f) else 1f
}.getOrDefault(1f)
