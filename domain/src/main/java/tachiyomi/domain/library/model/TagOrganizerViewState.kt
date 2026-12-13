package tachiyomi.domain.library.model

import kotlinx.serialization.Serializable

/**
 * SY-specific file
 */
@Serializable
data class TagOrganizerViewState(
    val showAllTags: Boolean = false,
    val category: ListPosition = ListPosition(),
    val library: ListPosition = ListPosition(),
) {
    @Serializable
    data class ListPosition(
        val tag: String? = null,
        val index: Int = 0,
        val offset: Int = 0,
        val knownTags: Set<String> = emptySet(),
    ) {
        fun withCurrentTags(tags: Set<String>): ListPosition {
            return if (tags.any { it !in knownTags }) {
                ListPosition(knownTags = tags)
            } else {
                copy(knownTags = tags)
            }
        }
    }
}

fun Iterable<LibraryManga>.organizerTags(aliases: Map<String, String> = emptyMap()): Set<String> = buildSet {
    for (entry in this@organizerTags) {
        for (genre in entry.manga.genre.orEmpty()) {
            val tag = TagNames.resolve(genre, aliases)
            if (tag.isNotEmpty()) add(tag)
        }
    }
}
