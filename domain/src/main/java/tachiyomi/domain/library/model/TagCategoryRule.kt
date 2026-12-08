package tachiyomi.domain.library.model

import kotlinx.serialization.Serializable

/**
 * SY-specific file
 */
@Serializable
data class TagCategoryRule(
    val categoryId: Long,
    val categoryUid: Long,
    val isPriority: Boolean = false,
)
