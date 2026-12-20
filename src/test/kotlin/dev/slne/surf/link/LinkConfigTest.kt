package dev.slne.surf.link

import kotlin.test.*

class LinkConfigTest {
    private val env = mapOf(
        "MINECRAFT_LINK_ENDPOINT" to "https://example.org/api/minecraft-link",
        "ACCOUNT_LINKING_URL" to "https://example.org/account",
        "MINECRAFT_LINK_API_SECRET" to "test"
    )

    @Test
    fun rejectsMissingAuthenticationAndInsecureUrls() {
        assertFailsWith<IllegalArgumentException> { LinkConfig(env - "MINECRAFT_LINK_API_SECRET") }
        assertFailsWith<IllegalArgumentException> {
            LinkConfig(env + ("MINECRAFT_LINK_ENDPOINT" to "http://example.org"))
        }
        assertFailsWith<IllegalArgumentException> {
            LinkConfig(env + ("ACCOUNT_LINKING_URL" to "javascript:alert(1)"))
        }
    }

    @Test
    fun requiresProxyHeadersUnlessExplicitlyDisabled() {
        assertTrue(LinkConfig(env).proxyProtocol)
        assertFalse(LinkConfig(env + ("PROXY_PROTOCOL" to "false")).proxyProtocol)
        assertFailsWith<IllegalArgumentException> { LinkConfig(env + ("PROXY_PROTOCOL" to "typo")) }
    }

    @Test
    fun capsSessionLifetime() {
        assertEquals(120L, LinkConfig(env).timeoutSeconds)
        assertFailsWith<IllegalArgumentException> { LinkConfig(env + ("SESSION_TIMEOUT_SECONDS" to "121")) }
    }
}
