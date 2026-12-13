package eu.kanade.tachiyomi.ui.favourites

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import mihon.core.metro.AppCoroutineScope
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * SY-specific file
 * Keeps the favourites data for every screen, so moving between them reuses the indexes instead of
 * re-reading the whole library and rebuilding them on each visit.
 */
@Inject
@SingleIn(AppScope::class)
class FavouritesDataSource(
    private val repository: FavouritesRepository,
    libraryPreferences: LibraryPreferences,
    @AppCoroutineScope scope: CoroutineScope,
) {
    @Volatile
    private var normalized = false

    internal val data: StateFlow<FavouritesData?> = flow {
        if (!normalized) {
            // Folds labels saved before names were case-insensitive before anything reads them.
            repository.normalizeLabels()
            normalized = true
        }
        emitAll(
            combine(repository.library(), repository.observe(), libraryPreferences.tagAliases().changes(), ::FavouritesData),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, null)
}
