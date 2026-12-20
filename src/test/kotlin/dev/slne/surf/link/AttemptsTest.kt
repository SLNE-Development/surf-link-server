package dev.slne.surf.link

import java.net.InetAddress
import java.util.UUID
import kotlin.test.*

class AttemptsTest {
    @Test
    fun limitsBothAccountAndAddressAcrossConnections() {
        var now = 0L
        val limits = Attempts { now }
        val address = InetAddress.getLoopbackAddress()
        val uuid = UUID.randomUUID()
        repeat(5) { assertTrue(limits.acquire(uuid, address)) }
        assertFalse(limits.acquire(uuid, address))
        repeat(25) { assertTrue(limits.acquire(UUID.randomUUID(), address)) }
        assertFalse(limits.acquire(UUID.randomUUID(), address))
        now += 60_000_000_000L
        assertTrue(limits.acquire(uuid, address))
    }
}
