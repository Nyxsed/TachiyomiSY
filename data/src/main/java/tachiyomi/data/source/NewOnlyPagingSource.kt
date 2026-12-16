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

            val favorites = getFavorites()
            val latest = createLatest()
            if (favorites.isEmpty()) {
                unfilteredLatest = latest
                return latest.load(params)
            }

            loadNewManga(latest, params, favorites)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    private suspend fun loadNewManga(
        latest: SourcePagingSource,
        refresh: LoadParams.Refresh<Long>,
        favorites: List<Manga>,
    ): LoadResult<Long, Pair<Manga, RaisedSearchMetadata?>> {
        val favoriteUrls = favorites.mapTo(hashSetOf()) { it.url }
        val favoriteIds = favorites.mapNotNullTo(hashSetOf()) { SourceMangaId.fromUrl(it.url) }
        val newestFavoriteIds = favoriteIds
            .groupBy { it.format }
            .mapValues { (_, ids) -> ids.maxOf { it.value } }
        val matches = mutableListOf<Pair<Manga, RaisedSearchMetadata?>>()
        val requestedKeys = hashSetOf(refresh.key ?: 1L)
        var request: LoadParams<Long> = refresh
        var reachedFavorite = false
        var pagesLeft = MAX_PAGES

        while (pagesLeft-- > 0) {
            when (val page = latest.load(request)) {
                is LoadResult.Page -> {
                    for (entry in page.data) {
                        if (isFavorite(entry.first, favoriteUrls, favoriteIds)) {
                            reachedFavorite = true
                            break
                        }
                        matches += entry
                    }
                    if (reachedFavorite) break
                    val nextKey = page.nextKey ?: break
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

        val result = if (reachedFavorite) {
            matches
        } else {
            // None of the library titles is in the scanned feed, so fall back to the newest
            // source id among them as the boundary.
            matches.filter { (manga, _) ->
                val id = SourceMangaId.fromUrl(manga.url) ?: return@filter false
                val newest = newestFavoriteIds[id.format] ?: return@filter false
                id.value > newest
            }
        }

        // The oldest match is known once Latest reaches the library.
        return LoadResult.Page(data = result.asReversed(), prevKey = null, nextKey = null)
    }

    private fun isFavorite(
        manga: Manga,
        favoriteUrls: Set<String>,
        favoriteIds: Set<SourceMangaId>,
    ): Boolean {
        if (manga.url in favoriteUrls) return true
        val id = SourceMangaId.fromUrl(manga.url) ?: return false
        return id in favoriteIds
    }

    private companion object {
        // Deep enough to cross a rarely updated title without reading a whole large feed.
        const val MAX_PAGES = 20
    }
}
