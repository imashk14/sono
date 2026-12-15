package dev.imashk.sono.core.ui.components

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import dev.imashk.sono.core.ui.model.OrbitalArtworkPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ExtractedArtworkColors(
    val ambientGlow: Color,
    val radialAccent: Color,
    val seedColor: Color,
)

private object ArtworkColorCache {
    private const val MAX_ENTRIES = 64
    private val map = object : LinkedHashMap<Any, ExtractedArtworkColors>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, ExtractedArtworkColors>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(key: Any): ExtractedArtworkColors? = map[key]

    @Synchronized
    fun put(key: Any, value: ExtractedArtworkColors) {
        map[key] = value
    }
}

private fun fallbackExtractedColors(palette: OrbitalArtworkPalette): ExtractedArtworkColors =
    ExtractedArtworkColors(
        ambientGlow = palette.ambientGlow,
        radialAccent = palette.planet,
        seedColor = palette.planet,
    )

private fun paletteCacheKey(model: Any): Any = when (model) {
    is java.io.File -> "${model.absolutePath}:${model.lastModified()}"
    else -> model
}

private suspend fun extractArtworkColors(
    context: Context,
    artworkModel: Any,
    fallback: OrbitalArtworkPalette,
): ExtractedArtworkColors? {
    val cacheKey = paletteCacheKey(artworkModel)
    ArtworkColorCache.get(cacheKey)?.let { return it }
    return withContext(Dispatchers.Default) {
        try {
            val loader = SingletonImageLoader.get(context)
            val request = ImageRequest.Builder(context)
                .data(artworkModel)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .size(128)
                .build()
            val result = loader.execute(request) as? SuccessResult ?: return@withContext null
            val bitmap = result.image.toBitmap()
            val palette = Palette.from(bitmap).generate()
            val ambientInt = palette.getMutedColor(
                palette.getLightMutedColor(
                    palette.getDominantColor(0),
                ),
            )
            val accentInt = palette.getVibrantColor(
                palette.getDominantColor(ambientInt),
            )
            val seedInt = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getDarkVibrantColor(
                        palette.getDominantColor(ambientInt),
                    ),
                ),
            )
            if (ambientInt == 0 && accentInt == 0 && seedInt == 0) {
                null
            } else {
                ExtractedArtworkColors(
                    ambientGlow = if (ambientInt != 0) Color(ambientInt) else fallback.ambientGlow,
                    radialAccent = if (accentInt != 0) Color(accentInt) else fallback.planet,
                    seedColor = if (seedInt != 0) Color(seedInt) else fallback.planet,
                ).also { ArtworkColorCache.put(cacheKey, it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }
}

fun prefetchTrackArtwork(
    context: Context,
    artworkModel: Any?,
    sizePx: Int = 1024,
) {
    if (artworkModel == null) return
    val loader = SingletonImageLoader.get(context)
    val request = ImageRequest.Builder(context)
        .data(artworkModel)
        .size(sizePx, sizePx)
        .precision(Precision.INEXACT)
        .build()
    loader.enqueue(request)
}

suspend fun prefetchExtractedArtworkColors(
    context: Context,
    artworkModel: Any?,
    fallback: OrbitalArtworkPalette,
) {
    if (artworkModel == null) return
    if (ArtworkColorCache.get(paletteCacheKey(artworkModel)) != null) return
    extractArtworkColors(
        context = context,
        artworkModel = artworkModel,
        fallback = fallback,
    )
}

@Composable
fun rememberExtractedArtworkColors(
    artworkModel: Any?,
    fallback: OrbitalArtworkPalette,
): ExtractedArtworkColors {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val cachedColors = remember(artworkModel) {
        if (artworkModel != null && !isInspection) ArtworkColorCache.get(paletteCacheKey(artworkModel)) else null
    }
    var extracted by remember {
        mutableStateOf(cachedColors ?: fallbackExtractedColors(fallback))
    }

    if (cachedColors != null && extracted != cachedColors) {
        extracted = cachedColors
    }

    LaunchedEffect(artworkModel, fallback, isInspection) {
        if (artworkModel == null || isInspection) {
            extracted = fallbackExtractedColors(fallback)
            return@LaunchedEffect
        }
        val colors = extractArtworkColors(
            context = context,
            artworkModel = artworkModel,
            fallback = fallback,
        )
        extracted = colors ?: fallbackExtractedColors(fallback)
    }

    return extracted
}

@Composable
fun TrackArtwork(
    palette: OrbitalArtworkPalette,
    artworkModel: Any?,
    contentDescription: String?,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    retainPreviousArtwork: Boolean = false,
    loadingContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    enforceSquareAspectRatio: Boolean = true,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current

    if (artworkModel == null) {
        Box(
            modifier = modifier
                .then(if (enforceSquareAspectRatio) Modifier.aspectRatio(1f) else Modifier)
                .clip(shape)
                .background(palette.background),
        ) {
            OrbitalTrackArtworkCanvas(
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val request = remember(context, artworkModel) {
        ImageRequest.Builder(context)
            .data(artworkModel)
            .precision(Precision.INEXACT)
            .build()
    }
    var imageState by remember(artworkModel) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }
    var previousSuccessPainter by remember { mutableStateOf<Painter?>(null) }

    val showFallback = isInspection || imageState is AsyncImagePainter.State.Error
    val containerColor = if (showFallback) palette.background else loadingContainerColor

    Box(
        modifier = modifier
            .then(if (enforceSquareAspectRatio) Modifier.aspectRatio(1f) else Modifier)
            .clip(shape)
            .background(containerColor),
    ) {
        if (showFallback) {
            OrbitalTrackArtworkCanvas(
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (
            retainPreviousArtwork &&
            previousSuccessPainter != null &&
            imageState !is AsyncImagePainter.State.Success
        ) {
            Image(
                painter = previousSuccessPainter!!,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onState = { state ->
                imageState = state
                if (state is AsyncImagePainter.State.Success) {
                    previousSuccessPainter = state.painter
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun OrbitalTrackArtworkCanvas(
    palette: OrbitalArtworkPalette,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val strokeWidth = (w * 0.0065f).coerceAtLeast(1f)

        // Concentric tilted elliptical orbits
        rotate(degrees = -34f, pivot = Offset(cx, cy)) {
            val ringCount = 13
            for (i in 0 until ringCount) {
                val fraction = i.toFloat() / (ringCount - 1).coerceAtLeast(1)
                val rx = w * (0.21f + fraction * 0.34f)
                val ry = h * (0.145f + fraction * 0.255f)
                val ringColor = when {
                    i == ringCount - 1 -> palette.orbitPrimary.copy(alpha = 0.85f)
                    i % 2 == 0 -> lerp(palette.orbitSecondary, palette.orbitPrimary, fraction * 0.65f)
                        .copy(alpha = 0.72f)
                    else -> palette.orbitSecondary.copy(alpha = 0.65f)
                }
                drawOval(
                    color = ringColor,
                    topLeft = Offset(cx - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = strokeWidth),
                )
            }
        }

        // Subtle horizontal corner accent bars
        val barStroke = (w * 0.0085f).coerceAtLeast(1f)
        drawLine(
            color = palette.orbitPrimary.copy(alpha = 0.75f),
            start = Offset(w * 0.08f, h * 0.125f),
            end = Offset(w * 0.255f, h * 0.125f),
            strokeWidth = barStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.orbitPrimary.copy(alpha = 0.65f),
            start = Offset(w * 0.08f, h * 0.155f),
            end = Offset(w * 0.19f, h * 0.155f),
            strokeWidth = barStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.orbitPrimary.copy(alpha = 0.75f),
            start = Offset(w * 0.75f, h * 0.868f),
            end = Offset(w * 0.92f, h * 0.868f),
            strokeWidth = barStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.orbitPrimary.copy(alpha = 0.65f),
            start = Offset(w * 0.805f, h * 0.898f),
            end = Offset(w * 0.92f, h * 0.898f),
            strokeWidth = barStroke,
            cap = StrokeCap.Round,
        )

        // Small stars and orbital moons
        drawSparkle(
            center = Offset(w * 0.79f, h * 0.285f),
            armLength = w * 0.042f,
            color = palette.accent,
            strokeWidth = (w * 0.008f).coerceAtLeast(1f),
        )
        drawSparkle(
            center = Offset(w * 0.225f, h * 0.715f),
            armLength = w * 0.028f,
            color = palette.accent,
            strokeWidth = (w * 0.007f).coerceAtLeast(0.9f),
        )
        drawCircle(
            color = palette.accent,
            radius = (w * 0.011f).coerceAtLeast(1.2f),
            center = Offset(w * 0.675f, h * 0.162f),
        )
        drawCircle(
            color = palette.accent,
            radius = (w * 0.009f).coerceAtLeast(1f),
            center = Offset(w * 0.29f, h * 0.83f),
        )

        // Central planet with crescent shadow
        val planetRadius = w * 0.165f
        val planetCenter = Offset(cx, cy)
        val planetClip = Path().apply {
            addOval(
                Rect(
                    center = planetCenter,
                    radius = planetRadius,
                ),
            )
        }
        drawCircle(
            color = palette.planet,
            radius = planetRadius,
            center = planetCenter,
        )
        clipPath(planetClip) {
            // Crescent shadow band across the lower hemisphere
            drawCircle(
                color = palette.planetShadow,
                radius = planetRadius * 1.18f,
                center = Offset(cx + planetRadius * 0.06f, cy + planetRadius * 0.72f),
            )
            // Subtle warm rim glow along bottom edge
            drawCircle(
                color = palette.planet.copy(alpha = 0.85f),
                radius = planetRadius * 1.12f,
                center = Offset(cx + planetRadius * 0.04f, cy + planetRadius * 1.65f),
            )
        }
    }
}

private fun DrawScope.drawSparkle(
    center: Offset,
    armLength: Float,
    color: Color,
    strokeWidth: Float,
) {
    drawLine(
        color = color,
        start = Offset(center.x - armLength, center.y),
        end = Offset(center.x + armLength, center.y),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(center.x, center.y - armLength),
        end = Offset(center.x, center.y + armLength),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
}

/**
 * Material 3 expressive geometric illustration used as placeholder art for playlists
 * (soft rounded triangle on top, scalloped star bottom-left, rounded square bottom-right).
 */
@Composable
fun PlaylistGeometricPlaceholder(
    modifier: Modifier = Modifier,
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val shapeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(containerColor),
    ) {
        val w = size.width
        val h = size.height

        // 1. Top soft rounded triangle
        val triPath = buildRoundedTrianglePath(
            center = Offset(w * 0.50f, h * 0.305f),
            radius = w * 0.165f,
        )
        drawPath(path = triPath, color = shapeColor)

        // 2. Bottom-left 10-point scalloped cookie/star
        val starPath = buildScallopedStarPath(
            center = Offset(w * 0.32f, h * 0.65f),
            outerRadius = w * 0.162f,
            innerRadius = w * 0.132f,
            points = 10,
        )
        drawPath(path = starPath, color = shapeColor)

        // 3. Bottom-right slightly rotated rounded square
        val squareSize = w * 0.285f
        val squareCenter = Offset(w * 0.675f, h * 0.645f)
        rotate(degrees = 6f, pivot = squareCenter) {
            drawRoundRect(
                color = shapeColor,
                topLeft = Offset(
                    squareCenter.x - squareSize / 2f,
                    squareCenter.y - squareSize / 2f,
                ),
                size = Size(squareSize, squareSize),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f),
            )
        }
    }
}

private fun buildRoundedTrianglePath(
    center: Offset,
    radius: Float,
): Path {
    val angles = listOf(-90.0, 30.0, 150.0)
    val vertices = angles.map { deg ->
        val rad = deg * PI / 180.0
        Offset(
            x = center.x + (radius * cos(rad)).toFloat(),
            y = center.y + (radius * sin(rad)).toFloat(),
        )
    }
    return Path().apply {
        val roundness = 0.32f
        for (i in vertices.indices) {
            val prev = vertices[(i + vertices.size - 1) % vertices.size]
            val curr = vertices[i]
            val next = vertices[(i + 1) % vertices.size]
            val start = Offset(
                x = curr.x + (prev.x - curr.x) * roundness,
                y = curr.y + (prev.y - curr.y) * roundness,
            )
            val end = Offset(
                x = curr.x + (next.x - curr.x) * roundness,
                y = curr.y + (next.y - curr.y) * roundness,
            )
            if (i == 0) moveTo(start.x, start.y) else lineTo(start.x, start.y)
            quadraticTo(curr.x, curr.y, end.x, end.y)
        }
        close()
    }
}

private fun buildScallopedStarPath(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    points: Int,
): Path {
    val totalSteps = points * 2
    val stepAngle = (2.0 * PI) / totalSteps
    return Path().apply {
        val pts = List(totalSteps) { index ->
            val r = if (index % 2 == 0) outerRadius else innerRadius
            val angle = index * stepAngle - PI / 2.0
            Offset(
                x = center.x + (r * cos(angle)).toFloat(),
                y = center.y + (r * sin(angle)).toFloat(),
            )
        }
        val firstMid = Offset(
            (pts.last().x + pts.first().x) / 2f,
            (pts.last().y + pts.first().y) / 2f,
        )
        moveTo(firstMid.x, firstMid.y)
        for (i in pts.indices) {
            val curr = pts[i]
            val next = pts[(i + 1) % pts.size]
            val mid = Offset((curr.x + next.x) / 2f, (curr.y + next.y) / 2f)
            quadraticTo(curr.x, curr.y, mid.x, mid.y)
        }
        close()
    }
}
