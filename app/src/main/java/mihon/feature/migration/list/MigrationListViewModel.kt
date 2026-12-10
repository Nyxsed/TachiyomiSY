package mihon.feature.migration.list

import androidx.annotation.FloatRange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.getNameForMangaInfo
import exh.util.ThrottleManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.migration.usecases.MigrateMangaUseCase
import mihon.domain.source.interactor.UpdateMangaFromRemote
import mihon.feature.migration.list.models.MigratingManga
import mihon.feature.migration.list.models.MigratingManga.SearchResult
import mihon.feature.migration.list.search.SmartSourceSearchEngine
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChapterSummaryByMangaId
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager

@AssistedInject
class MigrationListViewModel(
    @Assisted mangaIds: Collection<Long>,
    @Assisted extraSearchQuery: String?,
    // SY -->
    @Assisted migrateImmediately: Boolean,
    // SY <--
    private val preferences: SourcePreferences,
    private val sourceManager: SourceManager,
    private val getManga: GetManga,
    private val networkToLocalManga: NetworkToLocalManga,
    private val getChapterSummaryByMangaId: GetChapterSummaryByMangaId,
    private val migrateManga: MigrateMangaUseCase,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
) : ViewModel() {

    val state: StateFlow<MigrationListViewModel.State>
        field = MutableStateFlow<MigrationListViewModel.State>(
            State(/* SY --> */ isAutomaticMigrationRunning = migrateImmediately /* SY <-- */),
        )

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            mangaIds: Collection<Long>,
            extraSearchQuery: String?,
            // SY -->
            migrateImmediately: Boolean,
            // SY <--
        ): MigrationListViewModel
    }

    private val smartSearchEngine = SmartSourceSearchEngine(extraSearchQuery)

    // SY -->
    private val throttleManager = ThrottleManager()
    private val throttleMutex = Mutex()

    private suspend fun throttle() = throttleMutex.withLock { throttleManager.throttle() }
    // SY <--

    val items
        inline get() = state.value.items

    private val hideUnmatched = preferences.migrationHideUnmatched.get()
    private val hideWithoutUpdates = preferences.migrationHideWithoutUpdates.get()

    private val navigateBackChannel = Channel<Unit>()
    val navigateBackEvent = navigateBackChannel.receiveAsFlow()

    // SY -->
    private var stopMigration = false
    private var stoppingAutomaticMigration = false
    private val automaticMatches = if (migrateImmediately) Channel<MigrationMatch>(Channel.UNLIMITED) else null

    private val searchJob = viewModelScope.launch {
        try {
            val manga = withContext(Dispatchers.IO) {
                mangaIds.map {
                    async {
                        val manga = getManga.await(it) ?: return@async null
                        if (migrateImmediately && !manga.favorite) return@async null
                        val chapterInfo = getChapterInfo(it)
                        MigratingManga(
                            manga = manga,
                            chapterCount = chapterInfo.chapterCount,
                            latestChapter = chapterInfo.latestChapter,
                            source = sourceManager.getOrStub(manga.source).getNameForMangaInfo(preferences),
                            parentContext = viewModelScope.coroutineContext,
                        )
                    }
                }
                    .awaitAll()
                    .filterNotNull()
            }
            state.update { it.copy(items = manga) }
            runMigrations(manga)
        } finally {
            automaticMatches?.close()
        }
    }

    init {
        if (automaticMatches != null) {
            viewModelScope.launch {
                for (match in automaticMatches) {
                    if (stoppingAutomaticMigration) break
                    transferMatch(match, replace = true, throttled = true)
                }
                state.update { it.copy(isAutomaticMigrationRunning = false) }
                if (stoppingAutomaticMigration || items.isEmpty()) navigateBack()
            }
        }
    }
    // SY <--

    private suspend fun getChapterInfo(id: Long) = getChapterSummaryByMangaId.await(id).let { summary ->
        ChapterInfo(
            latestChapter = summary.latestChapterNumber,
            chapterCount = summary.chapterCount.toInt(),
        )
    }

    private suspend fun Manga.toSuccessSearchResult(): SearchResult.Success {
        val chapterInfo = getChapterInfo(id)
        val source = sourceManager.getOrStub(source).getNameForMangaInfo(preferences)
        return SearchResult.Success(
            manga = this,
            chapterCount = chapterInfo.chapterCount,
            latestChapter = chapterInfo.latestChapter,
            source = source,
        )
    }

    private suspend fun runMigrations(mangas: List<MigratingManga>) {
        // SY -->
        throttleManager.resetThrottle()
        // SY <--
        val prioritizeByChapters = preferences.migrationPrioritizeByChapters.get()
        val deepSearchMode = preferences.migrationDeepSearchMode.get()

        val sources = preferences.migrationSources.get()
            .mapNotNull { sourceManager.get(it) }

        for (manga in mangas) {
            if (!currentCoroutineContext().isActive) break
            if (manga.manga.id !in state.value.mangaIds) continue
            if (manga.searchResult.value != SearchResult.Searching) continue
            if (!manga.migrationScope.isActive) continue

            val result = try {
                manga.migrationScope.async {
                    if (prioritizeByChapters) {
                        val sourceSemaphore = Semaphore(5)
                        sources.map { source ->
                            async innerAsync@{
                                sourceSemaphore.withPermit {
                                    val result = searchSource(manga.manga, source, deepSearchMode)
                                    if (result == null || result.second.chapterCount == 0) return@innerAsync null
                                    result
                                }
                            }
                        }
                            .mapNotNull { it.await() }
                            .maxByOrNull { it.second.latestChapter ?: 0.0 }
                    } else {
                        sources.forEach { source ->
                            val result = searchSource(manga.manga, source, deepSearchMode)
                            if (result != null) return@async result
                        }
                        null
                    }
                }
                    .await()
            } catch (_: CancellationException) {
                continue
            }

            // SY -->
            if (manga !in items) continue
            if (result == null && hideUnmatched) {
                removeManga(manga)
            } else if (result != null &&
                hideWithoutUpdates &&
                (result.second.latestChapter ?: 0.0) <= (manga.latestChapter ?: 0.0)
            ) {
                removeManga(manga)
            } else {
                val searchResult = withContext(Dispatchers.IO) {
                    if (result != null && result.first.thumbnailUrl == null) {
                        try {
                            updateMangaFromRemote(result.first, fetchDetails = true, manualFetch = true).getOrThrow()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                    result?.first?.toSuccessSearchResult() ?: SearchResult.NotFound
                }
                if (manga !in items) continue
                manga.searchResult.value = searchResult
                if (searchResult is SearchResult.Success) {
                    automaticMatches?.trySend(MigrationMatch(manga, searchResult.manga))
                }
            }
            // SY <--

            updateMigrationProgress()
        }
    }

    private suspend fun searchSource(
        manga: Manga,
        source: Source,
        deepSearchMode: Boolean,
    ): Pair<Manga, ChapterInfo>? {
        return try {
            val searchResult = if (deepSearchMode) {
                smartSearchEngine.deepSearch(source, manga.title)
            } else {
                smartSearchEngine.regularSearch(source, manga.title)
            }

            if (searchResult == null || (searchResult.url == manga.url && source.id == manga.source)) return null

            val localManga = networkToLocalManga(searchResult)
            try {
                updateMangaFromRemote(
                    localManga,
                    fetchChapters = true,
                    // SY -->
                    throttleFunc = ::throttle,
                    // SY <--
                ).getOrThrow()
            } catch (e: Exception) {
                // SY -->
                if (e is CancellationException) throw e
                // SY <--
                logcat(LogPriority.ERROR, e)
            }
            localManga to getChapterInfo(localManga.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun updateMigrationProgress() {
        state.update { state ->
            state.copy(
                finishedCount = state.items.count { it.searchResult.value != SearchResult.Searching },
                // SY -->
                hasMatches = state.items.any { it.searchResult.value is SearchResult.Success },
                // SY <--
            )
        }
        if (items.isEmpty() /* SY --> */ && !state.value.isMigrationBusy /* SY <-- */) {
            navigateBack()
        }
    }

    fun useMangaForMigration(current: Long, target: Long, onMissingChapters: () -> Unit) {
        // SY -->
        if (state.value.isMigrationBusy) return
        // SY <--
        val migratingManga = items.find { it.manga.id == current } ?: return
        migratingManga.searchResult.value = SearchResult.Searching
        // SY -->
        viewModelScope.launch {
            updateMigrationProgress()
            // SY <--
            val result = migratingManga.migrationScope.async {
                val manga = getManga.await(target) ?: return@async null
                try {
                    val source = sourceManager.get(manga.source)!!
                    updateMangaFromRemote(
                        source = source,
                        manga = manga,
                        fetchChapters = true,
                        // SY -->
                        throttleFunc = ::throttle,
                        // SY <--
                    ).getOrThrow().manga
                    // SY -->
                } catch (e: CancellationException) {
                    throw e
                    // SY <--
                } catch (_: Exception) {
                    null
                }
            }
                .await()

            // SY -->
            val searchResult = withContext(Dispatchers.IO) {
                result?.toSuccessSearchResult() ?: SearchResult.NotFound
            }
            if (migratingManga !in items) return@launch
            migratingManga.searchResult.value = searchResult
            updateMigrationProgress()
            if (result == null) onMissingChapters()
            // SY <--
        }
    }

    // SY -->
    fun confirmMigration() {
        val dialog = state.value.dialog as? Dialog.Migrate ?: return
        migrateMangas(dialog.matches, replace = !dialog.copy, batch = dialog)
    }

    private fun migrateMangas(matches: List<MigrationMatch>, replace: Boolean, batch: Dialog.Migrate? = null) {
        if (state.value.isMigrationBusy) return
        stopMigration = false
        state.update { it.copy(isMigrating = true, dialog = batch?.let { Dialog.Progress(0f) }) }

        viewModelScope.launch {
            try {
                for ((index, match) in matches.withIndex()) {
                    if (stopMigration) break
                    transferMatch(match, replace, throttled = batch != null)
                    if (batch != null) {
                        state.update { it.copy(dialog = Dialog.Progress((index + 1f) / matches.size, stopMigration)) }
                    }
                }
            } finally {
                state.update { it.copy(isMigrating = false, dialog = null) }
            }

            val finishedFullBatch = !stopMigration && batch?.searchFinished == true &&
                items.all { it.searchResult.value == SearchResult.NotFound }
            if (items.isEmpty() || finishedFullBatch) {
                navigateBack()
            }
        }
    }

    private suspend fun transferMatch(match: MigrationMatch, replace: Boolean, throttled: Boolean) {
        val migrated = try {
            withContext(Dispatchers.IO) {
                migrateManga(
                    current = match.item.manga,
                    target = match.target,
                    replace = replace,
                    throttleFunc = if (throttled) ::throttle else suspend {},
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, throwable = e)
            false
        }
        if (migrated) {
            removeManga(match.item)
            updateMigrationProgress()
        }
    }

    fun cancelMigrate() {
        val progress = state.value.dialog as? Dialog.Progress ?: return
        stopMigration = true
        state.update { it.copy(dialog = progress.copy(cancelRequested = true)) }
    }
    // SY <--

    private suspend fun navigateBack() {
        navigateBackChannel.send(Unit)
    }

    fun migrateNow(mangaId: Long, replace: Boolean) {
        // SY -->
        val item = items.find { it.manga.id == mangaId } ?: return
        val match = item.toMigrationMatch() ?: return
        migrateMangas(listOf(match), replace)
        // SY <--
    }

    fun removeManga(mangaId: Long) {
        viewModelScope.launch {
            // SY -->
            if (state.value.isMigrationBusy) return@launch
            // SY <--
            val item = items.find { it.manga.id == mangaId } ?: return@launch
            removeManga(item)
            updateMigrationProgress()
        }
    }

    private fun removeManga(item: MigratingManga) {
        state.update { it.copy(items = it.items - item) }
        // SY -->
        item.migrationScope.cancel()
        // SY <--
    }

    override fun onCleared() {
        items.forEach {
            it.migrationScope.cancel()
        }
    }

    fun showMigrateDialog(copy: Boolean) {
        // SY -->
        if (!state.value.canMigrate) return
        val matches = items.mapNotNull { it.toMigrationMatch() }
        val searchFinished = state.value.finishedCount == items.size
        val skippedCount = if (searchFinished) items.size - matches.size else 0
        state.update { it.copy(dialog = Dialog.Migrate(copy, matches, skippedCount, searchFinished)) }
        // SY <--
    }

    fun showExitDialog() {
        // SY -->
        if (state.value.isMigrating || stoppingAutomaticMigration) return
        // SY <--
        state.update {
            it.copy(dialog = Dialog.Exit)
        }
    }

    fun dismissDialog() {
        state.update { it.copy(dialog = null) }
    }

    // SY -->
    fun exitMigration(onExit: () -> Unit) {
        if (!state.value.isAutomaticMigrationRunning) {
            onExit()
            return
        }
        stoppingAutomaticMigration = true
        state.update { it.copy(dialog = Dialog.Progress(Float.NaN, cancelRequested = true)) }
        searchJob.cancel()
        automaticMatches?.close()
        items.forEach { it.migrationScope.cancel() }
    }
    // SY <--

    data class ChapterInfo(
        val latestChapter: Double?,
        val chapterCount: Int,
    )

    // SY -->
    private fun MigratingManga.toMigrationMatch(): MigrationMatch? {
        val result = searchResult.value as? SearchResult.Success ?: return null
        return MigrationMatch(this, result.manga)
    }

    data class MigrationMatch(val item: MigratingManga, val target: Manga)
    // SY <--

    sealed interface Dialog {
        // SY -->
        data class Migrate(
            val copy: Boolean,
            val matches: List<MigrationMatch>,
            val skippedCount: Int,
            val searchFinished: Boolean,
        ) : Dialog

        // SY <--
        data class Progress(
            @FloatRange(0.0, 1.0) val progress: Float,
            // SY -->
            val cancelRequested: Boolean = false,
            // SY <--
        ) : Dialog
        data object Exit : Dialog
    }

    data class State(
        val items: List<MigratingManga> = listOf(),
        val finishedCount: Int = 0,
        // SY -->
        val hasMatches: Boolean = false,
        val isMigrating: Boolean = false,
        val isAutomaticMigrationRunning: Boolean = false,
        // SY <--
        val dialog: Dialog? = null,
    ) {
        val mangaIds: List<Long> = items.map { it.manga.id }

        // SY -->
        val isMigrationBusy: Boolean get() = isMigrating || isAutomaticMigrationRunning
        val canMigrate: Boolean get() = hasMatches && !isMigrationBusy
        // SY <--
    }
}
