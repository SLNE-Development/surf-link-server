package dev.slne.surf.link

import net.kyori.adventure.nbt.CompoundBinaryTag
import net.minestom.server.Auth
import net.minestom.server.MinecraftServer
import net.minestom.server.dialog.Dialog
import net.minestom.server.dialog.DialogAction
import net.minestom.server.dialog.DialogAfterAction
import net.minestom.server.event.player.AsyncPlayerPreLoginEvent
import net.minestom.server.network.ConnectionState
import net.minestom.server.network.ConnectionState.*
import net.minestom.server.network.NetworkBuffer
import net.minestom.server.network.packet.PacketReading
import net.minestom.server.network.packet.PacketWriting
import net.minestom.server.network.packet.client.ClientPacket
import net.minestom.server.network.packet.client.common.ClientCustomClickActionPacket
import net.minestom.server.network.packet.client.handshake.ClientHandshakePacket
import net.minestom.server.network.packet.client.login.ClientLoginAcknowledgedPacket
import net.minestom.server.network.packet.client.login.ClientLoginStartPacket
import net.minestom.server.network.packet.client.common.ClientKeepAlivePacket
import net.minestom.server.network.packet.client.common.ClientPongPacket
import net.minestom.server.network.packet.client.configuration.ClientSelectKnownPacksPacket
import net.minestom.server.network.packet.server.common.*
import net.minestom.server.network.packet.server.configuration.SelectKnownPacksPacket
import net.minestom.server.network.packet.server.login.LoginSuccessPacket
import net.kyori.adventure.text.TextComponent
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.*

class ConfigurationTest {
    private val attempts = ConcurrentLinkedQueue<String>()
    private val started = CountDownLatch(1)
    private val interrupted = CountDownLatch(1)
    @Volatile private var clientIp = ""
    private lateinit var links: LinkServer

    @BeforeTest
    fun startServer() {
        configureProxyProtocol(true)
        val server = MinecraftServer.init(Auth.Offline())
        MinecraftServer.setCompressionThreshold(0)
        links = LinkServer("https://example.org/account", 2) { _, code ->
            attempts.add(code)
            if (code == "12345678") {
                started.countDown()
                try {
                    Thread.sleep(5000)
                } catch (failure: InterruptedException) {
                    interrupted.countDown()
                    throw failure
                }
            }
            if (attempts.size == 1) LinkResult.INVALID else LinkResult.SUCCESS
        }
        MinecraftServer.getGlobalEventHandler().addListener(AsyncPlayerPreLoginEvent::class.java) {
            clientIp = (it.connection.remoteAddress as java.net.InetSocketAddress).address.hostAddress
        }
        links.register()
        server.start("127.0.0.1", 0)
    }

    @AfterTest
    fun stopServer() {
        links.close()
        MinecraftServer.stopCleanly()
    }

    @Test
    fun retriesThenDisconnectsWithoutEnteringPlay() = withClient {
        val first = submission("ABCDEFGH")
        send(CONFIGURATION, first)
        val second = submission("A7KF92BX")
        send(CONFIGURATION, first)
        send(CONFIGURATION, second)
        assertDisconnect("Account erfolgreich")
        assertEquals(listOf("ABCDEFGH", "A7KF92BX"), attempts.toList())
    }

    @Test
    fun websiteConfirmationReturnsToCurrentDialog() = withClient {
        val dialog = assertIs<Dialog.Confirmation>(assertIs<ShowDialogPacket>(receive(CONFIGURATION)).dialog)
        assertEquals(DialogAfterAction.NONE, dialog.metadata.afterAction)
    }

    @Test
    fun cancelDoesNotRedeem() = withClient {
        val dialog = assertIs<Dialog.Confirmation>(assertIs<ShowDialogPacket>(receive(CONFIGURATION)).dialog)
        val cancel = assertIs<DialogAction.Custom>(dialog.noButton.action)
        send(CONFIGURATION, ClientCustomClickActionPacket(cancel.key, assertNotNull(cancel.payload)))
        assertDisconnect("Verknüpfung abgebrochen")
        assertTrue(attempts.isEmpty())
    }

    @Test
    fun missingPongDoesNotBlockDisconnect() = withClient {
        val dialog = assertIs<Dialog.Confirmation>(assertIs<ShowDialogPacket>(receive(CONFIGURATION)).dialog)
        val cancel = assertIs<DialogAction.Custom>(dialog.noButton.action)
        send(CONFIGURATION, ClientCustomClickActionPacket(cancel.key, assertNotNull(cancel.payload)))
        assertIs<ClearDialogPacket>(receive(CONFIGURATION))
        val ping = assertIs<PingPacket>(receive(CONFIGURATION))
        send(CONFIGURATION, ClientPongPacket(ping.id + 1))
        assertIs<DisconnectPacket>(receive(CONFIGURATION))
    }

    @Test
    fun idleSessionExpires() = withClient {
        assertIs<ShowDialogPacket>(receive(CONFIGURATION))
        assertDisconnect("Zeit abgelaufen")
        assertTrue(attempts.isEmpty())
    }

    @Test
    fun disconnectInterruptsPendingRequest() {
        withClient {
            send(CONFIGURATION, submission("12345678"))
            assertTrue(started.await(1, TimeUnit.SECONDS))
        }
        assertTrue(interrupted.await(1, TimeUnit.SECONDS))
    }

    private fun Socket.assertDisconnect(prefix: String) {
        assertIs<ClearDialogPacket>(receive(CONFIGURATION))
        val ping = assertIs<PingPacket>(receive(CONFIGURATION))
        send(CONFIGURATION, ClientPongPacket(ping.id))
        val message = assertIs<DisconnectPacket>(receive(CONFIGURATION)).message
        assertTrue(assertIs<TextComponent>(message).content().startsWith(prefix))
    }

    private fun withClient(test: Socket.() -> Unit) {
        val port = MinecraftServer.getServer().port
        Socket("127.0.0.1", port).use {
            it.soTimeout = 5000
            it.getOutputStream().write("PROXY TCP4 192.0.2.1 127.0.0.1 45678 $port\r\n".toByteArray())
            it.send(HANDSHAKE, ClientHandshakePacket(MinecraftServer.PROTOCOL_VERSION,
                "localhost", port, ClientHandshakePacket.Intent.LOGIN))
            it.send(LOGIN, ClientLoginStartPacket("LinkTest", UUID.randomUUID()))
            assertIs<LoginSuccessPacket>(it.receive(LOGIN))
            it.send(LOGIN, ClientLoginAcknowledgedPacket())
            assertEquals("192.0.2.1", clientIp)
            it.test()
        }
    }

    private fun Socket.submission(code: String): ClientCustomClickActionPacket {
        val packet = assertIs<ShowDialogPacket>(receive(CONFIGURATION))
        val dialog = assertIs<Dialog.Confirmation>(packet.dialog)
        val action = assertIs<DialogAction.DynamicCustom>(dialog.yesButton.action)
        return ClientCustomClickActionPacket(action.key, CompoundBinaryTag.builder().putString("code", code).build())
    }

    private fun Socket.send(state: ConnectionState, packet: ClientPacket) {
        getOutputStream().write(NetworkBuffer.makeArray { PacketWriting.writeFramedPacket(it, state, packet, 0) })
    }

    private fun Socket.receive(state: ConnectionState): Any {
        val buffer = NetworkBuffer.resizableBuffer(MinecraftServer.process())
        while (true) {
            val byte = getInputStream().read()
            check(byte >= 0) { "Unexpected EOF in $state" }
            buffer.write(NetworkBuffer.BYTE, byte.toByte())
            val result = PacketReading.readServer(buffer, state, false)
            if (result is PacketReading.Result.Success) {
                val packet = result.packets.single().packet
                when (packet) {
                    is PluginMessagePacket -> Unit
                    is KeepAlivePacket -> send(state, ClientKeepAlivePacket(packet.id))
                    is SelectKnownPacksPacket -> send(state, ClientSelectKnownPacksPacket(emptyList()))
                    else -> return packet
                }
                buffer.clear()
            }
        }
    }
}
