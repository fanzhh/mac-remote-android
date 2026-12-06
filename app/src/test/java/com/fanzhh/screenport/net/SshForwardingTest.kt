package com.fanzhh.screenport.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress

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
}
