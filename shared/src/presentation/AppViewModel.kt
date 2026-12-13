package nl.entreco.xmas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import nl.entreco.xmas.core.*

internal class AppViewModel(
    private val loader: ContentLoader,
    private val sessions: SessionRepository,
    restored: AppRestoration = AppRestoration(),
    private val closeResources: () -> Unit = {},
    scopeOverride: CoroutineScope? = null,
) : ViewModel() {
    private val scope = scopeOverride ?: viewModelScope
    private val mutable = MutableStateFlow(AppUiState(
        url = restored.url, reducedMotion = restored.reducedMotion,
        imageOnly = restored.imageOnly, confirmation = restored.confirmation,
    ))
    val state = mutable.asStateFlow()
    private var quiz = restored.quiz
    private var recovery: AppRestoration? = restored
    private var cached: Snapshot? = null
    private var saved: SavedSession? = null
    var experience: PreparedExperience? = null
        private set
    val finale = FinaleController(scope, onCompleted = { publishQuiz() })
    private val saves = Channel<SavedSession>(Channel.CONFLATED)

    init {
        scope.launch {
            finale.state.collect { playback ->
                mutable.value = mutable.value.copy(playback = playback)
            }
        }
        scope.launch {
            for (session in saves) {
                val result = contentAttempt { sessions.save(session) }
                if (result.isSuccess) {
                    saved = session
                    mutable.value = mutable.value.copy(canResume = true)
                } else mutable.value = mutable.value.copy(
                    notice = Notice(NoticeKind.ProgressSave, failure = result.exceptionOrNull()),
                )
            }
        }
        scope.launch {
            val snapshotResult = contentAttempt { sessions.snapshot() }
            val sessionResult = contentAttempt { sessions.session() }
            cached = snapshotResult.getOrNull()
            saved = sessionResult.getOrNull()
            mutable.value = mutable.value.copy(
                url = restored.url.ifBlank { cached?.url?.takeUnless { it == BUNDLED_URL }.orEmpty() },
                cachedRevision = cached?.content?.revision,
                canResume = saved != null,
                error = snapshotResult.exceptionOrNull() ?: sessionResult.exceptionOrNull(),
            )
            if (restored.identity.isNotEmpty()) {
                val recovery = contentAttempt {
                    val snapshot = cached ?: throw ContentException(FailureReason.MISSING_SESSION)
                    if (snapshot.identity() != restored.identity) throw ContentException(FailureReason.SESSION_MISMATCH)
                    quiz.validated(snapshot.content)
                    adopt(loader.prepare(snapshot, allowDownload = false), restored.quiz, restored.playback)
                }
                mutable.value = mutable.value.copy(
                    error = recovery.exceptionOrNull(),
                    notice = mutable.value.notice ?: if (recovery.isSuccess) Notice(NoticeKind.Restored) else null,
                )
            }
            recovery = null
            mutable.value = mutable.value.copy(loading = false)
        }
    }

    fun editUrl(value: String) { mutable.value = mutable.value.copy(url = value) }
    fun toggleMotion() { mutable.value = mutable.value.copy(reducedMotion = !mutable.value.reducedMotion) }
    fun toggleImageOnly() { mutable.value = mutable.value.copy(imageOnly = !mutable.value.imageOnly) }
    fun confirmRestart() { mutable.value = mutable.value.copy(confirmation = Confirmation.Restart) }
    fun dismissConfirmation() { mutable.value = mutable.value.copy(confirmation = null) }
    fun foreground(value: Boolean) = finale.foreground(value)

    fun load(sample: Boolean = false) = begin {
        adopt(loader.load(mutable.value.url.trim(), sample), QuizState())
    }

    fun openCached(resume: Boolean) = begin {
        val snapshot = cached ?: throw ContentException(FailureReason.MISSING_SESSION)
        val restored = if (resume) (saved ?: throw ContentException(FailureReason.MISSING_SESSION)).restore(snapshot) else QuizState()
        adopt(loader.prepare(snapshot, allowDownload = false), restored)
        if (mutable.value.notice == null) {
            mutable.value = mutable.value.copy(notice = Notice(NoticeKind.Offline, snapshot.content.revision))
        }
    }

    private fun begin(action: suspend () -> Unit) {
        if (mutable.value.loading || experience != null) return
        mutable.value = mutable.value.copy(loading = true, error = null, notice = null)
        scope.launch {
            val result = contentAttempt { action() }
            mutable.value = mutable.value.copy(loading = false, error = result.exceptionOrNull())
        }
    }

    private fun adopt(prepared: PreparedExperience, restored: QuizState, playback: PlaybackState = PlaybackState()) {
        experience = prepared
        cached = prepared.snapshot
        quiz = restored
        finale.attach(prepared.player, playback)
        mutable.value = mutable.value.copy(
            cachedRevision = prepared.snapshot.content.revision,
            notice = prepared.saveFailure?.let { Notice(NoticeKind.SnapshotSave, failure = it) },
        )
        publishQuiz()
        persist()
    }

    fun start() = update { it.start() }
    fun answer(questionId: String, answerId: String) {
        val content = experience?.snapshot?.content ?: return
        if (content.questions.getOrNull(quiz.answerIds.size)?.id != questionId) return
        update { it.answer(content, answerId) }
    }
    fun next() {
        val content = experience?.snapshot?.content ?: return
        val previous = quiz.phase
        update { it.next(content) }
        if (previous == Phase.FEEDBACK && quiz.phase == Phase.RESULTS) replay()
    }
    fun scroll(value: Int) { if (quiz.phase == Phase.POEM) update { it.copy(poemScroll = value) } }
    fun replay() {
        if (finale.player == null) return
        mutable.value = mutable.value.copy(imageOnly = false)
        finale.replay()
    }

    private fun update(reduce: (QuizState) -> QuizState) {
        val next = reduce(quiz)
        if (quiz == next) return
        quiz = next
        publishQuiz()
        persist()
    }

    private fun publishQuiz() {
        val current = experience ?: return
        mutable.value = mutable.value.copy(quiz = quizPresentation(current.snapshot, quiz, finale.player != null))
    }

    private fun persist() {
        val snapshot = experience?.snapshot ?: return
        saves.trySend(SavedSession(snapshot.url, snapshot.content.contentId, snapshot.content.revision, quiz))
    }

    fun back() {
        when {
            mutable.value.confirmation != null -> dismissConfirmation()
            finale.state.value.visible -> finale.hide()
            mutable.value.imageOnly -> toggleImageOnly()
            experience != null -> mutable.value = mutable.value.copy(confirmation = Confirmation.Leave)
        }
    }

    fun requestLeave() { mutable.value = mutable.value.copy(confirmation = Confirmation.Leave) }

    fun confirm() {
        when (mutable.value.confirmation) {
            Confirmation.Restart -> { quiz = QuizState(); publishQuiz(); persist() }
            Confirmation.Leave -> {
                finale.hide()
                finale.release()
                experience = null
                mutable.value = mutable.value.copy(quiz = null, imageOnly = false, notice = null, error = null)
            }
            null -> return
        }
        dismissConfirmation()
    }

    fun restoration(): AppRestoration = recovery ?: AppRestoration(
        mutable.value.url, experience?.snapshot?.identity().orEmpty(), quiz,
        mutable.value.reducedMotion, mutable.value.imageOnly, mutable.value.confirmation, finale.state.value,
    )

    override fun onCleared() {
        try {
            finale.release()
        } finally {
            saves.close()
            closeResources()
        }
    }
}
