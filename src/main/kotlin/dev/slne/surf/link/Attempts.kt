package dev.slne.surf.link

import java.net.InetAddress
import java.time.Duration
import java.util.UUID

/** Shares a fixed one-minute window across sessions, including reconnects. */
internal class Attempts(private val nanoTime: () -> Long = System::nanoTime) {
    private val accounts = mutableMapOf<UUID, Int>()
    private val addresses = mutableMapOf<InetAddress, Int>()
    private var start = nanoTime()

    @Synchronized
    fun acquire(uuid: UUID, address: InetAddress): Boolean {
        val now = nanoTime()
        if (now - start >= Duration.ofMinutes(1).toNanos()) {
            accounts.clear()
            addresses.clear()
            start = now
        }
        val accountCount = accounts.getOrDefault(uuid, 0)
        val addressCount = addresses.getOrDefault(address, 0)
        if (accountCount >= 5 || addressCount >= 30) return false
        accounts[uuid] = accountCount + 1
        addresses[address] = addressCount + 1
        return true
    }
}
