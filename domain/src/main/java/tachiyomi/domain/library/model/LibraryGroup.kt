package tachiyomi.domain.library.model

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

    fun authorNames(author: String?): List<String> = author.orEmpty()
        .split(',')
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
}
