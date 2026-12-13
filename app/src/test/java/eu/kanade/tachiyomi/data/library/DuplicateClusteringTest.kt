package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.data.library.FindLibraryDuplicates.Match
import eu.kanade.tachiyomi.data.library.FindLibraryDuplicates.Reason
import eu.kanade.tachiyomi.data.library.FindLibraryDuplicates.Title
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * SY-specific file
 */
class DuplicateClusteringTest {

    @Test
    fun `a chain of pairs becomes one group`() {
        val first = title(1)
        val second = title(2)
        val third = title(3)

        val groups = clusterDuplicates(
            listOf(
                Match(first, second, listOf(Reason.TITLE)),
                Match(second, third, listOf(Reason.COVER)),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L, 3L), groups.single().titles.map { it.id })
        assertEquals(listOf(Reason.COVER, Reason.TITLE), groups.single().reasons)
    }

    @Test
    fun `separate pairs stay apart`() {
        val groups = clusterDuplicates(
            listOf(
                Match(title(1), title(2), listOf(Reason.TITLE)),
                Match(title(3), title(4), listOf(Reason.TITLE)),
            ),
        )

        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), groups.map { group -> group.titles.map { it.id } })
    }

    @Test
    fun `tracker evidence ranks a group first, then group size`() {
        val groups = clusterDuplicates(
            listOf(
                Match(title(1), title(2), listOf(Reason.TITLE)),
                Match(title(2), title(3), listOf(Reason.TITLE)),
                Match(title(4), title(5), listOf(Reason.COVER)),
                Match(title(6), title(7), listOf(Reason.TRACKER)),
            ),
        )

        assertEquals(
            listOf(listOf(6L, 7L), listOf(1L, 2L, 3L), listOf(4L, 5L)),
            groups.map { group -> group.titles.map { it.id } },
        )
    }

    private fun title(id: Long) = Title(id = id, name = "title $id", source = 1, cachedCoverPath = null)
}
