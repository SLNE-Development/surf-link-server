package dev.slne.surf.link

import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class LinkClientTest {
    @Test
    fun sendsAuthenticatedWebsiteRequestAndInterpretsResponses() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val uuid = UUID.randomUUID()
        val expected = buildJsonObject {
            put("minecraftUuid", uuid.toString())
            put("code", "A7KF92BX")
        }
        server.createContext("/") { exchange ->
            exchange.use {
                val valid = it.requestMethod == "POST" &&
                    it.requestHeaders.getFirst("Authorization") == "Bearer test-secret" &&
                    Json.parseToJsonElement(it.requestBody.reader().readText()) == expected
                val status = if (valid) it.requestURI.path.drop(1).toInt() else 403
                val body = when (status) {
                    200 -> """{"ok":true}"""
                    400 -> """{"ok":false,"reason":"expired_code"}"""
                    else -> "error"
                }.toByteArray()
                it.sendResponseHeaders(status, body.size.toLong())
                it.responseBody.write(body)
            }
        }
        server.start()
        try {
            HttpClient.newHttpClient().use { http ->
                fun request(status: Int): LinkResult {
                    val url = URI("http://127.0.0.1:${server.address.port}/$status")
                    return LinkClient(http, url, "test-secret").redeem(uuid, "A7KF92BX")
                }
                assertEquals(LinkResult.SUCCESS, request(200))
                assertEquals(LinkResult.INVALID, request(400))
                assertEquals(LinkResult.LIMITED, request(429))
                for (status in listOf(401, 403, 500, 201)) {
                    assertEquals(LinkResult.UNAVAILABLE, request(status))
                }
            }
        } finally {
            server.stop(0)
        }
    }
}
