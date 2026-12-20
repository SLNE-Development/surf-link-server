package dev.slne.surf.link

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*
import org.slf4j.LoggerFactory
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID

internal enum class LinkResult { SUCCESS, INVALID, LIMITED, UNAVAILABLE }

internal class LinkClient(private val http: HttpClient, private val endpoint: URI, private val token: String) {
    private val log = LoggerFactory.getLogger(LinkClient::class.java)

    fun redeem(uuid: UUID, code: String): LinkResult {
        val body = buildJsonObject {
            put("minecraftUuid", uuid.toString())
            put("code", code)
        }
        val request = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(5))
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build()

        return try {
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            interpret(response.statusCode(), response.body())
        } catch (failure: IOException) {
            log.warn("Link request failed ({})", failure.javaClass.simpleName)
            LinkResult.UNAVAILABLE
        }
    }

    private fun interpret(status: Int, body: String): LinkResult {
        if (status == 429) return LinkResult.LIMITED
        if (status == 200 || status == 400) {
            val json = try {
                Json.parseToJsonElement(body) as? JsonObject
            } catch (_: SerializationException) {
                null
            }
            if (status == 200 && json?.get("ok") == JsonPrimitive(true)) return LinkResult.SUCCESS
            val reason = (json?.get("reason") as? JsonPrimitive)?.content
            if (status == 400 && reason in setOf("invalid_code", "expired_code", "code_already_used")) {
                return LinkResult.INVALID
            }
        }
        log.warn("Unexpected link service response (HTTP {})", status)
        return LinkResult.UNAVAILABLE
    }
}
