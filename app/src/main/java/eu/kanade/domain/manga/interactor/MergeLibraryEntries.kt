package eu.kanade.domain.manga.interactor

import dev.zacsweers.metro.Inject
import exh.source.MERGED_SOURCE_ID
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.manga.model.Manga

/**
 * SY-specific file
 */
@Inject
class MergeLibraryEntries(
    private val smartSearchMerge: SmartSearchMerge,
    private val getCategories: GetCategories,
    private val setMangaCategories: SetMangaCategories,
) {
    sealed interface Result {
        data class Success(val mergedMangaId: Long, val removableEntries: List<Manga>) : Result
        data object Nothing : Result
        data class Error(val message: String) : Result
    }

    /**
     * Merges [manga] into one merged entry. A merged entry among them is the target; otherwise the first
     * entry creates a new one.
     */
    suspend fun await(manga: List<Manga>): Result {
        val mergedManga = manga.firstOrNull { it.source == MERGED_SOURCE_ID }?.let { listOf(it) } ?: emptyList()
        val toMergeMangas = mergedManga + manga.filterNot { it.source == MERGED_SOURCE_ID }
        if (toMergeMangas.size <= 1) return Result.Nothing

        val removableEntries = toMergeMangas.filterNot { it.source == MERGED_SOURCE_ID }
        return try {
            var mergingMangaId = toMergeMangas.first().id
            for (entry in toMergeMangas.drop(1)) {
                mergingMangaId = smartSearchMerge.smartSearchMerge(entry, mergingMangaId).id
            }
            val categoryIds = toMergeMangas
                .flatMap { getCategories.await(it.id) }
                .map { it.id }
                .toSet()
                .toList()
            setMangaCategories.await(mergingMangaId, categoryIds)
            Result.Success(mergingMangaId, removableEntries)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to merge" }
            Result.Error(e.message.orEmpty())
        }
    }
}
