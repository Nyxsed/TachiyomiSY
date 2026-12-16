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
    fun `stops at the freshest library title in latest, not the one added to library last`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/103/token", "/g/102/token", "/g/101/token", "/g/50/token"),
                81L to page(null, "/g/20/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/101/token", addedAt = 1_000), favorite("/g/10/token", addedAt = 5_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/102/token", "/g/103/token")
        latest.requestedKeys shouldBe listOf(null)
    }

    @Test
    fun `shows everything above the first library title across pages`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/40/token", "/g/30/token"),
                81L to page(132, "/g/25/token", "/g/10/token", "/g/20/token"),
                132L to page(null, "/g/15/token", "/g/5/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/10/token", addedAt = 2_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/25/token", "/g/30/token", "/g/40/token")
        result.nextKey shouldBe null
        latest.requestedKeys shouldBe listOf(null, 81L)
    }

    @Test
    fun `stops at the first library title even when a newer id sits below it`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(81, "/g/105/token", "/g/101/token", "/g/150/token", "/g/99/token"),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/101/token", addedAt = 1_000), favorite("/g/99/token", addedAt = 5_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/105/token")
        latest.requestedKeys shouldBe listOf(null)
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
            listOf(favorite("/manga/second-favorite", addedAt = 1_000), favorite("/manga/first-favorite", addedAt = 2_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/manga/second", "/manga/newest")
        latest.requestedKeys shouldBe listOf(null, 81L)
    }

    @Test
    fun `a favorite at the top ends with no results`() = runTest {
        val latest = LatestSource(mapOf(null to page(81, "/g/10/token", "/g/9/token")))
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/10/token", addedAt = 1_000)) }

        source.load(LoadParams.Refresh(null, 20, false)) shouldBe page(null)
        latest.requestedKeys shouldBe listOf(null)
    }

    @Test
    fun `recognizes a favorite by its source id when the feed spells the url differently`() = runTest {
        val latest = LatestSource(mapOf(null to page(null, "/g/5/token", "/g/10/token/")))
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/10/token", addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/5/token")
    }

    @Test
    fun `recognizes a uuid favorite regardless of letter case`() = runTest {
        val latest = LatestSource(
            mapOf(
                null to page(
                    null,
                    "/manga/8000000b-0000-4000-8000-000000000000",
                    "/manga/8000000a-0000-4000-8000-000000000000",
                    "/manga/7fffffff-0000-4000-8000-000000000000",
                ),
            ),
        )
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/manga/8000000A-0000-4000-8000-000000000000", addedAt = 1_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/manga/8000000b-0000-4000-8000-000000000000")
    }

    @Test
    fun `uses the newest favorite id when no favorite is in the feed`() = runTest {
        val latest = LatestSource(mapOf(null to page(null, "/g/70/token", "/g/30/token", "/g/20/token")))
        val source = NewOnlyPagingSource({ latest }) {
            listOf(favorite("/g/50/token", addedAt = 1_000), favorite("/g/10/token", addedAt = 5_000))
        }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.map { it.first.url } shouldBe listOf("/g/70/token")
        latest.requestedKeys shouldBe listOf(null)
    }

    @Test
    fun `reads at most twenty pages when no favorite is in the feed`() = runTest {
        val latest = LatestSource { key -> page((key ?: 1) + 1, "/g/${900 + (key ?: 1)}/token") }
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/g/10/token", addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data.size shouldBe 20
        latest.requestedKeys.size shouldBe 20
    }

    @Test
    fun `returns no titles when an opaque favorite is not in the feed`() = runTest {
        val latest = LatestSource(mapOf(null to page(null, "/manga/newest", "/manga/older")))
        val source = NewOnlyPagingSource({ latest }) { listOf(favorite("/manga/my-favorite", addedAt = 1_000)) }

        val result = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page

        result.data shouldBe emptyList()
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
