package dev.imashk.sono.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.ui.theme.SonoMotion
import kotlin.math.PI
import kotlin.math.sin

private val MediaThumbSize = DpSize(width = 4.dp, height = 22.dp)
private val SquigglyTrackHeight = 14.dp
private val ActiveStrokeWidth = 3.5.dp
private val InactiveTrackHeight = 3.5.dp
private val WaveLength = 28.dp
private val WaveAmplitude = 2.5.dp
private val WaveTaperWidth = 12.dp
private val ThumbTrackGap = 6.dp
private const val WaveCyclesPerSecond = 1.15f
private const val TwoPi = (2.0 * PI).toFloat()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaSquigglySlider(
    value: Float,
    enabled: Boolean,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    stateDescriptionText: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors(
        thumbColor = activeColor,
        activeTrackColor = activeColor,
        inactiveTrackColor = inactiveColor,
        disabledThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        disabledActiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        disabledInactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
    )

    val isWaveActive = enabled && isPlaying && !isScrubbing
    val amplitudeScaleState = animateFloatAsState(
        targetValue = if (isWaveActive) 1f else 0f,
        animationSpec = SonoMotion.spatialDefault(),
        label = "mediaSquigglyAmplitude",
    )

    val phaseRadState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isWaveActive) {
        if (!isWaveActive) return@LaunchedEffect
        var lastFrameNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos >= 0L) {
                    val deltaSec = (frameNanos - lastFrameNanos) / 1_000_000_000f
                    phaseRadState.floatValue = (phaseRadState.floatValue + (deltaSec * WaveCyclesPerSecond * TwoPi)) % TwoPi
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val sliderState = remember { SliderState(value = value) }
    if (!sliderState.isDragging) {
        sliderState.value = value
    }

    Slider(
        state = sliderState,
        enabled = enabled,
        onValueChange = { newValue ->
            sliderState.value = newValue
            onValueChange(newValue)
        },
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interactionSource,
        colors = colors,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                colors = colors,
                enabled = enabled,
                thumbSize = MediaThumbSize,
            )
        },
        track = { activeSliderState ->
            val fraction = (
                (activeSliderState.value - activeSliderState.trackRange.start) /
                    (activeSliderState.trackRange.endInclusive - activeSliderState.trackRange.start)
                        .coerceAtLeast(0.0001f)
                ).coerceIn(0f, 1f)

            SquigglySliderTrack(
                fraction = fraction,
                amplitudeScaleProvider = { amplitudeScaleState.value },
                phaseRadProvider = { phaseRadState.floatValue },
                activeColor = if (enabled) activeColor else colors.disabledActiveTrackColor,
                inactiveColor = if (enabled) inactiveColor else colors.disabledInactiveTrackColor,
                thumbWidth = MediaThumbSize.width,
            )
        },
        modifier = modifier.semantics {
            contentDescription = "Playback position"
            if (!stateDescriptionText.isNullOrBlank()) {
                stateDescription = stateDescriptionText
            }
        },
    )
}

@Composable
private fun SquigglySliderTrack(
    fraction: Float,
    amplitudeScaleProvider: () -> Float,
    phaseRadProvider: () -> Float,
    activeColor: Color,
    inactiveColor: Color,
    thumbWidth: Dp,
) {
    val wavePath = remember { Path() }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(SquigglyTrackHeight),
    ) {
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val centerY = size.height / 2f
        val strokePx = ActiveStrokeWidth.toPx()
        val inactiveHeightPx = InactiveTrackHeight.toPx()
        val gapFromCenterPx = thumbWidth.toPx() / 2f + ThumbTrackGap.toPx()
        val thumbCenterX = if (isRtl) {
            size.width * (1f - fraction)
        } else {
            size.width * fraction
        }

        // Inactive portion (straight rounded track)
        val inactiveRadius = inactiveHeightPx / 2f
        if (isRtl) {
            val inactiveEnd = (thumbCenterX - gapFromCenterPx).coerceAtLeast(0f)
            if (inactiveEnd > inactiveHeightPx) {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, centerY - inactiveRadius),
                    size = Size(inactiveEnd, inactiveHeightPx),
                    cornerRadius = CornerRadius(inactiveRadius, inactiveRadius),
                )
            }
        } else {
            val inactiveStart = (thumbCenterX + gapFromCenterPx).coerceAtMost(size.width)
            val inactiveWidth = size.width - inactiveStart
            if (inactiveWidth > inactiveHeightPx) {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(inactiveStart, centerY - inactiveRadius),
                    size = Size(inactiveWidth, inactiveHeightPx),
                    cornerRadius = CornerRadius(inactiveRadius, inactiveRadius),
                )
            }
        }

        // Active portion (animated squiggly wave when playing, flat when paused/scrubbing)
        val activeStart = if (isRtl) {
            (thumbCenterX + gapFromCenterPx).coerceAtMost(size.width)
        } else {
            0f
        }
        val activeEnd = if (isRtl) {
            size.width
        } else {
            (thumbCenterX - gapFromCenterPx).coerceAtLeast(0f)
        }
        val activeSpan = activeEnd - activeStart
        val halfStroke = strokePx / 2f
        if (activeSpan > strokePx) {
            val drawStart = activeStart + halfStroke
            val drawEnd = activeEnd - halfStroke
            val drawLength = drawEnd - drawStart
            if (drawLength > 0f) {
                val effectiveAmp = WaveAmplitude.toPx() * amplitudeScaleProvider()
                val phaseRad = phaseRadProvider()
                if (effectiveAmp < 0.25f) {
                    drawLine(
                        color = activeColor,
                        start = Offset(drawStart, centerY),
                        end = Offset(drawEnd, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                } else {
                    val waveLengthPx = WaveLength.toPx().coerceAtLeast(1f)
                    val taperPx = WaveTaperWidth.toPx().coerceAtMost(drawLength * 0.4f)
                    val stepPx = 2.dp.toPx().coerceAtLeast(1f)
                    val angularFreq = TwoPi / waveLengthPx

                    wavePath.rewind()
                    var x = 0f
                    while (x <= drawLength) {
                        val px = if (isRtl) drawEnd - x else drawStart + x
                        val distFromThumbTip = drawLength - x
                        val tipTaper = if (taperPx > 0f && distFromThumbTip < taperPx) {
                            (distFromThumbTip / taperPx).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        val y = centerY + effectiveAmp * tipTaper * sin(x * angularFreq - phaseRad)
                        if (x == 0f) {
                            wavePath.moveTo(px, y)
                        } else {
                            wavePath.lineTo(px, y)
                        }
                        if (x == drawLength) break
                        x = (x + stepPx).coerceAtMost(drawLength)
                    }

                    drawPath(
                        path = wavePath,
                        color = activeColor,
                        style = Stroke(
                            width = strokePx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}
