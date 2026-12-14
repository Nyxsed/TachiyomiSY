package tachiyomi.data.manga

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import tachiyomi.data.InMemoryDatabase

/**
 * SY-specific file
 */
class OrganizeByTagMoveTest {

    private val db = InMemoryDatabase()
    private val repository = MangaRepositoryImpl(db.database, db.driver)

    @AfterEach
    fun close() {
        db.close()
    }

    @Test
    fun `a move records the categories each title had and can be undone`() = runTest {
        db.create()
        insertCategory(1)
        insertCategory(2)
        insertCategory(3)
        insertManga(10)
        insertCategoryLink(10, 1)
        insertCategoryLink(10, 3)

        val move = repository.moveMangaToCategories(1, mapOf(10L to setOf(2L)))

        move.moved shouldBe 1
        move.previous shouldBe mapOf(10L to setOf(1L, 3L))
        categoriesOf(10) shouldContainExactlyInAnyOrder listOf(2L, 3L)

        repository.restoreMangaCategories(move.previous)

        categoriesOf(10) shouldContainExactlyInAnyOrder listOf(1L, 3L)
    }

    @Test
    fun `titles outside the source tab or without a destination stay put`() = runTest {
        db.create()
        insertCategory(1)
        insertCategory(2)
        insertManga(10)
        insertManga(11)
        insertCategoryLink(10, 1)
        insertCategoryLink(11, 1)

        val move = repository.moveMangaToCategories(1, mapOf(10L to setOf(2L)))

        move.moved shouldBe 1
        move.previous.keys shouldBe setOf(10L)
        categoriesOf(10) shouldContainExactlyInAnyOrder listOf(2L)
        categoriesOf(11) shouldContainExactlyInAnyOrder listOf(1L)
    }

    private suspend fun categoriesOf(mangaId: Long): List<Long> =
        repository.getLibraryManga().first { it.manga.id == mangaId }.categories

    private suspend fun insertCategory(id: Long) {
        db.execute("INSERT INTO category (id, name, `order`, flags) VALUES ($id, 'c$id', $id, 0)")
    }

    private suspend fun insertCategoryLink(mangaId: Long, categoryId: Long) {
        db.execute("INSERT INTO manga_category (manga_id, category_id) VALUES ($mangaId, $categoryId)")
    }

    private suspend fun insertManga(id: Long) {
        db.execute(
            """
            INSERT INTO manga (
                id, source_id, remote_url, remote_title, remote_status, remote_update_strategy, remote_memo,
                user_favorite_at, user_notes, user_reader_flags, user_chapter_flags,
                state_chapter_fetch_interval, state_initialized, state_last_modified_at
            ) VALUES ($id, 1, '/m$id', 'm', 0, 0, X'7B7D', 1, '', 0, 0, 0, 0, 0)
            """.trimIndent(),
        )
    }
}
