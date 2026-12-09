package eu.kanade.tachiyomi.ui.favourites

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.data.Favourites_label
import tachiyomi.data.Favourites_manga
import tachiyomi.data.manga.FavouritesRepository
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
                    Favourites_label("tag", "Drama", "tags", "Merged tags"),
                    Favourites_label("tag", "Драма", "tags", "Merged tags"),
                    Favourites_label("tag", "Action", null, null),
                    Favourites_label("author", "Yamada", "authors", "Merged authors"),
                    Favourites_label("author", "A. Yamada", "authors", "Merged authors"),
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
}
