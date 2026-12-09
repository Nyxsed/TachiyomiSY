package tachiyomi.data.source

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState
import exh.metadata.metadata.RaisedSearchMetadata
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.repository.SourcePagingSource
import java.math.BigInteger

/**
 * SY-specific file
 */
class NewOnlyPagingSourceTest {

    @Test
    fun `reverses all matching pages and stops at the first library title`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/12/token", "/g/4/token"),
                81L to page(132, "/g/11/token", "/g/8/token", "/g/5/token", "/g/13/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(manga("/g/9/token"), manga("/g/6/token"), manga("/g/5/token"))
        }

        val page = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        page.data.map { it.first.url } shouldBe listOf("/g/11/token", "/g/12/token")
        page.nextKey shouldBe null
        latest.requestedKeys shouldBe listOf(null, 81L)
    }

    @Test
    fun `stops at the first library title in latest order when IDs are opaque`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/manga/newest"),
                81L to page(132, "/manga/second", "/manga/first-favorite", "/manga/older"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(manga("/manga/second-favorite"), manga("/manga/first-favorite"))
        }

        val page = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        page.data.map { it.first.url } shouldBe listOf("/manga/second", "/manga/newest")
        page.nextKey shouldBe null
        latest.requestedKeys shouldBe listOf(null, 81L)
    }

    @Test
    fun `compares UUIDs as unsigned values and ignores their letter case`() = runTest {
        val lower = "/manga/7fffffff-0000-4000-8000-000000000000"
        val equal = "/manga/8000000a-0000-4000-8000-000000000000"
        val higher = "/manga/8000000b-0000-4000-8000-000000000000"
        val latest = LatestSource(mapOf(null to page(null, equal, higher, lower)))
        val source = NewOnlyPagingSource({ latest }) {
            listOf(manga("/manga/8000000A-0000-4000-8000-000000000000"))
        }

        val page = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        page.data.map { it.first.url } shouldBe listOf(higher)
        page.nextKey shouldBe null
    }

    @Test
    fun `returns the same latest page for an empty library`() = runTest {
        val firstPage = page(81, "/manga/first-title", "/g/2/token")
        val secondPage = page(null, "/manga/older-title")
        val latest = LatestSource(mapOf(null to firstPage, 81L to secondPage))
        val source = NewOnlyPagingSource({ latest }) { emptyList() }

        source.load(LoadParams.Refresh(null, 20, false)) shouldBe firstPage
        source.load(LoadParams.Append(81, 20, false)) shouldBe secondPage
    }

    @Test
    fun `a favorite at the top ends pagination with no results`() = runTest {
        val latest = LatestSource(mapOf(null to page(81, "/g/10/token", "/g/9/token")))
        val source = NewOnlyPagingSource({ latest }) { listOf(manga("/g/10/token")) }

        source.load(LoadParams.Refresh(null, 20, false)) shouldBe page(null)
        latest.requestedKeys shouldBe listOf(null)
    }

    @Test
    fun `an empty last source page finishes the reversed list`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/10/token", "/g/9/token"),
                81L to LoadResult.Error(NoResultsException()),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) { listOf(manga("/g/7/token")) }

        source.load(LoadParams.Refresh(null, 20, false)) shouldBe page(null, "/g/9/token", "/g/10/token")
    }

    @Test
    fun `recognizes numeric paths and explicit query IDs without interpreting slugs as IDs`() {
        SourceMangaId.fromUrl("https://example.org/g/123/token?lang=en") shouldBe SourceMangaId.fromUrl("/g/123/token")
        SourceMangaId.fromUrl("/series?manga_id=456&lang=en")?.value shouldBe BigInteger.valueOf(456L)
        SourceMangaId.fromUrl("/manga/86-eighty-six") shouldBe null
        SourceMangaId.fromUrl("/manga/123/chapter/4") shouldBe null
    }

    private fun manga(url: String) = Manga.create().copy(url = url)

    private fun page(next: Long?, vararg urls: String): LoadResult.Page<Long, Pair<Manga, RaisedSearchMetadata?>> {
        return LoadResult.Page(urls.map { manga(it) to null }, prevKey = null, nextKey = next)
    }

    private class LatestSource(
        private val pages: Map<Long?, LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>>>,
    ) : SourcePagingSource() {
        val requestedKeys = mutableListOf<Long?>()

        override fun getRefreshKey(state: PagingState<Long, Pair<Manga, RaisedSearchMetadata?>>): Long? = null

        override suspend fun load(params: LoadParams<Long>): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
            requestedKeys += params.key
            return pages.getValue(params.key)
        }
    }
}
