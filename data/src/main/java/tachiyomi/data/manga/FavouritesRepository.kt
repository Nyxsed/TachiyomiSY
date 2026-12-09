package tachiyomi.data.manga

import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import tachiyomi.data.Database
import tachiyomi.data.Favourites_label
import tachiyomi.data.Favourites_manga
import tachiyomi.data.subscribeToList
import tachiyomi.data.subscribeToOneOrNull
import tachiyomi.domain.manga.model.Manga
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
        ::Snapshot,
    )

    fun observeLabels() = queries.labels().subscribeToList(Dispatchers.IO)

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
        names.forEach { queries.addLabel(kind, it, null, null) }
    }

    suspend fun removeLabels(kind: String, names: List<String>) = queries.deleteLabels(kind, names)

    suspend fun mergeLabels(kind: String, name: String, names: List<String>) =
        saveGroup(kind, UUID.randomUUID().toString(), name, names)

    suspend fun saveGroup(kind: String, groupId: String, name: String, names: List<String>) = database.transaction {
        queries.splitLabels(kind, groupId)
        names.forEach { queries.addLabel(kind, it, null, null) }
        if (names.size >= 2) {
            names.chunked(500).forEach { queries.groupLabels(groupId, name, kind, it) }
        } else if (names.isNotEmpty()) {
            queries.ungroupLabels(kind, names)
        }
        queries.dissolveSmallGroups(kind)
    }

    suspend fun splitLabels(kind: String, groupId: String) = queries.splitLabels(kind, groupId)

    suspend fun snapshot() = database.transactionWithResult {
        Snapshot(queries.allManga().awaitAsList(), queries.labels().awaitAsList())
    }

    suspend fun restore(snapshot: Snapshot) = database.transaction {
        snapshot.manga.forEach {
            queries.restoreManga(it.source_id, it.manga_url, it.starred, it.visits)
        }
        snapshot.labels.forEach {
            queries.restoreLabel(it.kind, it.name, it.group_id, it.group_name)
        }
        snapshot.labels.map { it.kind }.distinct().forEach { queries.dissolveSmallGroups(it) }
    }

    data class Snapshot(
        val manga: List<Favourites_manga>,
        val labels: List<Favourites_label>,
    )
}
