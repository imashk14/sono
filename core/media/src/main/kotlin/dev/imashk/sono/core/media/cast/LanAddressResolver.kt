package dev.imashk.sono.core.media.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

fun interface LanHostProvider {
    fun resolveLanIpv4(): String?
}

@Singleton
class LanAddressResolver @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LanHostProvider {

    override fun resolveLanIpv4(): String? {
        resolveFromConnectivityManager()?.let { return it }
        return resolveFromNetworkInterfaces()
    }

    private fun resolveFromConnectivityManager(): String? {
        val cm = try {
            context.getSystemService(ConnectivityManager::class.java)
        } catch (_: RuntimeException) {
            null
        } ?: return null

        val activeNetwork = try {
            cm.activeNetwork
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        } ?: return null

        val capabilities = try {
            cm.getNetworkCapabilities(activeNetwork)
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        } ?: return null

        val isPreferredTransport =
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)

        if (!isPreferredTransport) {
            return null
        }

        val linkProperties = try {
            cm.getLinkProperties(activeNetwork)
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        } ?: return null

        val interfaceName = linkProperties.interfaceName
        val candidates = linkProperties.linkAddresses.mapNotNull { linkAddress ->
            val addr = linkAddress.address as? Inet4Address ?: return@mapNotNull null
            val hostAddress = addr.hostAddress ?: return@mapNotNull null
            LanIpv4Candidate(
                address = hostAddress,
                interfaceName = interfaceName,
                isSiteLocal = addr.isSiteLocalAddress,
                isUsable = isUsableLanIpv4(addr),
                isPreferredTransport = true,
            )
        }

        return selectBestLanIpv4(candidates)
    }

    private fun resolveFromNetworkInterfaces(): String? {
        val candidates = mutableListOf<LanIpv4Candidate>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val ifaceName = iface.name.orEmpty().lowercase(Locale.ROOT)
                if (isExcludedInterfaceName(ifaceName)) continue

                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement() as? Inet4Address ?: continue
                    val hostAddress = addr.hostAddress ?: continue
                    candidates += LanIpv4Candidate(
                        address = hostAddress,
                        interfaceName = ifaceName,
                        isSiteLocal = addr.isSiteLocalAddress,
                        isUsable = isUsableLanIpv4(addr),
                        isPreferredTransport = isPreferredInterfaceName(ifaceName),
                    )
                }
            }
        } catch (_: Exception) {
            return null
        }
        return selectBestLanIpv4(candidates)
    }

    internal data class LanIpv4Candidate(
        val address: String,
        val interfaceName: String?,
        val isSiteLocal: Boolean,
        val isUsable: Boolean,
        val isPreferredTransport: Boolean,
    )

    internal companion object {
        private val excludedPrefixes = listOf(
            "lo",
            "tun",
            "tap",
            "ppp",
            "rmnet",
            "ccmni",
            "pdp",
            "veth",
            "docker",
            "dummy",
            "ipsec",
            "wg",
        )

        private val preferredPrefixes = listOf(
            "wlan",
            "eth",
            "en",
            "ap",
            "swlan",
            "wifi",
        )

        fun isUsableLanIpv4(addr: Inet4Address): Boolean {
            return !addr.isLoopbackAddress &&
                !addr.isAnyLocalAddress &&
                !addr.isLinkLocalAddress &&
                !addr.isMulticastAddress
        }

        fun isExcludedInterfaceName(rawName: String): Boolean {
            val name = rawName.lowercase(Locale.ROOT)
            return excludedPrefixes.any { name.startsWith(it) }
        }

        fun isPreferredInterfaceName(rawName: String): Boolean {
            val name = rawName.lowercase(Locale.ROOT)
            return preferredPrefixes.any { name.startsWith(it) }
        }

        fun selectBestLanIpv4(candidates: List<LanIpv4Candidate>): String? {
            return candidates
                .asSequence()
                .filter { it.isUsable }
                .filter { candidate ->
                    val name = candidate.interfaceName ?: return@filter true
                    !isExcludedInterfaceName(name)
                }
                .sortedWith(
                    compareByDescending<LanIpv4Candidate> { it.isPreferredTransport }
                        .thenByDescending { it.isSiteLocal }
                        .thenBy { it.interfaceName.orEmpty() },
                )
                .firstOrNull()
                ?.address
        }
    }
}
