package dev.slne.surf.link

import net.kyori.adventure.key.Key
import net.kyori.adventure.nbt.CompoundBinaryTag
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.NamedTextColor.*
import net.minestom.server.entity.Player
import net.minestom.server.event.player.PlayerConfigCustomClickEvent
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CompletableFuture

/** Only the configuration thread redeems codes. Each dialog accepts a single reply. */
internal class LinkSession(
    private val player: Player,
    private val website: String,
    private val attempts: Attempts,
    private val redeem: (UUID, String) -> LinkResult
) {
    private val owner = Thread.currentThread()
    @Volatile private var prompt = Prompt()

    private class Prompt {
        val key = Key.key("surf:link/${UUID.randomUUID()}")
        val reply = CompletableFuture<String?>()
    }

    fun click(event: PlayerConfigCustomClickEvent) {
        val current = prompt
        when (event.key) {
            cancelKey -> current.reply.complete(null)
            current.key -> current.reply.complete((event.payload as? CompoundBinaryTag)?.getString("code").orEmpty())
        }
    }

    fun cancel() {
        if (Thread.currentThread() !== owner) owner.interrupt()
    }

    fun run(): Component {
        val address = (player.playerConnection.remoteAddress as InetSocketAddress).address
        var error = ""
        while (player.isOnline) {
            val current = Prompt()

            prompt = current
            player.showDialog(linkDialog(player.username, website, current.key, error))

            val input = current.reply.get() ?: return text("Verknüpfung abgebrochen.")

            if (!attempts.acquire(player.uuid, address)) return limited

            val code = parseCode(input)
            if (code == null) {
                error = "Gib den achtstelligen Code von der Website ein."
                continue
            }

            if (!player.isOnline || owner.isInterrupted) break
            when (redeem(player.uuid, code)) {
                LinkResult.SUCCESS -> return text("Account erfolgreich verknüpft!\nDu kannst zur Website zurückkehren.", GREEN)
                LinkResult.INVALID -> error = "Code ungültig, abgelaufen oder bereits verwendet."
                LinkResult.LIMITED -> return limited
                LinkResult.UNAVAILABLE -> return unavailable
            }
        }
        return unavailable
    }

    companion object {
        val unavailable: Component = text("Verknüpfung konnte nicht bestätigt werden. Prüfe deinen Account auf der Website.", RED)
        private val limited = text("Zu viele Versuche. Bitte versuche es später erneut.", RED)
    }
}
