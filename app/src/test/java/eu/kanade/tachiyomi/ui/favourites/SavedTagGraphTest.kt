package eu.kanade.tachiyomi.ui.favourites

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

/**
 * SY-specific file
 */
class SavedTagGraphTest {

    @Test
    fun `saved graphs survive a round trip`() {
        val graphs = listOf(
            SavedTagGraph(
                name = "Action and comedy",
                favouritesOnly = false,
                nodes = listOf(FavouritesTagNode("action"), FavouritesTagNode("comedy")),
            ),
            SavedTagGraph(
                name = "Funny action",
                nodes = listOf(FavouritesTagNode("action"), FavouritesTagNode("Funny", "funny")),
            ),
        )

        decodeSavedTagGraphs(encodeSavedTagGraphs(graphs)) shouldBe graphs
    }

    @Test
    fun `unreadable saved graphs are ignored`() {
        decodeSavedTagGraphs("not json") shouldBe emptyList()
        decodeSavedTagGraphs("""[{"unexpected":"value"}]""") shouldBe emptyList()
    }
}
