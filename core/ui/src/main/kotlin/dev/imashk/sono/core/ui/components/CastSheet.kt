package dev.imashk.sono.core.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.media.cast.CastDeviceRoute
import dev.imashk.sono.core.media.cast.CastDeviceType
import dev.imashk.sono.core.media.cast.CastState
import dev.imashk.sono.core.ui.R
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme
import kotlin.math.roundToInt

private const val PERMISSION_ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

private fun hasLocalNetworkPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 37) return true
    return ContextCompat.checkSelfPermission(
        context,
        PERMISSION_ACCESS_LOCAL_NETWORK,
    ) == PackageManager.PERMISSION_GRANTED
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CastSheet(
    castState: CastState,
    onDismiss: () -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onClearError: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    var hasPermission by remember { mutableStateOf(hasLocalNetworkPermission(context)) }
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted || hasLocalNetworkPermission(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = hasLocalNetworkPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !hasRequestedPermission) {
            hasRequestedPermission = true
            permissionLauncher.launch(PERMISSION_ACCESS_LOCAL_NETWORK)
        }
    }

    DisposableEffect(hasPermission) {
        if (hasPermission) {
            onStartDiscovery()
        }
        onDispose {
            if (hasPermission) {
                onStopDiscovery()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        CastSheetContent(
            castState = castState,
            hasLocalNetworkPermission = hasPermission,
            showOpenSettingsAction = hasRequestedPermission,
            onRequestLocalNetworkPermission = {
                hasRequestedPermission = true
                permissionLauncher.launch(PERMISSION_ACCESS_LOCAL_NETWORK)
            },
            onOpenAppSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            },
            onRetryDiscovery = {
                onClearError()
                onStartDiscovery()
            },
            onConnectDevice = onConnectDevice,
            onDisconnect = onDisconnect,
            onSetVolume = onSetVolume,
            onClearError = onClearError,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CastSheetContent(
    castState: CastState,
    onRetryDiscovery: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
    hasLocalNetworkPermission: Boolean = true,
    showOpenSettingsAction: Boolean = false,
    onRequestLocalNetworkPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.xl)
            .padding(bottom = SonoSpacing.xl),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.cast_sheet_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.cast_sheet_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = castState.isSupported && castState.isDiscovering,
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = SonoSpacing.md)
                        .size(28.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(SonoSpacing.lg))

        // Error Banner
        val errorMessage = castState.errorMessage
        if (!errorMessage.isNullOrBlank()) {
            CastErrorCard(
                message = errorMessage,
                onDismiss = onClearError,
                onRetry = onRetryDiscovery,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.md))
        }

        // Unsupported Play Services-less State
        if (!castState.isSupported) {
            CastUnsupportedCard()
            return@Column
        }

        // Android 17+ Local Network Permission State
        if (!hasLocalNetworkPermission) {
            CastPermissionCard(
                showOpenSettingsAction = showOpenSettingsAction,
                onAllowClick = onRequestLocalNetworkPermission,
                onOpenSettingsClick = onOpenAppSettings,
            )
            return@Column
        }

        // Connected / Connecting Card
        if (castState.isCasting || castState.isConnecting) {
            ActiveCastDeviceCard(
                deviceName = castState.connectedDeviceName ?: stringResource(R.string.sono_cd_cast),
                isConnecting = castState.isConnecting && !castState.isCasting,
                volume = castState.volume,
                isMuted = castState.isMuted,
                isStreamVolumeOnly = castState.isStreamVolumeOnly,
                onSetVolume = onSetVolume,
                onDisconnect = onDisconnect,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.lg))
        }

        // Available Devices Section
        if (castState.availableDevices.isNotEmpty()) {
            Text(
                text = stringResource(R.string.cast_available_devices),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = SonoSpacing.xs, vertical = SonoSpacing.xs),
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))

            val transparentColors = ListItemDefaults.colors(containerColor = Color.Transparent)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(
                    items = castState.availableDevices,
                    key = { _, route -> route.id },
                ) { index, route ->
                    val shape = segmentedListItemShape(
                        index = index,
                        count = castState.availableDevices.size,
                    )
                    val isActive = route.isSelected || route.isConnecting
                    val containerColor = if (isActive) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val contentColor = if (isActive) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }

                    Surface(
                        shape = shape,
                        color = containerColor,
                        contentColor = contentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .clickable(enabled = !route.isSelected && !route.isConnecting) {
                                onConnectDevice(route.id)
                            },
                    ) {
                        ListItem(
                            supportingContent = route.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                {
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = contentColor.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = castDeviceIcon(route.deviceType),
                                    contentDescription = null,
                                    tint = if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            },
                            trailingContent = {
                                when {
                                    route.isConnecting -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }

                                    route.isSelected -> {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            },
                            colors = transparentColors,
                        ) {
                            Text(
                                text = route.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else if (!castState.isCasting && !castState.isConnecting) {
            CastEmptyState(
                isDiscovering = castState.isDiscovering,
                onRetry = onRetryDiscovery,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActiveCastDeviceCard(
    deviceName: String,
    isConnecting: Boolean,
    volume: Float,
    isMuted: Boolean,
    isStreamVolumeOnly: Boolean,
    onSetVolume: (Float) -> Unit,
    onDisconnect: () -> Unit,
) {
    val sliderState = rememberSliderState(
        value = volume.coerceIn(0f, 1f),
        trackRange = 0f..1f,
    )
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(volume, isDragging) {
        if (!isDragging && !sliderState.isDragging) {
            sliderState.value = volume.coerceIn(0f, 1f)
        }
    }
    val displayVolume = sliderState.value

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            if (isConnecting) R.string.cast_status_connecting else R.string.cast_status_casting,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(SonoSpacing.md))

            // Volume slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
            ) {
                Icon(
                    imageVector = if (isMuted || displayVolume <= 0.001f) {
                        Icons.AutoMirrored.Rounded.VolumeMute
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = stringResource(R.string.cast_volume_label),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Slider(
                    state = sliderState,
                    onValueChange = { next ->
                        isDragging = true
                        val clamped = next.coerceIn(0f, 1f)
                        sliderState.value = clamped
                        onSetVolume(clamped)
                    },
                    onValueChangeFinished = {
                        onSetVolume(sliderState.value)
                        isDragging = false
                    },
                    enabled = !isConnecting,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        activeTrackColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        inactiveTrackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.24f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(displayVolume * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier.width(38.dp),
                    textAlign = TextAlign.End,
                )
            }

            if (isStreamVolumeOnly && !isConnecting) {
                Text(
                    text = stringResource(R.string.cast_stream_volume_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.padding(top = 2.dp, start = 28.dp),
                )
            }

            Spacer(modifier = Modifier.height(SonoSpacing.sm))

            Button(
                onClick = onDisconnect,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    contentColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.cast_action_disconnect),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CastErrorCard(
    message: String,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.cast_error_title),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.cast_action_dismiss),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                TextButton(
                    onClick = onRetry,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.cast_action_retry),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CastPermissionCard(
    showOpenSettingsAction: Boolean,
    onAllowClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Rounded.Cast,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.cast_permission_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.cast_permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            Button(
                onClick = onAllowClick,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.cast_permission_action),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
            if (showOpenSettingsAction) {
                TextButton(
                    onClick = onOpenSettingsClick,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(
                        text = stringResource(R.string.cast_permission_open_settings),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }
        }
    }
}

@Composable
private fun CastUnsupportedCard() {
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.cast_not_supported_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.cast_not_supported_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CastEmptyState(
    isDiscovering: Boolean,
    onRetry: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SonoSpacing.xl, horizontal = SonoSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            if (isDiscovering) {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = stringResource(R.string.cast_searching),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Cast,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = stringResource(R.string.cast_no_devices),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                FilledTonalButton(
                    onClick = onRetry,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.cast_action_retry))
                }
            }
        }
    }
}

private fun castDeviceIcon(deviceType: CastDeviceType): ImageVector = when (deviceType) {
    CastDeviceType.SPEAKER -> Icons.Rounded.Speaker
    CastDeviceType.TV -> Icons.Rounded.Tv
    CastDeviceType.GROUP -> Icons.Rounded.SpeakerGroup
    CastDeviceType.UNKNOWN -> Icons.Rounded.Cast
}

@Preview(showBackground = true)
@Composable
private fun CastSheetActivePreview() {
    SonoTheme(darkTheme = true, amoledBlack = true) {
        Surface {
            CastSheetContent(
                castState = CastState(
                    isSupported = true,
                    isDiscovering = true,
                    isCasting = true,
                    connectedDeviceName = "Living Room Speaker",
                    volume = 0.65f,
                    availableDevices = listOf(
                        CastDeviceRoute(
                            id = "1",
                            name = "Living Room Speaker",
                            description = "Google Cast Audio",
                            isSelected = true,
                            deviceType = CastDeviceType.SPEAKER,
                        ),
                        CastDeviceRoute(
                            id = "2",
                            name = "Bedroom TV",
                            description = "Chromecast with Google TV",
                            deviceType = CastDeviceType.TV,
                        ),
                        CastDeviceRoute(
                            id = "3",
                            name = "Home Group",
                            description = "2 speakers",
                            deviceType = CastDeviceType.GROUP,
                        ),
                    ),
                ),
                onRetryDiscovery = {},
                onConnectDevice = {},
                onDisconnect = {},
                onSetVolume = {},
                onClearError = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CastSheetUnsupportedPreview() {
    SonoTheme(darkTheme = true) {
        Surface {
            CastSheetContent(
                castState = CastState(isSupported = false),
                onRetryDiscovery = {},
                onConnectDevice = {},
                onDisconnect = {},
                onSetVolume = {},
                onClearError = {},
            )
        }
    }
}
