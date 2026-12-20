package dev.slne.surf.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LinkCodeTest {
    @Test
    fun acceptsWebsiteCodeAndCopiedCommand() {
        assertEquals("A7KF92BX", parseCode(" a7kf92bx "))
        assertEquals("A7KF92BX", parseCode("/link A7KF92BX"))
    }

    @Test
    fun rejectsMalformedInput() {
        listOf("", "ABCDEFG", "ABCDEFGHJ", "ABCDEFGI", "/other A7KF92BX", "ß123456").forEach {
            assertNull(parseCode(it))
        }
    }
}
