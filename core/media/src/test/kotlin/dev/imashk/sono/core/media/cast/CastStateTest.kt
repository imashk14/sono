package dev.imashk.sono.core.media.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastStateTest {

    @Test
    fun defaultStateIsUnsupportedAndIdle() {
        val state = CastState()
        assertFalse(state.isSupported)
        assertFalse(state.isDiscovering)
        assertTrue(state.availableDevices.isEmpty())
        assertNull(state.connectedDeviceName)
        assertFalse(state.isConnecting)
        assertFalse(state.isCasting)
        assertEquals(1f, state.volume, 0.0001f)
        assertFalse(state.isMuted)
        assertFalse(state.isStreamVolumeOnly)
        assertNull(state.errorMessage)
    }

    @Test
    fun connectingToConnectedToDisconnectedTransitions() {
        val route = CastDeviceRoute(
            id = "route-1",
            name = "Living Room Speaker",
            description = "Google Cast",
            isSelected = false,
            isConnecting = true,
            deviceType = CastDeviceType.SPEAKER,
        )

        val connecting = CastState(
            isSupported = true,
            isDiscovering = true,
            availableDevices = listOf(route),
            connectedDeviceName = route.name,
            isConnecting = true,
            isCasting = false,
        )
        assertTrue(connecting.isConnecting)
        assertFalse(connecting.isCasting)
        assertEquals("Living Room Speaker", connecting.connectedDeviceName)

        val connected = connecting.copy(
            availableDevices = listOf(route.copy(isSelected = true, isConnecting = false)),
            isConnecting = false,
            isCasting = true,
            volume = 0.65f,
            isMuted = false,
            errorMessage = null,
        )
        assertFalse(connected.isConnecting)
        assertTrue(connected.isCasting)
        assertEquals(0.65f, connected.volume, 0.0001f)
        assertTrue(connected.availableDevices.single().isSelected)

        val disconnected = connected.copy(
            availableDevices = listOf(route.copy(isSelected = false, isConnecting = false)),
            connectedDeviceName = null,
            isConnecting = false,
            isCasting = false,
        )
        assertFalse(disconnected.isCasting)
        assertFalse(disconnected.isConnecting)
        assertNull(disconnected.connectedDeviceName)
        assertFalse(disconnected.availableDevices.single().isSelected)
    }

    @Test
    fun errorStatePreservesDevicesAndCanBeCleared() {
        val errorState = CastState(
            isSupported = true,
            isDiscovering = true,
            errorMessage = "Connect to a Wi-Fi network to cast",
        )
        assertEquals("Connect to a Wi-Fi network to cast", errorState.errorMessage)

        val cleared = errorState.copy(errorMessage = null)
        assertNull(cleared.errorMessage)
        assertTrue(cleared.isSupported)
        assertTrue(cleared.isDiscovering)
    }

    @Test
    fun streamVolumeOnlyFlagTogglesCleanly() {
        val fixedRouteState = CastState(
            isSupported = true,
            isCasting = true,
            connectedDeviceName = "Bedroom TV",
            volume = 0.5f,
            isStreamVolumeOnly = true,
        )
        assertTrue(fixedRouteState.isStreamVolumeOnly)

        val reset = fixedRouteState.copy(isCasting = false, isStreamVolumeOnly = false)
        assertFalse(reset.isStreamVolumeOnly)
    }
}
