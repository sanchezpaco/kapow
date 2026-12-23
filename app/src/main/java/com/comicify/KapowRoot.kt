package com.comicify

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.comicify.feature.library.domain.LibraryCatalog
import com.comicify.feature.library.domain.LibraryComic
import com.comicify.feature.library.ui.ComicSettingsScreen
import com.comicify.feature.library.ui.CoverPickerScreen
import com.comicify.feature.library.ui.LibraryScreen
import com.comicify.feature.library.ui.LibraryViewModel
import com.comicify.feature.library.ui.ReadingListActions
import com.comicify.feature.library.ui.LocalAnimatedVisibilityScope
import com.comicify.feature.library.ui.LocalSharedTransitionScope
import com.comicify.feature.onboarding.ui.OnboardingScreen
import com.comicify.feature.onboarding.ui.OnboardingViewModel
import com.comicify.feature.reader.ui.ReaderScreen
import com.comicify.feature.reader.ui.StripComic
import com.comicify.feature.review.ui.InAppReviewPrompt
import com.comicify.feature.review.ui.ReviewPromptViewModel
import com.comicify.feature.settings.ui.AppSettingsScreen
import com.comicify.feature.settings.ui.LicencesScreen
import com.comicify.feature.stats.ui.ReadingSessionViewModel
import com.comicify.feature.stats.ui.StatsScreen

private const val SCREEN_FADE_MS = 350
private const val READER_ENTER_SCALE = 0.94f

private data class OpenRequest(val uri: Uri, val comicId: Long?, val initialPage: Int, val ambient: Color?)

private data class SettingsRequest(val comics: List<LibraryComic>, val showDetails: Boolean)

private sealed interface Screen {
    data object Onboarding : Screen
    data object Library : Screen
    data class Settings(val request: SettingsRequest) : Screen
    data class CoverPicker(val comic: LibraryComic) : Screen
    data object Stats : Screen
    data object AppSettings : Screen
    data object Licences : Screen
    data class Reader(val request: OpenRequest) : Screen
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun KapowRoot(initialUri: Uri? = null, initialComicId: Long? = null) {
    val viewModel: LibraryViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onForeground() }
    val onboarding: OnboardingViewModel = hiltViewModel()
    val onboardingSeen by onboarding.seen.collectAsStateWithLifecycle()
    val review: ReviewPromptViewModel = hiltViewModel()
    val sessionRecorder: ReadingSessionViewModel = hiltViewModel()
    LaunchedEffect(viewModel) { viewModel.comicFinished.collect { review.onComicFinished() } }
    InAppReviewPrompt(review)
    var open by remember {
        mutableStateOf(initialUri?.let { OpenRequest(uri = it, comicId = null, initialPage = 0, ambient = null) })
    }
    var requestedComicId by remember { mutableStateOf(initialComicId) }
    LaunchedEffect(state.allComics) {
        val comic = state.allComics.firstOrNull { it.id == requestedComicId } ?: return@LaunchedEffect
        requestedComicId = null
        open = comic.toOpenRequest()
    }
    var settingsOf by remember { mutableStateOf<SettingsRequest?>(null) }
    var coverPickerOf by remember { mutableStateOf<Long?>(null) }
    var statsOpen by remember { mutableStateOf(false) }
    var appSettingsOpen by remember { mutableStateOf(false) }
    var licencesOpen by remember { mutableStateOf(false) }
    val appSettingsScroll = rememberScrollState()
    val seen = onboardingSeen ?: return
    val screen: Screen = open?.let { Screen.Reader(it) }
        ?: if (!seen) Screen.Onboarding
        else settingsOf?.let { Screen.Settings(it) }
        ?: coverPickerOf?.let { id -> state.allComics.firstOrNull { it.id == id } }?.let { Screen.CoverPicker(it) }
        ?: if (statsOpen) Screen.Stats
        else if (licencesOpen) Screen.Licences
        else if (appSettingsOpen) Screen.AppSettings else Screen.Library

    Surface(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background,
    ) {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = screen,
                contentKey = { it.key() },
                transitionSpec = {
                    val enter = fadeIn(tween(SCREEN_FADE_MS)) +
                        if (targetState is Screen.Reader) scaleIn(tween(SCREEN_FADE_MS), initialScale = READER_ENTER_SCALE) else fadeIn()
                    enter togetherWith fadeOut(tween(SCREEN_FADE_MS))
                },
                label = "screen",
            ) { target ->
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides this@SharedTransitionLayout,
                    LocalAnimatedVisibilityScope provides this@AnimatedContent,
                ) {
                    when (target) {
                        Screen.Onboarding -> OnboardingScreen(
                            folderUri = state.folderUri,
                            onFolderPicked = viewModel::onFolderPicked,
                            onFinished = { appSettingsOpen = false; onboarding.finish() },
                        )
                        Screen.Library -> LibraryScreen(
                            state = state,
                            onFolderPicked = viewModel::onFolderPicked,
                            onOpenComic = { open = it.toOpenRequest() },
                            onOpenSettings = { settingsOf = SettingsRequest(comics = it, showDetails = false) },
                            onOpenDetails = { settingsOf = SettingsRequest(comics = listOf(it), showDetails = true) },
                            onChooseCover = { coverPickerOf = it.id },
                            onOpenStats = { statsOpen = true },
                            onOpenAppSettings = { appSettingsOpen = true },
                            onOpenFile = { open = OpenRequest(uri = it, comicId = null, initialPage = 0, ambient = null) },
                            onFilterSelected = viewModel::onFilterSelected,
                            onToggleGrouped = viewModel::onToggleGrouped,
                            onUnshelve = viewModel::onUnshelve,
                            onReshelve = viewModel::onReshelve,
                            onSetRead = viewModel::onSetRead,
                            onUndoSetRead = viewModel::onUndoSetRead,
                            onSetFavorite = viewModel::onSetFavorite,
                            onUndoSetFavorite = viewModel::onUndoSetFavorite,
                            onDeleteComics = viewModel::onDeleteComics,
                            onQueryChanged = viewModel::onQueryChanged,
                            onPresetQuery = viewModel::onPresetQuery,
                            onSortSelected = viewModel::onSortSelected,
                            onOpenSeries = viewModel::onOpenSeries,
                            onToggleSelection = viewModel::onToggleSelection,
                            onSelectRange = viewModel::onSelectRange,
                            onDragSelecting = viewModel::onDragSelecting,
                            onDragHintShown = viewModel::onDragHintShown,
                            onClearSelection = viewModel::onClearSelection,
                            listActions = ReadingListActions(
                                open = viewModel::onOpenList,
                                create = viewModel::onCreateList,
                                rename = viewModel::onRenameList,
                                delete = viewModel::onDeleteList,
                                restore = viewModel::onRestoreList,
                                toggle = viewModel::onToggleInList,
                                remove = viewModel::onRemoveFromList,
                                undoRemove = viewModel::onUndoRemoveFromList,
                                move = viewModel::onMoveInList,
                            ),
                        )
                        is Screen.Settings -> ComicSettingsScreen(
                            comics = target.request.comics,
                            showDetails = target.request.showDetails,
                            onBack = { settingsOf = null },
                        )
                        is Screen.CoverPicker -> CoverPickerScreen(
                            comic = target.comic,
                            onBack = { coverPickerOf = null },
                        )
                        Screen.Stats -> StatsScreen(
                            onBack = { statsOpen = false },
                            onOpenComic = { comic -> statsOpen = false; open = comic.toOpenRequest() },
                        )
                        Screen.AppSettings -> AppSettingsScreen(
                            scanning = state.scanning,
                            scrollState = appSettingsScroll,
                            onFolderPicked = viewModel::onFolderPicked,
                            onRefresh = viewModel::onRefresh,
                            onOpenLicences = { licencesOpen = true },
                            onBack = { appSettingsOpen = false },
                        )
                        Screen.Licences -> LicencesScreen(onBack = { licencesOpen = false })
                        is Screen.Reader -> ReaderSession(target.request) {
                            RecordReadingSession(recorder = sessionRecorder, comicId = target.request.comicId)
                            ReaderScreen(
                                uri = target.request.uri,
                                initialPage = target.request.initialPage,
                                comic = target.request.comicId
                                    ?.let { id -> state.allComics.firstOrNull { it.id == id } }
                                    ?.toStripComic(),
                                nextInSeries = { current ->
                                    LibraryCatalog.nextInSeries(state.allComics, current.id)?.toStripComic()
                                },
                                onPageChanged = { comicId, pageIndex, pageCount, autoplayed ->
                                    comicId?.let {
                                        viewModel.saveProgress(it, pageIndex, pageCount)
                                        sessionRecorder.onPageChanged(it, pageIndex, pageCount, autoplayed)
                                    }
                                },
                                onClose = { open = null; review.onReaderClosed() },
                                onOpenIssue = { issue ->
                                    open = state.allComics.firstOrNull { it.id == issue.id }?.toOpenRequest()
                                },
                                initialAmbient = target.request.ambient,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Screen.key(): Any = when (this) {
    Screen.Onboarding -> "onboarding"
    Screen.Library -> "library"
    is Screen.Settings -> "settings-${request.comics.first().id}"
    is Screen.CoverPicker -> "cover-picker-${comic.id}"
    Screen.Stats -> "stats"
    Screen.AppSettings -> "app-settings"
    Screen.Licences -> "licences"
    is Screen.Reader -> request
}

@Composable
private fun RecordReadingSession(recorder: ReadingSessionViewModel, comicId: Long?) {
    if (comicId == null) return
    DisposableEffect(comicId) {
        recorder.onReaderOpened(comicId)
        onDispose { recorder.onReaderClosed(comicId) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { recorder.onAppStopped() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { recorder.onReaderOpened(comicId) }
}

@Composable
private fun ReaderSession(request: OpenRequest, content: @Composable () -> Unit) {
    val owner = remember(request) {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}

private fun LibraryComic.toStripComic(): StripComic =
    StripComic(id = id, uri = documentUri.toUri(), title = LibraryCatalog.title(series, issueNumber))

private fun LibraryComic.toOpenRequest(): OpenRequest =
    OpenRequest(uri = documentUri.toUri(), comicId = id, initialPage = pageIndex, ambient = coverAmbient?.let { Color(it) })
