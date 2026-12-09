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
    private val createLatest: () -> SourcePagingSource,
    private val getFavorites: suspend () -> List<Manga>,
) : SourcePagingSource() {
    private var unfilteredLatest: SourcePagingSource? = null

    override fun getRefreshKey(state: PagingState<Long, Pair<Manga, RaisedSearchMetadata?>>): Long? = null

    override suspend fun load(params: LoadParams<Long>): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
        return try {
            if (params !is LoadParams.Refresh) {
                return checkNotNull(unfilteredLatest).load(params)
            }

            val favoriteUrls = getFavorites().mapTo(mutableSetOf()) { it.url }
            val latest = createLatest()
            if (favoriteUrls.isEmpty()) {
                unfilteredLatest = latest
                return latest.load(params)
            }

            loadNewManga(latest, params, favoriteUrls)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    private suspend fun loadNewManga(
        latest: SourcePagingSource,
        refresh: LoadParams.Refresh<Long>,
        favoriteUrls: Set<String>,
    ): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
        val favoriteIds = favoriteUrls.mapNotNull(SourceMangaId::fromUrl)
        val formats = favoriteIds.map { it.format }.distinct()
        val threshold = favoriteIds.takeIf { it.size == favoriteUrls.size && formats.size == 1 }
            ?.maxBy { it.value }
        val matches = mutableListOf<Pair<Manga, RaisedSearchMetadata?>>()
        val requestedKeys = hashSetOf(refresh.key ?: 1L)
        var request: LoadParams<Long> = refresh

        while (true) {
            when (val page = latest.load(request)) {
                is LoadResult.Page -> {
                    val beforeFavorite = page.data.takeWhile { (manga, _) -> manga.url !in favoriteUrls }
                    matches += beforeFavorite.filter { (manga, _) ->
                        threshold == null || isAboveThreshold(manga, threshold)
                    }
                    val nextKey = page.nextKey
                    if (beforeFavorite.size < page.data.size || nextKey == null) break
                    check(requestedKeys.add(nextKey)) { "Latest repeated a page key: $nextKey" }
                    request = LoadParams.Append(nextKey, refresh.loadSize, refresh.placeholdersEnabled)
                }
                is LoadResult.Error -> {
                    if (page.throwable is NoResultsException) break
                    return page
                }
                is LoadResult.Invalid -> return page
            }
        }

        // The oldest match is known once Latest reaches the library.
        return LoadResult.Page(data = matches.asReversed(), prevKey = null, nextKey = null)
    }

    private fun isAboveThreshold(manga: Manga, threshold: SourceMangaId): Boolean {
        val id = SourceMangaId.fromUrl(manga.url)
        return id != null && id.format == threshold.format && id.value > threshold.value
    }
}
