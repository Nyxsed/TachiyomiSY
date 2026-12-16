package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.data.manga.FavouritesRepository.Label
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.library.model.TagGraphNode
import tachiyomi.domain.library.model.TagNames
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.random.Random

/**
 * SY-specific file
 */
@Serializable
data class FavouritesListRoute(val kind: FavouritesKind, val frequent: Boolean) : NavKey

@Serializable
data class FavouritesTitlesRoute(
    val list: FavouritesListRoute,
    val name: String? = null,
    val groupId: String? = null,
    val individual: Boolean = false,
    val tagNodes: List<TagGraphNode> = emptyList(),
    val anyTags: List<String> = emptyList(),
    val starredOnly: Boolean = false,
) : NavKey

internal fun LibraryPreferences.forCollection(collection: FavouritesTitlesRoute): LibraryPreferences =
    if (collection.anyTags.isNotEmpty()) {
        forCloud(collection.screenKey())
    } else {
        forFavourites(collection.list.frequent, collection.screenKey())
    }

private fun FavouritesTitlesRoute.screenKey(): String {
    // Built from stable values: enum identity hashes change between launches, so the route's own hash would not persist.
    val parts = buildList {
        add("${list.kind.key}:${list.frequent}")
        add("name:${name.orEmpty()}")
        add("group:${groupId.orEmpty()}:$individual")
        add("starred:$starredOnly")
        tagNodes.sortedWith(compareBy({ it.name }, { it.groupId.orEmpty() }, { it.excluded })).forEach {
            add("node:${it.name}:${it.groupId.orEmpty()}:${it.excluded}")
        }
        anyTags.sorted().forEach { add("tag:$it") }
    }
    return Integer.toHexString(parts.hashCode())
}

@Serializable
data object TagGraphsRoute : NavKey

@Serializable
data object TagCloudRoute : NavKey

@Serializable
data class TagGraphRoute(val id: String? = null) : NavKey

@Serializable
data object TagMergesRoute : NavKey

@Serializable
enum class FavouritesKind(val key: String) {
    MANGA("manga"),
    TAGS("tag"),
    AUTHORS("author"),
}

enum class FavouritesSort(val defaultDescending: Boolean = false) {
    NAME,
    MANGA_COUNT(defaultDescending = true),
    VISITS(defaultDescending = true),
    RANDOM,
}

enum class FavouritesDisplay {
    LIST,
    PREVIEWS,
}

enum class TagMergeSort(val defaultDescending: Boolean = false) {
    RELEVANCE,
    NAME,
    SHARED(defaultDescending = true),
}

/** Tags and authors differing only by case are the same label, stored and shown in lower case. */
internal fun canonicalLabelName(name: String): String = name.trim().lowercase()

private fun similarTagNames(first: String, second: String): Boolean {
    val a = first.replace(" ", "")
    val b = second.replace(" ", "")
    if (a == b) return true
    if (a.length >= 4 && b.length >= 4 && (a.contains(b) || b.contains(a))) return true
    val limit = if (minOf(a.length, b.length) >= 8) 2 else 1
    return kotlin.math.abs(a.length - b.length) <= limit && editDistance(a, b, limit) <= limit
}

/** Levenshtein distance, abandoned once it is known to exceed [limit]. */
private fun editDistance(first: String, second: String, limit: Int): Int {
    var previous = IntArray(second.length + 1) { it }
    var current = IntArray(second.length + 1)
    for (i in 1..first.length) {
        current[0] = i
        var rowMinimum = current[0]
        for (j in 1..second.length) {
            val substitution = previous[j - 1] + if (first[i - 1] == second[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, substitution)
            rowMinimum = minOf(rowMinimum, current[j])
        }
        if (rowMinimum > limit) return limit + 1
        val swap = previous
        previous = current
        current = swap
    }
    return previous[second.length]
}

internal data class FavouritesManga(val manga: Manga, val starred: Boolean, val visits: Long)

internal data class FavouritesLabel(
    val name: String,
    val members: List<Member>,
    val manga: List<FavouritesManga>,
    val groupId: String? = null,
    val excluded: List<Member> = emptyList(),
    val requireAll: Boolean = false,
) {
    val visits = manga.sumOf { it.visits }
    val asMember = Member(name, groupId)
    val canBeReferenced = groupId != null && !requireAll && members.isNotEmpty() &&
        members.none { it.referencedGroupId != null } && excluded.none { it.referencedGroupId != null }
}

internal data class FavouritesTagGraphEntry(
    val label: FavouritesLabel,
    /** Titles matching the selected graph nodes and this label. */
    val manga: List<FavouritesManga>,
) {
    val count: Int get() = manga.size
    val visits: Long get() = manga.sumOf { it.visits }
}

internal data class FavouritesTagGraph(
    val graph: SavedTagGraph,
    /** Titles matching the graph nodes. */
    val manga: List<FavouritesManga>,
) {
    val count: Int get() = manga.size
}

/** A tag in the cloud: how many titles carry it and how much the user's reading favours it. */
internal data class TagCloudTag(
    val name: String,
    val count: Int,
    val weight: Double,
)

/** Tags that regularly appear together, with the titles carrying any of them. */
internal data class TagCloudBlock(
    /** Tags of the block, most frequent first. */
    val tags: List<String>,
    val manga: List<FavouritesManga>,
) {
    val count: Int get() = manga.size
    val topTags: List<String> get() = topTags(defaultTagCloudNameTags)
    fun topTags(nameCount: Int): List<String> = tags.take(nameCount)
}

internal data class TagCloud(
    val blocks: List<TagCloudBlock>,
    val tags: List<TagCloudTag>,
)

private const val cloudSmallLibrary = 10
private const val cloudCommonTagShare = 0.5

/** A suggestion on the possible merges screen: add a tag to an existing group. */
internal sealed interface TagMergeSuggestion {
    val key: String
    val shared: Int
}

/** A tag that looks like a tag already in [groupName], offered to be added to that group. */
internal data class TagGroupSuggestion(
    val tag: String,
    val groupId: String,
    val groupName: String,
    override val shared: Int,
) : TagMergeSuggestion {
    override val key: String get() = tagGroupSuggestionKey(tag, groupId)
}

internal fun tagGroupSuggestionKey(tag: String, groupId: String): String =
    "group\u0000$tag\u0000$groupId"

internal data class DismissedTagMerge(val key: String, val tag: String, val target: String?)

private data class TagMergeCandidate(val first: String, val second: String, val shared: Int)

private fun pairKey(first: Int, second: Int, size: Int): Long =
    minOf(first, second).toLong() * size + maxOf(first, second)

internal class FavouritesData(
    library: List<Manga>,
    snapshot: FavouritesRepository.Snapshot,
) {
    private val savedManga = snapshot.manga.associateBy { it.source_id to it.manga_url }
    private val manga = library.map { title ->
        val entry = savedManga[title.source to title.url]
        FavouritesManga(title, entry?.starred == true, entry?.visits ?: 0)
    }.sortedBy { it.manga.title.lowercase() }
    private val tagNamesByManga: List<List<String>> = manga.map { title ->
        title.manga.genre.orEmpty()
            .map { TagNames.canonical(it) }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    private val tags: Map<String, List<FavouritesManga>> = buildMap<String, MutableList<FavouritesManga>> {
        for ((index, title) in manga.withIndex()) {
            for (name in tagNamesByManga[index]) {
                getOrPut(name) { mutableListOf() }.add(title)
            }
        }
    }
    private val tagNamesByMangaId: Map<Long, List<String>> by lazy {
        manga.withIndex().associate { (index, title) -> title.manga.id to tagNamesByManga[index] }
    }
    private val cloudCache = mutableMapOf<Pair<Boolean, TagCloudOptions>, TagCloud>()
    private val specificities: Map<Long, Double> by lazy {
        val total = manga.size
        manga.withIndex().associate { (index, title) ->
            val names = tagNamesByManga[index]
            val score = if (total == 0 || names.isEmpty()) {
                0.0
            } else {
                names.sumOf { name -> ln(total.toDouble() / tags.getValue(name).size) } / names.size
            }
            title.manga.id to score
        }
    }
    private val authors = indexBy(LibraryGroup::creatorNames)
    private val savedByKind = snapshot.labels.groupBy { it.kind }
    private val savedTags = savedGroups(FavouritesKind.TAGS)
    private val savedAuthors = savedGroups(FavouritesKind.AUTHORS)

    // Built once here, off the UI thread, instead of on every visit to a favourites screen.
    private val frequentTags = buildFrequentLabels(FavouritesKind.TAGS)
    private val frequentAuthors = buildFrequentLabels(FavouritesKind.AUTHORS)

    val starredManga = manga.filter { it.starred }
    val frequentManga = manga.filter { it.visits > 0 }.sortedByDescending { it.visits }
    val graphs: List<SavedTagGraph> = snapshot.graphs

    /** The graphs opened for browsing their titles most often, for the Favourites tab. */
    fun topGraphs(count: Int): List<SavedTagGraph> = graphs
        .sortedWith(compareByDescending<SavedTagGraph> { it.visits }.thenBy { it.name.lowercase() })
        .take(count)

    fun labels(
        kind: FavouritesKind,
        frequent: Boolean,
        sort: FavouritesSort = FavouritesSort.NAME,
        descending: Boolean = false,
        randomSeed: Int = 0,
    ): List<FavouritesLabel> {
        val labels = if (frequent) frequentLabels(kind) else savedLabels(kind)
        val random = Random(randomSeed)
        return labels.filter { it.groupId != null }.ordered(sort, descending, random) +
            labels.filter { it.groupId == null }.ordered(sort, descending, random)
    }

    private fun List<FavouritesLabel>.ordered(
        sort: FavouritesSort,
        descending: Boolean,
        random: Random,
    ): List<FavouritesLabel> = when (sort) {
        FavouritesSort.NAME -> sortedBy { it.name.lowercase() }.let { if (descending) it.reversed() else it }
        FavouritesSort.MANGA_COUNT ->
            sortedWith(compareBy<FavouritesLabel> { it.manga.size }.thenBy { it.name.lowercase() })
                .let { if (descending) it.reversed() else it }
        FavouritesSort.VISITS ->
            sortedWith(compareBy<FavouritesLabel> { it.visits }.thenBy { it.name.lowercase() })
                .let { if (descending) it.reversed() else it }
        FavouritesSort.RANDOM -> shuffled(random)
    }

    private fun savedLabels(kind: FavouritesKind): List<FavouritesLabel> = when (kind) {
        FavouritesKind.TAGS -> savedTags
        FavouritesKind.AUTHORS -> savedAuthors
        FavouritesKind.MANGA -> emptyList()
    }

    private fun frequentLabels(kind: FavouritesKind): List<FavouritesLabel> = when (kind) {
        FavouritesKind.TAGS -> frequentTags
        FavouritesKind.AUTHORS -> frequentAuthors
        FavouritesKind.MANGA -> emptyList()
    }

    private fun buildFrequentLabels(kind: FavouritesKind): List<FavouritesLabel> {
        val titlesByLabel = index(kind)
        val authorGroups = if (kind == FavouritesKind.AUTHORS) {
            savedAuthors.filter { it.groupId != null }
        } else {
            emptyList()
        }
        val groupedNames = authorGroups.flatMapTo(mutableSetOf()) { group -> group.members.map { it.name } }
        val individuals = titlesByLabel.filterKeys { it !in groupedNames }.map { (name, titles) ->
            FavouritesLabel(name, listOf(Member(name)), titles)
        }
        return (authorGroups + individuals)
            .map { label -> label.copy(manga = label.manga.filter { it.visits > 0 }) }
            .filter { it.manga.isNotEmpty() }
    }

    private fun savedGroups(kind: FavouritesKind): List<FavouritesLabel> {
        val titlesByLabel = index(kind)
        val rows = savedByKind[kind.key].orEmpty()
        val (individuals, grouped) = rows.partition { it.groupId == null }
        val groups = grouped.groupBy { requireNotNull(it.groupId) }.mapValues { (_, groupRows) -> foldMembers(kind, groupRows) }
        val matchesByGroup = mutableMapOf<String, List<FavouritesManga>?>()

        fun matchesForGroup(id: String): List<FavouritesManga>? {
            val groupRows = groups[id] ?: return emptyList()
            if (id in matchesByGroup) return matchesByGroup[id]
            // A reference cycle invalidates the group rather than dropping one of its conditions.
            matchesByGroup[id] = null
            val matches = matchingTitles(groupRows) { row ->
                val referencedGroupId = row.referencedGroupId
                if (referencedGroupId == null) {
                    titlesByLabel[labelKey(kind, row.name)].orEmpty()
                } else {
                    matchesForGroup(referencedGroupId)
                }
            }
            matchesByGroup[id] = matches
            return matches
        }

        fun Label.toMember(): Member {
            val referencedName = referencedGroupId?.let { groups[it]?.first()?.groupName }
            return Member(referencedName ?: name, referencedGroupId)
        }

        val namedGroups = groups.map { (id, groupRows) ->
            val first = groupRows.first()
            val (excluded, included) = groupRows.partition { it.excluded }
            FavouritesLabel(
                name = first.groupName ?: first.name,
                members = included.map { it.toMember() }.sortedBy { it.name.lowercase() },
                manga = matchesForGroup(id).orEmpty(),
                groupId = id,
                excluded = excluded.map { it.toMember() }.sortedBy { it.name.lowercase() },
                requireAll = first.requireAll,
            )
        }
        return namedGroups + individuals
            .map { labelKey(kind, it.name) }
            .distinct()
            .map { name -> FavouritesLabel(name, listOf(Member(name)), titlesByLabel[name].orEmpty()) }
    }

    /** Rows written before names were case-folded can still hold several spellings of one member. */
    private fun foldMembers(kind: FavouritesKind, rows: List<Label>): List<Label> = rows
        .groupBy { labelKey(kind, it.name) to it.referencedGroupId }
        .map { (key, same) -> (same.firstOrNull { !it.excluded } ?: same.first()).copy(name = key.first) }

    private fun matchingTitles(
        rows: List<Label>,
        findTitles: (Label) -> List<FavouritesManga>?,
    ): List<FavouritesManga>? {
        val (excluded, included) = rows.partition { it.excluded }
        val includedMatches = included.map { findTitles(it) ?: return null }
        val excludedIds = excluded.flatMap { findTitles(it) ?: return null }.mapTo(mutableSetOf()) { it.manga.id }
        val titles = if (rows.first().requireAll && includedMatches.isNotEmpty()) {
            val remainingMemberIds = includedMatches.drop(1).map { titles -> titles.mapTo(mutableSetOf()) { it.manga.id } }
            includedMatches.first().filter { title -> remainingMemberIds.all { title.manga.id in it } }
        } else {
            includedMatches.flatten().distinctBy { it.manga.id }
        }
        return titles.filterNot { it.manga.id in excludedIds }.sortedBy { it.manga.title.lowercase() }
    }

    fun referenceableGroups(): List<FavouritesLabel> = savedTags.filter { it.canBeReferenced }.sortedBy { it.name.lowercase() }

    fun referencedGroupIds(): Set<String> = savedTags.flatMapTo(mutableSetOf()) { label ->
        label.members.mapNotNull { it.referencedGroupId } + label.excluded.mapNotNull { it.referencedGroupId }
    }

    fun tagGroup(id: String): FavouritesLabel? = savedTags.firstOrNull { it.groupId == id }

    fun memberCount(kind: FavouritesKind, member: Member): Int {
        val id = member.referencedGroupId
        return if (id == null) index(kind)[labelKey(kind, member.name)].orEmpty().size else tagGroup(id)?.manga.orEmpty().size
    }

    /** Tags listed by the graph, narrowed to the ones still present together with every selected node. */
    fun tagGraphEntries(
        favouritesOnly: Boolean,
        nodes: List<TagGraphNode>,
        sort: FavouritesSort,
        descending: Boolean,
        randomSeed: Int,
    ): List<FavouritesTagGraphEntry> {
        val candidates = if (favouritesOnly) savedTags else allTagLabels()
        val matchIds = if (nodes.isEmpty()) {
            null
        } else {
            tagGraphManga(nodes).mapTo(mutableSetOf()) { it.manga.id }
        }
        val entries = candidates.mapNotNull { label ->
            val titles = if (matchIds == null) label.manga else label.manga.filter { it.manga.id in matchIds }
            titles.takeIf { it.isNotEmpty() }?.let { FavouritesTagGraphEntry(label, it) }
        }
        val random = Random(randomSeed)
        fun List<FavouritesTagGraphEntry>.ordered() = when (sort) {
            FavouritesSort.NAME ->
                sortedBy { it.label.name.lowercase() }.let { if (descending) it.reversed() else it }
            FavouritesSort.MANGA_COUNT ->
                sortedWith(compareBy<FavouritesTagGraphEntry> { it.count }.thenBy { it.label.name.lowercase() })
                    .let { if (descending) it.reversed() else it }
            FavouritesSort.VISITS ->
                sortedWith(compareBy<FavouritesTagGraphEntry> { it.visits }.thenBy { it.label.name.lowercase() })
                    .let { if (descending) it.reversed() else it }
            FavouritesSort.RANDOM -> shuffled(random)
        }
        return entries.filter { it.label.groupId != null }.ordered() +
            entries.filter { it.label.groupId == null }.ordered()
    }

    fun tagGraphManga(nodes: List<TagGraphNode>): List<FavouritesManga> {
        if (nodes.isEmpty()) return manga
        var matches = manga
        for (node in nodes) {
            if (node.excluded) continue
            val ids = nodeManga(node).mapTo(mutableSetOf()) { it.manga.id }
            matches = matches.filter { it.manga.id in ids }
            if (matches.isEmpty()) break
        }
        val excludedIds = nodes.filter { it.excluded }
            .flatMapTo(mutableSetOf()) { nodeManga(it).map { title -> title.manga.id } }
        return if (excludedIds.isEmpty()) matches else matches.filterNot { it.manga.id in excludedIds }
    }

    /** Saved graphs with the titles each one matches, ordered for the graphs list. */
    fun sortedGraphs(
        sort: FavouritesSort = FavouritesSort.NAME,
        descending: Boolean = false,
        randomSeed: Int = 0,
    ): List<FavouritesTagGraph> {
        val random = Random(randomSeed)
        val entries = graphs.map { FavouritesTagGraph(it, tagGraphManga(it.nodes)) }
        return when (sort) {
            FavouritesSort.NAME ->
                entries.sortedBy { it.graph.name.lowercase() }.let { if (descending) it.reversed() else it }
            FavouritesSort.MANGA_COUNT ->
                entries.sortedWith(compareBy<FavouritesTagGraph> { it.count }.thenBy { it.graph.name.lowercase() })
                    .let { if (descending) it.reversed() else it }
            FavouritesSort.VISITS ->
                entries.sortedWith(compareBy<FavouritesTagGraph> { it.graph.visits }.thenBy { it.graph.name.lowercase() })
                    .let { if (descending) it.reversed() else it }
            FavouritesSort.RANDOM -> entries.shuffled(random)
        }
    }

    private fun nodeManga(node: TagGraphNode): List<FavouritesManga> {
        val groupId = node.groupId
        return if (groupId == null) {
            tags[TagNames.canonical(node.name)].orEmpty()
        } else {
            tagGroup(groupId)?.manga.orEmpty()
        }
    }

    private fun allTagLabels(): List<FavouritesLabel> =
        tags.map { (name, titles) -> FavouritesLabel(name, listOf(Member(name)), titles) }

    fun allLabels(kind: FavouritesKind): List<String> = (index(kind).keys + addedLabels(kind)).sorted()

    fun titles(route: FavouritesTitlesRoute): List<FavouritesManga> {
        val (kind, frequent) = route.list
        if (kind == FavouritesKind.MANGA) return if (frequent) frequentManga else starredManga
        if (route.tagNodes.isNotEmpty()) return tagGraphManga(route.tagNodes)
        if (route.anyTags.isNotEmpty()) return titlesWithAnyTag(route.anyTags, route.starredOnly)
        if (route.individual) return index(kind)[labelKey(kind, route.name.orEmpty())].orEmpty()
        return labels(kind, frequent).firstOrNull {
            if (route.groupId == null) it.groupId == null && it.name == route.name else it.groupId == route.groupId
        }?.manga.orEmpty()
    }

    /** How rare a title's tags are in the whole library: the mean inverse document frequency of its tags. */
    fun tagSpecificities(): Map<Long, Double> = specificities

    /** Tags and the blocks they form, either across the starred titles or across the whole library. */
    fun tagCloud(favouritesOnly: Boolean, options: TagCloudOptions = TagCloudOptions()): TagCloud =
        synchronized(cloudCache) {
            cloudCache.getOrPut(favouritesOnly to options) { buildTagCloud(favouritesOnly, options) }
        }

    private fun titlesWithAnyTag(names: List<String>, starredOnly: Boolean): List<FavouritesManga> {
        val wanted = names.mapTo(mutableSetOf()) { TagNames.canonical(it) }
        return manga.filter { title ->
            (!starredOnly || title.starred) &&
                tagNamesByMangaId[title.manga.id].orEmpty().any { it in wanted }
        }
    }

    private fun buildTagCloud(favouritesOnly: Boolean, options: TagCloudOptions): TagCloud {
        val universe = if (favouritesOnly) manga.filter { it.starred } else manga
        val total = universe.size
        if (total == 0) return TagCloud(emptyList(), emptyList())

        val titleTags = universe.map { title -> title to tagNamesByMangaId[title.manga.id].orEmpty() }
        val counts = mutableMapOf<String, Int>()
        val starredCounts = mutableMapOf<String, Int>()
        val visitedCounts = mutableMapOf<String, Int>()
        for ((title, names) in titleTags) {
            for (name in names) {
                counts[name] = (counts[name] ?: 0) + 1
                if (title.starred) starredCounts[name] = (starredCounts[name] ?: 0) + 1
                if (title.visits > 0) visitedCounts[name] = (visitedCounts[name] ?: 0) + 1
            }
        }
        val minTitles = if (total >= cloudSmallLibrary) options.minTagTitles else 1
        val names = counts.keys.filter { name ->
            val count = counts.getValue(name)
            count >= minTitles &&
                (!options.hideCommonTags || count.toDouble() / total < cloudCommonTagShare)
        }.sorted()
        if (names.isEmpty()) return TagCloud(emptyList(), emptyList())

        fun weight(name: String): Double {
            val count = counts.getValue(name)
            val starShare = (starredCounts[name] ?: 0).toDouble() / count
            val visitShare = (visitedCounts[name] ?: 0).toDouble() / count
            val rarity = 1.0 - count.toDouble() / total
            val factors = options.frequencyWeight +
                options.favouriteWeight * starShare +
                options.readingWeight * visitShare +
                options.rarityWeight * rarity
            return ln(1.0 + count) * factors
        }

        val rankedTags = names
            .map { TagCloudTag(it, counts.getValue(it), weight(it)) }
            .sortedWith(
                compareByDescending<TagCloudTag> { it.weight }
                    .thenByDescending { it.count }
                    .thenBy { it.name },
            )
        val cloudTags = if (options.tagLimit > 0) rankedTags.take(options.tagLimit) else rankedTags
        return TagCloud(buildTagBlocks(names, counts, titleTags, universe, total, options), cloudTags)
    }

    private fun buildTagBlocks(
        names: List<String>,
        counts: Map<String, Int>,
        titleTags: List<Pair<FavouritesManga, List<String>>>,
        universe: List<FavouritesManga>,
        total: Int,
        options: TagCloudOptions,
    ): List<TagCloudBlock> {
        val minShared = options.strictness.minShared
        if (names.size < 2 || total < minShared) return emptyList()
        val positions = names.withIndex().associate { (position, name) -> name to position }
        val sizes = IntArray(names.size) { counts.getValue(names[it]) }
        val titlesByTag = Array(names.size) { mutableSetOf<Long>() }
        val shared = HashMap<Long, Int>()
        for ((title, tagNames) in titleTags) {
            val indexes = tagNames.mapNotNull(positions::get).distinct().sorted()
            for (index in indexes) titlesByTag[index].add(title.manga.id)
            for (first in indexes.indices) {
                for (second in first + 1 until indexes.size) {
                    val key = pairKey(indexes[first], indexes[second], names.size)
                    shared[key] = (shared[key] ?: 0) + 1
                }
            }
        }

        data class Edge(val first: Int, val second: Int, val jaccard: Double, val shared: Int)

        val edges = shared.mapNotNull { (key, count) ->
            if (count < minShared) return@mapNotNull null
            val first = (key / names.size).toInt()
            val second = (key % names.size).toInt()
            val union = sizes[first] + sizes[second] - count
            val jaccard = count.toDouble() / union
            if (jaccard < options.strictness.minJaccard) null else Edge(first, second, jaccard, count)
        }.sortedWith(
            compareByDescending<Edge> { it.jaccard }
                .thenByDescending { it.shared }
                .thenBy { names[it.first] }
                .thenBy { names[it.second] },
        )

        val maxBlockTitles = maxOf(4, (total * options.blockSize.maxShare).toInt())
        val minBlockTitles = maxOf(2, ceil(total * options.blockSize.minShare).toInt())
        val parents = IntArray(names.size) { it }
        val blockTags = Array(names.size) { mutableListOf(it) }
        val blockTitles = Array(names.size) { titlesByTag[it] }

        fun root(index: Int): Int {
            var current = index
            while (parents[current] != current) current = parents[current]
            return current
        }

        // Greedy merging under both caps keeps a handful of readable blocks instead of chaining every
        // common tag into one component that covers the whole library.
        for (edge in edges) {
            val first = root(edge.first)
            val second = root(edge.second)
            if (first == second) continue
            if (blockTags[first].size + blockTags[second].size > options.maxBlockTags) continue
            val smaller = if (blockTitles[first].size <= blockTitles[second].size) first else second
            val larger = if (smaller == first) second else first
            val added = blockTitles[smaller].count { it !in blockTitles[larger] }
            if (blockTitles[larger].size + added > maxBlockTitles) continue
            blockTitles[larger].addAll(blockTitles[smaller])
            blockTags[larger].addAll(blockTags[smaller])
            parents[smaller] = larger
        }

        val blocks = mutableListOf<TagCloudBlock>()
        for (index in names.indices) {
            if (parents[index] != index) continue
            val clusterTags = blockTags[index]
            if (clusterTags.size < 2) continue
            val titleIds = blockTitles[index]
            if (titleIds.size < minBlockTitles) continue
            val blockNames = clusterTags.map { names[it] }
                .sortedWith(compareByDescending<String> { counts.getValue(it) }.thenBy { it })
            blocks += TagCloudBlock(blockNames, universe.filter { it.manga.id in titleIds })
        }
        fun rarity(block: TagCloudBlock): Double =
            block.tags.sumOf { 1.0 - counts.getValue(it).toDouble() / total } / block.tags.size

        fun interestingness(block: TagCloudBlock): Double {
            val indexes = block.tags.map { positions.getValue(it) }
            var cohesion = 0.0
            var pairs = 0
            for (first in indexes.indices) {
                for (second in first + 1 until indexes.size) {
                    val left = indexes[first]
                    val right = indexes[second]
                    val common = shared[pairKey(left, right, names.size)] ?: 0
                    val union = sizes[left] + sizes[right] - common
                    if (union > 0) cohesion += common.toDouble() / union
                    pairs++
                }
            }
            return rarity(block) * (0.5 + if (pairs > 0) cohesion / pairs else 0.0)
        }

        val ordered = when (options.sort) {
            TagCloudSort.SIZE -> blocks.sortedWith(
                compareByDescending<TagCloudBlock> { it.count }
                    .thenByDescending { it.tags.size }
                    .thenBy { it.tags.first() },
            )
            TagCloudSort.SPECIFICITY -> blocks.sortedWith(
                compareByDescending<TagCloudBlock> { rarity(it) }
                    .thenByDescending { it.count }
                    .thenByDescending { it.tags.size }
                    .thenBy { it.tags.first() },
            )
            TagCloudSort.INTERESTING -> blocks.sortedWith(
                compareByDescending<TagCloudBlock> { interestingness(it) }
                    .thenByDescending { it.count }
                    .thenByDescending { it.tags.size }
                    .thenBy { it.tags.first() },
            )
            TagCloudSort.RANDOM -> blocks.shuffled(Random(options.randomSeed))
        }
        return ordered.take(maxTagCloudBlocks)
    }

    fun addedLabels(kind: FavouritesKind): Set<String> = savedByKind[kind.key].orEmpty()
        .filter { it.referencedGroupId == null }
        .mapTo(mutableSetOf()) { labelKey(kind, it.name) }

    /**
     * Tags that look like they belong in an existing group. Names differing by a typo or a word, and tags
     * carried by nearly the same titles, are candidates, which is how a translation and its original show up.
     * [dismissed] holds suggestions the user said are different.
     */
    fun tagMergeSuggestions(
        dismissed: Set<String>,
        favouritesOnly: Boolean = false,
    ): List<TagMergeSuggestion> =
        cachedTagMergeSuggestions(favouritesOnly).filterNot { it.key in dismissed }

    fun dismissedTagMerges(keys: Set<String>): List<DismissedTagMerge> {
        val groupNames = savedTags.associate { it.groupId to it.name }
        return keys.map { key ->
            val parts = key.split('\u0000', limit = 3)
            if (parts.size == 3 && parts.first() == "group") {
                DismissedTagMerge(key, parts[1], groupNames[parts[2]])
            } else {
                // Older versions dismissed pairs of tags.
                DismissedTagMerge(key, parts.first(), parts.getOrNull(1))
            }
        }.sortedWith(compareBy({ it.tag }, { it.target }))
    }

    private val tagMergeCache = mutableMapOf<Boolean, List<TagMergeSuggestion>>()

    private fun cachedTagMergeSuggestions(favouritesOnly: Boolean): List<TagMergeSuggestion> =
        synchronized(tagMergeCache) {
            tagMergeCache.getOrPut(favouritesOnly) { computeTagMergeSuggestions(favouritesOnly) }
        }

    private fun computeTagMergeSuggestions(favouritesOnly: Boolean): List<TagMergeSuggestion> {
        val candidates = computeTagMergeCandidates(favouritesOnly)
        if (candidates.isEmpty()) return emptyList()

        data class GroupTags(
            val groupId: String,
            val groupName: String,
            val included: Set<String>,
            val excluded: Set<String>,
        ) {
            fun contains(tag: String): Boolean = tag in included || tag in excluded
        }

        val groups = savedTags.mapNotNull { group ->
            val groupId = group.groupId ?: return@mapNotNull null
            GroupTags(
                groupId = groupId,
                groupName = group.name,
                included = group.members
                    .filter { it.referencedGroupId == null }
                    .mapTo(mutableSetOf()) { TagNames.canonical(it.name) },
                excluded = group.excluded
                    .filter { it.referencedGroupId == null }
                    .mapTo(mutableSetOf()) { TagNames.canonical(it.name) },
            )
        }.sortedBy { it.groupName.lowercase() }
        val groupsByTag = mutableMapOf<String, MutableList<GroupTags>>()
        for (group in groups) {
            for (tag in group.included) {
                groupsByTag.getOrPut(tag) { mutableListOf() }.add(group)
            }
        }
        val suggestions = LinkedHashMap<String, TagMergeSuggestion>()
        fun offerGroup(tag: String, group: GroupTags, shared: Int) {
            if (group.contains(tag)) return
            val suggestion = TagGroupSuggestion(tag, group.groupId, group.groupName, shared)
            suggestions.putIfAbsent(suggestion.key, suggestion)
        }
        for (candidate in candidates) {
            groupsByTag[candidate.first].orEmpty().forEach { group ->
                offerGroup(candidate.second, group, candidate.shared)
            }
            groupsByTag[candidate.second].orEmpty().forEach { group ->
                offerGroup(candidate.first, group, candidate.shared)
            }
        }
        return suggestions.values.toList()
    }

    /**
     * Shared titles are counted once per title rather than by intersecting every pair of tag sets, and names
     * are compared only inside a bucket of the same first letters, so a library with thousands of tags stays
     * cheap enough to scan on a background thread.
     */
    private fun computeTagMergeCandidates(favouritesOnly: Boolean): List<TagMergeCandidate> {
        val available = if (favouritesOnly) {
            savedByKind[FavouritesKind.TAGS.key].orEmpty()
                .filter { it.referencedGroupId == null }
                .mapTo(mutableSetOf()) { labelKey(FavouritesKind.TAGS, it.name) }
        } else {
            tags.keys
        }
        val names = available.filter { it.isNotEmpty() && it in tags }.sorted()
        if (names.size < 2) return emptyList()
        val positions = names.withIndex().associate { (position, name) -> name to position }
        val sizes = IntArray(names.size) { tags.getValue(names[it]).size }

        val shared = HashMap<Long, Int>()
        for (titleTags in tagNamesByManga) {
            if (titleTags.size < 2) continue
            val indexes = titleTags.mapNotNull(positions::get).sorted()
            for (first in indexes.indices) {
                for (second in first + 1 until indexes.size) {
                    val key = pairKey(indexes[first], indexes[second], names.size)
                    shared[key] = (shared[key] ?: 0) + 1
                }
            }
        }

        val similar = mutableSetOf<Long>()
        val buckets = HashMap<String, MutableList<Int>>()
        for ((position, name) in names.withIndex()) {
            val compact = name.replace(" ", "")
            if (compact.length < 2) continue
            buckets.getOrPut(compact.take(3)) { mutableListOf() }.add(position)
        }
        for (bucket in buckets.values) {
            for (first in bucket.indices) {
                for (second in first + 1 until bucket.size) {
                    val left = bucket[first]
                    val right = bucket[second]
                    if (similarTagNames(names[left], names[right])) {
                        similar += pairKey(left, right, names.size)
                    }
                }
            }
        }

        val candidates = HashMap<Long, TagMergeCandidate>()
        val scores = HashMap<Long, Double>()
        for ((key, count) in shared) {
            val first = (key / names.size).toInt()
            val second = (key % names.size).toInt()
            val smallest = minOf(sizes[first], sizes[second])
            if (smallest < 3) continue
            val overlap = count.toDouble() / smallest
            if (overlap < 0.9) continue
            candidates[key] = TagMergeCandidate(names[first], names[second], count)
            scores[key] = overlap
        }
        for (key in similar) {
            val first = (key / names.size).toInt()
            val second = (key % names.size).toInt()
            if (minOf(sizes[first], sizes[second]) < 2) continue
            candidates.putIfAbsent(key, TagMergeCandidate(names[first], names[second], shared[key] ?: 0))
            scores[key] = (scores[key] ?: 0.0) + 2.0
        }

        return candidates.map { (key, candidate) -> key to candidate }
            .sortedWith(
                compareByDescending<Pair<Long, TagMergeCandidate>> { scores.getValue(it.first) }
                    .thenByDescending { it.second.shared }
                    .thenBy { it.first },
            )
            .map { it.second }
    }

    private fun labelKey(kind: FavouritesKind, name: String): String =
        if (kind == FavouritesKind.TAGS) TagNames.canonical(name) else canonicalLabelName(name)

    private fun index(kind: FavouritesKind) = if (kind == FavouritesKind.TAGS) tags else authors

    private fun indexBy(names: (Manga) -> List<String>): Map<String, List<FavouritesManga>> {
        val titlesByLabel = mutableMapOf<String, MutableList<FavouritesManga>>()
        for (title in manga) {
            for (name in names(title.manga).map(::canonicalLabelName).filter { it.isNotEmpty() }.distinct()) {
                titlesByLabel.getOrPut(name) { mutableListOf() }.add(title)
            }
        }
        return titlesByLabel
    }
}

@Composable
internal fun favouritesData(): FavouritesData? {
    val source = LocalContext.current.appGraph.favouritesDataSource
    val data by source.data.collectAsStateWithLifecycle()
    return data
}
