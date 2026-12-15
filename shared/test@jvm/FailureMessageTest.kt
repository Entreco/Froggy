package nl.entreco.xmas

import kotlinx.coroutines.runBlocking
import nl.entreco.xmas.core.FailureReason
import nl.entreco.xmas.presentation.failureResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FailureMessageTest {
    @Test
    fun `every failure maps to a nonempty resource and HTTP formats its status`() = runBlocking {
        val generic = getString(failureResource(FailureReason.UNKNOWN))
        assertTrue(generic.isNotBlank())
        FailureReason.entries.filter { it != FailureReason.HTTP_ERROR }.forEach { reason ->
            val message = getString(failureResource(reason))
            assertTrue(message.isNotBlank(), reason.name)
            if (reason != FailureReason.UNKNOWN) assertNotEquals(generic, message, reason.name)
        }
        val http = getString(failureResource(FailureReason.HTTP_ERROR), "404")
        assertTrue(http.contains("404"))
    }
}
