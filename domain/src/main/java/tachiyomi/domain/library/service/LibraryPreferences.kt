package tachiyomi.domain.library.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.GroupLibraryMode
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.model.TagCategoryRule
import tachiyomi.domain.library.model.TagOrganizerViewState
import tachiyomi.domain.manga.model.Manga

// SY -->
@SingleIn(AppScope::class)
class LibraryPreferences private constructor(
    private val preferenceStore: PreferenceStore,
    private val listPrefix: String?,
) {
    @Inject
    constructor(preferenceStore: PreferenceStore) : this(preferenceStore, null)

    fun forFavourites(frequent: Boolean) = LibraryPreferences(preferenceStore, if (frequent) "frequent_" else "favourites_")

    fun forCloud() = LibraryPreferences(preferenceStore, "cloud_")

    private fun listKey(key: String) = listPrefix?.let { "$it$key" } ?: key
    // SY <--

    // SY -->
    fun tagCategoryRules(source: Category): Preference<Map<String, TagCategoryRule>> = preferenceStore.getObjectFromString(
        Preference.appStateKey("library_tag_category_rules_${source.id}_${source.uid}"),
        emptyMap(),
        { Json.encodeToString(it) },
        { Json.decodeFromString(it) },
    )

    fun tagOrganizerViewState(source: Category): Preference<TagOrganizerViewState> = preferenceStore.getObjectFromString(
        Preference.appStateKey("library_tag_organizer_view_${source.id}_${source.uid}"),
        TagOrganizerViewState(),
        { Json.encodeToString(it) },
        { Json.decodeFromString(it) },
    )

    /** Canonical tags that stand for another tag, see [TagNames][tachiyomi.domain.library.model.TagNames]. */
    fun tagAliases(): Preference<Map<String, String>> = preferenceStore.getObjectFromString(
        "library_tag_aliases",
        emptyMap(),
        { Json.encodeToString(it) },
        { Json.decodeFromString(it) },
    )

    /** Tag pairs the user marked as different, so the merge suggestions leave them alone. */
    fun dismissedTagMerges(): Preference<Set<String>> = preferenceStore.getStringSet("library_dismissed_tag_merges")
    // SY <--

    val displayMode: Preference<LibraryDisplayMode> = preferenceStore.getObjectFromString(
        /* SY --> */ listKey("pref_display_mode_library") /* SY <-- */,
        /* SY --> */ if (listPrefix == null) LibraryDisplayMode.default else LibraryDisplayMode.List, /* SY <-- */
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    val sortingMode: Preference<LibrarySort> = preferenceStore.getObjectFromString(
        /* SY --> */ listKey("library_sorting_mode") /* SY <-- */,
        // SY -->
        when (listPrefix) {
            "frequent_" -> LibrarySort(LibrarySort.Type.ReadingFrequency, LibrarySort.Direction.Descending)
            "cloud_" -> LibrarySort(LibrarySort.Type.TagSpecificity, LibrarySort.Direction.Descending)
            else -> LibrarySort.default
        },
        // SY <--
        LibrarySort.Serializer::serialize,
        LibrarySort.Serializer::deserialize,
    )

    val randomSortSeed: Preference<Int> = preferenceStore.getInt(/* SY --> */ listKey("library_random_sort_seed") /* SY <-- */, 0)

    val portraitColumns: Preference<Int> = preferenceStore.getInt(/* SY --> */ listKey("pref_library_columns_portrait_key") /* SY <-- */, 0)

    val landscapeColumns: Preference<Int> = preferenceStore.getInt(/* SY --> */ listKey("pref_library_columns_landscape_key") /* SY <-- */, 0)

    val lastUpdatedTimestamp: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("library_update_last_timestamp"),
        0L,
    )
    val autoUpdateInterval: Preference<Int> = preferenceStore.getInt("pref_library_update_interval_key", 0)

    val autoUpdateDeviceRestrictions: Preference<Set<String>> = preferenceStore.getStringSet(
        "library_update_restriction",
        setOf(
            DEVICE_ONLY_ON_WIFI,
        ),
    )
    val autoUpdateMangaRestrictions: Preference<Set<String>> = preferenceStore.getStringSet(
        "library_update_manga_restriction",
        setOf(
            MANGA_HAS_UNREAD,
            MANGA_NON_COMPLETED,
            MANGA_NON_READ,
            MANGA_OUTSIDE_RELEASE_PERIOD,
        ),
    )

    val autoUpdateMetadata: Preference<Boolean> = preferenceStore.getBoolean("auto_update_metadata", false)

    val showContinueReadingButton: Preference<Boolean> = preferenceStore.getBoolean(
        /* SY --> */ listKey("display_continue_reading_button") /* SY <-- */,
        false,
    )

    val markDuplicateReadChapterAsRead: Preference<Set<String>> = preferenceStore.getStringSet(
        "mark_duplicate_read_chapter_read",
        emptySet(),
    )

    // region Filter

    val filterDownloaded: Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_downloaded_v2") /* SY <-- */,
        TriState.DISABLED,
    )

    val filterUnread: Preference<TriState> = preferenceStore.getEnum(/* SY --> */ listKey("pref_filter_library_unread_v2") /* SY <-- */, TriState.DISABLED)

    val filterStarted: Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_started_v2") /* SY <-- */,
        TriState.DISABLED,
    )

    val filterBookmarked: Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_bookmarked_v2") /* SY <-- */,
        TriState.DISABLED,
    )

    val filterCompleted: Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_completed_v2") /* SY <-- */,
        TriState.DISABLED,
    )

    val filterIntervalCustom: Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_interval_custom") /* SY <-- */,
        TriState.DISABLED,
    )

    // SY -->
    val filterLewd: Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_lewd_v2") /* SY <-- */,
        TriState.DISABLED,
    )
    // SY <--

    // SY -->
    val filterStarred: Preference<TriState> = preferenceStore.getEnum(
        listKey("pref_filter_library_starred"),
        TriState.DISABLED,
    )

    val filterHasTags: Preference<TriState> = preferenceStore.getEnum(
        listKey("pref_filter_library_has_tags"),
        TriState.DISABLED,
    )

    val filterHasAuthor: Preference<TriState> = preferenceStore.getEnum(
        listKey("pref_filter_library_has_author"),
        TriState.DISABLED,
    )

    val filterAbandoned: Preference<TriState> = preferenceStore.getEnum(
        listKey("pref_filter_library_abandoned"),
        TriState.DISABLED,
    )
    // SY <--

    fun filterTracking(id: Int): Preference<TriState> = preferenceStore.getEnum(
        /* SY --> */ listKey("pref_filter_library_tracked_${id}_v2") /* SY <-- */,
        TriState.DISABLED,
    )

    // endregion

    // region Badges

    val downloadBadge: Preference<Boolean> = preferenceStore.getBoolean(/* SY --> */ listKey("display_download_badge") /* SY <-- */, false)

    val unreadBadge: Preference<Boolean> = preferenceStore.getBoolean(/* SY --> */ listKey("display_unread_badge") /* SY <-- */, true)

    val localBadge: Preference<Boolean> = preferenceStore.getBoolean(/* SY --> */ listKey("display_local_badge") /* SY <-- */, true)

    val languageBadge: Preference<Boolean> = preferenceStore.getBoolean(/* SY --> */ listKey("display_language_badge") /* SY <-- */, false)

    val newShowUpdatesCount: Preference<Boolean> = preferenceStore.getBoolean("library_show_updates_count", true)
    val newUpdatesCount: Preference<Int> = preferenceStore.getInt(
        Preference.appStateKey("library_unseen_updates_count"),
        0,
    )

    // endregion

    // region Category

    val defaultCategory: Preference<Int> = preferenceStore.getInt(DEFAULT_CATEGORY_PREF_KEY, -1)

    val lastUsedCategory: Preference<Int> = preferenceStore.getInt(Preference.appStateKey("last_used_category"), 0)

    val categoryTabs: Preference<Boolean> = preferenceStore.getBoolean("display_category_tabs", true)

    val categoryNumberOfItems: Preference<Boolean> = preferenceStore.getBoolean(/* SY --> */ listKey("display_number_of_items") /* SY <-- */, false)

    val categorizedDisplaySettings: Preference<Boolean> = preferenceStore.getBoolean("categorized_display", false)

    val updateCategories: Preference<Set<String>> = preferenceStore.getStringSet(
        LIBRARY_UPDATE_CATEGORIES_PREF_KEY,
        emptySet(),
    )

    val updateCategoriesExclude: Preference<Set<String>> = preferenceStore.getStringSet(
        LIBRARY_UPDATE_CATEGORIES_EXCLUDE_PREF_KEY,
        emptySet(),
    )

    // endregion

    // region Chapter

    val filterChapterByRead: Preference<Long> = preferenceStore.getLong(
        "default_chapter_filter_by_read",
        Manga.SHOW_ALL,
    )

    val filterChapterByDownloaded: Preference<Long> = preferenceStore.getLong(
        "default_chapter_filter_by_downloaded",
        Manga.SHOW_ALL,
    )

    val filterChapterByBookmarked: Preference<Long> = preferenceStore.getLong(
        "default_chapter_filter_by_bookmarked",
        Manga.SHOW_ALL,
    )

    // and upload date
    val sortChapterBySourceOrNumber: Preference<Long> = preferenceStore.getLong(
        "default_chapter_sort_by_source_or_number",
        Manga.CHAPTER_SORTING_SOURCE,
    )

    val displayChapterByNameOrNumber: Preference<Long> = preferenceStore.getLong(
        "default_chapter_display_by_name_or_number",
        Manga.CHAPTER_DISPLAY_NAME,
    )

    val sortChapterByAscendingOrDescending: Preference<Long> = preferenceStore.getLong(
        "default_chapter_sort_by_ascending_or_descending",
        Manga.CHAPTER_SORT_DESC,
    )

    fun setChapterSettingsDefault(manga: Manga) {
        filterChapterByRead.set(manga.unreadFilterRaw)
        filterChapterByDownloaded.set(manga.downloadedFilterRaw)
        filterChapterByBookmarked.set(manga.bookmarkedFilterRaw)
        sortChapterBySourceOrNumber.set(manga.sorting)
        displayChapterByNameOrNumber.set(manga.displayMode)
        sortChapterByAscendingOrDescending.set(
            if (manga.sortDescending()) Manga.CHAPTER_SORT_DESC else Manga.CHAPTER_SORT_ASC,
        )
    }

    val autoClearChapterCache: Preference<Boolean> = preferenceStore.getBoolean("auto_clear_chapter_cache", false)

    val hideMissingChapters: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_hide_missing_chapter_indicators",
        false,
    )

    // endregion

    // region Swipe Actions

    val swipeToStartAction: Preference<ChapterSwipeAction> = preferenceStore.getEnum(
        "pref_chapter_swipe_end_action",
        ChapterSwipeAction.ToggleBookmark,
    )

    val swipeToEndAction: Preference<ChapterSwipeAction> = preferenceStore.getEnum(
        "pref_chapter_swipe_start_action",
        ChapterSwipeAction.ToggleRead,
    )

    val updateMangaTitles: Preference<Boolean> = preferenceStore.getBoolean("pref_update_library_manga_titles", false)

    val disallowNonAsciiFilenames: Preference<Boolean> = preferenceStore.getBoolean(
        "disallow_non_ascii_filenames",
        false,
    )
    val enableChapterNameHash: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_enable_chapter_name_hash",
        false,
    )

    // endregion

    enum class ChapterSwipeAction {
        ToggleRead,
        ToggleBookmark,
        Download,
        Disabled,
    }

    // SY -->

    val sortTagsForLibrary: Preference<Set<String>> = preferenceStore.getStringSet("sort_tags_for_library", mutableSetOf())

    val groupLibraryUpdateType: Preference<GroupLibraryMode> = preferenceStore.getEnum("group_library_update_type", GroupLibraryMode.GLOBAL)

    val groupLibraryBy: Preference<Int> = preferenceStore.getInt("group_library_by", LibraryGroup.BY_DEFAULT)

    // SY <--

    companion object {
        const val DEVICE_ONLY_ON_WIFI = "wifi"
        const val DEVICE_NETWORK_NOT_METERED = "network_not_metered"
        const val DEVICE_CHARGING = "ac"

        const val MANGA_NON_COMPLETED = "manga_ongoing"
        const val MANGA_HAS_UNREAD = "manga_fully_read"
        const val MANGA_NON_READ = "manga_started"
        const val MANGA_OUTSIDE_RELEASE_PERIOD = "manga_outside_release_period"

        const val MARK_DUPLICATE_CHAPTER_READ_NEW = "new"
        const val MARK_DUPLICATE_CHAPTER_READ_EXISTING = "existing"

        const val DEFAULT_CATEGORY_PREF_KEY = "default_category"
        private const val LIBRARY_UPDATE_CATEGORIES_PREF_KEY = "library_update_categories"
        private const val LIBRARY_UPDATE_CATEGORIES_EXCLUDE_PREF_KEY = "library_update_categories_exclude"
        val categoryPreferenceKeys = setOf(
            DEFAULT_CATEGORY_PREF_KEY,
            LIBRARY_UPDATE_CATEGORIES_PREF_KEY,
            LIBRARY_UPDATE_CATEGORIES_EXCLUDE_PREF_KEY,
        )
    }
}
