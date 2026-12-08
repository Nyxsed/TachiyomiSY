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
    fun `filters by the largest comparable remote ID and preserves the latest cursor`() = runTest {
        val latest = listOf("/g/10/token", "/g/4/token", "/g/6/token", "/g/7/token")
        val source = NewOnlyPagingSource(LatestSource(latest)) {
            listOf(manga("/g/6/token"), manga("/g/5/token"))
        }

        val page = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        page.data.map { it.first.url } shouldBe listOf("/g/10/token", "/g/7/token")
        page.nextKey shouldBe 81L
    }

    @Test
    fun `stops at the first library title in latest order when IDs are opaque`() = runTest {
        val latest = listOf("/manga/top-title", "/manga/first-favorite", "/manga/older-title", "/manga/second-favorite")
        val source = NewOnlyPagingSource(LatestSource(latest)) { listOf(manga(latest.last()), manga(latest[1])) }

        val page = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        page.data.map { it.first.url } shouldBe listOf(latest.first())
        page.nextKey shouldBe null
    }

    @Test
    fun `compares UUIDs as unsigned values and ignores their letter case`() = runTest {
        val lower = "/manga/7fffffff-0000-4000-8000-000000000000"
        val equal = "/manga/8000000a-0000-4000-8000-000000000000"
        val higher = "/manga/8000000b-0000-4000-8000-000000000000"
        val source = NewOnlyPagingSource(LatestSource(listOf(lower, equal, higher))) {
            listOf(manga("/manga/8000000A-0000-4000-8000-000000000000"), manga(lower))
        }

        val page = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        page.data.map { it.first.url } shouldBe listOf(higher)
        page.nextKey shouldBe 81L
    }

    @Test
    fun `returns the same latest page for an empty library`() = runTest {
        val latest = LatestSource(listOf("/manga/first-title", "/g/2/token"))
        val source = NewOnlyPagingSource(latest) { emptyList() }
        val request = LoadParams.Refresh<Long>(null, 20, false)

        source.load(request) shouldBe latest.load(request)
    }

    @Test
    fun `recognizes numeric paths and explicit query IDs without interpreting slugs as IDs`() {
        SourceMangaId.fromUrl("https://example.org/g/123/token?lang=en") shouldBe SourceMangaId.fromUrl("/g/123/token")
        SourceMangaId.fromUrl("/series?manga_id=456&lang=en")?.value shouldBe BigInteger.valueOf(456L)
        SourceMangaId.fromUrl("/manga/86-eighty-six") shouldBe null
        SourceMangaId.fromUrl("/manga/123/chapter/4") shouldBe null
    }

    private fun manga(url: String) = Manga.create().copy(url = url)

    private inner class LatestSource(private val urls: List<String>) : SourcePagingSource() {
        override fun getRefreshKey(state: PagingState<Long, Pair<Manga, RaisedSearchMetadata?>>): Long? = null

        override suspend fun load(params: LoadParams<Long>): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
            return LoadResult.Page(urls.map { manga(it) to null }, prevKey = null, nextKey = 81)
        }
    }
}
