package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.data.preferences.ArtistInfoPreferences
import dev.imashk.sono.core.data.preferences.BackupPreferences
import dev.imashk.sono.core.data.preferences.ListeningPreferences
import dev.imashk.sono.core.data.preferences.LyricsPreferences
import dev.imashk.sono.core.ui.R
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme

private data class OnboardingToggleItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val checked: Boolean,
    val enabled: Boolean = true,
    val onCheckedChange: (Boolean) -> Unit,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    onPickFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
    lyricsPreferences: LyricsPreferences = LyricsPreferences(),
    artistInfoPreferences: ArtistInfoPreferences = ArtistInfoPreferences(),
    listeningPreferences: ListeningPreferences = ListeningPreferences(),
    backupPreferences: BackupPreferences = BackupPreferences(),
    onAutoFetchLyricsChange: (Boolean) -> Unit = {},
    onAutoFetchArtistInfoChange: (Boolean) -> Unit = {},
    onTrackListeningStatsChange: (Boolean) -> Unit = {},
    onAutoMixesEnabledChange: (Boolean) -> Unit = {},
    onAutoBackupChange: (Boolean) -> Unit = {},
) {
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )

    val toggleItems = listOf(
        OnboardingToggleItem(
            icon = Icons.Rounded.Lyrics,
            title = "Auto-fetch lyrics (opt-in)",
            subtitle = "Optional: look up synced lyrics on LRCLIB and save as .lrc sidecars",
            checked = lyricsPreferences.autoFetchLyrics,
            onCheckedChange = onAutoFetchLyricsChange,
        ),
        OnboardingToggleItem(
            icon = Icons.Rounded.Person,
            title = "Auto-fetch artist info (opt-in)",
            subtitle = "Optional: look up artist photos and bios via MusicBrainz, Wikipedia, and Deezer",
            checked = artistInfoPreferences.autoFetchArtistInfo,
            onCheckedChange = onAutoFetchArtistInfoChange,
        ),
        OnboardingToggleItem(
            icon = Icons.Rounded.BarChart,
            title = "Track listening stats",
            subtitle = "Record play time, streaks, and top artists privately on-device",
            checked = listeningPreferences.trackListeningStats,
            onCheckedChange = onTrackListeningStatsChange,
        ),
        OnboardingToggleItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Create automatic mixes",
            subtitle = if (listeningPreferences.trackListeningStats) {
                "Build time-of-day playlists from your listening routine"
            } else {
                "Requires listening stats"
            },
            checked = listeningPreferences.trackListeningStats && listeningPreferences.autoMixesEnabled,
            enabled = listeningPreferences.trackListeningStats,
            onCheckedChange = onAutoMixesEnabledChange,
        ),
        OnboardingToggleItem(
            icon = Icons.Rounded.Restore,
            title = "Auto-backup stats & mixes",
            subtitle = "Automatically back up and restore listening history in your music folder",
            checked = backupPreferences.autoBackupEnabled,
            onCheckedChange = onAutoBackupChange,
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        if (isMediumOrWider) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 920.dp)
                        .fillMaxWidth()
                        .padding(horizontal = SonoSpacing.xxl, vertical = SonoSpacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xxl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        OnboardingHeroSection(centered = false)
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                        OnboardingActionSection(
                            onPickFolderClick = onPickFolderClick,
                            centeredFootnote = false,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        OnboardingFeatureToggles(items = toggleItems)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = SonoSpacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    OnboardingHeroSection(centered = true)
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    OnboardingFeatureToggles(items = toggleItems)
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(horizontal = SonoSpacing.xl, vertical = SonoSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OnboardingActionSection(
                        onPickFolderClick = onPickFolderClick,
                        centeredFootnote = true,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun OnboardingHeroSection(
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    val heroShape = MaterialShapes.Sunny.toShape()
    val infiniteTransition = rememberInfiniteTransition(label = "onboardingHeroSpin")
    val sunnyRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 32_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "onboardingSunnyRotation",
    )

    val alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)),
            )
            Box(
                modifier = Modifier
                    .size(114.dp)
                    .graphicsLayer { rotationZ = sunnyRotation }
                    .clip(heroShape),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.sono_logo_background),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Image(
                painter = painterResource(id = R.drawable.sono_logo),
                contentDescription = "Sono logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(114.dp),
            )
        }

        Spacer(modifier = Modifier.height(SonoSpacing.lg))

        Text(
            text = "Welcome to Sono",
            style = MaterialTheme.typography.headlineLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = textAlign,
            modifier = Modifier.semantics { heading() },
        )

        Spacer(modifier = Modifier.height(SonoSpacing.sm))

        Text(
            text = "Your local music player (.flac, .mp3, .m4a, .aac, .ogg, .opus, .wav, .aiff, .wv) with synced playlists, lyrics, and personal listening mixes.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
        )

        Spacer(modifier = Modifier.height(SonoSpacing.md))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(
                space = SonoSpacing.sm,
                alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            ),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
        ) {
            listOf("Lossless & Hi-Res", "Live .m3u sync", "100% local").forEach { label ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        modifier = Modifier.padding(horizontal = SonoSpacing.md, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OnboardingFeatureToggles(
    items: List<OnboardingToggleItem>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Set up features",
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "You can adjust these anytime in Settings",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(SonoSpacing.md))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEachIndexed { index, item ->
                OnboardingFeatureToggleRow(
                    item = item,
                    index = index,
                    count = items.size,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OnboardingFeatureToggleRow(
    item: OnboardingToggleItem,
    index: Int,
    count: Int,
) {
    val shape = segmentedListItemShape(index = index, count = count)
    val contentAlpha = if (item.enabled) 1f else 0.5f

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                value = item.checked,
                enabled = item.enabled,
                role = Role.Switch,
                onValueChange = item.onCheckedChange,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = contentAlpha)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = contentAlpha),
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }

            Switch(
                checked = item.checked,
                onCheckedChange = null,
                enabled = item.enabled,
                thumbContent = if (item.checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OnboardingActionSection(
    onPickFolderClick: () -> Unit,
    centeredFootnote: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (centeredFootnote) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Button(
            onClick = onPickFolderClick,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = SonoSpacing.xl, vertical = SonoSpacing.md + 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(SonoSpacing.sm))
            Text(
                text = "Choose Music Folder",
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        }

        Spacer(modifier = Modifier.height(SonoSpacing.sm))

        Text(
            text = "Existing .m3u playlists and Sono backups inside your folder will sync automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (centeredFootnote) TextAlign.Center else TextAlign.Start,
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingScreenPreview() {
    SonoTheme(dynamicColor = false) {
        OnboardingScreen(onPickFolderClick = {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingScreenDarkPreview() {
    SonoTheme(darkTheme = true, dynamicColor = false) {
        OnboardingScreen(
            onPickFolderClick = {},
            listeningPreferences = ListeningPreferences(
                trackListeningStats = false,
                autoMixesEnabled = true,
            ),
        )
    }
}
