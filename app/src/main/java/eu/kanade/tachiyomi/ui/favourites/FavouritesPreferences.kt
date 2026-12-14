package eu.kanade.tachiyomi.ui.favourites

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum

/**
 * SY-specific file
 */
@Inject
@SingleIn(AppScope::class)
class FavouritesPreferences(private val preferenceStore: PreferenceStore) {

    fun sort(kind: FavouritesKind): Preference<FavouritesSort> =
        preferenceStore.getEnum("favourites_sort_${kind.key}", FavouritesSort.NAME)

    fun sortDescending(kind: FavouritesKind, sort: FavouritesSort): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_sort_descending_${kind.key}_${sort.name}", sort.defaultDescending)

    fun randomSeed(kind: FavouritesKind): Preference<Int> =
        preferenceStore.getInt("favourites_random_seed_${kind.key}", 0)

    fun display(kind: FavouritesKind): Preference<FavouritesDisplay> =
        preferenceStore.getEnum("favourites_display_${kind.key}", FavouritesDisplay.LIST)

    fun tagMergeSort(): Preference<TagMergeSort> =
        preferenceStore.getEnum("favourites_tag_merge_sort", TagMergeSort.RELEVANCE)

    fun tagMergeSortDescending(sort: TagMergeSort): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_merge_sort_descending_${sort.name}", sort.defaultDescending)

    fun graphSort(): Preference<FavouritesSort> =
        preferenceStore.getEnum("favourites_graph_sort", FavouritesSort.NAME)

    fun graphSortDescending(sort: FavouritesSort): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_graph_sort_descending_${sort.name}", sort.defaultDescending)

    fun graphRandomSeed(): Preference<Int> =
        preferenceStore.getInt("favourites_graph_random_seed", 0)

    fun graphDisplay(): Preference<FavouritesDisplay> =
        preferenceStore.getEnum("favourites_graph_display", FavouritesDisplay.LIST)

    fun tagGraphFavouritesOnly(): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_graph_only_favourites", true)

    fun tagCloudFavouritesOnly(): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_cloud_only_favourites", true)
}
