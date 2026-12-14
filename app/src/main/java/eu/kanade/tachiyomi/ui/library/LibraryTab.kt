package eu.kanade.tachiyomi.ui.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.domain.manga.interactor.MergeLibraryEntries
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.library.DeleteLibraryMangaDialog
import eu.kanade.presentation.library.LibraryDuplicatesRoute
import eu.kanade.presentation.library.LibrarySettingsDialog
import eu.kanade.presentation.library.OrganizeByTagDialog
import eu.kanade.presentation.library.components.LibraryContent
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.LibraryToolbarTitle
import eu.kanade.presentation.library.components.MergeFinishedDialog
import eu.kanade.presentation.library.components.SyncFavoritesConfirmDialog
import eu.kanade.presentation.library.components.SyncFavoritesProgressDialog
import eu.kanade.presentation.library.components.SyncFavoritesWarningDialog
import eu.kanade.presentation.manga.components.LibraryBottomActionMenu
import eu.kanade.presentation.more.onboarding.GETTING_STARTED_URL
import eu.kanade.tachiyomi.data.library.LibraryUpdateWorker
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.ui.favourites.FavouritesTitlesRoute
import eu.kanade.tachiyomi.ui.home.ShowBottomNavEvent
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import exh.favorites.FavoritesSyncStatus
import exh.recs.RecommendsArgs
import exh.recs.RecommendsRoute
import exh.recs.batch.RecommendationSearchBottomSheetDialog
import exh.recs.batch.RecommendationSearchProgressDialog
import exh.recs.batch.SearchStatus
import exh.source.MERGED_SOURCE_ID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.MigrationConfigRoute
import mihon.core.navigation.SmartSearchConfig
import mihon.core.navigation.SourcesRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.isLocal

@Composable
fun LibraryTab(
    // SY -->
    collection: FavouritesTitlesRoute? = null,
    collectionTitle: String? = null,
    // SY <--
) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val resultBus = LocalResultEventBus.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // SY -->
    val viewModel = assistedMetroViewModel<LibraryViewModel, LibraryViewModel.Factory> { create(collection) }
    val settingsViewModel = assistedMetroViewModel<LibrarySettingsViewModel, LibrarySettingsViewModel.Factory> {
        create(collection?.list?.frequent)
    }
    // SY <--
    val state by viewModel.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val onClickRefresh: suspend (Category?) -> Boolean = refresh@{ category ->
        // SY -->
        if (collection != null) {
            val ids = state.libraryData.collectionMangaIds
            val started = ids.isNotEmpty() && LibraryUpdateWorker.updateCollection(context.workManager, ids)
            val message = when {
                ids.isEmpty() -> MR.strings.information_no_entries_found
                started -> SYMR.strings.favourites_updating_collection
                else -> MR.strings.update_already_running
            }
            scope.launch { snackbarHostState.showSnackbar(context.stringResource(message)) }
            return@refresh started
        }
        // SY <--
        // SY -->
        val started = LibraryUpdateWorker.startNow(
            workManager = context.workManager,
            syncPreferences = context.appGraph.syncPreferences,
            category = if (state.groupType == LibraryGroup.BY_DEFAULT) category else null,
            group = state.groupType,
            groupExtra = when (state.groupType) {
                LibraryGroup.BY_DEFAULT -> null
                LibraryGroup.BY_SOURCE, LibraryGroup.BY_TRACK_STATUS -> category?.id?.toString()
                LibraryGroup.BY_STATUS -> category?.id?.minus(1)?.toString()
                LibraryGroup.BY_AUTHOR -> category?.let { if (it.id == LibraryGroup.UNKNOWN_AUTHOR_ID) "" else it.name }
                else -> null
            },
        )
        // SY <--
        scope.launch {
            val msgRes = when {
                !started -> MR.strings.update_already_running
                category != null -> MR.strings.updating_category
                else -> MR.strings.updating_library
            }
            snackbarHostState.showSnackbar(context.stringResource(msgRes))
        }
        started
    }

    Scaffold(
        topBar = { scrollBehavior ->
            val title = /* SY --> */ collectionTitle?.let { name ->
                LibraryToolbarTitle(name, state.activeCategory?.let(state::getItemCountForCategory))
            } ?: /* SY <-- */ state.getToolbarTitle(
                defaultTitle = stringResource(MR.strings.label_library),
                defaultCategoryTitle = stringResource(MR.strings.label_default),
                page = state.coercedActiveCategoryIndex,
            )
            LibraryToolbar(
                hasActiveFilters = state.hasActiveFilters,
                selectedCount = state.selection.size,
                title = title,
                onClickUnselectAll = viewModel::clearSelection,
                onClickSelectAll = viewModel::selectAll,
                onClickInvertSelection = viewModel::invertSelection,
                onClickFilter = viewModel::showSettingsDialog,
                onClickRefresh = { scope.launch { onClickRefresh(state.activeCategory) } },
                onClickGlobalUpdate = /* SY --> */ if (collection == null) {
                    { scope.launch { onClickRefresh(null) } }
                } else {
                    null
                }, /* SY <-- */
                onClickOpenRandomManga = {
                    scope.launch {
                        val randomItem = viewModel.getRandomLibraryItemForCurrentCategory()
                        if (randomItem != null) {
                            navigator.push(MangaRoute(randomItem.libraryManga.manga.id))
                        } else {
                            snackbarHostState.showSnackbar(
                                context.stringResource(MR.strings.information_no_entries_found),
                            )
                        }
                    }
                },
                // SY -->
                navigateUp = if (collection != null) ({ navigator.pop() }) else null,
                refreshTitle = if (collection == null) MR.strings.action_update_category else SYMR.strings.favourites_update_collection,
                onClickOrganizeByTag = viewModel::openOrganizeByTagDialog.takeIf {
                    collection == null && state.groupType == LibraryGroup.BY_DEFAULT && state.activeCategory != null
                },
                onClickFindDuplicates = if (collection == null) ({ navigator.push(LibraryDuplicatesRoute) }) else null,
                onClickSyncNow = {
                    scope.launch {
                        if (!SyncDataJob.isRunning(context)) {
                            SyncDataJob.startNow(context, manual = true)
                        } else {
                            context.toast(SYMR.strings.sync_in_progress)
                        }
                    }
                },
                onClickSyncExh = viewModel::openFavoritesSyncDialog.takeIf { collection == null && state.showSyncExh },
                isSyncEnabled = collection == null && state.isSyncEnabled,
                // SY <--
                searchQuery = state.searchQuery,
                onSearchQueryChange = viewModel::search,
                // For scroll overlay when no tab
                scrollBehavior = scrollBehavior.takeIf { !state.showCategoryTabs },
            )
        },
        bottomBar = {
            LibraryBottomActionMenu(
                visible = state.selectionMode,
                onChangeCategoryClicked = viewModel::openChangeCategoryDialog,
                onMarkAsReadClicked = { viewModel.markReadSelection(true) },
                onMarkAsUnreadClicked = { viewModel.markReadSelection(false) },
                onDownloadClicked = viewModel::performDownloadAction
                    .takeIf { state.selectedManga.fastAll { !it.isLocal() } },
                onDeleteClicked = viewModel::openDeleteMangaDialog,
                onMigrateClicked = {
                    val selection = state.selectedManga
                        // SY -->
                        .filterNot { it.source == MERGED_SOURCE_ID }
                        .map { it.id }
                    // SY <--
                    viewModel.clearSelection()
                    // SY -->
                    if (selection.isNotEmpty()) {
                        navigator.push(MigrationConfigRoute(selection.toList()))
                    } else {
                        context.toast(SYMR.strings.no_valid_entry)
                    }
                    // SY <--
                },
                // SY -->
                allSelectedStarred = state.selection.isNotEmpty() &&
                    state.selection.all { state.libraryData.favoritesById[it]?.starred == true },
                onClickStar = {
                    val selectedIds = state.selection
                    scope.launch {
                        val removed = withContext(Dispatchers.IO) {
                            context.appGraph.favouritesRepository.updateSelectionStars(selectedIds)
                        }
                        viewModel.clearSelection()
                        val message = if (removed) SYMR.strings.favourites_manga_removed else SYMR.strings.favourites_manga_added
                        snackbarHostState.showSnackbar(context.stringResource(message))
                    }
                },
                onClickFullRefresh = {
                    val selectedIds = state.selection
                    scope.launch {
                        if (selectedIds.isEmpty()) return@launch
                        val started = LibraryUpdateWorker.refreshSelected(context.workManager, selectedIds)
                        val message = if (started) {
                            context.stringResource(SYMR.strings.updating_selected_manga)
                        } else {
                            context.stringResource(MR.strings.update_already_running)
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                },
                onClickCleanTitles = viewModel::cleanTitles.takeIf { state.showCleanTitles },
                onClickCollectRecommendations = viewModel::showRecommendationSearchDialog.takeIf { state.selection.size > 1 },
                onClickAddToMangaDex = viewModel::syncMangaToDex.takeIf { state.showAddToMangadex },
                onClickResetInfo = viewModel::resetInfo.takeIf { state.showResetInfo },
                onClickMerge = {
                    val selection = state.selectedManga
                    if (selection.size == 1) {
                        val manga = selection.first()
                        viewModel.clearSelection()
                        navigator.push(SourcesRoute(SmartSearchConfig(manga.title, manga.id)))
                    } else if (selection.isNotEmpty()) {
                        viewModel.clearSelection()
                        scope.launch(Dispatchers.IO) {
                            when (val result = viewModel.mergeLibraryEntries(selection)) {
                                is MergeLibraryEntries.Result.Success -> {
                                    viewModel.showMergeFinishedDialog(result.removableEntries, result.mergedMangaId)
                                }
                                is MergeLibraryEntries.Result.Nothing -> {
                                    snackbarHostState.showSnackbar(context.stringResource(SYMR.strings.merged_references_invalid))
                                }
                                is MergeLibraryEntries.Result.Error -> {
                                    withContext(Dispatchers.Main) {
                                        context.toast(
                                            context.stringResource(SYMR.strings.failed_merge, result.message),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        viewModel.clearSelection()
                        context.toast(SYMR.strings.no_valid_entry)
                    }
                },
                // SY <--
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        when {
            state.isLoading -> {
                LoadingScreen(Modifier.padding(contentPadding))
            }

            /* SY --> */ collection == null && /* SY <-- */
                state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty -> {
                val handler = LocalUriHandler.current
                EmptyScreen(
                    stringRes = MR.strings.information_empty_library,
                    modifier = Modifier.padding(contentPadding),
                    actions = listOf(
                        EmptyScreenAction(
                            stringRes = MR.strings.getting_started_guide,
                            icon = MaterialSymbols.AutoMirroredRounded.Help,
                            onClick = { handler.openUri(GETTING_STARTED_URL) },
                        ),
                    ),
                )
            }

            else -> {
                LibraryContent(
                    categories = state.displayedCategories,
                    searchQuery = state.searchQuery,
                    selection = state.selection,
                    contentPadding = contentPadding,
                    currentPage = state.coercedActiveCategoryIndex,
                    hasActiveFilters = state.hasActiveFilters,
                    showPageTabs = /* SY --> */ collection == null && (/* SY <-- */
                        state.showCategoryTabs || !state.searchQuery.isNullOrEmpty() /* SY --> */
                        ) /* SY <-- */,
                    onChangeCurrentPage = viewModel::updateActiveCategoryIndex,
                    onClickManga = { navigator.push(MangaRoute(it)) },
                    onContinueReadingClicked = { it: LibraryManga ->
                        scope.launch {
                            val chapter = viewModel.getNextUnreadChapter(it.manga)
                            if (chapter != null) {
                                context.startActivity(
                                    ReaderActivity.newIntent(context, chapter.mangaId, chapter.id),
                                )
                            } else {
                                snackbarHostState.showSnackbar(context.stringResource(MR.strings.no_next_chapter))
                            }
                        }
                        Unit
                    }.takeIf { state.showMangaContinueButton },
                    onToggleSelection = viewModel::toggleSelection,
                    onToggleRangeSelection = { category, manga ->
                        viewModel.toggleRangeSelection(category, manga)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onRefresh = { onClickRefresh(state.activeCategory) },
                    onGlobalSearchClicked = /* SY --> */ if (collection == null) {
                        { navigator.push(GlobalSearchRoute(viewModel.state.value.searchQuery ?: "")) }
                    } else {
                        null
                    }, /* SY <-- */
                    getItemCountForCategory = { state.getItemCountForCategory(it) },
                    getDisplayMode = { viewModel.getDisplayMode() },
                    getColumnsForOrientation = { viewModel.getColumnsForOrientation(it) },
                    getItemsForCategory = { state.getItemsForCategory(it) },
                )
            }
        }
    }

    val onDismissRequest = viewModel::closeDialog
    when (val dialog = state.dialog) {
        is LibraryViewModel.Dialog.SettingsSheet -> run {
            LibrarySettingsDialog(
                onDismissRequest = onDismissRequest,
                viewModel = settingsViewModel,
                category = state.activeCategory,
                // SY -->
                hasCategories = state.libraryData.categories.fastAny { !it.isSystemCategory },
                // SY <--
            )
        }
        is LibraryViewModel.Dialog.ChangeCategory -> {
            ChangeCategoryDialog(
                initialSelection = dialog.initialSelection,
                onDismissRequest = onDismissRequest,
                onEditCategories = {
                    viewModel.clearSelection()
                    navigator.push(CategoryRoute)
                },
                onConfirm = { include, exclude ->
                    viewModel.clearSelection()
                    viewModel.setMangaCategories(dialog.manga, include, exclude)
                },
            )
        }
        is LibraryViewModel.Dialog.DeleteManga -> {
            DeleteLibraryMangaDialog(
                containsLocalManga = dialog.manga.any(Manga::isLocal),
                onDismissRequest = onDismissRequest,
                onConfirm = { deleteManga, deleteChapter ->
                    viewModel.removeMangas(dialog.manga, deleteManga, deleteChapter)
                    viewModel.clearSelection()
                },
            )
        }
        // SY -->
        is LibraryViewModel.Dialog.OrganizeByTag -> {
            val libraryEntries = remember(state.libraryData.unfilteredFavorites) {
                state.libraryData.unfilteredFavorites.map { it.libraryManga }
            }
            OrganizeByTagDialog(
                source = dialog.source,
                categories = state.libraryData.categories,
                libraryEntries = libraryEntries,
                savedRules = dialog.savedRules,
                savedViewState = dialog.savedViewState,
                tagAliases = dialog.tagAliases,
                onDismissRequest = onDismissRequest,
                onSaveRules = { viewModel.saveTagCategoryRules(dialog.source, it) },
                onSaveViewState = { viewModel.saveTagOrganizerViewState(dialog.source, it) },
                onSearch = { tag ->
                    onDismissRequest()
                    viewModel.search(tag)
                },
                onGlobalSearch = { tag ->
                    onDismissRequest()
                    navigator.push(GlobalSearchRoute(tag))
                },
                onCopyTag = { context.copyToClipboard(it, it) },
                onApply = { destinations ->
                    val move = viewModel.organizeByTag(dialog.source.id, destinations)
                    if (move != null) {
                        onDismissRequest()
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = context.stringResource(SYMR.strings.library_organize_by_tag_moved, move.moved),
                                actionLabel = context.stringResource(SYMR.strings.library_organize_by_tag_undo),
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                val undone = viewModel.undoOrganizeByTag(move)
                                snackbarHostState.showSnackbar(
                                    context.stringResource(
                                        if (undone) {
                                            SYMR.strings.library_organize_by_tag_undone
                                        } else {
                                            SYMR.strings.library_organize_by_tag_undo_failed
                                        },
                                    ),
                                )
                            }
                        }
                    }
                    move != null
                },
            )
        }

        LibraryViewModel.Dialog.SyncFavoritesWarning -> {
            SyncFavoritesWarningDialog(
                onDismissRequest = onDismissRequest,
                onAccept = {
                    onDismissRequest()
                    viewModel.onAcceptSyncWarning()
                },
            )
        }

        LibraryViewModel.Dialog.SyncFavoritesConfirm -> {
            SyncFavoritesConfirmDialog(
                onDismissRequest = onDismissRequest,
                onAccept = {
                    onDismissRequest()
                    viewModel.runSync()
                },
            )
        }

        is LibraryViewModel.Dialog.RecommendationSearchSheet -> {
            RecommendationSearchBottomSheetDialog(
                selectedCount = dialog.manga.size,
                onDismissRequest = onDismissRequest,
                onSearchRequest = {
                    onDismissRequest()
                    viewModel.clearSelection()
                    viewModel.runRecommendationSearch(dialog.manga)
                },
            )
        }

        is LibraryViewModel.Dialog.MergeFinished -> {
            val navigateToMerged = {
                navigator.push(MangaRoute(dialog.mergedMangaId))
                onDismissRequest()
            }
            MergeFinishedDialog(
                onDismissRequest = navigateToMerged,
                onConfirm = { removeEntries ->
                    if (removeEntries) {
                        viewModel.removeMangas(dialog.entries, deleteFromLibrary = true, deleteChapters = false)
                    }
                    navigateToMerged()
                },
            )
        }
        // SY <--
        null -> {}
    }

    // SY -->
    SyncFavoritesProgressDialog(
        status = viewModel.favoritesSync.status.collectAsStateWithLifecycle().value,
        setStatusIdle = { viewModel.favoritesSync.status.value = FavoritesSyncStatus.Idle },
        openManga = { navigator.push(MangaRoute(it)) },
        cancelSync = { viewModel.cancelSync() },
    )

    RecommendationSearchProgressDialog(
        status = viewModel.recommendationSearch.status.collectAsStateWithLifecycle().value,
        setStatusIdle = { viewModel.recommendationSearch.status.value = SearchStatus.Idle },
        setStatusCancelling = { viewModel.recommendationSearch.status.value = SearchStatus.Cancelling },
    )
    // SY <--

    BackHandler(enabled = state.selectionMode || state.searchQuery != null) {
        when {
            state.selectionMode -> viewModel.clearSelection()
            state.searchQuery != null -> viewModel.search(null)
        }
    }

    // SY -->
    if (collection == null) {
        // SY <--
        LaunchedEffect(state.selectionMode, state.dialog) {
            resultBus.sendResult(
                result = ShowBottomNavEvent(!state.selectionMode),
            )
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true
            }
        }
        // Lets startup be measured up to the library, not just its loading screen
        ReportDrawnWhen { !state.isLoading }
        // SY -->
    }
    // SY <--

    // SY -->
    val recSearchState by viewModel.recommendationSearch.status.collectAsStateWithLifecycle()
    LaunchedEffect(recSearchState) {
        when (val current = recSearchState) {
            is SearchStatus.Finished.WithResults -> {
                navigator.push(RecommendsRoute(RecommendsArgs.MergedSourceMangas(current.results)))

                viewModel.recommendationSearch.status.value = SearchStatus.Idle
            }

            is SearchStatus.Finished.WithoutResults -> {
                context.toast(SYMR.strings.rec_no_results)
                viewModel.recommendationSearch.status.value = SearchStatus.Idle
            }

            is SearchStatus.Cancelling -> {
                viewModel.cancelRecommendationSearch()
                viewModel.recommendationSearch.status.value = SearchStatus.Idle
            }

            else -> {}
        }
    }
    // SY <--

    // SY -->
    if (collection == null) {
        // SY <--
        ResultEffect<LibrarySearchEvent> {
            viewModel.search(it.query)
        }

        ResultEffect<Unit>(resultKey = TopLevelRoute.Library.reselectEventKey) {
            viewModel.showSettingsDialog()
        }
        // SY -->
    }
    // SY <--
}

data class LibrarySearchEvent(val query: String)
