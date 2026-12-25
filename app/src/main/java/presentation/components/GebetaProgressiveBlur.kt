package com.gebetabirr.ethiopia.presentation.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import kotlin.math.roundToInt

private const val DepthBlurSteps = 4
private const val MaxScrimAlpha = 0.88f
private const val MaxBlurLayerAlpha = 0.34f
private val DefaultFalloffHeight = 48.dp

/** Which edge of a scrollable surface the chrome is attached to. */
enum class GebetaBlurEdge {
    TOP,
    BOTTOM
}

/** A retained display-list snapshot and its location, shared by scrolling content and chrome. */
@Stable
class GebetaProgressiveBackdrop internal constructor(
    internal val layer: GraphicsLayer
) {
    private var recordedPosition by mutableStateOf(Offset.Zero)
    internal val positionInRoot: Offset
        get() = recordedPosition

    internal fun updatePosition(position: Offset) {
        if (recordedPosition != position) recordedPosition = position
    }
}

/**
 * Remembers a graphics layer that can be drawn again beneath a chrome overlay. The layer stores
 * drawing commands rather than a bitmap, so scrolling does not allocate a new image per frame.
 */
@Composable
fun rememberGebetaProgressiveBackdrop(): GebetaProgressiveBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GebetaProgressiveBackdrop(layer) }
}

/**
 * Records this scrollable body's display list while continuing to draw it normally. Apply this to
 * the scrolling content, not to the chrome that will sample it. Capture is skipped on API 24–30,
 * where the chrome uses the scrim fallback and does not need a backdrop layer.
 */
fun Modifier.captureGebetaProgressiveBackdrop(
    backdrop: GebetaProgressiveBackdrop
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this

    return onGloballyPositioned { coordinates ->
        backdrop.updatePosition(coordinates.positionInRoot())
    }.drawWithCache {
        onDrawWithContent {
            val layerSize = IntSize(
                width = size.width.roundToInt().coerceAtLeast(0),
                height = size.height.roundToInt().coerceAtLeast(0)
            )
            if (layerSize.width > 0 && layerSize.height > 0) {
                backdrop.layer.record(
                    density = this,
                    layoutDirection = drawContext.layoutDirection,
                    size = layerSize
                ) {
                    this@onDrawWithContent.drawContent()
                }
                backdrop.layer.topLeft = IntOffset.Zero
                backdrop.layer.translationX = 0f
                backdrop.layer.translationY = 0f
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        }
    }
}

/**
 * Ramps from zero over [rampHeight] while the first list item scrolls, then stays at or above one.
 * Chrome clamps visible intensity to one; the raw item/offset value keeps a sibling chrome's
 * backdrop draw invalidated as the list continues scrolling. Returns state so callers can avoid
 * recomposing the whole screen on every scroll pixel.
 */
@Composable
fun rememberGebetaProgressiveScrollProgress(
    listState: LazyListState,
    rampHeight: Dp = DefaultFalloffHeight
): State<Float> {
    val rampHeightPx = with(LocalDensity.current) { rampHeight.toPx().coerceAtLeast(1f) }
    return remember(listState, rampHeightPx) {
        derivedStateOf {
            (
                listState.firstVisibleItemIndex.toFloat() +
                    listState.firstVisibleItemScrollOffset / rampHeightPx
                ).coerceAtLeast(0f)
        }
    }
}

/**
 * A frosted chrome container with progressive depth blur on API 31+ and a smooth, cached theme
 * scrim on API 24–30. The scrim reaches 0.88 alpha; both blur and scrim ramp from zero to full
 * strength over the first [falloffHeight] of scrolling. Material 3 1.2.1's [surfaceVariantColor]
 * supplies the softer container tint because that pinned version predates `surfaceContainer`.
 *
 * [backdrop] is optional. Without it, the same cached scrim remains as the graceful fallback.
 */
@Composable
fun GebetaProgressiveChromeSurface(
    scrollProgress: Float = 0f,
    scrollProgressState: State<Float>? = null,
    edge: GebetaBlurEdge,
    chromeHeight: Dp,
    modifier: Modifier = Modifier,
    falloffHeight: Dp = DefaultFalloffHeight,
    backdrop: GebetaProgressiveBackdrop? = null,
    maxBlurRadius: Dp = 18.dp,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
    surfaceVariantColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val motion = LocalGebetaMotionScheme.current
    val inputScrollProgress = scrollProgressState?.value ?: scrollProgress
    val targetProgress = inputScrollProgress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = motion.fastEffects(),
        label = "progressive-edge-blur-intensity"
    )
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdrop != null
    val maxRadiusStep = maxBlurRadius.value.roundToInt().coerceAtLeast(1)
    val radiusStep = (maxBlurRadius.value * animatedProgress)
        .roundToInt()
        .coerceIn(0, maxRadiusStep)

    val blurLayers: Array<GraphicsLayer> = if (blurSupported) {
        val blurLayer0 = rememberGraphicsLayer()
        val blurLayer1 = rememberGraphicsLayer()
        val blurLayer2 = rememberGraphicsLayer()
        val blurLayer3 = rememberGraphicsLayer()
        remember(blurLayer0, blurLayer1, blurLayer2, blurLayer3) {
            arrayOf(blurLayer0, blurLayer1, blurLayer2, blurLayer3)
        }
    } else {
        emptyArray<GraphicsLayer>()
    }
    val effectRadiusStep = if (blurSupported) radiusStep else 0
    val blurEffects = remember(blurSupported, effectRadiusStep, density) {
        Array<BlurEffect?>(DepthBlurSteps) { depth ->
            if (effectRadiusStep == 0) {
                null
            } else {
                val radius = with(density) {
                    (radiusStep.toFloat() * (depth + 1) / DepthBlurSteps).dp.toPx()
                }
                BlurEffect(
                    radiusX = radius,
                    radiusY = radius,
                    edgeTreatment = TileMode.Decal
                )
            }
        }
    }
    val scrimBrush = remember(
        edge,
        chromeHeight,
        falloffHeight,
        surfaceColor,
        surfaceVariantColor,
        density
    ) {
        progressiveSurfaceBrush(
            edge = edge,
            chromeHeightPx = with(density) { chromeHeight.toPx() },
            falloffHeightPx = with(density) { falloffHeight.toPx() },
            surfaceColor = surfaceColor,
            surfaceVariantColor = surfaceVariantColor
        )
    }
    val chromePosition = remember(backdrop) { mutableStateOf(Offset.Zero) }
    val totalHeight = chromeHeight + falloffHeight

    SideEffect {
        for (index in blurLayers.indices) {
            val layer = blurLayers[index]
            layer.renderEffect = blurEffects[index]
            layer.alpha = animatedProgress * MaxBlurLayerAlpha * (index + 1) / DepthBlurSteps
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInRoot()
                if (chromePosition.value != position) chromePosition.value = position
            }
            .gebetaProgressiveEdgeBlur(
                scrollProgress = inputScrollProgress,
                animatedProgress = animatedProgress,
                edge = edge,
                chromeHeight = chromeHeight,
                falloffHeight = falloffHeight,
                scrimBrush = scrimBrush,
                backdrop = backdrop,
                blurLayers = blurLayers,
                blurSupported = blurSupported,
                sourcePositionInRoot = backdrop?.positionInRoot ?: Offset.Zero,
                chromePositionInRoot = chromePosition.value
            )
    ) {
        Box(
            modifier = Modifier
                .align(
                    if (edge == GebetaBlurEdge.TOP) Alignment.TopCenter
                    else Alignment.BottomCenter
                )
                .fillMaxWidth()
                .height(chromeHeight),
            content = content
        )
    }
}

/**
 * Low-level drawing extension used by [GebetaProgressiveChromeSurface]. [scrimBrush] should be
 * remembered by the caller; [blurLayers] are retained display-list copies with increasing radii.
 * The four-level falloff is clipped into cached bands so its blur depth fades toward the free edge.
 */
fun Modifier.gebetaProgressiveEdgeBlur(
    scrollProgress: Float,
    animatedProgress: Float,
    edge: GebetaBlurEdge,
    chromeHeight: Dp,
    falloffHeight: Dp = DefaultFalloffHeight,
    scrimBrush: Brush,
    backdrop: GebetaProgressiveBackdrop? = null,
    blurLayers: Array<GraphicsLayer> = emptyArray(),
    blurSupported: Boolean = false,
    sourcePositionInRoot: Offset = Offset.Zero,
    chromePositionInRoot: Offset = Offset.Zero
): Modifier = drawWithCache {
    val chromeHeightPx = chromeHeight.toPx().coerceIn(0f, size.height)
    val falloffHeightPx = falloffHeight.toPx().coerceAtLeast(0f)
    val scrimProgress = animatedProgress.coerceIn(0f, 1f)
    val sourceLayer = backdrop?.layer
    val sourceOffsetX = sourcePositionInRoot.x - chromePositionInRoot.x
    val sourceOffsetY = sourcePositionInRoot.y - chromePositionInRoot.y
    val hasFiniteScrollValue = scrollProgress.isFinite()
    val drawDensity = this

    onDrawWithContent {
        val drawLayoutDirection = drawContext.layoutDirection
        val sourceSize = sourceLayer?.size ?: IntSize.Zero
        if (
            blurSupported && hasFiniteScrollValue && scrimProgress > 0f &&
            sourceLayer != null && sourceSize != IntSize.Zero &&
            blurLayers.size >= DepthBlurSteps
        ) {
            for (index in 0 until DepthBlurSteps) {
                val blurLayer = blurLayers[index]
                blurLayer.record(
                    density = drawDensity,
                    layoutDirection = drawLayoutDirection,
                    size = sourceSize
                ) {
                    drawLayer(sourceLayer)
                }
                blurLayer.topLeft = IntOffset.Zero
                blurLayer.translationX = sourceOffsetX
                blurLayer.translationY = sourceOffsetY
            }

            val bandHeight = falloffHeightPx / DepthBlurSteps
            if (falloffHeightPx > 0f) {
                if (edge == GebetaBlurEdge.TOP) {
                    clipRect(
                        top = chromeHeightPx + bandHeight * 3f,
                        bottom = chromeHeightPx + falloffHeightPx
                    ) { drawLayer(blurLayers[0]) }
                    clipRect(
                        top = chromeHeightPx + bandHeight * 2f,
                        bottom = chromeHeightPx + bandHeight * 3f
                    ) { drawLayer(blurLayers[1]) }
                    clipRect(
                        top = chromeHeightPx + bandHeight,
                        bottom = chromeHeightPx + bandHeight * 2f
                    ) { drawLayer(blurLayers[2]) }
                    clipRect(
                        top = chromeHeightPx,
                        bottom = chromeHeightPx + bandHeight
                    ) { drawLayer(blurLayers[3]) }
                } else {
                    clipRect(top = 0f, bottom = bandHeight) { drawLayer(blurLayers[0]) }
                    clipRect(top = bandHeight, bottom = bandHeight * 2f) {
                        drawLayer(blurLayers[1])
                    }
                    clipRect(top = bandHeight * 2f, bottom = bandHeight * 3f) {
                        drawLayer(blurLayers[2])
                    }
                    clipRect(
                        top = bandHeight * 3f,
                        bottom = falloffHeightPx
                    ) { drawLayer(blurLayers[3]) }
                }
            }

            val chromeTop = if (edge == GebetaBlurEdge.TOP) 0f else falloffHeightPx
            clipRect(
                top = chromeTop,
                bottom = chromeTop + chromeHeightPx
            ) {
                drawLayer(blurLayers[DepthBlurSteps - 1])
            }
        }

        drawRect(
            brush = scrimBrush,
            alpha = scrimProgress,
            size = size
        )
        drawContent()
    }
}

private fun progressiveSurfaceBrush(
    edge: GebetaBlurEdge,
    chromeHeightPx: Float,
    falloffHeightPx: Float,
    surfaceColor: Color,
    surfaceVariantColor: Color
): Brush {
    val fullSurface = surfaceColor.copy(alpha = MaxScrimAlpha)
    val softSurface = surfaceVariantColor.copy(alpha = 0.22f)
    val clearSurface = surfaceColor.copy(alpha = 0f)
    val totalHeight = (chromeHeightPx + falloffHeightPx).coerceAtLeast(1f)

    if (falloffHeightPx <= 0f) {
        return Brush.verticalGradient(
            colorStops = arrayOf(0f to fullSurface, 1f to fullSurface)
        )
    }

    return when (edge) {
        GebetaBlurEdge.TOP -> {
            val chromeFraction = (chromeHeightPx / totalHeight).coerceIn(0f, 1f)
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to fullSurface,
                    chromeFraction to fullSurface,
                    ((chromeFraction + 1f) / 2f) to softSurface,
                    1f to clearSurface
                )
            )
        }
        GebetaBlurEdge.BOTTOM -> {
            val falloffFraction = (falloffHeightPx / totalHeight).coerceIn(0f, 1f)
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to clearSurface,
                    (falloffFraction / 2f) to softSurface,
                    falloffFraction to fullSurface,
                    1f to fullSurface
                )
            )
        }
    }
}

@Composable
private fun ProgressiveBlurPreview(themeMode: String, progress: Float) {
    GebetaBirrTheme(themeMode = themeMode) {
        val backdrop = rememberGebetaProgressiveBackdrop()
        val colors = MaterialTheme.colorScheme
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 24.dp)
                    .captureGebetaProgressiveBackdrop(backdrop),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                repeat(8) { index ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = when (index % 3) {
                            0 -> colors.primaryContainer
                            1 -> colors.secondaryContainer
                            else -> colors.tertiaryContainer
                        }
                    ) {}
                }
            }
            GebetaProgressiveChromeSurface(
                scrollProgress = progress,
                edge = GebetaBlurEdge.BOTTOM,
                chromeHeight = 76.dp,
                falloffHeight = 48.dp,
                backdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface.copy(alpha = 0.78f),
                    shadowElevation = 8.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.primaryContainer.copy(alpha = 0.25f))
                    )
                }
            }
        }
    }
}

@Preview(name = "At Rest · Light", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ProgressiveBlurAtRestLightPreview() {
    ProgressiveBlurPreview(themeMode = "light", progress = 0f)
}

@Preview(name = "Scrolled · Light", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ProgressiveBlurScrolledLightPreview() {
    ProgressiveBlurPreview(themeMode = "light", progress = 1f)
}

@Preview(name = "At Rest · Dark", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ProgressiveBlurAtRestDarkPreview() {
    ProgressiveBlurPreview(themeMode = "dark", progress = 0f)
}

@Preview(name = "Scrolled · Dark", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ProgressiveBlurScrolledDarkPreview() {
    ProgressiveBlurPreview(themeMode = "dark", progress = 1f)
}
