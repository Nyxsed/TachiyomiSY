package eu.kanade.tachiyomi.ui.favourites

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * SY-specific file
 */
class FavouritesPreferencesTest {

    @Test
    fun `favourites screens keep their own sort`() {
        val preferences = FavouritesPreferences(CachingPreferenceStore())

        preferences.sort(FavouritesKind.TAGS).set(FavouritesSort.MANGA_COUNT)
        preferences.graphEditorSort().set(FavouritesSort.VISITS)
        preferences.graphsSort().set(FavouritesSort.RANDOM)
        preferences.sort(FavouritesKind.TAGS, frequent = true).set(FavouritesSort.NAME)

        preferences.sort(FavouritesKind.TAGS).get() shouldBe FavouritesSort.MANGA_COUNT
        preferences.sort(FavouritesKind.TAGS, frequent = true).get() shouldBe FavouritesSort.NAME
        preferences.graphEditorSort().get() shouldBe FavouritesSort.VISITS
        preferences.graphsSort().get() shouldBe FavouritesSort.RANDOM
    }

    @Test
    fun `favourites list display is kept per section`() {
        val preferences = FavouritesPreferences(CachingPreferenceStore())

        preferences.display(FavouritesKind.TAGS).set(FavouritesDisplay.PREVIEWS)

        preferences.display(FavouritesKind.TAGS).get() shouldBe FavouritesDisplay.PREVIEWS
        preferences.display(FavouritesKind.TAGS, frequent = true).get() shouldBe FavouritesDisplay.LIST
    }

    @Test
    fun `collection screens keep their own sort`() {
        val store = CachingPreferenceStore()
        val library = LibraryPreferences(store)
        val list = FavouritesListRoute(FavouritesKind.TAGS, frequent = false)
        val action = library.forCollection(FavouritesTitlesRoute(list, name = "action"))
        val drama = library.forCollection(FavouritesTitlesRoute(list, name = "drama"))
        val cloud = library.forCollection(FavouritesTitlesRoute(list, name = "fantasy", anyTags = listOf("fantasy")))
        val otherCloud = library.forCollection(FavouritesTitlesRoute(list, name = "romance", anyTags = listOf("romance")))

        val sort = LibrarySort(LibrarySort.Type.LastRead, LibrarySort.Direction.Descending)
        action.sortingMode.set(sort)

        val cloudDefault = LibrarySort(LibrarySort.Type.TagSpecificity, LibrarySort.Direction.Descending)
        action.sortingMode.get() shouldBe sort
        drama.sortingMode.get() shouldBe LibrarySort.default
        cloud.sortingMode.get() shouldBe cloudDefault
        otherCloud.sortingMode.get() shouldBe cloudDefault
        library.sortingMode.get() shouldBe LibrarySort.default
    }

    private class CachingPreferenceStore : PreferenceStore by InMemoryPreferenceStore() {
        private val preferences = mutableMapOf<String, Preference<*>>()

        @Suppress("UNCHECKED_CAST")
        private fun <T> cached(key: String, defaultValue: T): Preference<T> = preferences.getOrPut(key) {
            InMemoryPreferenceStore.InMemoryPreference(key, null, defaultValue)
        } as Preference<T>

        override fun getString(key: String, defaultValue: String): Preference<String> = cached(key, defaultValue)

        override fun getLong(key: String, defaultValue: Long): Preference<Long> = cached(key, defaultValue)

        override fun getInt(key: String, defaultValue: Int): Preference<Int> = cached(key, defaultValue)

        override fun getFloat(key: String, defaultValue: Float): Preference<Float> = cached(key, defaultValue)

        override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> = cached(key, defaultValue)

        override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> =
            cached(key, defaultValue)

        override fun <T> getObjectFromString(
            key: String,
            defaultValue: T,
            serializer: (T) -> String,
            deserializer: (String) -> T,
        ): Preference<T> = cached(key, defaultValue)

        override fun <T> getObjectFromInt(
            key: String,
            defaultValue: T,
            serializer: (T) -> Int,
            deserializer: (Int) -> T,
        ): Preference<T> = cached(key, defaultValue)

        override fun <T> getObjectSetFromStringSet(
            key: String,
            defaultValue: Set<T>,
            serializer: (T) -> String,
            deserializer: (String) -> T?,
        ): Preference<Set<T>> = cached(key, defaultValue)
    }
}
