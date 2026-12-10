package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.data.manga.FavouritesRepository.Label
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.manga.model.Manga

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
) : NavKey

@Serializable
enum class FavouritesKind(val key: String) {
    MANGA("manga"),
    TAGS("tag"),
    AUTHORS("author"),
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

internal class FavouritesData(library: List<Manga>, snapshot: FavouritesRepository.Snapshot) {
    private val savedManga = snapshot.manga.associateBy { it.source_id to it.manga_url }
    private val manga = library.map { title ->
        val entry = savedManga[title.source to title.url]
        FavouritesManga(title, entry?.starred == true, entry?.visits ?: 0)
    }.sortedBy { it.manga.title.lowercase() }
    private val tags = indexBy { it.genre.orEmpty() }
    private val authors = indexBy { LibraryGroup.authorNames(it.author) }
    private val savedLabels = snapshot.labels.groupBy { it.kind }
    private val savedTags = savedGroups(FavouritesKind.TAGS)
    private val savedAuthors = savedGroups(FavouritesKind.AUTHORS)

    val starredManga = manga.filter { it.starred }
    val frequentManga = manga.filter { it.visits > 0 }.sortedByDescending { it.visits }

    fun labels(kind: FavouritesKind, frequent: Boolean): List<FavouritesLabel> {
        val titlesByLabel = index(kind)
        if (!frequent) {
            val saved = when (kind) {
                FavouritesKind.TAGS -> savedTags
                FavouritesKind.AUTHORS -> savedAuthors
                FavouritesKind.MANGA -> emptyList()
            }
            return saved.sortedWith(compareByDescending<FavouritesLabel> { it.groupId != null }.thenBy { it.name.lowercase() })
        }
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
            .sortedWith(compareByDescending<FavouritesLabel> { it.visits }.thenBy { it.name.lowercase() })
    }

    private fun savedGroups(kind: FavouritesKind): List<FavouritesLabel> {
        val titlesByLabel = index(kind)
        val (individuals, grouped) = savedLabels[kind.key].orEmpty().partition { it.groupId == null }
        val groups = grouped.groupBy { requireNotNull(it.groupId) }
        val matchesByGroup = mutableMapOf<String, List<FavouritesManga>?>()

        fun matchesForGroup(id: String): List<FavouritesManga>? {
            val rows = groups[id] ?: return emptyList()
            if (id in matchesByGroup) return matchesByGroup[id]
            // A reference cycle invalidates the group rather than dropping one of its conditions.
            matchesByGroup[id] = null
            val matches = matchingTitles(rows) { row ->
                val referencedGroupId = row.referencedGroupId
                if (referencedGroupId == null) {
                    titlesByLabel[row.name].orEmpty()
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

        val namedGroups = groups.map { (id, rows) ->
            val first = rows.first()
            val (excluded, included) = rows.partition { it.excluded }
            FavouritesLabel(
                name = first.groupName ?: first.name,
                members = included.map { it.toMember() }.sortedBy { it.name.lowercase() },
                manga = matchesForGroup(id).orEmpty(),
                groupId = id,
                excluded = excluded.map { it.toMember() }.sortedBy { it.name.lowercase() },
                requireAll = first.requireAll,
            )
        }
        return namedGroups + individuals.map { FavouritesLabel(it.name, listOf(Member(it.name)), titlesByLabel[it.name].orEmpty()) }
    }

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

    fun tagGroup(id: String): FavouritesLabel? = savedTags.firstOrNull { it.groupId == id }

    fun memberCount(kind: FavouritesKind, member: Member): Int {
        val id = member.referencedGroupId
        return if (id == null) index(kind)[member.name].orEmpty().size else tagGroup(id)?.manga.orEmpty().size
    }

    fun allLabels(kind: FavouritesKind): List<String> = (index(kind).keys + addedLabels(kind)).sortedBy { it.lowercase() }

    fun titles(route: FavouritesTitlesRoute): List<FavouritesManga> {
        val (kind, frequent) = route.list
        if (kind == FavouritesKind.MANGA) return if (frequent) frequentManga else starredManga
        if (route.individual) return index(kind)[route.name].orEmpty()
        return labels(kind, frequent).firstOrNull {
            if (route.groupId == null) it.groupId == null && it.name == route.name else it.groupId == route.groupId
        }?.manga.orEmpty()
    }

    fun addedLabels(kind: FavouritesKind): Set<String> = savedLabels[kind.key].orEmpty()
        .filter { it.referencedGroupId == null }
        .mapTo(mutableSetOf()) { it.name }

    private fun index(kind: FavouritesKind) = if (kind == FavouritesKind.TAGS) tags else authors

    private fun indexBy(names: (Manga) -> List<String>): Map<String, List<FavouritesManga>> {
        val titlesByLabel = mutableMapOf<String, MutableList<FavouritesManga>>()
        for (title in manga) {
            for (name in names(title.manga).map { it.trim() }.filter { it.isNotEmpty() }.distinct()) {
                titlesByLabel.getOrPut(name) { mutableListOf() }.add(title)
            }
        }
        return titlesByLabel
    }
}

@Composable
internal fun favouritesData(): FavouritesData? {
    val repository = LocalContext.current.appGraph.favouritesRepository
    val data = remember(repository) {
        combine(repository.library(), repository.observe(), ::FavouritesData).flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    return data.value
}
