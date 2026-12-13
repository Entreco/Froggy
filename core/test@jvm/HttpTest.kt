package nl.entreco.xmas.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class HttpTest {
    @Test
    fun `HTTP errors are surfaced and body limits are enforced`() = runBlocking<Unit> {
        HttpClient(MockEngine { respond("missing", HttpStatusCode.NotFound) }).use { client ->
            val error = assertFailsWith<ContentException> { client.fetchContent("https://example.org/file", 10) }
            assertEquals(FailureReason.HTTP_ERROR, error.reason)
            assertEquals(listOf("404"), error.arguments)
        }
        HttpClient(MockEngine { respond("a".repeat(11)) }).use { client ->
            assertFailsWith<ContentException> { client.fetchContent("https://example.org/file", 10) }
        }
        HttpClient(MockEngine { respond("a".repeat(10)) }).use { client ->
            assertEquals(10, client.fetchContent("https://example.org/file", 10).size)
        }
    }

    @Test
    fun `malformed manifest never produces a snapshot`() = runBlocking<Unit> {
        HttpClient(MockEngine { respond("<html>not JSON</html>") }).use { client ->
            val repository = ContentRepository { url, limit -> client.fetchContent(url, limit) }
            assertTrue(contentAttempt { repository.load("https://example.org/manifest.json") }.isFailure)
        }

        @Test
        fun `requests time out instead of waiting indefinitely`() = runBlocking<Unit> {
            HttpClient(MockEngine { delay(500); respond("late") }) {
                install(HttpTimeout) { requestTimeoutMillis = 10 }
            }.use { client ->
                assertFailsWith<HttpRequestTimeoutException> { client.fetchContent("https://example.org/file", 10) }
            }
        }
    }
}
