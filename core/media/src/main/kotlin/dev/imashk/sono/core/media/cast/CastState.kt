package dev.imashk.sono.core.media.cast

enum class CastDeviceType {
    SPEAKER,
    TV,
    GROUP,
    UNKNOWN,
}

data class CastDeviceRoute(
    val id: String,
    val name: String,
    val description: String? = null,
    val isSelected: Boolean = false,
    val isConnecting: Boolean = false,
    val deviceType: CastDeviceType = CastDeviceType.UNKNOWN,
)

data class CastState(
    val isSupported: Boolean = false,
    val isDiscovering: Boolean = false,
    val availableDevices: List<CastDeviceRoute> = emptyList(),
    val connectedDeviceName: String? = null,
    val isConnecting: Boolean = false,
    val isCasting: Boolean = false,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val isStreamVolumeOnly: Boolean = false,
    val errorMessage: String? = null,
)
