package tachiyomi.data.manga

import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import tachiyomi.data.Database
import tachiyomi.data.Favourites_manga
import tachiyomi.data.Favourites_tag_graph
import tachiyomi.data.Favourites_tag_graph_node
import tachiyomi.data.subscribeToList
import tachiyomi.data.subscribeToOneOrNull
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.library.model.TagGraphNode
import tachiyomi.domain.manga.model.Manga
import java.io.Serializable
import java.util.UUID

/**
 * SY-specific file
 */
@Inject
@SingleIn(AppScope::class)
class FavouritesRepository(private val database: Database) {

    private val queries get() = database.favouritesQueries

    fun library() = database.mangaQueries.getFavorites(MangaMapper::mapManga).subscribeToList(Dispatchers.IO)

    fun observe() = combine(
        queries.allManga().subscribeToList(Dispatchers.IO),
        observeLabels(),
        observeGraphs(),
        ::Snapshot,
    )

    fun observeGraphs() = combine(
        queries.graphs().subscribeToList(Dispatchers.IO),
        queries.graphNodes().subscribeToList(Dispatchers.IO),
        ::toGraphs,
    )

    private fun labels() = queries.labels { kind, name, groupId, groupName, requireAll, excluded, referencedGroupId ->
        Label(kind, name, groupId.ifEmpty { null }, groupName, requireAll, excluded, referencedGroupId.ifEmpty { null })
    }

    fun observeLabels() = labels().subscribeToList(Dispatchers.IO)

    fun isStarred(manga: Manga) = queries.starred(manga.source, manga.url).subscribeToOneOrNull(Dispatchers.IO)

    suspend fun recordVisit(mangaId: Long) = queries.recordVisit(mangaId)

    suspend fun toggleStar(mangaId: Long) = queries.toggleStar(mangaId)

    suspend fun updateSelectionStars(ids: Set<Long>): Boolean = database.transactionWithResult {
        val stars = ids.chunked(500).flatMap { queries.selectionStars(it).awaitAsList() }
        val remove = stars.isNotEmpty() && stars.all { it != 0L }
        ids.forEach { if (remove) queries.clearStar(it) else queries.addStar(it) }
        remove
    }

    suspend fun addLabels(kind: String, names: Collection<String>) = database.transaction {
        names.map(::canonicalName).distinct().forEach { queries.addLabel(kind, it) }
    }

    suspend fun removeLabels(kind: String, names: List<String>, groupIds: List<String>) = database.transaction {
        names.chunked(500).forEach { queries.deleteLabels(kind, it) }
        groupIds.chunked(500).forEach { queries.deleteGroups(kind, it) }
    }

    suspend fun saveGroup(
        kind: String,
        groupId: String?,
        name: String,
        included: List<Member>,
        excluded: List<Member>,
        requireAll: Boolean,
        absorbedGroupIds: List<String> = emptyList(),
    ) = database.transaction {
        val id = groupId ?: UUID.randomUUID().toString()
        val groupName = name.trim()
        val keptLabels = (included + excluded)
            .filter { it.referencedGroupId == null }
            .mapTo(mutableSetOf()) { canonicalName(it.name) }
        val removedLabels = if (groupId == null) {
            emptyList()
        } else {
            labels().awaitAsList()
                .filter {
                    it.kind == kind &&
                        it.groupId == id &&
                        it.referencedGroupId == null &&
                        canonicalName(it.name) !in keptLabels
                }
                .map { canonicalName(it.name) }
                .distinct()
        }
        queries.deleteGroups(kind, listOf(id))
        val mergedLabels = mutableListOf<String>()
        included.forEach {
            val memberName = canonicalName(it.name)
            queries.addGroupMember(kind, memberName, id, groupName, requireAll, false, it.referencedGroupId.orEmpty())
            if (it.referencedGroupId == null) mergedLabels.add(memberName)
        }
        excluded.forEach {
            queries.addGroupMember(kind, canonicalName(it.name), id, groupName, requireAll, true, it.referencedGroupId.orEmpty())
        }
        // Labels merged into a group are no longer favourites of their own.
        mergedLabels.distinct().chunked(500).forEach { queries.deleteLabels(kind, it) }
        // Labels taken out of a group stay favourites on their own.
        removedLabels.forEach { queries.addLabel(kind, it) }
        // Groups merged into this one are gone, their members now live here.
        absorbedGroupIds.chunked(500).forEach { queries.deleteGroups(kind, it) }
    }

    suspend fun resetVisits() = database.transaction {
        queries.resetVisits()
        queries.resetGraphVisits()
    }

    /**
     * Rewrites labels saved before names were case-folded: spellings differing only by case become one name,
     * duplicates inside a group collapse into one member, and a group left with a single plain member
     * becomes that label again.
     */
    suspend fun normalizeLabels() = database.transaction {
        val labels = labels().awaitAsList()
        val normalized = foldLabels(labels)
        if (normalized.sortedWith(labelOrder) == labels.sortedWith(labelOrder)) return@transaction
        queries.deleteAllLabels()
        normalized.forEach { label ->
            val groupId = label.groupId
            if (groupId == null) {
                queries.addLabel(label.kind, label.name)
            } else {
                queries.addGroupMember(
                    label.kind,
                    label.name,
                    groupId,
                    label.groupName,
                    label.requireAll,
                    label.excluded,
                    label.referencedGroupId.orEmpty(),
                )
            }
        }
    }

    suspend fun splitLabels(kind: String, groupId: String) = database.transaction {
        queries.addIncludedMembersAsLabels(kind, groupId)
        queries.deleteGroups(kind, listOf(groupId))
    }

    suspend fun saveGraph(id: String?, name: String, favouritesOnly: Boolean, nodes: List<TagGraphNode>) = database.transaction {
        val graphId = id ?: UUID.randomUUID().toString()
        queries.insertGraph(graphId, name.trim(), favouritesOnly)
        queries.deleteGraphNodes(graphId)
        nodes.forEachIndexed { index, node ->
            queries.insertNode(graphId, index.toLong(), node.name, node.groupId.orEmpty(), node.excluded)
        }
    }

    suspend fun deleteGraph(id: String) = database.transaction {
        queries.deleteGraphNodes(id)
        queries.deleteGraph(id)
    }

    suspend fun recordGraphVisit(id: String) = queries.recordGraphVisit(id)

    suspend fun snapshot() = database.transactionWithResult {
        Snapshot(
            manga = queries.allManga().awaitAsList(),
            labels = labels().awaitAsList(),
            graphs = toGraphs(queries.graphs().awaitAsList(), queries.graphNodes().awaitAsList()),
        )
    }

    suspend fun restore(snapshot: Snapshot) {
        database.transaction {
            snapshot.manga.forEach {
                queries.restoreManga(it.source_id, it.manga_url, it.starred, it.visits)
            }
            for ((key, labels) in snapshot.labels.groupBy { it.kind to it.groupId }) {
                val (kind, groupId) = key
                if (groupId.isNullOrEmpty()) {
                    labels.forEach { queries.addLabel(kind, canonicalName(it.name)) }
                } else {
                    queries.deleteGroups(kind, listOf(groupId))
                    labels.forEach {
                        queries.addGroupMember(
                            kind,
                            canonicalName(it.name),
                            groupId,
                            it.groupName,
                            it.requireAll,
                            it.excluded,
                            it.referencedGroupId.orEmpty(),
                        )
                    }
                }
            }
            snapshot.graphs.forEach { graph ->
                queries.insertGraph(graph.id, graph.name, graph.favouritesOnly)
                queries.deleteGraphNodes(graph.id)
                graph.nodes.forEachIndexed { index, node ->
                    queries.insertNode(graph.id, index.toLong(), node.name, node.groupId.orEmpty(), node.excluded)
                }
            }
        }
        // Backups written before names were case-folded can hold duplicate spellings.
        normalizeLabels()
    }

    data class Snapshot(
        val manga: List<Favourites_manga>,
        val labels: List<Label>,
        val graphs: List<SavedTagGraph> = emptyList(),
    )

    data class Label(
        val kind: String,
        val name: String,
        val groupId: String? = null,
        val groupName: String? = null,
        val requireAll: Boolean = false,
        val excluded: Boolean = false,
        val referencedGroupId: String? = null,
    )

    data class Member(val name: String, val referencedGroupId: String? = null) : Serializable {
        val key: String
            get() = referencedGroupId?.let { "group/$it" } ?: "label/$name"
    }
}

private fun canonicalName(name: String) = name.trim().lowercase()

private fun toGraphs(
    graphs: List<Favourites_tag_graph>,
    nodes: List<Favourites_tag_graph_node>,
): List<SavedTagGraph> {
    val nodesByGraph = nodes.groupBy { it.graph_id }
    return graphs.map { graph ->
        SavedTagGraph(
            id = graph.id,
            name = graph.name,
            favouritesOnly = graph.favourites_only,
            nodes = nodesByGraph[graph.id].orEmpty().map {
                TagGraphNode(it.name, it.group_id.ifEmpty { null }, it.excluded)
            },
            visits = graph.visits,
        )
    }
}

private val labelOrder = compareBy<FavouritesRepository.Label>(
    { it.kind },
    { it.groupId.orEmpty() },
    { it.name },
    { it.referencedGroupId.orEmpty() },
    { it.excluded },
)

/**
 * Case-folds stored labels: spellings differing only by case become one name, duplicate members of a group
 * collapse into one (an included spelling wins over an excluded one), and a group left with a single plain
 * member is returned as that label instead, unless another group still references it.
 */
internal fun foldLabels(labels: List<FavouritesRepository.Label>): List<FavouritesRepository.Label> {
    val folded = mutableListOf<FavouritesRepository.Label>()
    val referencedGroups = labels.mapNotNullTo(mutableSetOf()) { it.referencedGroupId }

    labels.filter { it.groupId == null }
        .groupBy { it.kind }
        .forEach { (_, plain) ->
            plain.distinctBy { canonicalName(it.name) }
                .forEach { folded += it.copy(name = canonicalName(it.name)) }
        }

    labels.filter { it.groupId != null }
        .groupBy { it.kind to it.groupId }
        .forEach { (_, rows) ->
            val members = rows
                .groupBy { canonicalName(it.name) to it.referencedGroupId }
                .map { (key, same) -> (same.firstOrNull { !it.excluded } ?: same.first()).copy(name = key.first) }
            val single = members.singleOrNull()
            if (single != null && single.referencedGroupId == null && !single.excluded && single.groupId !in referencedGroups) {
                folded += FavouritesRepository.Label(single.kind, single.name)
            } else {
                folded += members
            }
        }

    return folded
}
