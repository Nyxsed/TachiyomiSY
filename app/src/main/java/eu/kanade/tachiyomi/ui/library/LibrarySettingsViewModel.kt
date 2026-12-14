package eu.kanade.tachiyomi.ui.library

import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.core.preference.asState
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.favourites.FavouritesTitlesRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.category.interactor.SetDisplayMode
import tachiyomi.domain.category.interactor.SetSortModeForCategory
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

// SY -->
// SY <--
@AssistedInject
class LibrarySettingsViewModel(
    val preferences: BasePreferences,
    /* SY --> */
    defaultLibraryPreferences /* SY <-- */: LibraryPreferences,
    /* SY --> */
    @Assisted val collection: FavouritesTitlesRoute?, /* SY <-- */
    private val setDisplayMode: SetDisplayMode,
    private val setSortModeForCategory: SetSortModeForCategory,
    trackerManager: TrackerManager,
) : ViewModel() {

    // SY -->
    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(collection: FavouritesTitlesRoute?): LibrarySettingsViewModel
    }

    val libraryPreferences = collection?.let {
        if (it.anyTags.isNotEmpty()) {
            defaultLibraryPreferences.forCloud()
        } else {
            defaultLibraryPreferences.forFavourites(it.list.frequent)
        }
    } ?: defaultLibraryPreferences
    val isCollection = collection != null
    // SY <--

    val trackersFlow = trackerManager.loggedInTrackersFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds),
            initialValue = trackerManager.loggedInTrackers(),
        )

    // SY -->
    private val libraryGrouping by libraryPreferences.groupLibraryBy.asState(viewModelScope)
    val grouping get() = if (isCollection) LibraryGroup.UNGROUPED else libraryGrouping

    // SY <--
    fun toggleFilter(preference: (LibraryPreferences) -> Preference<TriState>) {
        preference(libraryPreferences).getAndSet {
            it.next()
        }
    }

    fun toggleTracker(id: Int) {
        toggleFilter { libraryPreferences.filterTracking(id) }
    }

    fun setDisplayMode(mode: LibraryDisplayMode) {
        // SY -->
        if (isCollection) {
            libraryPreferences.displayMode.set(mode)
            return
        }
        // SY <--
        setDisplayMode.await(mode)
    }

    fun setSort(category: Category?, mode: LibrarySort.Type, direction: LibrarySort.Direction) {
        viewModelScope.launch {
            // SY -->
            if (isCollection) {
                if (mode == LibrarySort.Type.Random) libraryPreferences.randomSortSeed.set(Random.nextInt())
                libraryPreferences.sortingMode.set(LibrarySort(mode, direction))
                return@launch
            }
            // SY <--
            setSortModeForCategory.await(category, mode, direction)
        }
    }

    // SY -->
    fun setGrouping(grouping: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryPreferences.groupLibraryBy.set(grouping)
        }
    }
    // SY <--
}
