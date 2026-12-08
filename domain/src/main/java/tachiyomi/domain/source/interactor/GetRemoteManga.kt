package tachiyomi.domain.source.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.source.model.FilterList
import tachiyomi.domain.source.repository.SourcePagingSource
import tachiyomi.domain.source.repository.SourceRepository

@Inject
class GetRemoteManga(
    private val repository: SourceRepository,
) {

    operator fun invoke(sourceId: Long, query: String, filterList: FilterList): SourcePagingSource {
        return when (query) {
            QUERY_POPULAR -> repository.getPopular(sourceId)
            QUERY_LATEST -> repository.getLatest(sourceId)
            // SY -->
            QUERY_NEW_ONLY -> repository.getNewOnly(sourceId)
            // SY <--
            else -> repository.search(sourceId, query, filterList)
        }
    }

    companion object {
        const val QUERY_POPULAR = "eu.kanade.domain.source.interactor.POPULAR"
        const val QUERY_LATEST = "eu.kanade.domain.source.interactor.LATEST"

        // SY -->
        const val QUERY_NEW_ONLY = "eu.kanade.domain.source.interactor.NEW_ONLY"
        // SY <--
    }
}
