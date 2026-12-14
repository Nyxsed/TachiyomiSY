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
        // The title added to the library last is the boundary of the user's own additions: the
        // feed above it is everything the source published or updated since then.
        val anchor = favorites.maxBy { it.favoriteAt ?: Manga.UNKNOWN_FAVORITE_AT }
        // Random UUIDs carry no order, so sources using them are matched by feed position only.
        val anchorId = SourceMangaId.fromUrl(anchor.url)?.takeUnless { it.format.isUuid }
        val matches = mutableListOf<Pair<Manga, RaisedSearchMetadata?>>()
        val requestedKeys = hashSetOf(refresh.key ?: 1L)
        var request: LoadParams<Long> = refresh
        var reachedAnchor = false
        var pagesLeft = MAX_PAGES

        while (pagesLeft-- > 0) {
            when (val page = latest.load(request)) {
                is LoadResult.Page -> {
                    var anchorOnThisPage = false
                    var pageHasNewerId = false
                    for (entry in page.data) {
                        if (reachedAnchor) {
                            // Below the anchor only titles created after it still count as new.
                            if (anchorId != null && isNewerThan(entry.first, anchorId)) {
                                matches += entry
                                pageHasNewerId = true
                            }
                        } else if (entry.first.url == anchor.url || isSameTitle(entry.first, anchorId)) {
                            reachedAnchor = true
                            anchorOnThisPage = true
                        } else {
                            matches += entry
                        }
                    }

                    val nextKey = page.nextKey ?: break
                    if (reachedAnchor && anchorId == null) break
                    if (reachedAnchor && !anchorOnThisPage && !pageHasNewerId) break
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

        val result = if (!reachedAnchor && anchorId != null) {
            // The anchor is outside the scanned feed, so its id is the only boundary left.
            matches.filter { (manga, _) -> isNewerThan(manga, anchorId) }
        } else {
            matches
        }

        // The oldest match is known once Latest reaches the library.
        return LoadResult.Page(data = result.asReversed(), prevKey = null, nextKey = null)
    }

    private fun isNewerThan(manga: Manga, anchor: SourceMangaId): Boolean {
        val id = SourceMangaId.fromUrl(manga.url)
        return id != null && id.format == anchor.format && id.value > anchor.value
    }

    private fun isSameTitle(manga: Manga, anchorId: SourceMangaId?): Boolean {
        if (anchorId == null) return false
        val id = SourceMangaId.fromUrl(manga.url)
        return id != null && id.format == anchorId.format && id.value == anchorId.value
    }

    private companion object {
        // Deep enough to cross a rarely updated title without reading a whole large feed.
        const val MAX_PAGES = 20
    }
}
