package nl.entreco.xmas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import io.ktor.http.decodeURLPart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable
import nl.entreco.xmas.core.*
import nl.entreco.xmas.resources.Res
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.reload.DevelopmentEntryPoint
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private val StateSaver = Saver<QuizState, String>(
    save = { ContentJson.encodeToString(it) },
    restore = { ContentJson.decodeFromString<QuizState>(it) },
)

@Serializable
private data class Screen(val phase: Phase?) : NavKey

@OptIn(ExperimentalResourceApi::class)
internal suspend fun sampleSnapshot(): Snapshot {
    val manifest = Res.readBytes("files/sample/manifest.json").decodeToString()
    val source = ContentJson.decodeFromString<QuizContent>(manifest)
    val content = source.validated("https://example.invalid/sample/manifest.json")
    return Snapshot(
        "https://example.invalid/sample/manifest.json",
        content,
        Res.readBytes("files/sample/${source.poemUrl.removePrefix("./")}").decodeToString(),
        source.backgrounds.stages.map {
            Base64.encode(Res.readBytes("files/sample/${it.removePrefix("./").decodeURLPart()}"))
        },
    )
}

@OptIn(ExperimentalResourceApi::class)
private fun decodeImages(snapshot: Snapshot): List<ImageBitmap> = snapshot.images.indices.map {
    snapshot.imageBytes(it).decodeToImageBitmap().also { image ->
        require(image.width in 1..8192 && image.height in 1..8192 &&
            image.width.toLong() * image.height <= 32_000_000) { "Een afbeelding heeft te grote afmetingen." }
    }
}

@Composable
@DevelopmentEntryPoint
@OptIn(ExperimentalResourceApi::class)
fun App(television: Boolean = false, onFullscreen: (() -> Unit)? = null) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFECCB86), onPrimary = Color(0xFF16202A), surface = Color(0xFF17202A))) {
        val store = rememberContentStore()
        val movieCache = rememberMovieCache()
        val scope = rememberCoroutineScope()
        val client = remember { contentHttpClient() }
        DisposableEffect(client) { onDispose { client.close() } }
        val repository = remember(client) { ContentRepository { url, limit -> client.fetchContent(url, limit) } }
        var url by rememberSaveable { mutableStateOf("") }
        var state by rememberSaveable(stateSaver = StateSaver) { mutableStateOf(QuizState()) }
        var activeIdentity by rememberSaveable { mutableStateOf("") }
        var reducedMotion by rememberSaveable { mutableStateOf(false) }
        var snapshot by remember { mutableStateOf<Snapshot?>(null) }
        var images by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
        var cached by remember { mutableStateOf<Snapshot?>(null) }
        var saved by remember { mutableStateOf<SavedSession?>(null) }
        var busy by remember { mutableStateOf(true) }
        var error by remember { mutableStateOf<String?>(null) }
        var notice by remember { mutableStateOf<String?>(null) }
        var confirmLeave by rememberSaveable { mutableStateOf(false) }
        var confirmRestart by rememberSaveable { mutableStateOf(false) }
        var imageOnly by rememberSaveable { mutableStateOf(false) }
        var viewport by remember { mutableStateOf(Rect.Zero) }
        var finale by remember { mutableStateOf<FinalePlayer?>(null) }
        var finaleVisible by rememberSaveable { mutableStateOf(false) }
        var moviePosition by rememberSaveable { mutableStateOf(0L) }
        var moviePlaying by rememberSaveable { mutableStateOf(true) }
        val movieFocus = remember { FocusRequester() }
        DisposableEffect(finale) {
            val player = finale
            onDispose { player?.release() }
        }
        LaunchedEffect(finaleVisible, finale) {
            val player = finale ?: return@LaunchedEffect
            if (finaleVisible) {
                player.seekTo(moviePosition)
                if (moviePlaying) player.play()
                delay(80)
                movieFocus.requestFocus()
                while (true) {
                    moviePosition = player.positionMs
                    if (player.ended) {
                        finaleVisible = false
                        break
                    }
                    delay(200)
                }
            } else player.pause()
        }
        val activeMovie = finaleVisible
        LifecycleStartEffect(finale, activeMovie) {
            val player = finale
            if (activeMovie && moviePlaying) player?.play()
            onStopOrDispose {
                if (activeMovie && player != null) {
                    moviePosition = player.positionMs
                    moviePlaying = player.playing
                    player.pause()
                }
            }
        }
        val setupFocus = remember { FocusRequester() }
        val imageToggleFocus = remember { FocusRequester() }
        val cancelFocus = remember { FocusRequester() }
        LaunchedEffect(imageOnly) {
            if (imageOnly) {
                delay(80)
                imageToggleFocus.requestFocus()
            }
        }
        LaunchedEffect(confirmLeave, confirmRestart) {
            if (confirmLeave || confirmRestart) {
                delay(80)
                cancelFocus.requestFocus()
            }
        }
        GameBackHandler(snapshot != null && !confirmLeave && !confirmRestart) {
            if (finaleVisible) { finaleVisible = false; finale?.pause() }
            else if (imageOnly) imageOnly = false else confirmLeave = true
        }

        fun identity(value: Snapshot) = "${value.url}|${value.content.contentId}|${value.content.revision}"

        suspend fun open(value: Snapshot, restored: QuizState = QuizState(), message: String? = null, allowDownload: Boolean = true) {
            value.validated(requireVideo = false)
            restored.validated(value.content)
            val moviePath = value.content.finaleVideoUrl?.let { videoUrl ->
                movieCache.find(identity(value)) ?: run {
                    if (!allowDownload && value.url != "https://example.invalid/sample/manifest.json") {
                        throw ContentException("De offline finalefilm ontbreekt. Laad de inhoud opnieuw met een verbinding.")
                    }
                    val bytes = if (value.url == "https://example.invalid/sample/manifest.json") {
                        Res.readBytes("files/sample/${videoUrl.substringAfter("/sample/").decodeURLPart()}")
                    } else client.fetchContent(videoUrl, VIDEO_LIMIT)
                    require(bytes.size <= VIDEO_LIMIT && isMp4(bytes)) { "De finalefilm is ongeldig of te groot." }
                    movieCache.store(identity(value), bytes)
                }
            }
            val decoded = decodeImages(value)
            val prepared = moviePath?.let { prepareFinalePath(it) }
            val cacheResult = try {
                contentAttempt { store.writeSnapshot(ContentJson.encodeToString(value)) }
            } catch (error: Exception) {
                prepared?.release()
                throw error
            }
            notice = if (cacheResult.isFailure) "Offline opslaan mislukt: ${cacheResult.exceptionOrNull()?.message}" else message
            snapshot = value
            images = decoded
            cached = value
            state = restored
            if (activeIdentity != identity(value)) {
                finaleVisible = false
                moviePosition = 0
                moviePlaying = true
            }
            finale = prepared
            activeIdentity = identity(value)
        }

        fun load(sample: Boolean = false) {
            if (busy || snapshot != null) return
            busy = true
            error = null
            scope.launch {
                val result = contentAttempt {
                    open(
                        if (sample) sampleSnapshot() else repository.load(url.trim(), includeVideo = false),
                        message = null,
                    )
                }
                error = result.exceptionOrNull()?.let { "Inhoud laden mislukt: ${it.message}" }
                busy = false
            }
        }

        fun openCached(value: Snapshot, session: SavedSession? = null) {
            if (busy || snapshot != null) return
            busy = true
            error = null
            scope.launch {
                error = contentAttempt {
                    open(value, session?.restore(value) ?: QuizState(), "Offline inhoud, revisie ${value.content.revision}.", allowDownload = false)
                }.exceptionOrNull()?.message
                busy = false
            }
        }

        fun leave() {
            snapshot = null
            images = emptyList()
            finale = null
            finaleVisible = false
            activeIdentity = ""
            confirmLeave = false
        }

        LaunchedEffect(store) {
            val cachedResult = contentAttempt {
                store.readSnapshot()?.let { ContentJson.decodeFromString<Snapshot>(it).validated(requireVideo = false) }
            }
            cached = cachedResult.getOrNull()
            val savedResult = contentAttempt {
                store.readSession()?.let { ContentJson.decodeFromString<SavedSession>(it) }
            }
            saved = savedResult.getOrNull()
            if (url.isBlank()) url = cached?.url?.takeUnless { it.contains("example.invalid") }.orEmpty()
            error = (cachedResult.exceptionOrNull() ?: savedResult.exceptionOrNull())?.let {
                "Opgeslagen inhoud lezen mislukt: ${it.message}"
            }
            val existing = cached
            if (activeIdentity.isNotEmpty()) {
                if (existing != null && identity(existing) == activeIdentity) {
                    val restored = contentAttempt { open(existing, state, "Hersteld uit offline opslag.", allowDownload = false) }
                    error = restored.exceptionOrNull()?.message
                } else {
                    error = "De vorige inhoudsrevisie is niet beschikbaar. Laad de inhoud opnieuw."
                    activeIdentity = ""
                }
            }
            busy = false
        }

        LaunchedEffect(state, snapshot) {
            val current = snapshot ?: return@LaunchedEffect
            val session = SavedSession(current.url, current.content.contentId, current.content.revision, state)
            val result = contentAttempt { store.writeSession(ContentJson.encodeToString(session)) }
            if (result.isFailure) notice = "Voortgang opslaan mislukt: ${result.exceptionOrNull()?.message}"
            else saved = session
        }

        LaunchedEffect(busy, snapshot) {
            if (!busy && snapshot == null) {
                delay(80)
                setupFocus.requestFocus()
            }
        }

        Surface(modifier = Modifier.fillMaxSize().remoteNavigation().onGloballyPositioned { viewport = it.boundsInRoot() }, color = Color(0xFF101925), contentColor = Color.White) {
            val current = snapshot
            val progress by animateFloatAsState(current?.let { stageProgress(state.progress(it.content), images.size.coerceAtLeast(2)) } ?: 0f, tween(if (reducedMotion) 0 else 1400))
            val blend = imageBlend(progress.coerceIn(0f, 1f), images.size.coerceAtLeast(2))
            if (current != null && images.isNotEmpty()) {
                Image(images[blend.lower], null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth)
                Image(images[blend.upper], null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth, alpha = blend.fraction)
                if (state.phase == Phase.FEEDBACK && !imageOnly) {
                    Box(Modifier.fillMaxSize().border(3.dp,
                        if (state.lastCorrect(current.content)) Color(0xFF38CF80) else Color(0xFFE56060),
                    ))
                }
            }
            if (finaleVisible && finale != null) {
                val player = finale!!
                Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.MediaPlayPause) {
                        moviePlaying = !player.playing
                        if (player.playing) player.pause() else player.play()
                        true
                    } else false
                }, contentAlignment = Alignment.Center) {
                    FinaleSurface(player, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }
                Column(Modifier.fillMaxWidth(0.15f).fillMaxHeight().padding(8.dp).verticalScroll(rememberScrollState()).onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.MediaPlayPause) {
                        moviePlaying = !player.playing
                        if (player.playing) player.pause() else player.play()
                        true
                    } else false
                }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    player.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.background(Color.Black).padding(8.dp)) }
                    Action(if (player.playing) "Pauzeren" else "Afspelen", {
                        if (player.playing) { moviePlaying = false; player.pause() }
                        else { moviePlaying = true; player.play() }
                    }, modifier = Modifier.focusRequester(movieFocus))
                    Action("Film opnieuw", { moviePosition = 0; moviePlaying = true; player.seekTo(0); player.play() })
                    Action("Naar resultaat", { finaleVisible = false; player.pause() })
                }
            } else {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val margin = if (television) 24.dp else 12.dp
                val availableHeight = maxHeight
                Column(
                    if (current == null) Modifier.fillMaxSize().padding(margin)
                    else Modifier.quizRail(maxWidth),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (current == null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Sinterklaas & Kerst", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (onFullscreen != null) Action("Volledig scherm", onFullscreen)
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().heightIn(max = availableHeight * 0.4f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!imageOnly && onFullscreen != null) Action("Volledig scherm", onFullscreen, modifier = Modifier.fillMaxWidth())
                            Action(if (imageOnly) "Toon quiz" else "Alleen beeld", { imageOnly = !imageOnly }, modifier = Modifier.fillMaxWidth().focusRequester(imageToggleFocus))
                            if (!imageOnly) Action("Inhoud", { confirmLeave = true }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    if (!imageOnly) {
                    if (notice != null || error != null) {
                        val noticeScroll = rememberScrollState()
                        Column(Modifier.fillMaxWidth().heightIn(max = availableHeight * 0.2f).verticalScroll(noticeScroll)) {
                            notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.scrollKeys(noticeScroll, scope).readingFocus().background(Color(0xDD101925)).padding(4.dp)) }
                            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.scrollKeys(noticeScroll, scope).readingFocus().background(Color(0xDD101925)).padding(4.dp)) }
                        }
                    }
                    NavDisplay(
                        backStack = listOf(Screen(current?.let { state.phase })),
                        onBack = { if (current != null) confirmLeave = true },
                        modifier = Modifier.weight(1f),
                        entryProvider = { key ->
                            NavEntry(key) {
                                if (current == null) {
                                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Text("Een gedicht, een quiz en een winterse verrassing.", fontSize = 22.sp)
                                        Text("Laad HTTPS-inhoud of speel met de meegeleverde beelden.")
                                        OutlinedTextField(url, { url = it }, label = { Text("URL van manifest.json") }, enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        Action("Inhoud laden", { load() }, !busy && url.isNotBlank(), modifier = if (url.isNotBlank()) Modifier.focusRequester(setupFocus) else Modifier, television = television)
                                        Action("Voorbeeld spelen", { load(true) }, !busy, modifier = if (url.isBlank()) Modifier.focusRequester(setupFocus) else Modifier, television = television)
                                        val offline = cached
                                        if (offline != null) {
                                            Action("Offline spelen (${offline.content.revision})", {
                                                openCached(offline)
                                            }, !busy, television = television)
                                            val session = saved
                                            if (session != null) Action("Opgeslagen quiz hervatten", {
                                                openCached(offline, session)
                                            }, !busy, television = television)
                                        }
                                        Action(if (reducedMotion) "Animatie inschakelen" else "Minder beweging", { reducedMotion = !reducedMotion }, television = television)
                                        if (busy) {
                                            CircularProgressIndicator()
                                            Text("Gedicht, beelden en finalefilm vooraf laden…")
                                        }
                                    }
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                                        GlassPanel(
                                            images[blend.lower], images[blend.upper], blend.fraction, viewport,
                                            Modifier.fillMaxSize(),
                                        ) {
                                            Game(
                                                current, state, { reduce -> state = reduce(state) }, television, false,
                                                onRestart = { confirmRestart = true },
                                                onFinale = finale?.let { player -> {
                                                    imageOnly = false
                                                    moviePosition = 0
                                                    moviePlaying = true
                                                    player.seekTo(0)
                                                    finaleVisible = true
                                                } },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                    }
                }
            }
            }
            if (confirmLeave || confirmRestart) {
                AlertDialog(
                    onDismissRequest = { confirmLeave = false; confirmRestart = false; imageToggleFocus.requestFocus() },
                    title = { Text(if (confirmRestart) "Opnieuw beginnen?" else "Terug naar inhoud?") },
                    text = { Text(if (confirmRestart) "Alle antwoorden worden gewist." else "Je voortgang blijft lokaal opgeslagen. Nieuwe inhoud wordt alleen buiten de quiz geladen.") },
                    confirmButton = { Action("Bevestigen", {
                        if (confirmRestart) { state = QuizState(); confirmRestart = false } else leave()
                    }, television = television) },
                    dismissButton = { Action("Annuleren", { confirmLeave = false; confirmRestart = false; imageToggleFocus.requestFocus() }, modifier = Modifier.focusRequester(cancelFocus), television = television) },
                )
            }
        }
    }
}

internal fun Modifier.quizRail(availableWidth: Dp): Modifier =
    width(availableWidth * 0.15f).fillMaxHeight().clipToBounds().padding(4.dp).testTag("quiz-rail")

@Composable
internal fun GlassPanel(lower: ImageBitmap, upper: ImageBitmap, fraction: Float, viewport: Rect, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val shape = MaterialTheme.shapes.large
    Box(modifier.onGloballyPositioned { bounds = it.boundsInRoot() }.shadow(12.dp, shape).clip(shape)) {
        if (viewport.width > 0 && viewport.height > 0) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset { IntOffset((viewport.left - bounds.left).roundToInt(), (viewport.top - bounds.top).roundToInt()) }
                        .requiredSize(with(density) { viewport.width.toDp() }, with(density) { viewport.height.toDp() })
                        .blur(20.dp),
                ) {
                    Image(lower, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth)
                    Image(upper, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth, alpha = fraction)
                }
            }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xAA283A4A), Color(0xC0101925)))))
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0x20FFFFFF), Color.Transparent))))
        Box(Modifier.matchParentSize().border(1.dp, Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x22FFFFFF))), shape))
        Box(Modifier.fillMaxWidth().padding(8.dp)) { content() }
    }
}

@Composable
internal fun Game(snapshot: Snapshot, state: QuizState, update: ((QuizState) -> QuizState) -> Unit, television: Boolean, wide: Boolean, onRestart: () -> Unit, onFinale: (() -> Unit)? = null) {
    val content = snapshot.content
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    val fontSize = if (television) 22.sp else 18.sp
    val scroll = rememberScrollState()
    LaunchedEffect(state.phase, state.answerIds.size) {
        scroll.scrollTo(if (state.phase == Phase.POEM) state.poemScroll else 0)
        delay(80.milliseconds)
        firstFocus.requestFocus()
    }
    if (state.phase == Phase.POEM) {
        LaunchedEffect(scroll.value) { if (state.poemScroll != scroll.value) update { it.copy(poemScroll = scroll.value) } }
    }
    Column(Modifier.fillMaxWidth().remoteNavigation().verticalScroll(scroll).testTag("game-scroll"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (state.phase) {
            Phase.POEM -> {
                Box(
                    Modifier.fillMaxWidth().focusRequester(firstFocus)
                        .scrollKeys(scroll, scope).readingFocus(),
                ) {
                    Text(snapshot.poem, fontSize = fontSize, lineHeight = if (television) 30.sp else 26.sp)
                }
                Action("Start de quiz", { update { it.start() } }, television = television)
            }
            Phase.QUESTION, Phase.FEEDBACK -> {
                val index = if (state.phase == Phase.FEEDBACK) state.answerIds.lastIndex else state.answerIds.size
                val question = content.questions[index]
                Text("Vraag ${index + 1} van ${content.questions.size}", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(question.text, fontSize = fontSize, fontWeight = FontWeight.Bold, modifier = Modifier.scrollKeys(scroll, scope).readingFocus())
                    val rows = question.answers.chunked(if (wide) question.answers.size.coerceAtMost(4) else 1)
                    rows.forEach { row ->
                        if (state.phase == Phase.QUESTION || row.any { it.id == state.answerIds.getOrNull(index) }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEach { answer ->
                                    val answerIndex = question.answers.indexOf(answer)
                                    val selected = state.answerIds.getOrNull(index) == answer.id
                                    Action(
                                        "${answerIndex + 1}. ${answer.text}${if (selected) " (gekozen)" else ""}",
                                        { update { it.answer(content, answer.id) } },
                                        state.phase == Phase.QUESTION,
                                        Modifier.weight(1f).then(if (answerIndex == 0 && state.phase == Phase.QUESTION) Modifier.focusRequester(firstFocus) else Modifier),
                                        television,
                                    )
                                }
                            }
                        }
                    }
                    if (state.phase == Phase.FEEDBACK) {
                        Column(Modifier.fillMaxWidth().scrollKeys(scroll, scope).readingFocus(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (state.lastCorrect(content)) "Goed! Je blijft zoals je bent." else "Helaas! Je wordt een beetje meer kikker.", fontSize = fontSize, fontWeight = FontWeight.Bold)
                            Text("Juiste antwoord: ${question.answers.first { it.id == question.correctAnswerId }.text}", fontSize = 20.sp)
                            if (question.explanation.isNotBlank()) Text(question.explanation, fontSize = 20.sp)
                        }
                    }
                }
                if (state.phase == Phase.FEEDBACK) Action(
                    if (state.answerIds.size == content.questions.size) "Bekijk het resultaat" else "Volgende vraag",
                    {
                        update { it.next(content) }
                        if (state.answerIds.size == content.questions.size) onFinale?.invoke()
                    }, modifier = Modifier.focusRequester(firstFocus), television = television,
                )
            }
            Phase.RESULTS -> {
                val wrong = state.wrongCount(content)
                Column(Modifier.fillMaxWidth().scrollKeys(scroll, scope).readingFocus(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text("${content.questions.size - wrong} van ${content.questions.size} goed", fontSize = if (television) 28.sp else 24.sp, fontWeight = FontWeight.Bold)
                    Text(when (wrong) {
                        0 -> "Alles goed! Geen kikker te bekennen."
                        content.questions.size -> "Alles fout… Kwaak! De verandering is compleet."
                        else -> "Een beetje kikker, maar nog helemaal jezelf."
                    }, fontSize = fontSize)
                }
                Action("Opnieuw spelen", onRestart, modifier = Modifier.focusRequester(firstFocus), television = television)
                if (onFinale != null) Action("Bekijk de finalefilm", onFinale, television = television)
            }
        }
    }
}

@Composable
private fun Modifier.remoteNavigation(): Modifier {
    val focus = LocalFocusManager.current
    return onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) false
        else when (event.key) {
            Key.DirectionDown, Key.DirectionRight -> focus.moveFocus(FocusDirection.Next)
            Key.DirectionUp, Key.DirectionLeft -> focus.moveFocus(FocusDirection.Previous)
            else -> false
        }
    }
}

@Composable
private fun Modifier.readingFocus(): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }
        .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, MaterialTheme.shapes.small)
        .focusable()
}

private fun Modifier.scrollKeys(scroll: ScrollState, scope: CoroutineScope): Modifier = onPreviewKeyEvent { event ->
    val step = (scroll.viewportSize / 3).coerceAtLeast(1)
    if (event.type != KeyEventType.KeyDown) false
    else when (event.key) {
        Key.DirectionDown -> if (scroll.canScrollForward) {
            scope.launch { scroll.scrollTo((scroll.value + step).coerceAtMost(scroll.maxValue)) }
            true
        } else false
        Key.DirectionUp -> if (scroll.canScrollBackward) {
            scope.launch { scroll.scrollTo((scroll.value - step).coerceAtLeast(0)) }
            true
        } else false
        else -> false
    }
}

@Composable
private fun Action(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier, television: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp)
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x55FFFFFF), MaterialTheme.shapes.extraLarge),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0x9923313D), contentColor = Color.White),
    ) {
        Text(label, fontSize = if (television) 18.sp else 14.sp)
    }
}
