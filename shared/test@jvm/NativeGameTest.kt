package nl.entreco.xmas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import nl.entreco.xmas.core.*
import nl.entreco.xmas.data.sampleSnapshot
import nl.entreco.xmas.presentation.AppUiState
import nl.entreco.xmas.presentation.QuizActions
import nl.entreco.xmas.presentation.quizPresentation
import nl.entreco.xmas.ui.components.GlassPanel
import nl.entreco.xmas.ui.quiz.Background
import nl.entreco.xmas.ui.quiz.QuizScreen
import nl.entreco.xmas.ui.quiz.quizRail
import nl.entreco.xmas.ui.theme.AppTheme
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

    @Test
    fun `feedback frame is six dp and only visible for answer feedback`() = runSkikoComposeUiTest(size = Size(120f, 80f)) {
        val feedback = mutableStateOf<Boolean?>(null)
        val image = ImageBitmap(20, 20)
        setContent {
            Box(Modifier.requiredSize(120.dp, 80.dp).background(Color.Black).testTag("feedback-background")) {
                Background(listOf(image), ImageBlend(0, 0, 0f), feedback.value, Modifier.requiredSize(120.dp, 80.dp))
            }
        }
        fun pixels() = onNodeWithTag("feedback-background").captureToImage().toPixelMap()
        assertEquals(Color.Black, pixels()[2, 40])
        runOnIdle { feedback.value = true }
        assertEquals(Color(0xFF38CF80), pixels()[2, 40])
        assertEquals(Color(0xFF38CF80), pixels()[5, 40])
        assertEquals(Color.Black, pixels()[6, 40])
        runOnIdle { feedback.value = false }
        assertEquals(Color(0xFFE56060), pixels()[5, 40])
        assertEquals(Color.Black, pixels()[6, 40])
        runOnIdle { feedback.value = null }
        assertEquals(Color.Black, pixels()[2, 40])
    }

    @Test
    fun `quiz utility icons expose accessible actions and restore image only focus`() = runSkikoComposeUiTest(size = Size(750f, 560f)) {
        val imageOnly = mutableStateOf(false)
        var fullscreen = 0
        var leave = 0
        val image = ImageBitmap(20, 20)
        val actions = QuizActions({}, {}, {}, {}, {}, {})
        setContent {
            AppTheme {
                Surface(contentColor = Color.White) {
                    QuizScreen(
                        AppUiState(imageOnly = imageOnly.value, quiz = quizPresentation(snapshot, QuizState().start(), false)),
                        listOf(image, image), actions, { imageOnly.value = !imageOnly.value }, { leave++ }, { fullscreen++ }, false,
                    )
                }
            }
        }
        onNodeWithContentDescription("Volledig scherm").assertIsDisplayed().performClick()
        assertEquals(1, fullscreen)
        onNodeWithContentDescription("Inhoud").assertIsDisplayed().performClick()
        assertEquals(1, leave)
        onNodeWithContentDescription("Alleen beeld").performClick()
        mainClock.advanceTimeBy(200)
        onNodeWithContentDescription("Toon quiz").assertIsDisplayed().assertIsFocused().performClick()
        onNodeWithContentDescription("Alleen beeld").assertIsDisplayed()
    }

    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun `bundled frog screen keeps the rail clear in feedback results and image only`() {
        val bundled = runBlocking { sampleSnapshot() }
        val frog = bundled.imageBytes(bundled.images.lastIndex).decodeToImageBitmap()
        var feedback = QuizState().start()
        bundled.content.questions.forEachIndexed { index, question ->
            feedback = feedback.answer(bundled.content, question.answers.first { it.id != question.correctAnswerId }.id)
            if (index < bundled.content.questions.lastIndex) feedback = feedback.next(bundled.content)
        }
        val results = feedback.next(bundled.content)
        val correct = QuizState().start().answer(bundled.content, bundled.content.questions.first().correctAnswerId)
        val actions = QuizActions({}, {}, {}, {}, {}, {})
        for ((name, width, height) in listOf(Triple("tv", 960, 540), Triple("desktop-small", 750, 560), Triple("desktop", 1280, 720), Triple("tablet", 834, 1194))) {
            for ((phase, state, imageOnly) in listOf(Triple("question", QuizState().start(), false), Triple("feedback", feedback, false), Triple("correct", correct, false), Triple("results", results, false), Triple("image-only", results, true))) {
                runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat())) {
                    setContent {
                        AppTheme {
                            Surface(color = Color(0xFF101925), contentColor = Color.White) {
                                QuizScreen(
                                    AppUiState(reducedMotion = true, imageOnly = imageOnly, quiz = quizPresentation(bundled, state, false)),
                                    listOf(frog, frog), actions, {}, {}, {}, name == "tv",
                                )
                            }
                        }
                    }
                    mainClock.advanceTimeBy(200)
                    val rail = onNodeWithTag("quiz-rail").fetchSemanticsNode().boundsInRoot
                    assertTrue(rail.right <= width * 0.26f, "Rail exceeds 26% on $name: $rail")
                    if (state.phase == Phase.FEEDBACK && !imageOnly) {
                        onNodeWithTag("quiz-feedback").assertExists()
                        onNodeWithText(if (state.lastCorrect(bundled.content)) "Goed! Je blijft zoals je bent." else "Helaas! Je wordt een beetje meer kikker.").assertIsDisplayed()
                        onNodeWithText("Juiste antwoord: ${bundled.content.questions[state.answerIds.lastIndex].answers.first { it.id == bundled.content.questions[state.answerIds.lastIndex].correctAnswerId }.text}").assertIsDisplayed()
                    } else {
                        onNodeWithTag("quiz-feedback").assertDoesNotExist()
                    }
                    if (name == "desktop-small" && state.phase == Phase.QUESTION && !imageOnly) {
                        assertTrue(rail.width >= 180f, "Desktop quiz rail is too narrow: $rail")
                        assertTrue(onNodeWithText("Vraag 1 van 8").fetchSemanticsNode().boundsInRoot.height < 30f)
                    }
                    val output = Path.of("build", "native-ui-tests")
                    Files.createDirectories(output)
                    val bytes = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData()?.bytes
                        ?: error("Screenshot kon niet worden opgeslagen.")
                    Files.write(output.resolve("frog-$name-$phase.png"), bytes)
                }
            }
        }
    }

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
                                GlassPanel(portrait, portrait, 0f, androidx.compose.ui.geometry.Rect(0f, 0f, 960f, 540f), Modifier.requiredSize(241.dp, 532.dp)) {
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
            assertTrue(panel.right <= 960f * 0.26f, "Rail must not cover the center: $panel")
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
    fun `wide feedback keeps only the selected wrong answer and the correct answer text`() = runComposeUiTest {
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
        onNodeWithText("2. Juni").performClick()
        onNodeWithText("2. Juni (gekozen)").assertIsNotEnabled()
        onNodeWithText("1. December").assertDoesNotExist()
        onNodeWithText("Helaas! Je wordt een beetje meer kikker.").assertIsDisplayed()
        onNodeWithText("Juiste antwoord: December").assertIsDisplayed()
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
                assertTrue(rail.right <= width * 0.26f, "Rail exceeds 26% on $name: $rail")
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
