package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import tachiyomi.data.Favourites_manga
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.library.model.TagGraphNode

/**
 * SY-specific file
 */
@Serializable
data class BackupFavourites(
    @ProtoNumber(1) val manga: List<MangaEntry> = emptyList(),
    @ProtoNumber(2) val labels: List<Label> = emptyList(),
    @ProtoNumber(3) val tagGraphs: List<TagGraph> = emptyList(),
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

    @Serializable
    data class TagGraph(
        @ProtoNumber(1) val id: String,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val favouritesOnly: Boolean = true,
        @ProtoNumber(4) val nodes: List<Node> = emptyList(),
    ) {
        @Serializable
        data class Node(
            @ProtoNumber(1) val name: String,
            @ProtoNumber(2) val groupId: String? = null,
            @ProtoNumber(3) val excluded: Boolean = false,
        )
    }

    fun toSnapshot() = FavouritesRepository.Snapshot(
        manga = manga.map { Favourites_manga(it.source, it.url, it.starred, it.visits) },
        labels = labels.map {
            FavouritesRepository.Label(it.kind, it.name, it.groupId, it.groupName, it.requireAll, it.excluded, it.referencedGroupId)
        },
        graphs = tagGraphs.map { graph ->
            SavedTagGraph(
                id = graph.id,
                name = graph.name,
                favouritesOnly = graph.favouritesOnly,
                nodes = graph.nodes.map { TagGraphNode(it.name, it.groupId, it.excluded) },
            )
        },
    )

    companion object {
        fun fromSnapshot(snapshot: FavouritesRepository.Snapshot) = BackupFavourites(
            manga = snapshot.manga.map { MangaEntry(it.source_id, it.manga_url, it.starred, it.visits) },
            labels = snapshot.labels.map { Label(it.kind, it.name, it.groupId, it.groupName, it.requireAll, it.excluded, it.referencedGroupId) },
            tagGraphs = snapshot.graphs.map { graph ->
                TagGraph(
                    id = graph.id,
                    name = graph.name,
                    favouritesOnly = graph.favouritesOnly,
                    nodes = graph.nodes.map { node -> TagGraph.Node(node.name, node.groupId, node.excluded) },
                )
            },
        ).takeIf { it.manga.isNotEmpty() || it.labels.isNotEmpty() || it.tagGraphs.isNotEmpty() }
    }
}
