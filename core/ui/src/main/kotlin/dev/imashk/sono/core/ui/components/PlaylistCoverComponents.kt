package dev.imashk.sono.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.ui.coil.TrackCoverRequest
import dev.imashk.sono.core.ui.model.OrbitalArtworkPalette
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiPlaylistCover
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.theme.SonoSpacing
import java.io.File
import java.util.Locale

@Immutable
data class PlaylistIconPreset(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

@Immutable
data class PlaylistColorStyleSpec(
    val key: String,
    val label: String,
    val staticPalette: OrbitalArtworkPalette? = null,
)

@Immutable
data class ResolvedPlaylistColorStyle(
    val containerColor: Color,
    val contentColor: Color,
    val accentColor: Color,
)

object PlaylistCoverCatalog {

    const val DEFAULT_ICON_KEY = "music_note"
    const val DEFAULT_COLOR_KEY = "primary"

    val icons: List<PlaylistIconPreset> = listOf(
        PlaylistIconPreset("music_note", "Music", Icons.Rounded.MusicNote),
        PlaylistIconPreset("favorite", "Favorites", Icons.Rounded.Favorite),
        PlaylistIconPreset("headphones", "Headphones", Icons.Rounded.Headphones),
        PlaylistIconPreset("auto_awesome", "Curated", Icons.Rounded.AutoAwesome),
        PlaylistIconPreset("nightlight", "Night", Icons.Rounded.NightsStay),
        PlaylistIconPreset("wb_sunny", "Daytime", Icons.Rounded.WbSunny),
        PlaylistIconPreset("directions_car", "Drive", Icons.Rounded.DirectionsCar),
        PlaylistIconPreset("fitness_center", "Workout", Icons.Rounded.FitnessCenter),
        PlaylistIconPreset("local_cafe", "Chill", Icons.Rounded.LocalCafe),
        PlaylistIconPreset("bolt", "Energy", Icons.Rounded.Bolt),
        PlaylistIconPreset("local_fire_department", "Fire", Icons.Rounded.LocalFireDepartment),
        PlaylistIconPreset("album", "Vinyl", Icons.Rounded.Album),
        PlaylistIconPreset("piano", "Acoustic", Icons.Rounded.Piano),
        PlaylistIconPreset("forest", "Nature", Icons.Rounded.Forest),
        PlaylistIconPreset("flight", "Travel", Icons.Rounded.Flight),
        PlaylistIconPreset("star", "Top picks", Icons.Rounded.Star),
    )

    val colorStyles: List<PlaylistColorStyleSpec> = listOf(
        PlaylistColorStyleSpec("primary", "Primary"),
        PlaylistColorStyleSpec("secondary", "Secondary"),
        PlaylistColorStyleSpec("tertiary", "Tertiary"),
        PlaylistColorStyleSpec("error", "Coral"),
        PlaylistColorStyleSpec("midnight", "Midnight", SonoArtworkPalettes.MidnightSignal),
        PlaylistColorStyleSpec("teal", "Teal", SonoArtworkPalettes.SoftStatic),
        PlaylistColorStyleSpec("warm", "Amber", SonoArtworkPalettes.LowTide),
        PlaylistColorStyleSpec("indigo", "Indigo", SonoArtworkPalettes.PassingLights),
    )

    private val iconsByKey: Map<String, PlaylistIconPreset> = icons.associateBy { it.key }
    private val stylesByKey: Map<String, PlaylistColorStyleSpec> = colorStyles.associateBy { it.key }

    fun resolveIcon(key: String): PlaylistIconPreset =
        iconsByKey[key] ?: icons.first()

    fun resolveColorStyleSpec(key: String): PlaylistColorStyleSpec =
        stylesByKey[key] ?: colorStyles.first()

    fun resolveStaticColors(key: String): Pair<Color, Color>? {
        val palette = resolveColorStyleSpec(key).staticPalette ?: return null
        return palette.background to palette.planet
    }

    @Composable
    fun resolveColorStyle(key: String): ResolvedPlaylistColorStyle {
        val scheme = MaterialTheme.colorScheme
        return when (resolveColorStyleSpec(key).key) {
            "primary" -> ResolvedPlaylistColorStyle(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                accentColor = scheme.primary,
            )

            "secondary" -> ResolvedPlaylistColorStyle(
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                accentColor = scheme.secondary,
            )

            "tertiary" -> ResolvedPlaylistColorStyle(
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                accentColor = scheme.tertiary,
            )

            "error" -> ResolvedPlaylistColorStyle(
                containerColor = scheme.errorContainer,
                contentColor = scheme.onErrorContainer,
                accentColor = scheme.error,
            )

            "midnight" -> staticStyle(SonoArtworkPalettes.MidnightSignal)
            "teal" -> staticStyle(SonoArtworkPalettes.SoftStatic)
            "warm" -> staticStyle(SonoArtworkPalettes.LowTide)
            "indigo" -> staticStyle(SonoArtworkPalettes.PassingLights)

            else -> ResolvedPlaylistColorStyle(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                accentColor = scheme.primary,
            )
        }
    }

    private fun staticStyle(palette: OrbitalArtworkPalette): ResolvedPlaylistColorStyle =
        ResolvedPlaylistColorStyle(
            containerColor = palette.background,
            contentColor = palette.planet,
            accentColor = palette.orbitSecondary,
        )
}

@Composable
fun PlaylistIconCoverArt(
    iconKey: String,
    colorKey: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val preset = PlaylistCoverCatalog.resolveIcon(iconKey)
    val colors = PlaylistCoverCatalog.resolveColorStyle(colorKey)

    BoxWithConstraints(
        modifier = modifier.background(colors.containerColor),
        contentAlignment = Alignment.Center,
    ) {
        val referenceEdge = if (constraints.hasBoundedHeight) {
            minOf(maxWidth, maxHeight)
        } else {
            maxWidth
        }
        val iconSize = (referenceEdge * 0.44f).coerceIn(18.dp, 96.dp)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val strokeWidth = (minDim * 0.014f).coerceAtLeast(1.dp.toPx())

            drawCircle(
                color = colors.accentColor.copy(alpha = 0.14f),
                radius = minDim * 0.28f,
                center = center,
            )
            drawCircle(
                color = colors.accentColor.copy(alpha = 0.20f),
                radius = minDim * 0.35f,
                center = center,
                style = Stroke(width = strokeWidth),
            )
            drawCircle(
                color = colors.accentColor.copy(alpha = 0.14f),
                radius = minDim * 0.46f,
                center = center,
                style = Stroke(width = strokeWidth),
            )
        }

        Icon(
            imageVector = preset.icon,
            contentDescription = contentDescription,
            tint = colors.contentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Immutable
data class PlaylistArtworkTile(
    val model: Any?,
    val palette: OrbitalArtworkPalette,
)

private fun UiTrack.artworkDistinctKey(): Any? {
    val model = artworkModel ?: return null
    return when (model) {
        is TrackCoverRequest -> {
            album.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
                ?: model.folderArtUri?.takeIf { it.isNotBlank() }
                ?: folderPath.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
                ?: model
        }
        else -> model
    }
}

fun resolveTrackArtworkTiles(tracks: List<UiTrack>): List<PlaylistArtworkTile> {
    val unique = tracks
        .mapNotNull { track ->
            val model = track.artworkModel ?: return@mapNotNull null
            val key = track.artworkDistinctKey() ?: return@mapNotNull null
            key to PlaylistArtworkTile(model = model, palette = track.artworkPalette)
        }
        .distinctBy { it.first }
        .map { it.second }
        .take(4)

    return when {
        unique.size >= 4 -> unique
        unique.isNotEmpty() -> listOf(unique.first())
        else -> emptyList()
    }
}

fun resolvePlaylistArtworkTiles(playlist: UiPlaylist): List<PlaylistArtworkTile> {
    val fromEntries = resolveTrackArtworkTiles(playlist.entries.mapNotNull { it.track })
    return when {
        fromEntries.isNotEmpty() -> fromEntries
        playlist.artworkModel != null -> listOf(
            PlaylistArtworkTile(
                model = playlist.artworkModel,
                palette = SonoArtworkPalettes.MidnightSignal,
            ),
        )
        else -> emptyList()
    }
}

/**
 * Renders the canonical playlist artwork consistently across cards, detail headers, stats rows,
 * and preview tiles: custom photo or custom icon badge when set, else a 2x2 track-art mosaic
 * (when 4+ track artworks exist), single cover art, or geometric placeholder.
 */
@Composable
fun PlaylistArtworkContent(
    playlist: UiPlaylist,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    mosaicGap: Dp = 2.dp,
    tiles: List<PlaylistArtworkTile> = remember(playlist.entries, playlist.artworkModel) {
        resolvePlaylistArtworkTiles(playlist)
    },
) {
    when (val customCover = playlist.customCover) {
        is UiPlaylistCover.Image -> {
            TrackArtwork(
                palette = playlist.entries.firstNotNullOfOrNull { it.track?.artworkPalette }
                    ?: SonoArtworkPalettes.MidnightSignal,
                artworkModel = File(customCover.filePath),
                contentDescription = contentDescription,
                cornerRadius = 0.dp,
                modifier = modifier,
            )
        }

        is UiPlaylistCover.Icon -> {
            PlaylistIconCoverArt(
                iconKey = customCover.iconKey,
                colorKey = customCover.colorKey,
                contentDescription = contentDescription,
                modifier = modifier,
            )
        }

        null -> {
            PlaylistTileMosaicContent(
                tiles = tiles,
                contentDescription = contentDescription,
                modifier = modifier,
                mosaicGap = mosaicGap,
            )
        }
    }
}

@Composable
fun PlaylistTileMosaicContent(
    tiles: List<PlaylistArtworkTile>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    mosaicGap: Dp = 2.dp,
) {
    when {
        tiles.size >= 4 -> {
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(mosaicGap),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(mosaicGap),
                ) {
                    TrackArtwork(
                        palette = tiles[0].palette,
                        artworkModel = tiles[0].model,
                        contentDescription = null,
                        cornerRadius = 0.dp,
                        enforceSquareAspectRatio = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    TrackArtwork(
                        palette = tiles[1].palette,
                        artworkModel = tiles[1].model,
                        contentDescription = null,
                        cornerRadius = 0.dp,
                        enforceSquareAspectRatio = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(mosaicGap),
                ) {
                    TrackArtwork(
                        palette = tiles[2].palette,
                        artworkModel = tiles[2].model,
                        contentDescription = null,
                        cornerRadius = 0.dp,
                        enforceSquareAspectRatio = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    TrackArtwork(
                        palette = tiles[3].palette,
                        artworkModel = tiles[3].model,
                        contentDescription = null,
                        cornerRadius = 0.dp,
                        enforceSquareAspectRatio = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }

        tiles.size == 1 -> {
            TrackArtwork(
                palette = tiles[0].palette,
                artworkModel = tiles[0].model,
                contentDescription = contentDescription,
                cornerRadius = 0.dp,
                enforceSquareAspectRatio = false,
                modifier = modifier,
            )
        }

        else -> {
            PlaylistGeometricPlaceholder(modifier = modifier)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaylistCoverCustomizerSheet(
    playlist: UiPlaylist,
    onDismiss: () -> Unit,
    onPickImageClick: () -> Unit,
    onApplyIconCover: (iconKey: String, colorKey: String) -> Unit,
    onResetCover: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val existingIconCover = playlist.customCover as? UiPlaylistCover.Icon
    val initialIcon = existingIconCover?.iconKey ?: PlaylistCoverCatalog.DEFAULT_ICON_KEY
    val initialColor = existingIconCover?.colorKey ?: PlaylistCoverCatalog.DEFAULT_COLOR_KEY
    val initialIconIndex = remember(initialIcon) {
        PlaylistCoverCatalog.icons.indexOfFirst { it.key == initialIcon }.coerceAtLeast(0)
    }
    val initialColorIndex = remember(initialColor) {
        PlaylistCoverCatalog.colorStyles.indexOfFirst { it.key == initialColor }.coerceAtLeast(0)
    }

    var selectedIconKey by remember(playlist.id, initialIcon) { mutableStateOf(initialIcon) }
    var selectedColorKey by remember(playlist.id, initialColor) { mutableStateOf(initialColor) }
    var previewAsIconDraft by remember(playlist.id, playlist.customCover) {
        mutableStateOf(playlist.customCover is UiPlaylistCover.Icon)
    }

    val colorListState = rememberLazyListState(initialFirstVisibleItemIndex = initialColorIndex)
    val iconListState = rememberLazyListState(initialFirstVisibleItemIndex = initialIconIndex)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = SonoSpacing.xl),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SonoSpacing.xl),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Playlist cover",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                if (playlist.customCover != null) {
                    TextButton(
                        onClick = {
                            onResetCover()
                            onDismiss()
                        },
                    ) {
                        Text("Reset")
                    }
                }
            }

            Spacer(modifier = Modifier.height(SonoSpacing.md))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SonoSpacing.xl),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.lg),
                ) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    ) {
                        if (previewAsIconDraft) {
                            PlaylistIconCoverArt(
                                iconKey = selectedIconKey,
                                colorKey = selectedColorKey,
                                contentDescription = "Selected icon preview",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            PlaylistArtworkContent(
                                playlist = playlist,
                                contentDescription = "${playlist.name} cover preview",
                                mosaicGap = 1.5.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                    ) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Pick a photo or customize an icon",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onPickImageClick()
                            },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(SonoSpacing.sm))
                            Text(
                                text = "Choose image",
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                Text(
                    text = "Icon & color",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = SonoSpacing.xl)
                        .semantics { heading() },
                )
                Spacer(modifier = Modifier.height(SonoSpacing.sm))

                LazyRow(
                    state = colorListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = SonoSpacing.xl),
                ) {
                    items(
                        items = PlaylistCoverCatalog.colorStyles,
                        key = { it.key },
                    ) { styleSpec ->
                        val resolved = PlaylistCoverCatalog.resolveColorStyle(styleSpec.key)
                        val isSelected = previewAsIconDraft && selectedColorKey == styleSpec.key
                        val ringColor = MaterialTheme.colorScheme.primary

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClickLabel = "Select ${styleSpec.label} color") {
                                    selectedColorKey = styleSpec.key
                                    previewAsIconDraft = true
                                }
                                .semantics {
                                    selected = isSelected
                                    contentDescription = "${styleSpec.label} color"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(resolved.containerColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(2.5.dp, ringColor, CircleShape)
                                        } else {
                                            Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant,
                                                CircleShape,
                                            )
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = resolved.contentColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(SonoSpacing.sm))

                LazyRow(
                    state = iconListState,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = SonoSpacing.xl),
                ) {
                    items(
                        items = PlaylistCoverCatalog.icons,
                        key = { it.key },
                    ) { preset ->
                        val isSelected = previewAsIconDraft && selectedIconKey == preset.key
                        Surface(
                            onClick = {
                                selectedIconKey = preset.key
                                previewAsIconDraft = true
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = if (isSelected) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .semantics { selected = isSelected },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = preset.icon,
                                    contentDescription = preset.label,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SonoSpacing.lg))

            Button(
                onClick = {
                    val unchangedIcon = existingIconCover != null &&
                        existingIconCover.iconKey == selectedIconKey &&
                        existingIconCover.colorKey == selectedColorKey
                    if (previewAsIconDraft && !unchangedIcon) {
                        onApplyIconCover(selectedIconKey, selectedColorKey)
                    }
                    onDismiss()
                },
                enabled = previewAsIconDraft,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SonoSpacing.xl)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Save",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
    }
}
