package tachiyomi.domain.library.model

import kotlinx.serialization.Serializable

/**
 * SY-specific file
 * A node of the tag graph: one tag, or a favourites group standing for any of its tags.
 */
@Serializable
data class TagGraphNode(val name: String, val groupId: String? = null, val excluded: Boolean = false)

@Serializable
data class SavedTagGraph(
    val id: String,
    val name: String,
    val favouritesOnly: Boolean = true,
    val nodes: List<TagGraphNode> = emptyList(),
)
