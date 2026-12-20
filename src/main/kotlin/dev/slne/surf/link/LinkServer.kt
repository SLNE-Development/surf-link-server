package dev.slne.surf.link

import net.kyori.adventure.text.Component.text
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerConfigCustomClickEvent
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.server.ServerListPingEvent
import net.minestom.server.network.packet.client.common.ClientPongPacket
import net.minestom.server.ping.Status
import org.slf4j.LoggerFactory
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal class LinkServer(
    private val website: String,
    private val timeoutSeconds: Long,
    private val redeem: (UUID, String) -> LinkResult
) : AutoCloseable {
    private val log = LoggerFactory.getLogger(LinkServer::class.java)
    private val attempts = Attempts()
    private val sessions = ConcurrentHashMap<Player, LinkSession>()
    private val timer = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }

    fun register() {
        MinecraftServer.getPacketListenerManager().setConfigurationListener(ClientPongPacket::class.java) { packet, player ->
            sessions[player]?.pong(packet.id)
        }
        val events = MinecraftServer.getGlobalEventHandler()
        val status = Status.builder()
            .description(text("Minecraft-Account verknüpfen\nHalte deinen Code von der Website bereit."))
            .playerInfo(null)
            .build()
        events.addListener(ServerListPingEvent::class.java) { it.status = status }
        events.addListener(AsyncPlayerConfigurationEvent::class.java) { configure(it.player) }
        events.addListener(PlayerConfigCustomClickEvent::class.java) { sessions[it.player]?.click(it) }
        events.addListener(PlayerDisconnectEvent::class.java) { sessions.remove(it.player)?.cancel() }
    }

    /** Configuration must end with a disconnect before Minestom looks for a spawn instance. */
    private fun configure(player: Player) {
        val session = LinkSession(player, website, attempts, redeem)
        sessions[player] = session
        var message = LinkSession.unavailable
        try {
            if (!player.isOnline || timer.isShutdown) return
            val timeout = timer.schedule(session::cancel, timeoutSeconds, TimeUnit.SECONDS)
            try {
                message = session.run()
            } finally {
                timeout.cancel(false)
            }
        } catch (_: InterruptedException) {
            message = text("Zeit abgelaufen oder Verbindung beendet. Prüfe deinen Account auf der Website.")
        } catch (failure: Exception) {
            log.error("Link session failed ({})", failure.javaClass.simpleName)
        } finally {
            try {
                if (player.isOnline && !timer.isShutdown) session.closeDialog()
            } finally {
                sessions.remove(player, session)
                if (player.isOnline) player.kick(message)
            }
        }
    }

    override fun close() {
        timer.shutdownNow()
        sessions.values.forEach(LinkSession::cancel)
    }
}
