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
    val members: List<String>,
    val manga: List<FavouritesManga>,
    val groupId: String? = null,
    val excluded: List<String> = emptyList(),
    val requireAll: Boolean = false,
) {
    val visits = manga.sumOf { it.visits }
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

    val starredManga = manga.filter { it.starred }
    val frequentManga = manga.filter { it.visits > 0 }.sortedByDescending { it.visits }

    fun labels(kind: FavouritesKind, frequent: Boolean): List<FavouritesLabel> {
        val titlesByLabel = index(kind)
        if (!frequent) {
            return savedGroups(kind).sortedWith(compareByDescending<FavouritesLabel> { it.groupId != null }.thenBy { it.name.lowercase() })
        }
        val authorGroups = if (kind == FavouritesKind.AUTHORS) {
            savedGroups(kind).filter { it.groupId != null }
        } else {
            emptyList()
        }
        val groupedNames = authorGroups.flatMapTo(mutableSetOf()) { it.members }
        val individuals = titlesByLabel.filterKeys { it !in groupedNames }.map { (name, titles) ->
            FavouritesLabel(name, listOf(name), titles)
        }
        return (authorGroups + individuals)
            .map { label -> label.copy(manga = label.manga.filter { it.visits > 0 }) }
            .filter { it.manga.isNotEmpty() }
            .sortedWith(compareByDescending<FavouritesLabel> { it.visits }.thenBy { it.name.lowercase() })
    }

    private fun savedGroups(kind: FavouritesKind): List<FavouritesLabel> {
        val titlesByLabel = index(kind)
        return savedLabels[kind.key].orEmpty()
            .groupBy { label -> label.groupId to label.name.takeIf { label.groupId == null } }
            .values.map { labels ->
                val first = labels.first()
                val (excludedLabels, includedLabels) = labels.partition { it.excluded }
                val members = includedLabels.map { it.name }.sortedBy { it.lowercase() }
                val excluded = excludedLabels.map { it.name }.sortedBy { it.lowercase() }
                val excludedIds = excluded.flatMap { titlesByLabel[it].orEmpty() }.mapTo(mutableSetOf()) { it.manga.id }
                val titlesByMember = members.map { titlesByLabel[it].orEmpty() }
                val titles = if (first.requireAll && titlesByMember.isNotEmpty()) {
                    val remainingMemberIds = titlesByMember.drop(1).map { titles -> titles.mapTo(mutableSetOf()) { it.manga.id } }
                    titlesByMember.first().filter { title -> remainingMemberIds.all { title.manga.id in it } }
                } else {
                    titlesByMember.flatten().distinctBy { it.manga.id }
                }
                FavouritesLabel(
                    name = first.groupName ?: first.name,
                    members = members,
                    manga = titles.filterNot { it.manga.id in excludedIds }.sortedBy { it.manga.title.lowercase() },
                    groupId = first.groupId,
                    excluded = excluded,
                    requireAll = first.requireAll,
                )
            }
    }

    fun labelCount(kind: FavouritesKind, name: String): Int = index(kind)[name].orEmpty().size

    fun allLabels(kind: FavouritesKind): List<String> = (index(kind).keys + addedLabels(kind)).sortedBy { it.lowercase() }

    fun titles(route: FavouritesTitlesRoute): List<FavouritesManga> {
        val (kind, frequent) = route.list
        if (kind == FavouritesKind.MANGA) return if (frequent) frequentManga else starredManga
        if (route.individual) return index(kind)[route.name].orEmpty()
        return labels(kind, frequent).firstOrNull {
            if (route.groupId == null) it.groupId == null && it.name == route.name else it.groupId == route.groupId
        }?.manga.orEmpty()
    }

    fun addedLabels(kind: FavouritesKind): Set<String> = savedLabels[kind.key].orEmpty().mapTo(mutableSetOf()) { it.name }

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
