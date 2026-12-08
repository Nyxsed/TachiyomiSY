package tachiyomi.data.source

import androidx.paging.PagingState
import exh.metadata.metadata.RaisedSearchMetadata
import kotlinx.coroutines.CancellationException
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.repository.SourcePagingSource

/**
 * SY-specific file
 */
internal class NewOnlyPagingSource(
    private val latest: SourcePagingSource,
    private val getFavorites: suspend () -> List<Manga>,
) : SourcePagingSource() {
    private var favoriteUrls = emptySet<String>()
    private var cutoff: SourceMangaId? = null

    override fun getRefreshKey(state: PagingState<Long, Pair<Manga, RaisedSearchMetadata?>>): Long? = null

    override suspend fun load(params: LoadParams<Long>): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
        return try {
            if (params is LoadParams.Refresh) {
                favoriteUrls = getFavorites().mapTo(mutableSetOf()) { it.url }
                val favoriteIds = favoriteUrls.mapNotNull(SourceMangaId::fromUrl)
                val formats = favoriteIds.map { it.format }.distinct()
                cutoff = favoriteIds.takeIf { it.size == favoriteUrls.size && formats.size == 1 }
                    ?.maxBy { it.value }
            }

            val page = latest.load(params)
            if (page is LoadResult.Page && favoriteUrls.isNotEmpty()) {
                filter(page)
            } else {
                page
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    private fun filter(
        page: LoadResult.Page<Long, Pair<Manga, RaisedSearchMetadata?>>,
    ): LoadResult.Page<Long, Pair<Manga, RaisedSearchMetadata?>> {
        val threshold = cutoff
        if (threshold != null) {
            val matches = page.data.filter { (manga, _) ->
                val id = SourceMangaId.fromUrl(manga.url)
                id != null && id.format == threshold.format && id.value > threshold.value
            }
            return page.copy(data = matches)
        }

        val boundary = page.data.indexOfFirst { (manga, _) -> manga.url in favoriteUrls }
        return if (boundary < 0) page else page.copy(data = page.data.take(boundary), nextKey = null)
    }
}
