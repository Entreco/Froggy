package nl.entreco.xmas

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.entreco.xmas.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AppDependencies(private val store: ContentStore, private val movies: MovieCache) {
    fun create(restored: AppRestoration): AppViewModel {
        val client = contentHttpClient()
        val repository = ContentRepository { url, limit -> client.fetchContent(url, limit) }
        val sessions = SessionRepository(store)
        val bundled = BundledContentSource()
        return AppViewModel(
            ContentLoader(
                remote = { url -> withContext(Dispatchers.Default) { repository.load(url, includeVideo = false) } },
                bundled = bundled::load, bundledMovie = bundled::movie,
                fetchMovie = { client.fetchContent(it, VIDEO_LIMIT) }, movies = movies, sessions = sessions,
            ),
            sessions, restored, closeResources = client::close,
        )
    }
}

@Composable
internal fun rememberAppViewModel(): AppViewModel {
    val store = rememberContentStore()
    val movies = rememberMovieCache()
    val inherited = LocalViewModelStoreOwner.current
    val owner = inherited ?: remember {
        object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
    }
    if (inherited == null) {
        DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    }
    var restoration by rememberSaveable { mutableStateOf(ContentJson.encodeToString(AppRestoration())) }
    val model = viewModel<AppViewModel>(viewModelStoreOwner = owner) {
        AppDependencies(store, movies).create(ContentJson.decodeFromString<AppRestoration>(restoration))
    }
    val state by model.state.collectAsState()
    LaunchedEffect(state) { restoration = ContentJson.encodeToString(model.restoration()) }
    return model
}
