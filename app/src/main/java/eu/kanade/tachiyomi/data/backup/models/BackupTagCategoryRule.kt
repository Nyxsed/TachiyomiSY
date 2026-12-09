package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * SY-specific file
 */
@Serializable
data class BackupTagCategoryRule(
    @ProtoNumber(1) val sourceCategoryName: String? = null,
    @ProtoNumber(2) val tag: String = "",
    @ProtoNumber(3) val destinationCategoryName: String = "",
    @ProtoNumber(4) val isPriority: Boolean = false,
)
