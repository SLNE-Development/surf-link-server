package dev.slne.surf.link

import net.minestom.server.Auth
import net.minestom.server.MinecraftServer
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration

fun main() {
    val config = LinkConfig(System.getenv())
    configureProxyProtocol(config.proxyProtocol)
    val server = MinecraftServer.init(Auth.Online())
    val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build()

    val client = LinkClient(http, config.endpoint, config.secret)
    val links = LinkServer(config.website, config.timeoutSeconds, client::redeem)
    links.register()

    MinecraftServer.getSchedulerManager().buildShutdownTask {
        links.close()
        http.shutdownNow()
    }

    server.start(config.host, config.port)
}

/** Minestom freezes these settings when ServerProperties is first initialized. */
internal fun configureProxyProtocol(enabled: Boolean) {
    System.setProperty("minestom.proxy-protocol", enabled.toString())
    System.setProperty("minestom.proxy-protocol.required", enabled.toString())
}

internal class LinkConfig(env: Map<String, String>) {
    val proxyProtocol = (env["PROXY_PROTOCOL"] ?: "true").toBooleanStrict()
    val host = env["SERVER_HOST"] ?: "0.0.0.0"
    val port = (env["SERVER_PORT"] ?: "25565").toInt()
    val timeoutSeconds = (env["SESSION_TIMEOUT_SECONDS"] ?: "120").toLong()
    val endpoint = https(env, "MINECRAFT_LINK_ENDPOINT")
    val website = https(env, "ACCOUNT_LINKING_URL").toASCIIString()
    val secret = env["MINECRAFT_LINK_API_SECRET"].orEmpty()

    init {
        require(host.isNotBlank()) { "SERVER_HOST is empty" }
        require(port in 1..65535) { "Invalid SERVER_PORT" }
        require(timeoutSeconds in 1..120) { "SESSION_TIMEOUT_SECONDS must be between 1 and 120" }
        require(secret.isNotEmpty() && secret.all { it in '!'..'~' }) { "Invalid MINECRAFT_LINK_API_SECRET" }
    }

    private fun https(env: Map<String, String>, key: String): URI {
        val uri = URI.create(env[key].orEmpty())
        require(uri.scheme == "https" && uri.host != null && uri.userInfo == null && uri.fragment == null) {
            "$key must be an HTTPS URL without credentials or fragment"
        }
        return uri
    }
}
