package nl.entreco.xmas.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nl.entreco.xmas.core.*
import nl.entreco.xmas.data.ContentLoader
import nl.entreco.xmas.data.PreparedExperience
import nl.entreco.xmas.data.SessionRepository
import nl.entreco.xmas.data.identity
import nl.entreco.xmas.playback.FinaleController
import nl.entreco.xmas.playback.PlaybackState

internal class AppViewModel(
    private val loader: ContentLoader,
    private val sessions: SessionRepository,
    restored: AppRestoration = AppRestoration(),
    private val closeResources: () -> Unit = {},
    scopeOverride: CoroutineScope? = null,
) : ViewModel() {
    private val scope = scopeOverride ?: viewModelScope
    private val mutable = MutableStateFlow(AppUiState(reducedMotion = restored.reducedMotion))
    val state = mutable.asStateFlow()
    private var quiz = restored.quiz
    private var recovery: AppRestoration? = restored
    var experience: PreparedExperience? = null
        private set
    val finale = FinaleController(scope, onCompleted = { publishQuiz() })

    init {
        scope.launch {
            finale.state.collect { playback ->
                mutable.value = mutable.value.copy(playback = playback)
            }
        }
        scope.launch {
            val snapshotResult = contentAttempt { sessions.snapshot() }
            val sessionResult = contentAttempt { sessions.session() }
            mutable.value = mutable.value.copy(
                error = snapshotResult.exceptionOrNull() ?: sessionResult.exceptionOrNull(),
            )
            recovery = null
            mutable.value = mutable.value.copy(loading = false)
        }
    }

    fun foreground(value: Boolean) = finale.foreground(value)

    fun load() = begin {
        adopt(loader.load(), QuizState())
    }

    private fun begin(action: suspend () -> Unit) {
        if (mutable.value.loading || experience != null) return
        mutable.value = mutable.value.copy(loading = true, error = null)
        scope.launch {
            val result = contentAttempt { action() }
            mutable.value = mutable.value.copy(loading = false, error = result.exceptionOrNull())
        }
    }

    private fun adopt(
        prepared: PreparedExperience,
        restored: QuizState,
        playback: PlaybackState = PlaybackState()
    ) {
        experience = prepared
        quiz = restored
        finale.attach(prepared.player, playback)
        publishQuiz()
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

    fun scroll(value: Int) {
        if (quiz.phase == Phase.POEM) update { it.copy(poemScroll = value) }
    }

    fun replay() {
        if (finale.player == null) return
        mutable.value = mutable.value.copy()
        finale.replay()
    }

    private fun update(reduce: (QuizState) -> QuizState) {
        val next = reduce(quiz)
        if (quiz == next) return
        quiz = next
        publishQuiz()
    }

    private fun publishQuiz() {
        val current = experience ?: return
        mutable.value = mutable.value.copy(
            quiz = quizPresentation(
                current.snapshot,
                quiz,
                finale.player != null
            )
        )
    }

    fun back() {
        when {
            finale.state.value.visible -> finale.hide()
            experience != null -> mutable.value =
                mutable.value.copy()
        }
    }

    fun restoration(): AppRestoration = recovery ?: AppRestoration(
        experience?.snapshot?.identity().orEmpty(),
        quiz,
        mutable.value.reducedMotion,
        finale.state.value,
    )

    override fun onCleared() {
        try {
            finale.release()
        } finally {
            closeResources()
        }
    }
}
