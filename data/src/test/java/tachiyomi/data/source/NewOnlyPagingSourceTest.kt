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
import kotlin.time.Instant

/**
 * SY-specific file
 */
class NewOnlyPagingSourceTest {

    @Test
    fun `shows everything above the title added last across pages`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/40/token", "/g/30/token"),
                81L to page(132, "/g/25/token", "/g/10/token", "/g/20/token"),
                132L to page(null, "/g/15/token", "/g/5/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/10/token", addedAt = 2_000), favorite("/g/30/token", addedAt = 1_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe
            listOf("/g/15/token", "/g/20/token", "/g/25/token", "/g/30/token", "/g/40/token")
        result.nextKey shouldBe null
        latest.requestedKeys shouldBe listOf(null, 81L, 132L)
    }

    @Test
    fun `does not stop at a favorite updated after the last library addition`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/50/token", "/g/90/token", "/g/100/token"),
                81L to page(null, "/g/5/token", "/g/7/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/100/token", addedAt = 3_000), favorite("/g/50/token", addedAt = 1_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/90/token", "/g/50/token")
        latest.requestedKeys shouldBe listOf(null, 81L)
    }

    @Test
    fun `keeps titles that fell below the anchor and stops once a page has none`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/10/token"),
                81L to page(132, "/g/30/token", "/g/3/token"),
                132L to page(null, "/g/2/token", "/g/4/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/10/token", addedAt = 2_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/30/token")
        latest.requestedKeys shouldBe listOf(null, 81L, 132L)
    }

    @Test
    fun `picks the anchor by the library addition time, not by feed order`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/20/token", "/g/15/token", "/g/10/token", "/g/30/token"),
                81L to page(null, "/g/4/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/20/token", addedAt = 1_000), favorite("/g/10/token", addedAt = 5_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/30/token", "/g/15/token", "/g/20/token")
    }

    @Test
    fun `reads at most twenty pages when the anchor is not in the feed`() = runTest {
        val latest = LatestSource { key -> page((key ?: 1) + 1, "/g/${900 + (key ?: 1)}/token") }
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/10/token", addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.size shouldBe 20
        latest.requestedKeys.size shouldBe 20
    }

    @Test
    fun `keeps only titles created after an anchor that has left the feed`() = runTest {
        val latest = LatestSource(mapOf(null to page(null, "/g/70/token", "/g/30/token", "/g/20/token")))
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/50/token", addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/70/token")
        latest.requestedKeys shouldBe listOf(null)
    }

    @Test
    fun `matches uuid titles by position only`() = runTest {
        val anchor = "/manga/00000000-0000-4000-8000-000000000001"
        val latest = LatestSource(
            mapOf(
                null to page(
                    81,
                    "/manga/00000000-0000-4000-8000-000000000002",
                    anchor,
                    "/manga/00000000-0000-4000-8000-000000000003",
                ),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite(anchor, addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/manga/00000000-0000-4000-8000-000000000002")
        latest.requestedKeys shouldBe listOf(null)
    }

    @Test
    fun `recognizes the anchor by its source id when the feed spells the url differently`() = runTest {
        val latest = LatestSource(mapOf(null to page(null, "/g/5/token", "/g/10/token/")))
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/10/token", addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/5/token")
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
    fun `an empty last source page finishes the reversed list`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/10/token", "/g/9/token"),
                81L to LoadResult.Error(NoResultsException()),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/7/token", addedAt = 1_000)) }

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

    private fun favorite(url: String, addedAt: Long) = manga(url).copy(
        favoriteAt = Instant.fromEpochMilliseconds(addedAt),
    )

    private fun page(next: Long?, vararg urls: String): LoadResult.Page<Long, Pair<Manga, RaisedSearchMetadata?>> {
        return LoadResult.Page(urls.map { manga(it) to null }, prevKey = null, nextKey = next)
    }

    private class LatestSource(
        private val pages: Map<Long?, LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>>>,
    ) : SourcePagingSource() {
        constructor(nextPage: (Long?) -> LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>>) : this(emptyMap()) {
            generate = nextPage
        }

        val requestedKeys = mutableListOf<Long?>()
        private var generate: ((Long?) -> LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>>)? = null

        override fun getRefreshKey(state: PagingState<Long, Pair<Manga, RaisedSearchMetadata?>>): Long? = null

        override suspend fun load(params: LoadParams<Long>): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
            requestedKeys += params.key
            return generate?.invoke(params.key) ?: pages.getValue(params.key)
        }
    }
}
