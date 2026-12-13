package nl.entreco.xmas

import io.ktor.http.decodeURLPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.entreco.xmas.core.*
import nl.entreco.xmas.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi
import kotlin.io.encoding.Base64

internal const val BUNDLED_URL = "https://example.invalid/sample/manifest.json"
private const val SAMPLE_ROOT = "files/sample/"

@OptIn(ExperimentalResourceApi::class)
internal class BundledContentSource {
    suspend fun load(): Snapshot = withContext(Dispatchers.Default) {
        val source = ContentJson.decodeFromString<QuizContent>(
            Res.readBytes("${SAMPLE_ROOT}manifest.json").decodeToString(),
        )
        Snapshot(
            BUNDLED_URL,
            source.validated(BUNDLED_URL),
            read(source.poemUrl).decodeToString(),
            source.backgrounds.stages.map { Base64.encode(read(it)) },
        )
    }

    suspend fun movie(url: String): ByteArray =
        read(url.substringAfter("/sample/"))

    private suspend fun read(path: String): ByteArray =
        Res.readBytes(SAMPLE_ROOT + path.removePrefix("./").decodeURLPart())
}

internal suspend fun sampleSnapshot(): Snapshot = BundledContentSource().load()
