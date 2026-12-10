package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import tachiyomi.data.Favourites_manga
import tachiyomi.data.manga.FavouritesRepository

/**
 * SY-specific file
 */
@Serializable
data class BackupFavourites(
    @ProtoNumber(1) val manga: List<MangaEntry> = emptyList(),
    @ProtoNumber(2) val labels: List<Label> = emptyList(),
) {
    @Serializable
    data class MangaEntry(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val starred: Boolean,
        @ProtoNumber(4) val visits: Long,
    )

    @Serializable
    data class Label(
        @ProtoNumber(1) val kind: String,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val groupId: String? = null,
        @ProtoNumber(4) val groupName: String? = null,
        @ProtoNumber(5) val requireAll: Boolean = false,
        @ProtoNumber(6) val excluded: Boolean = false,
        @ProtoNumber(7) val referencedGroupId: String? = null,
    )

    fun toSnapshot() = FavouritesRepository.Snapshot(
        manga = manga.map { Favourites_manga(it.source, it.url, it.starred, it.visits) },
        labels = labels.map {
            FavouritesRepository.Label(it.kind, it.name, it.groupId, it.groupName, it.requireAll, it.excluded, it.referencedGroupId)
        },
    )

    companion object {
        fun fromSnapshot(snapshot: FavouritesRepository.Snapshot) = BackupFavourites(
            manga = snapshot.manga.map { MangaEntry(it.source_id, it.manga_url, it.starred, it.visits) },
            labels = snapshot.labels.map { Label(it.kind, it.name, it.groupId, it.groupName, it.requireAll, it.excluded, it.referencedGroupId) },
        ).takeIf { it.manga.isNotEmpty() || it.labels.isNotEmpty() }
    }
}
