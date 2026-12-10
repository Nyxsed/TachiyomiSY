package tachiyomi.domain.library.model

import tachiyomi.domain.manga.model.Manga

/**
 * SY-specific file
 */
object LibraryGroup {

    const val BY_DEFAULT = 0
    const val BY_SOURCE = 1
    const val BY_STATUS = 2
    const val BY_TRACK_STATUS = 3
    const val UNGROUPED = 4
    const val BY_AUTHOR = 5
    const val UNKNOWN_AUTHOR_ID = -1L

    fun creatorNames(manga: Manga): List<String> = (splitNames(manga.author) + splitNames(manga.artist)).distinct()

    fun splitNames(names: String?): List<String> = names.orEmpty()
        .split(',')
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
}
