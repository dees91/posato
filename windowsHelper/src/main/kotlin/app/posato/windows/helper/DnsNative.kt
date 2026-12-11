package app.posato.windows.helper

import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress

internal interface Iphlpapi : StdCallLibrary {
    fun getAdaptersAddresses(
        family: Int,
        flags: Int,
        reserved: Pointer?,
        addresses: Pointer?,
        size: IntByReference,
    ): Int

    companion object {
        val INSTANCE: Iphlpapi by lazy { loadLibrary("iphlpapi") }
    }
}

internal interface Dnsapi : StdCallLibrary {
    fun dnsFlushResolverCache(): Boolean

    companion object {
        val INSTANCE: Dnsapi by lazy { loadLibrary("dnsapi") }
    }
}

/**
 * The adapters and their DNS servers from `GetAdaptersAddresses`, which `jna-platform` does not bind. The structure is
 * read by its documented 64-bit offsets (`IP_ADAPTER_ADDRESSES_LH`); Posato ships for x64 and arm64 only.
 */
internal object DnsNative {
    fun flushCache() {
        runCatching { Dnsapi.INSTANCE.dnsFlushResolverCache() }
    }

    fun adapters(): List<DnsAdapter>? {
        var size = INITIAL_BUFFER
        repeat(ATTEMPTS) {
            val buffer = Memory(size.toLong())
            val needed = IntByReference(size)
            when (Iphlpapi.INSTANCE.getAdaptersAddresses(AF_UNSPEC, SKIP_ADDRESSES, null, buffer, needed)) {
                NO_ERROR -> return read(buffer)
                ERROR_BUFFER_OVERFLOW -> size = needed.value
                else -> return null
            }
        }
        return null
    }

    private fun read(first: Pointer): List<DnsAdapter> {
        val adapters = mutableListOf<DnsAdapter>()
        var adapter: Pointer? = first
        while (adapter != null) {
            val index = adapter.getInt(IF_INDEX)
            val metrics = listOf(adapter.getInt(IPV4_METRIC), adapter.getInt(IPV6_METRIC)).filter { it > 0 }
            adapters += DnsAdapter(
                index = index,
                up = adapter.getInt(OPER_STATUS) == IF_OPER_STATUS_UP,
                loopback = adapter.getInt(IF_TYPE) == IF_TYPE_SOFTWARE_LOOPBACK,
                metric = metrics.minOrNull() ?: Int.MAX_VALUE,
                servers = servers(adapter.getPointer(FIRST_DNS_SERVER)),
            )
            adapter = adapter.getPointer(NEXT)
        }
        return adapters
    }

    private fun servers(first: Pointer?): List<InetSocketAddress> {
        val servers = mutableListOf<InetSocketAddress>()
        var entry = first
        while (entry != null) {
            entry.getPointer(SOCKET_ADDRESS)?.let(::socketAddress)?.let { servers += it }
            entry = entry.getPointer(NEXT)
        }
        return servers
    }

    private fun socketAddress(sockaddr: Pointer): InetSocketAddress? {
        val port = ((sockaddr.getByte(PORT).toInt() and BYTE) shl BITS) or (sockaddr.getByte(PORT + 1).toInt() and BYTE)
        val address = when (sockaddr.getShort(0).toInt()) {
            AF_INET -> InetAddress.getByAddress(sockaddr.getByteArray(IPV4_ADDRESS, IPV4_BYTES))
            AF_INET6 -> Inet6Address.getByAddress(null, sockaddr.getByteArray(IPV6_ADDRESS, IPV6_BYTES), sockaddr.getInt(IPV6_SCOPE))
            else -> return null
        }
        return InetSocketAddress(address, if (port == 0) DNS_PORT else port)
    }

    private const val AF_UNSPEC = 0
    private const val AF_INET = 2
    private const val AF_INET6 = 23
    private const val SKIP_ADDRESSES = 0x1 or 0x2 or 0x4
    private const val NO_ERROR = 0
    private const val ERROR_BUFFER_OVERFLOW = 111
    private const val INITIAL_BUFFER = 16_384
    private const val ATTEMPTS = 3
    private const val IF_INDEX = 4L
    private const val NEXT = 8L
    private const val FIRST_DNS_SERVER = 48L
    private const val IF_TYPE = 100L
    private const val OPER_STATUS = 104L
    private const val IPV4_METRIC = 216L
    private const val IPV6_METRIC = 220L
    private const val SOCKET_ADDRESS = 16L
    private const val IF_OPER_STATUS_UP = 1
    private const val IF_TYPE_SOFTWARE_LOOPBACK = 24
    private const val PORT = 2L
    private const val IPV4_ADDRESS = 4L
    private const val IPV4_BYTES = 4
    private const val IPV6_ADDRESS = 8L
    private const val IPV6_BYTES = 16
    private const val IPV6_SCOPE = 24L
    private const val DNS_PORT = 53
    private const val BYTE = 0xFF
    private const val BITS = 8
}
