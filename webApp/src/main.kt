package nl.entreco.xmas.web

import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.suspendCancellableCoroutine
import io.ktor.client.request.get
import io.ktor.client.plugins.timeout
import io.ktor.client.statement.bodyAsBytes
import nl.entreco.xmas.core.*
import org.w3c.dom.*
import org.w3c.dom.events.KeyboardEvent
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag
import org.w3c.dom.url.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.io.encoding.Base64

private fun node(tag: String, text: String = "", css: String = ""): HTMLElement =
    (document.createElement(tag) as HTMLElement).also { it.textContent = text; it.className = css }

private fun button(text: String, enabled: Boolean = true, action: () -> Unit): HTMLButtonElement =
    (node("button", text) as HTMLButtonElement).also {
        it.type = "button"
        it.disabled = !enabled
        it.setAttribute("data-focus", text)
        it.onclick = { action(); null }
    }

private fun utilityButton(label: String, icon: String, action: () -> Unit): HTMLButtonElement =
    button("", action = action).also {
        it.className = "utility-button"
        it.setAttribute("aria-label", label)
        it.setAttribute("title", label)
        it.setAttribute("data-focus", label)
        val svg = document.createElementNS("http://www.w3.org/2000/svg", "svg")
        svg.setAttribute("viewBox", "0 0 24 24")
        svg.setAttribute("aria-hidden", "true")
        val use = document.createElementNS("http://www.w3.org/2000/svg", "use")
        use.setAttribute("href", "utility-icons.svg#$icon")
        svg.appendChild(use)
        it.appendChild(svg)
    }

private fun imageUrl(encoded: String): String =
    "data:image/${if (Base64.decode(encoded)[0] == 137.toByte()) "png" else "jpeg"};base64,$encoded"

private fun failureMessage(error: Throwable): String {
    val failure = error.toContentFailure()
    return when (failure.reason) {
        FailureReason.UNKNOWN -> "Er is iets misgegaan. Probeer het opnieuw."
        FailureReason.INVALID_URL -> "Ongeldige URL."
        FailureReason.HTTPS_REQUIRED -> "Gebruik een volledige HTTPS-URL."
        FailureReason.URL_CREDENTIALS -> "Gebruik geen inloggegevens in een URL."
        FailureReason.EMPTY_CONTENT_URL -> "Een inhouds-URL is leeg."
        FailureReason.UNSUPPORTED_VERSION -> "Deze inhoudsversie wordt niet ondersteund."
        FailureReason.MISSING_CONTENT_IDENTITY -> "Inhoud-ID en revisie zijn verplicht."
        FailureReason.MISSING_TITLE -> "De titel ontbreekt."
        FailureReason.QUESTION_COUNT -> "Gebruik 1 tot 100 vragen."
        FailureReason.DUPLICATE_QUESTION_ID -> "Vraag-ID's moeten uniek zijn."
        FailureReason.INVALID_QUESTION -> "Een vraag mist een ID of tekst."
        FailureReason.ANSWER_COUNT -> "Elke vraag heeft 2 tot 8 antwoorden nodig."
        FailureReason.INVALID_ANSWER -> "Een antwoord is leeg."
        FailureReason.DUPLICATE_ANSWER_ID -> "Antwoord-ID's moeten uniek zijn."
        FailureReason.INVALID_CORRECT_ANSWER -> "Een vraag mist een geldig juist antwoord."
        FailureReason.BACKGROUND_COUNT -> "Gebruik 2 tot 12 achtergrondbeelden."
        FailureReason.EMPTY_POEM -> "Het gedicht is leeg."
        FailureReason.INVALID_POEM -> "Het gedicht is leeg of te groot."
        FailureReason.MISSING_IMAGES -> "Achtergrondbeelden ontbreken."
        FailureReason.IMAGE_TOO_LARGE -> "Een achtergrondbeeld is te groot."
        FailureReason.INVALID_IMAGE -> "Een achtergrondbeeld is ongeldig of te groot. Gebruik PNG/JPEG, maximaal 8192 pixels per zijde en 32 megapixels."
        FailureReason.IMAGE_DIMENSIONS -> "Een achtergrondbeeld heeft ongeldige afmetingen."
        FailureReason.TOTAL_IMAGE_SIZE -> "De achtergrondbeelden zijn samen groter dan 24 MiB."
        FailureReason.TOTAL_IMAGE_PIXELS -> "Achtergrondbeelden bevatten samen meer dan 32 megapixels. Gebruik kleinere beelden."
        FailureReason.INVALID_VIDEO -> "De finalefilm is geen geldig MP4-bestand of is groter dan 96 MiB."
        FailureReason.VIDEO_TOO_LARGE -> "De finalefilm is te groot (maximaal 96 MiB)."
        FailureReason.VIDEO_MISMATCH -> "De vooraf geladen finalefilm ontbreekt of hoort niet bij deze inhoud."
        FailureReason.SESSION_MISMATCH -> "De opgeslagen sessie hoort bij een andere inhoudsrevisie."
        FailureReason.INVALID_PROGRESS -> "Ongeldige opgeslagen voortgang."
        FailureReason.INVALID_SAVED_ANSWERS -> "De opgeslagen antwoorden passen niet bij deze inhoud."
        FailureReason.INVALID_PHASE -> "De opgeslagen fase past niet bij deze voortgang."
        FailureReason.UNKNOWN_ANSWER -> "Onbekend antwoord."
        FailureReason.HTTP_ERROR -> "Download mislukt: HTTP ${failure.arguments.firstOrNull().orEmpty()}."
        FailureReason.CONTENT_TOO_LARGE -> "Een inhoudsbestand overschrijdt de toegestane grootte."
        FailureReason.VIDEO_PLAYBACK -> "Finalefilm afspelen mislukt. Gebruik H.264/AAC in MP4."
        FailureReason.VIDEO_PREPARATION -> "De finalefilm kan niet worden voorbereid. Gebruik MP4 met H.264/AAC."
        FailureReason.MOVIE_STORAGE -> "Filmopslag mislukt."
        FailureReason.MISSING_SESSION -> "Er is geen opgeslagen sessie."
    }
}

private suspend fun checkImage(source: String): Pair<Int, Int> = suspendCoroutine { continuation ->
    val image = document.createElement("img") as HTMLImageElement
    image.onload = {
        if (image.naturalWidth in 1..8192 && image.naturalHeight in 1..8192 &&
            image.naturalWidth.toDouble() * image.naturalHeight <= 32_000_000) continuation.resume(image.naturalWidth to image.naturalHeight)
        else continuation.resumeWithException(ContentException(FailureReason.IMAGE_DIMENSIONS))
        null
    }
    image.onerror = { _, _, _, _, _ ->
        continuation.resumeWithException(ContentException(FailureReason.INVALID_IMAGE))
    }
    image.src = source
}

private class BrowserApp {
    private val scope = MainScope()
    private val store = BrowserStore()
    private val client = contentHttpClient()
    private val repository = ContentRepository { url, limit -> client.fetchContent(url, limit) }
    private var snapshot: Snapshot? = null
    private var cached: Snapshot? = null
    private var saved: SavedSession? = null
    private var state = QuizState()
    private var busy = true
    private var error: String? = null
    private var notice: String? = null
    private var reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches
    private var imageOnly = false
    private var url = ""
    private var imageUrls = emptyList<String>()
    private var displayedProgress = 0f
    private var animation: Int? = null
    private var renderedState = ""
    private var confirmation: (() -> Unit)? = null
    private var confirmationTitle = ""
    private var confirmationFocus: String? = null
    private var video: HTMLVideoElement? = null
    private var videoUrl: String? = null
    private var finaleVisible = false
    private var resumeMovie = false
    private var movieError: String? = null
    private val firstImage = node("img", css = "background") as HTMLImageElement
    private val secondImage = node("img", css = "background") as HTMLImageElement
    private val feedbackLayer = node("div", css = "feedback-layer")
    private val content = node("main", css = "content")

    fun start() {
        firstImage.alt = ""
        secondImage.alt = ""
        val root = document.getElementById("app") ?: error("App-container ontbreekt.")
        root.appendChild(firstImage)
        root.appendChild(secondImage)
        root.appendChild(feedbackLayer)
        root.appendChild(node("div", css = "scrim"))
        root.appendChild(content)
        document.addEventListener("keydown", { event ->
            val key = event as KeyboardEvent
            if (key.repeat && key.key in listOf("Enter", " ")) key.preventDefault()
            if (!key.repeat && finaleVisible && key.key in listOf("MediaPlayPause", "MediaPause", "MediaPlay")) {
                key.preventDefault()
                if (key.key == "MediaPause" || video?.paused == false) { video?.pause(); render() } else playMovie()
            }
            if (key.key in listOf("ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight")) {
                navigate(key)
            } else if (!key.repeat && key.key in listOf("Escape", "BrowserBack", "GoBack")) {
                key.preventDefault()
                if (confirmation != null) {
                    dismissConfirmation()
                } else if (finaleVisible) {
                    finishMovie()
                } else if (document.asDynamic().fullscreenElement != null) {
                    document.asDynamic().exitFullscreen()
                } else if (imageOnly) {
                    imageOnly = false
                    render()
                } else if (snapshot != null) {
                    confirm("Terug naar inhoud? Je voortgang blijft lokaal opgeslagen.") {
                        snapshot = null
                    }
                }
            } else if (!key.repeat && key.key in listOf("Select", "Accept")) {
                val active = document.activeElement
                if (active is HTMLButtonElement && !active.disabled) {
                    key.preventDefault()
                    active.click()
                }
            }
        })
        window.addEventListener("beforeunload", { event ->
            if (snapshot != null && state.phase != Phase.POEM && state.phase != Phase.RESULTS) {
                event.preventDefault()
                event.asDynamic().returnValue = ""
            }
        })
        document.addEventListener("visibilitychange", {
            if (document.asDynamic().hidden == true && finaleVisible) {
                resumeMovie = video?.paused == false
                video?.pause()
            } else if (finaleVisible && resumeMovie) {
                resumeMovie = false
                playMovie()
            }
        })
        render()
        scope.launch {
            val result = contentAttempt { store.readSnapshot()?.let { ContentJson.decodeFromString<Snapshot>(it).validated() } }
            cached = result.getOrNull()
            val sessionResult = contentAttempt { store.readSession()?.let { ContentJson.decodeFromString<SavedSession>(it) } }
            saved = sessionResult.getOrNull()
            error = (result.exceptionOrNull() ?: sessionResult.exceptionOrNull())?.let { "Browseropslag lezen mislukt: ${failureMessage(it)}" }
            url = cached?.url?.takeUnless { it.contains("example.invalid") }.orEmpty()
            val query = window.location.search.removePrefix("?").split("&").firstOrNull { it.startsWith("content=") }
            if (query != null) {
                val raw = query.substringAfter("=")
                val decoded = contentAttempt { decodeQuery(raw) }
                decoded.getOrNull()?.let { url = it }
                decoded.exceptionOrNull()?.let { error = "Ongeldige inhoudsparameter: ${failureMessage(it)}" }
            }
            busy = false
            render()
        }
    }

    private fun releaseMovie() {
        video?.let { it.pause(); it.removeAttribute("src"); it.load(); it.parentNode?.removeChild(it) }
        video = null
        videoUrl?.let { URL.revokeObjectURL(it) }
        videoUrl = null
        finaleVisible = false
        movieError = null
    }

    private suspend fun preloadMovie(value: Snapshot) {
        releaseMovie()
        val bytes = value.videoBytes() ?: return
        val movie = document.createElement("video") as HTMLVideoElement
        movie.className = "finale-video"
        movie.preload = "auto"
        movie.setAttribute("playsinline", "")
        movie.setAttribute("aria-label", "Finalefilm")
        val objectUrl = URL.createObjectURL(Blob(arrayOf(bytes.asDynamic()), BlobPropertyBag(type = "video/mp4")))
        video = movie
        videoUrl = objectUrl
        document.getElementById("app")!!.appendChild(movie)
        try {
            withTimeout(30_000) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    movie.onloadeddata = {
                        if (continuation.isActive) continuation.resume(Unit)
                        null
                    }
                    movie.onerror = { _, _, _, _, _ ->
                        if (continuation.isActive) continuation.resumeWithException(ContentException(FailureReason.VIDEO_PREPARATION))
                    }
                    movie.src = objectUrl
                    movie.load()
                }
            }
            movie.onloadeddata = null
            movie.onerror = { _, _, _, _, _ ->
                movieError = "Finalefilm afspelen mislukt (mediacode ${movie.error?.code})."
                render()
            }
            movie.onended = { finishMovie(); null }
            movie.onplay = { if (finaleVisible) render(); null }
            movie.onpause = { if (finaleVisible && document.asDynamic().hidden != true) render(); null }
        } catch (error: Exception) {
            releaseMovie()
            throw error
        }
    }

    private fun playMovie() {
        val movie = video ?: return
        movieError = null
        val promise = movie.asDynamic().play() as kotlin.js.Promise<Unit>
        scope.launch {
            val result = contentAttempt { promise.await() }
            if (result.isFailure) {
                movieError = "Afspelen starten lukt niet. Druk op Afspelen om de film met geluid te starten."
                render()
            }
        }
    }

    private fun startMovie() {
        val movie = video ?: return
        movie.currentTime = 0.0
        finaleVisible = true
        imageOnly = false
        render()
        playMovie()
    }

    private fun finishMovie() {
        finaleVisible = false
        video?.pause()
        render()
    }

    private fun focusables(root: HTMLElement): List<HTMLElement> {
        val nodes = root.querySelectorAll("button:not(:disabled), input:not(:disabled), [tabindex='0']")
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? HTMLElement }
            .filter { it.getBoundingClientRect().height > 0 && it.closest("[hidden]") == null }
    }

    private fun navigate(key: KeyboardEvent) {
        val root = (content.querySelector("[role='dialog']") as? HTMLElement) ?: content
        val active = document.activeElement as? HTMLElement
        // Preserve caret movement and native editing in the URL field.
        if (active is HTMLInputElement && key.key in listOf("ArrowLeft", "ArrowRight")) return
        val forward = key.key in listOf("ArrowDown", "ArrowRight")
        val items = focusables(root)
        if (items.isEmpty()) return
        key.preventDefault()
        if (active != null && active.getAttribute("data-reading") != null && key.key in listOf("ArrowUp", "ArrowDown")) {
            var scroller: HTMLElement? = active
            while (scroller != null && scroller.scrollHeight <= scroller.clientHeight) scroller = scroller.parentElement as? HTMLElement
            if (scroller != null) {
                val rect = active.getBoundingClientRect()
                val viewport = scroller.getBoundingClientRect()
                val distance = if (scroller == active) {
                    if (forward) scroller.scrollHeight - scroller.clientHeight - scroller.scrollTop else scroller.scrollTop
                } else if (forward) rect.bottom - viewport.bottom else viewport.top - rect.top
                if (distance > 1) {
                    scroller.scrollTop += (if (forward) 1 else -1) * minOf(distance, scroller.clientHeight / 3.0)
                    return
                }
            }
        }
        val index = items.indexOf(active)
        val next = if (index < 0) 0 else (index + if (forward) 1 else -1).coerceIn(0, items.lastIndex)
        items[next].focus()
        items[next].asDynamic().scrollIntoView(js("({block: 'nearest', inline: 'nearest'})"))
    }

    private fun reading(tag: String, text: String = "", css: String): HTMLElement = node(tag, text, css).also {
        it.tabIndex = 0
        it.setAttribute("data-reading", "")
        it.setAttribute("data-focus", css)
    }

    private fun confirm(title: String, action: () -> Unit) {
        confirmationFocus = (document.activeElement as? HTMLElement)?.getAttribute("data-focus")
        confirmationTitle = title
        confirmation = action
        render()
    }

    private fun dismissConfirmation() {
        confirmation = null
        render()
        focusables(content).firstOrNull { it.getAttribute("data-focus") == confirmationFocus }?.focus()
    }

    private fun confirmationDialog() {
        val action = confirmation ?: return
        val overlay = node("div", css = "dialog-overlay")
        val dialog = node("section", css = "panel dialog")
        dialog.setAttribute("role", "dialog")
        dialog.setAttribute("aria-modal", "true")
        dialog.setAttribute("aria-label", confirmationTitle)
        dialog.appendChild(node("h2", confirmationTitle))
        val cancel = button("Annuleren") { dismissConfirmation() }
        dialog.appendChild(cancel)
        dialog.appendChild(button("Bevestigen") {
            confirmation = null
            action()
            render()
        })
        dialog.onkeydown = { event ->
            val key = event
            if (key.key == "Tab") {
                key.preventDefault()
                val items = focusables(dialog)
                val index = items.indexOf(document.activeElement)
                items[(index + if (key.shiftKey) items.size - 1 else 1) % items.size].focus()
            }
            null
        }
        overlay.appendChild(dialog)
        content.appendChild(overlay)
        cancel.focus()
    }

    private suspend fun open(value: Snapshot, restored: QuizState = QuizState(), message: String? = null) {
        value.validated()
        restored.validated(value.content)
        val urls = value.images.map(::imageUrl)
        urls.forEach { checkImage(it) }
        preloadMovie(value)
        val cacheResult = contentAttempt { store.writeSnapshot(ContentJson.encodeToString(value)) }
        notice = cacheResult.exceptionOrNull()?.let { "Offline opslaan mislukt: ${failureMessage(it)}" } ?: message
        snapshot = value
        cached = value
        imageUrls = urls
        state = restored
        displayedProgress = stageProgress(restored.progress(value.content), imageUrls.size)
        persist()
    }

    private fun persist() {
        val current = snapshot ?: return
        val session = SavedSession(current.url, current.content.contentId, current.content.revision, state)
        scope.launch {
            val result = contentAttempt { store.writeSession(ContentJson.encodeToString(session)) }
            if (result.isFailure) {
                notice = "Voortgang opslaan mislukt: ${failureMessage(result.exceptionOrNull()!!)}"
                render()
            } else saved = session
        }
    }

    private fun change(value: QuizState) {
        state = value
        persist()
        render()
    }

    private fun load(sample: Boolean) {
        if (busy || snapshot != null) return
        busy = true
        error = null
        render()
        scope.launch {
            val result = contentAttempt {
                val value = if (sample) {
                    val manifest = sampleBytes("manifest.json").decodeToString()
                    val source = ContentJson.decodeFromString<QuizContent>(manifest)
                    val content = source.validated("https://example.invalid/sample/manifest.json")
                    Snapshot(
                        "https://example.invalid/sample/manifest.json", content,
                        sampleBytes(source.poemUrl.removePrefix("./")).decodeToString(),
                        source.backgrounds.stages.map { Base64.encode(sampleBytes(it.removePrefix("./"))) },
                        source.finaleVideoUrl?.let { Base64.encode(sampleBytes(it.removePrefix("./"), VIDEO_LIMIT)) },
                    )
                } else repository.load(url.trim())
                open(value)
            }
            error = result.exceptionOrNull()?.let { "Inhoud laden mislukt: ${failureMessage(it)}" }
            busy = false
            render()
        }
    }

    private fun offline(resume: Boolean) {
        if (busy || snapshot != null) return
        val value = cached ?: return
        busy = true
        error = null
        render()
        scope.launch {
            val result = contentAttempt {
                val restored = if (resume) (saved ?: throw ContentException(FailureReason.MISSING_SESSION)).restore(value) else QuizState()
                open(value, restored, "Offline inhoud, revisie ${value.content.revision}.")
            }
            error = result.exceptionOrNull()?.let(::failureMessage)
            busy = false
            render()
        }
    }

    private fun background(value: Snapshot?) {
        animation?.let(window::cancelAnimationFrame)
        if (value == null) {
            firstImage.style.display = "none"
            secondImage.style.display = "none"
            feedbackLayer.className = "feedback-layer"
            return
        }
        firstImage.style.display = "block"
        secondImage.style.display = "block"
        val start = displayedProgress
        val target = stageProgress(state.progress(value.content), imageUrls.size)
        val startedAt = window.performance.now()
        fun frame(time: Double) {
            val fraction = if (reducedMotion) 1f else ((time - startedAt) / 1400).toFloat().coerceIn(0f, 1f)
            displayedProgress = start + (target - start) * fraction
            val blend = imageBlend(displayedProgress.coerceIn(0f, 1f), imageUrls.size)
            if (firstImage.getAttribute("src") != imageUrls[blend.lower]) firstImage.src = imageUrls[blend.lower]
            if (secondImage.getAttribute("src") != imageUrls[blend.upper]) secondImage.src = imageUrls[blend.upper]
            secondImage.style.opacity = blend.fraction.toString()
            if (fraction < 1f && start != target) animation = window.requestAnimationFrame(::frame)
        }
        frame(startedAt)
        feedbackLayer.className = "feedback-layer" + if (state.phase == Phase.FEEDBACK && !imageOnly) {
            if (state.lastCorrect(value.content)) " correct" else " wrong"
        } else ""
    }

    private fun render() {
        val focus = (document.activeElement as? HTMLElement)?.getAttribute("data-focus")
        val stateKey = "${snapshot?.url}|${state.phase}|${state.answerIds.size}|$imageOnly"
        val restoreFocus = stateKey == renderedState
        val railScroll = (content.querySelector(".rail") as? HTMLElement)?.scrollTop ?: 0.0
        while (content.firstChild != null) content.removeChild(content.firstChild!!)
        val current = snapshot
        content.className = if (current == null) "content" else "content playing" + if (imageOnly) " image-only" else ""
        background(current)
        video?.classList?.toggle("visible", finaleVisible)
        if (finaleVisible) {
            content.className = "content playing finale"
            val rail = node("div", css = "rail")
            movieError?.let { rail.appendChild(reading("p", it, "error").also { it.setAttribute("role", "alert") }) }
            val toggle = button(if (video?.paused == false) "Pauzeren" else "Afspelen") {
                if (video?.paused == false) video?.pause() else playMovie()
            }
            rail.appendChild(toggle)
            rail.appendChild(button("Film opnieuw") { startMovie() })
            rail.appendChild(button("Naar resultaat") { finishMovie() })
            content.appendChild(rail)
            toggle.focus()
            renderedState = "$stateKey|finale"
            return
        }
        val header = node("header", css = "header")
        if (current == null) header.appendChild(node("h1", "Froggy"))
        if (!imageOnly && document.documentElement?.asDynamic()?.requestFullscreen != null) header.appendChild(utilityButton("Volledig scherm", "fullscreen") { fullscreen() })
        if (current != null) header.appendChild(utilityButton(if (imageOnly) "Toon quiz" else "Alleen beeld", if (imageOnly) "quiz" else "image") {
            imageOnly = !imageOnly
            render()
            if (imageOnly) (content.querySelector(".header button") as HTMLElement?)?.focus()
        })
        if (current != null && !imageOnly) header.appendChild(utilityButton("Inhoud", "content") {
            confirm("Terug naar inhoud? Je voortgang blijft lokaal opgeslagen.") {
                snapshot = null
                releaseMovie()
            }
        })
        val rail = if (current == null) content else node("div", css = "rail").also { content.appendChild(it) }
        rail.appendChild(header)
        error?.let { rail.appendChild(reading("p", it, "error").also { p -> p.setAttribute("role", "alert") }) }
        if (!imageOnly) {
            notice?.let { rail.appendChild(reading("p", it, "notice")) }
            if (current == null) setup() else game(current, rail)
        }
        if (imageOnly) focusables(rail).firstOrNull()?.focus()
        if (current == null && !busy) focusables(content).firstOrNull { it.getAttribute("data-focus") == "Voorbeeld spelen" }?.focus()
        if (restoreFocus && focus != null) {
            rail.scrollTop = railScroll
            focusables(content).firstOrNull { it.getAttribute("data-focus") == focus }?.focus()
        }
        renderedState = stateKey
        confirmationDialog()
    }

    private fun setup() {
        val panel = node("section", css = "panel setup")
        panel.appendChild(node("h2", "Een gedicht, een quiz en een winterse verrassing."))
        panel.appendChild(node("p", "Laad HTTPS-inhoud of speel met de meegeleverde beelden."))
        val label = node("label", "URL van manifest.json")
        label.setAttribute("for", "content-url")
        val input = node("input") as HTMLInputElement
        input.id = "content-url"
        input.setAttribute("data-focus", "content-url")
        input.type = "url"
        input.value = url
        input.disabled = busy
        input.placeholder = "https://jouw-site.nl/manifest.json"
        input.oninput = { url = input.value; null }
        panel.appendChild(label)
        panel.appendChild(input)
        panel.appendChild(button("Inhoud laden", !busy) { url = input.value; load(false) })
        panel.appendChild(button("Voorbeeld spelen", !busy) { load(true) })
        cached?.let {
            panel.appendChild(button("Offline spelen (${it.content.revision})", !busy) { offline(false) })
            if (saved != null) panel.appendChild(button("Opgeslagen quiz hervatten", !busy) { offline(true) })
        }
        panel.appendChild(button(if (reducedMotion) "Animatie inschakelen" else "Minder beweging", !busy) {
            reducedMotion = !reducedMotion
            render()
        })
        if (busy) panel.appendChild(node("p", "Gedicht, beelden en finalefilm vooraf laden…").also { it.setAttribute("role", "status") })
        content.appendChild(panel)
    }

    private fun game(current: Snapshot, rail: HTMLElement) {
        val panel = node("section", css = "panel game")
        var initialFocus: HTMLElement? = null
        when (state.phase) {
            Phase.POEM -> {
                val poem = reading("div", current.poem, "poem")
                poem.setAttribute("aria-label", "Gedicht")
                poem.onscroll = { state = state.copy(poemScroll = poem.scrollTop.toInt()); persist(); null }
                panel.appendChild(poem)
                panel.appendChild(button("Start de quiz") { change(state.start()) })
                rail.appendChild(panel)
                poem.scrollTop = state.poemScroll.toDouble()
                initialFocus = poem
            }
            Phase.QUESTION, Phase.FEEDBACK -> {
                val index = if (state.phase == Phase.FEEDBACK) state.answerIds.lastIndex else state.answerIds.size
                val question = current.content.questions[index]
                panel.appendChild(node("p", "Vraag ${index + 1} van ${current.content.questions.size}", "question-counter"))
                if (state.phase == Phase.QUESTION) panel.appendChild(reading("h2", question.text, "question-text"))
                val answers = node("div", css = "answers")
                question.answers.forEachIndexed { answerIndex, answer ->
                    val selected = state.answerIds.getOrNull(index) == answer.id
                    val choice = button("${answerIndex + 1}. ${answer.text}${if (selected) " (gekozen)" else ""}", state.phase == Phase.QUESTION) {
                        change(state.answer(current.content, answer.id))
                    }
                    if (state.phase == Phase.FEEDBACK) {
                        choice.hidden = !selected
                        if (selected) choice.className = "answer-selected " + if (state.lastCorrect(current.content)) "correct" else "wrong"
                    }
                    if (answerIndex == 0 && state.phase == Phase.QUESTION) initialFocus = choice
                    answers.appendChild(choice)
                }
                panel.appendChild(answers)
                if (state.phase == Phase.FEEDBACK) {
                    val result = reading("div", css = "feedback " + if (state.lastCorrect(current.content)) "correct" else "wrong")
                    result.setAttribute("role", "status")
                    result.setAttribute("aria-live", "polite")
                    result.appendChild(node("h2", if (state.lastCorrect(current.content)) "Goed! Je blijft zoals je bent." else "Helaas! Je wordt een beetje meer kikker."))
                    result.appendChild(node("p", "Juiste antwoord: ${question.answers.first { it.id == question.correctAnswerId }.text}", "correct-answer"))
                    if (question.explanation.isNotBlank()) result.appendChild(node("p", question.explanation))
                    panel.appendChild(result)
                    val next = button(if (state.answerIds.size == current.content.questions.size) "Bekijk het resultaat" else "Volgende vraag") {
                        change(state.next(current.content))
                        if (state.phase == Phase.RESULTS && video != null) startMovie()
                    }
                    next.className = "feedback-next"
                    rail.appendChild(panel)
                    rail.appendChild(next)
                    initialFocus = next
                }
            }
            Phase.RESULTS -> {
                val wrong = state.wrongCount(current.content)
                val result = reading("div", css = "result-text")
                result.appendChild(node("h2", "${current.content.questions.size - wrong} van ${current.content.questions.size} goed"))
                result.appendChild(node("p", when (wrong) {
                    0 -> "Alles goed! Geen kikker te bekennen."
                    current.content.questions.size -> "Alles fout… Kwaak! De verandering is compleet."
                    else -> "Een beetje kikker, maar nog helemaal jezelf."
                }))
                panel.appendChild(result)
                val restart = button("Opnieuw spelen") {
                    confirm("Opnieuw beginnen? Alle antwoorden worden gewist.") { state = QuizState(); persist() }
                }
                panel.appendChild(restart)
                if (video != null) panel.appendChild(button("Bekijk de finalefilm") { startMovie() })
                initialFocus = restart
            }
        }
        if (panel.parentElement == null) rail.appendChild(panel)
        initialFocus?.focus()
    }

    private fun fullscreen() {
        scope.launch {
            val result = contentAttempt {
                val promise = document.documentElement?.asDynamic()?.requestFullscreen()
                if (promise != null) (promise as kotlin.js.Promise<Unit>).awaitFullscreen()
            }
            if (result.isFailure) { error = "Volledig scherm is niet beschikbaar."; render() }
        }
    }
}

private external fun decodeURIComponent(value: String): String
private fun decodeQuery(value: String): String = decodeURIComponent(value.replace("+", " "))

private suspend fun kotlin.js.Promise<Unit>.awaitFullscreen() = await()

private suspend fun sampleBytes(path: String, limit: Int = IMAGE_LIMIT): ByteArray {
    val client = contentHttpClient()
    return try {
        val source = "${window.location.href.substringBefore('?').substringBeforeLast('/')}/sample/$path"
        val response = client.getSample(source, limit)
        response
    } finally {
        client.close()
    }
}

private suspend fun io.ktor.client.HttpClient.getSample(url: String, limit: Int): ByteArray {
    val response = get(url) {
        if (limit == VIDEO_LIMIT) timeout { requestTimeoutMillis = 180_000 }
    }
    if (response.status.value != 200) throw ContentException(FailureReason.HTTP_ERROR, response.status.value.toString())
    return response.bodyAsBytes().also { if (it.size > limit) throw ContentException(FailureReason.CONTENT_TOO_LARGE) }
}

fun main() = BrowserApp().start()
