package tachiyomi.data.manga

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import tachiyomi.data.InMemoryDatabase
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.library.model.TagGraphNode

/**
 * SY-specific file
 */
class FavouritesTagGraphTest {

    private val db = InMemoryDatabase()
    private val repository = FavouritesRepository(db.database)

    @AfterEach
    fun close() {
        db.close()
    }

    @Test
    fun `saved graphs keep their nodes and mode`() = runTest {
        db.create()

        repository.saveGraph(
            id = "graph",
            name = "Long list",
            favouritesOnly = false,
            nodes = listOf(
                TagGraphNode("action"),
                TagGraphNode("funny", "group-id"),
                TagGraphNode("comedy", excluded = true),
            ),
        )

        repository.snapshot().graphs shouldBe listOf(
            SavedTagGraph(
                id = "graph",
                name = "Long list",
                favouritesOnly = false,
                nodes = listOf(
                    TagGraphNode("action"),
                    TagGraphNode("funny", "group-id"),
                    TagGraphNode("comedy", excluded = true),
                ),
            ),
        )
    }

    @Test
    fun `saving over a graph replaces its nodes`() = runTest {
        db.create()
        repository.saveGraph("graph", "Graph", true, listOf(TagGraphNode("action"), TagGraphNode("drama")))

        repository.saveGraph("graph", "Renamed", false, listOf(TagGraphNode("comedy")))

        repository.snapshot().graphs shouldBe listOf(
            SavedTagGraph("graph", "Renamed", favouritesOnly = false, nodes = listOf(TagGraphNode("comedy"))),
        )
    }

    @Test
    fun `a deleted graph is gone`() = runTest {
        db.create()
        repository.saveGraph("first", "First", true, listOf(TagGraphNode("action")))
        repository.saveGraph("second", "Second", true, listOf(TagGraphNode("drama")))

        repository.deleteGraph("first")

        repository.snapshot().graphs.map { it.id } shouldBe listOf("second")
    }

    @Test
    fun `restoring a snapshot adds its graphs`() = runTest {
        db.create()
        val graph = SavedTagGraph("restored", "Restored", false, listOf(TagGraphNode("action", excluded = true)))

        repository.restore(FavouritesRepository.Snapshot(emptyList(), emptyList(), listOf(graph)))

        repository.snapshot().graphs shouldBe listOf(graph)
    }
}
