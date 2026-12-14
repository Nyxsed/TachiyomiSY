package eu.kanade.tachiyomi.ui.favourites

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.library.model.TagNames
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * SY-specific file
 */
class TagMergingTest {

    @Test
    fun `a merge only writes an alias and removing it brings the tag back`() = runTest {
        val preferences = LibraryPreferences(CachingObjectStore())

        preferences.mergeTags("Science Fiction", "Sci-Fi")

        val aliases = preferences.tagAliases().get()
        aliases shouldBe mapOf("science fiction" to "sci fi")
        TagNames.resolve("Science Fiction", aliases) shouldBe "sci fi"
        TagNames.resolve("Sci-Fi", aliases) shouldBe "sci fi"

        preferences.tagAliases().set(aliases - "science fiction")

        TagNames.resolve("Science Fiction", preferences.tagAliases().get()) shouldBe "science fiction"
        TagNames.resolve("Sci-Fi", preferences.tagAliases().get()) shouldBe "sci fi"
    }

    /** The in-memory store hands out a fresh preference per call, so object values would not survive a write. */
    private class CachingObjectStore : PreferenceStore by InMemoryPreferenceStore() {
        private val objects = mutableMapOf<String, Preference<*>>()

        @Suppress("UNCHECKED_CAST")
        override fun <T> getObjectFromString(
            key: String,
            defaultValue: T,
            serializer: (T) -> String,
            deserializer: (String) -> T,
        ): Preference<T> = objects.getOrPut(key) {
            InMemoryPreferenceStore.InMemoryPreference(key, null, defaultValue)
        } as Preference<T>
    }
}
