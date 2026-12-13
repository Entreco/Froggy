package nl.entreco.xmas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import nl.entreco.xmas.core.*
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.ExperimentalResourceApi

@OptIn(ExperimentalTestApi::class)
class NativeGameTest {
    private val content = QuizContent(
        1, "quiz", "1", "Quiz", "./poem.txt", Backgrounds(listOf("./portrait.png", "./frog.png")),
        listOf(Question("q", "Welke maand?", listOf(Answer("a", "December"), Answer("b", "Juni")), "a")),
    ).validated("https://example.org/manifest.json")
    private val snapshot = Snapshot("https://example.org/manifest.json", content, "Een wintergedicht\nMet een tweede regel", emptyList())

    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun `bundled transformation uses all eight supplied images in order`() = runBlocking {
        val bundled = sampleSnapshot().validated(requireVideo = false)
        assertEquals(8, bundled.images.size)
        assertEquals("4", bundled.content.revision)
        assertTrue(bundled.content.finaleVideoUrl!!.endsWith("/videos/finale.mp4"))
        assertEquals(8, bundled.content.questions.size)
        bundled.content.backgrounds.stages.forEachIndexed { index, url ->
            assertTrue(url.contains("Transformation%20${index + 1}.png"), url)
            val image = bundled.imageBytes(index).decodeToImageBitmap()
            assertEquals(940, image.width)
            assertEquals(1118, image.height)
        }

    }

    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun `left glass rail leaves the center portrait clear and scrolls with dpad`() {
        val bundled = runBlocking { sampleSnapshot() }
        runSkikoComposeUiTest(size = Size(960f, 540f)) {
            val portrait = bundled.imageBytes(0).decodeToImageBitmap()
            setContent {
                MaterialTheme(darkColorScheme()) {
                    Surface(contentColor = Color.White) {
                        Box(Modifier.requiredSize(960.dp, 540.dp)) {
                            androidx.compose.foundation.Image(portrait, null, Modifier.requiredSize(960.dp, 540.dp), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth)
                            Box(Modifier.quizRail(960.dp)) {
                                GlassPanel(portrait, portrait, 0f, androidx.compose.ui.geometry.Rect(0f, 0f, 960f, 540f), Modifier.requiredSize(136.dp, 532.dp)) {
                                    QuizPanelHarness(bundled, QuizState().start(), {}, true, false, {})
                                }
                            }
                        }
                    }
                }
            }
            onNodeWithText("1. December").assertIsDisplayed()
            mainClock.advanceTimeBy(200)
            onNodeWithText("1. December").assertIsFocused()
            val panel = onNodeWithTag("quiz-rail").fetchSemanticsNode().boundsInRoot
            assertTrue(panel.right <= 960f * 0.15f, "Rail must not cover the center: $panel")
            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            onNodeWithText("2. Juni").assertIsFocused()
            onNodeWithText("2. Juni").assertIsDisplayed()
            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            onNodeWithText("3. September").assertIsFocused()
            onNodeWithText("3. September").assertIsDisplayed()
            val output = Path.of("build", "native-ui-tests")
            Files.createDirectories(output)
            val bytes = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData()?.bytes
                ?: error("Screenshot kon niet worden opgeslagen.")
            Files.write(output.resolve("left-glass.png"), bytes)
        }
    }

    @Test
    fun `remote scrolls a narrow poem and completes the native quiz`() = runSkikoComposeUiTest(size = Size(960f, 540f)) {
        val state = mutableStateOf(QuizState())
        val longPoem = snapshot.copy(poem = List(40) { "Een regel voor het gedicht $it" }.joinToString("\n"))
        setContent {
            MaterialTheme(darkColorScheme()) {
                Box(Modifier.quizRail(960.dp)) {
                    QuizPanelHarness(longPoem, state.value, { reduce -> state.value = reduce(state.value) }, true, false, {})
                }
            }
        }
        mainClock.advanceTimeBy(200)
        for (step in 0 until 100) {
            if (onNodeWithText("Start de quiz").fetchSemanticsNode().config[SemanticsProperties.Focused]) break
            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        }
        onNodeWithText("Start de quiz").assertIsFocused()
        onNodeWithText("Start de quiz").assertIsDisplayed()
        assertTrue(state.value.poemScroll > 0)
        onRoot().performKeyInput { pressKey(Key.Enter) }
        mainClock.advanceTimeBy(200)
        onNodeWithText("1. December").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("2. Juni").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        mainClock.advanceTimeBy(200)
        onNodeWithText("Bekijk het resultaat").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        mainClock.advanceTimeBy(200)
        onNodeWithText("Opnieuw spelen").assertIsFocused()
        assertEquals(Phase.RESULTS, state.value.phase)
        assertEquals(listOf("b"), state.value.answerIds)
    }

    @Test
    fun `native quiz locks answers and shows final score`() = runComposeUiTest {
        val state = mutableStateOf(QuizState().start())
        setContent {
            MaterialTheme(darkColorScheme()) {
                Surface(contentColor = Color.White) {
                    Box(Modifier.requiredSize(900.dp, 500.dp)) {
                        QuizPanelHarness(snapshot, state.value, { reduce -> state.value = reduce(state.value) }, true, true, {})
                    }

                }
            }
        }
        onNodeWithText("1. December").performClick()
        onNodeWithText("Goed! Je blijft zoals je bent.").assertIsDisplayed()
        onNodeWithText("1. December (gekozen)").assertIsNotEnabled()
        onNodeWithText("Bekijk het resultaat").performClick()
        onNodeWithText("1 van 1 goed").assertIsDisplayed()
        assertEquals(Phase.RESULTS, state.value.phase)
    }

    @Test
    fun `last answer launches prepared finale and results offer replay`() = runComposeUiTest {
        val state = mutableStateOf(QuizState().start().answer(content, "b"))
        var finaleStarts = 0
        setContent {
            MaterialTheme(darkColorScheme()) {
                Box(Modifier.requiredSize(200.dp, 500.dp)) {
                    QuizPanelHarness(snapshot, state.value, { reduce -> state.value = reduce(state.value) }, false, false, {}, { finaleStarts++ })
                }
            }
        }
        onNodeWithText("Bekijk het resultaat").performClick()
        assertEquals(Phase.RESULTS, state.value.phase)
        assertEquals(1, finaleStarts)
        onNodeWithText("Bekijk de finalefilm").performClick()
        assertEquals(2, finaleStarts)
    }

    @Test
    fun `rapid answers from a stale frame only record the first choice`() = runComposeUiTest {
        val updates = mutableListOf<(QuizState) -> QuizState>()
        setContent {
            MaterialTheme(darkColorScheme()) {
                Box(Modifier.requiredSize(900.dp, 500.dp)) {
                    QuizPanelHarness(snapshot, QuizState().start(), { updates.add(it) }, true, true, {})
                }
            }
        }
        onNodeWithText("1. December").performClick()
        onNodeWithText("2. Juni").performClick()
        val result = updates.fold(QuizState().start()) { state, reduce -> reduce(state) }
        assertEquals(listOf("a"), result.answerIds)
        assertEquals(Phase.FEEDBACK, result.phase)
    }

    @Test
    fun `screens render on television tablet and desktop`() {
        for ((name, width, height) in listOf(Triple("tv", 960, 540), Triple("tablet", 600, 900), Triple("desktop", 900, 600))) {
            for (phase in Phase.entries) runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat())) {
                val state = when (phase) {
                    Phase.POEM -> QuizState()
                    Phase.QUESTION -> QuizState().start()
                    Phase.FEEDBACK -> QuizState().start().answer(content, "b")
                    Phase.RESULTS -> QuizState().start().answer(content, "b").next(content)
                }
                setContent {
                    MaterialTheme(darkColorScheme()) {
                        Surface(contentColor = Color.White) {
                            Box(Modifier.quizRail(width.dp)) {
                                QuizPanelHarness(snapshot, state, {}, name == "tv", false, {})
                            }
                        }
                    }
                }
                val label = when (phase) {
                    Phase.POEM -> "Start de quiz"
                    Phase.QUESTION -> "1. December"
                    Phase.FEEDBACK -> "Bekijk het resultaat"
                    Phase.RESULTS -> "Opnieuw spelen"
                }
                onNodeWithText(label).assertIsDisplayed()
                val rail = onNodeWithTag("quiz-rail").fetchSemanticsNode().boundsInRoot
                assertTrue(rail.right <= width * 0.15f, "Rail exceeds 15% on $name: $rail")
                val bitmap = onRoot().captureToImage()
                val output = Path.of("build", "native-ui-tests")
                Files.createDirectories(output)
                val bytes = Image.makeFromBitmap(bitmap.asSkiaBitmap()).encodeToData()?.bytes
                    ?: error("Screenshot kon niet worden opgeslagen.")
                Files.write(output.resolve("$name-${phase.name.lowercase()}.png"), bytes)
            }
        }
    }
}
