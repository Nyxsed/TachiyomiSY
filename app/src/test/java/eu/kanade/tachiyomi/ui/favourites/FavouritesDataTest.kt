package eu.kanade.tachiyomi.ui.favourites

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.data.Favourites_manga
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.data.manga.FavouritesRepository.Label
import tachiyomi.domain.manga.model.Manga

/**
 * SY-specific file
 */
class FavouritesDataTest {

    @Test
    fun `grouped authors count a shared title once and members still have individual lists`() {
        val first = Manga.create().copy(id = 1, source = 42, url = "/a", ogAuthor = "Yamada, A. Yamada", ogGenre = listOf("Drama", "Драма"))
        val second = Manga.create().copy(id = 2, source = 42, url = "/b", ogAuthor = "A. Yamada", ogGenre = listOf("Драма"))
        val data = FavouritesData(
            library = listOf(first, second),
            snapshot = FavouritesRepository.Snapshot(
                manga = listOf(Favourites_manga(42, "/a", true, 10), Favourites_manga(42, "/b", false, 5)),
                labels = listOf(
                    Label("tag", "Drama", "tags", "Merged tags"),
                    Label("tag", "Драма", "tags", "Merged tags"),
                    Label("tag", "Action"),
                    Label("author", "Yamada", "authors", "Merged authors"),
                    Label("author", "A. Yamada", "authors", "Merged authors"),
                ),
            ),
        )

        val groupedAuthor = data.labels(FavouritesKind.AUTHORS, frequent = true).single()
        groupedAuthor.name shouldBe "Merged authors"
        groupedAuthor.visits shouldBe 15L
        groupedAuthor.manga.map { it.manga.id }.toSet() shouldBe setOf(1L, 2L)
        val route = FavouritesTitlesRoute(FavouritesListRoute(FavouritesKind.AUTHORS, false), "Yamada", individual = true)
        data.titles(route).map { it.manga.id } shouldBe listOf(1L)

        data.labels(FavouritesKind.TAGS, frequent = false).map { it.name } shouldBe listOf("Merged tags", "Action")
        data.labels(FavouritesKind.TAGS, frequent = true).map { it.name to it.visits } shouldBe
            listOf("Драма" to 15L, "Drama" to 10L)
    }

    @Test
    fun `tag groups apply exclusions to any and all and share members`() {
        val library = listOf(
            listOf("Drama"),
            listOf("Comedy"),
            listOf("Drama", "Comedy"),
            listOf("Drama", "Comedy", "Romance"),
            listOf("Drama", "Comedy", "Parody"),
            listOf("Romance"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                manga = emptyList(),
                labels = listOf(
                    Label("tag", "Drama"),
                    Label("tag", "Drama", "any", "Any"),
                    Label("tag", "Comedy", "any", "Any"),
                    Label("tag", "Romance", "any", "Any", excluded = true),
                    Label("tag", "Drama", "all", "All", requireAll = true),
                    Label("tag", "Comedy", "all", "All", requireAll = true),
                    Label("tag", "Romance", "all", "All", requireAll = true, excluded = true),
                    Label("tag", "Parody", "all", "All", requireAll = true, excluded = true),
                    Label("tag", "Drama", "missing", "Missing", requireAll = true),
                    Label("tag", "Missing", "missing", "Missing", requireAll = true),
                ),
            ),
        )

        data.labels(FavouritesKind.TAGS, frequent = false).associate { it.name to it.manga.map { title -> title.manga.id } } shouldBe mapOf(
            "All" to listOf(3L),
            "Any" to listOf(1L, 2L, 3L, 5L),
            "Missing" to emptyList(),
            "Drama" to listOf(1L, 3L, 4L, 5L),
        )
    }
}
