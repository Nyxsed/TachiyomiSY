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

    private fun prefix(frequent: Boolean): String =
        if (frequent) "favourites_frequent_" else "favourites_"

    fun sort(kind: FavouritesKind, frequent: Boolean = false): Preference<FavouritesSort> =
        preferenceStore.getEnum("${prefix(frequent)}sort_${kind.key}", FavouritesSort.NAME)

    fun sortDescending(kind: FavouritesKind, sort: FavouritesSort, frequent: Boolean = false): Preference<Boolean> =
        preferenceStore.getBoolean("${prefix(frequent)}sort_descending_${kind.key}_${sort.name}", sort.defaultDescending)

    fun randomSeed(kind: FavouritesKind, frequent: Boolean = false): Preference<Int> =
        preferenceStore.getInt("${prefix(frequent)}random_seed_${kind.key}", 0)

    fun display(kind: FavouritesKind, frequent: Boolean = false): Preference<FavouritesDisplay> =
        preferenceStore.getEnum("${prefix(frequent)}display_${kind.key}", FavouritesDisplay.LIST)

    fun tagMergeSort(): Preference<TagMergeSort> =
        preferenceStore.getEnum("favourites_tag_merge_sort", TagMergeSort.RELEVANCE)

    fun tagMergeSortDescending(sort: TagMergeSort): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_merge_sort_descending_${sort.name}", sort.defaultDescending)

    fun tagMergeFavouritesOnly(): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_merge_only_favourites", true)

    fun graphsSort(): Preference<FavouritesSort> =
        preferenceStore.getEnum("favourites_graph_sort", FavouritesSort.NAME)

    fun graphsSortDescending(sort: FavouritesSort): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_graph_sort_descending_${sort.name}", sort.defaultDescending)

    fun graphsRandomSeed(): Preference<Int> =
        preferenceStore.getInt("favourites_graph_random_seed", 0)

    fun graphsDisplay(): Preference<FavouritesDisplay> =
        preferenceStore.getEnum("favourites_graph_display", FavouritesDisplay.LIST)

    fun graphEditorSort(): Preference<FavouritesSort> =
        preferenceStore.getEnum("favourites_graph_editor_sort", FavouritesSort.NAME)

    fun graphEditorSortDescending(sort: FavouritesSort): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_graph_editor_sort_descending_${sort.name}", sort.defaultDescending)

    fun graphEditorRandomSeed(): Preference<Int> =
        preferenceStore.getInt("favourites_graph_editor_random_seed", 0)

    fun graphEditorDisplay(): Preference<FavouritesDisplay> =
        preferenceStore.getEnum("favourites_graph_editor_display", FavouritesDisplay.LIST)

    fun tagGraphFavouritesOnly(): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_graph_only_favourites", true)

    fun tagCloudFavouritesOnly(): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_cloud_only_favourites", true)

    fun tagCloudPreset(): Preference<TagCloudPreset> =
        preferenceStore.getEnum("favourites_tag_cloud_preset", TagCloudPreset.CUSTOM)

    fun tagCloudBlockLimit(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_block_limit", defaultTagCloudBlocks)

    fun tagCloudNameTags(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_name_tags", defaultTagCloudNameTags)

    fun tagCloudTagLimit(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_tag_limit", defaultTagCloudTagLimit)

    fun tagCloudMinTitles(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_min_titles", defaultTagCloudMinTitles)

    fun tagCloudFrequencyWeight(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_frequency_weight", defaultTagCloudFrequencyWeight)

    fun tagCloudFavouriteWeight(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_favourite_weight", defaultTagCloudFavouriteWeight)

    fun tagCloudReadingWeight(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_reading_weight", defaultTagCloudReadingWeight)

    fun tagCloudRarityWeight(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_rarity_weight", defaultTagCloudRarityWeight)

    fun tagCloudStrictness(): Preference<TagCloudStrictness> =
        preferenceStore.getEnum("favourites_tag_cloud_strictness", TagCloudStrictness.NORMAL)

    fun tagCloudBlockSize(): Preference<TagCloudBlockSize> =
        preferenceStore.getEnum("favourites_tag_cloud_block_size", TagCloudBlockSize.MEDIUM)

    fun tagCloudMaxBlockTags(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_max_block_tags", defaultTagCloudMaxBlockTags)

    fun tagCloudHideCommonTags(): Preference<Boolean> =
        preferenceStore.getBoolean("favourites_tag_cloud_hide_common_tags", false)

    fun tagCloudSort(): Preference<TagCloudSort> =
        preferenceStore.getEnum("favourites_tag_cloud_sort", TagCloudSort.SIZE)

    fun tagCloudRandomSeed(): Preference<Int> =
        preferenceStore.getInt("favourites_tag_cloud_random_seed", 0)
}
