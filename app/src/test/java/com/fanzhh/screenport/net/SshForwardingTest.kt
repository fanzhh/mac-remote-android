package com.fanzhh.screenport.net

import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.protocol.RfbPixelFormat
import com.fanzhh.screenport.data.QualityMode
import com.fanzhh.screenport.ui.initialPixelFormatFor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Base64

class SshForwardingTest {
    @Test
    fun macScreenSharingPortIsTheRemoteDestination() {
        val phoneLoopback = InetAddress.getLoopbackAddress()
        val parameters = screenSharingForwardParameters(phoneLoopback, 49152, 5901)

        assertEquals(phoneLoopback.hostAddress, parameters.localHost)
        assertEquals(49152, parameters.localPort)
        assertEquals("127.0.0.1", parameters.remoteHost)
        assertEquals(5901, parameters.remotePort)
    }

    @Test
    fun clipboardFramingEncodesAndDecodesBidirectionalUtf8Lines() {
        val original = "你好世界\n'quoted' \"text\" 🚀"
        val line = encodeClipboardLine(original)
        assertTrue(line.startsWith("SET "))
        assertTrue(line.endsWith("\n"))
        val payload = line.removePrefix("SET ").dropLast(1)
        assertFalse(payload.contains('\n'))
        assertFalse(payload.contains('\r'))
        val decoded = String(Base64.getDecoder().decode(payload), Charsets.UTF_8)
        assertEquals(original, decoded)

        assertEquals(original, decodeClipboardReply("CLIP $payload"))
        assertEquals("", decodeClipboardReply("CLIP "))
        assertEquals(null, decodeClipboardReply("ERR"))
    }

    @Test
    fun autoQualityStartsAt32BitOnLanAnd16BitOnRemoteTailscale() {
        assertTrue(isLanHost("192.168.8.103"))
        assertTrue(isLanHost("127.0.0.1"))
        assertFalse(isLanHost("100.110.100.101"))
        assertEquals(RfbPixelFormat.TRUE_COLOR_32, initialPixelFormatFor(QualityMode.AUTO, lanHost = true))
        assertEquals(RfbPixelFormat.RGB565_16, initialPixelFormatFor(QualityMode.AUTO, lanHost = false))
        assertEquals(RfbPixelFormat.RGB565_16, initialPixelFormatFor(QualityMode.BALANCED, lanHost = true))
    }

    @Test
    fun multiAddressSelectionFallsBackWhenPrimaryIsUnreachable() = runBlocking {
        val profile = HostProfile(
            name = "Mac mini",
            host = "192.168.8.103",
            fallbackHost = "100.110.100.101",
            port = 5900,
            sshEnabled = true,
            sshPort = 22,
        )
        val fallbackOnly: suspend (String, Int) -> Boolean = { host, _ -> host == "100.110.100.101" }
        assertTrue(probeHostReachable(profile, fallbackOnly))
        val selectedFallback = selectReachableProfile(profile, fallbackOnly)
        assertEquals("100.110.100.101", selectedFallback.host)
        assertEquals("100.110.100.101", selectedFallback.effectiveSshHost)

        val bothUp: suspend (String, Int) -> Boolean = { _, _ -> true }
        assertEquals("192.168.8.103", selectReachableProfile(profile, bothUp).host)

        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { listener ->
            assertTrue(probeEndpointReachable("127.0.0.1", listener.localPort))
        }
    }

    @Test
    fun targetingHostUpdatesBlankSshHostAlongWithPrimaryHost() {
        val base = HostProfile(host = "192.168.8.103", fallbackHost = "100.110.100.101", sshEnabled = true)
        val switched = base.targetingHost(base.fallbackHost)
        assertEquals("100.110.100.101", switched.host)
        assertEquals("100.110.100.101", switched.effectiveSshHost)
    }

    @Test
    fun directTransportOpensFreshSocketForVirtualFormatRenegotiation() {
        ServerSocket(0, 4, InetAddress.getLoopbackAddress()).use { listener ->
            val transport = DirectTransport("127.0.0.1", listener.localPort)
            transport.use {
                val first = it.open()
                val peer1 = listener.accept()
                assertTrue(first.tcpNoDelay)
                peer1.close()

                val second = it.openAdditionalSocket()
                val peer2 = listener.accept()
                assertTrue(second.tcpNoDelay)
                assertTrue(first !== second)
                peer2.close()
                second.close()
            }
        }
    }
}
