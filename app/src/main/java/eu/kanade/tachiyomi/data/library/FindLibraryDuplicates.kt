package eu.kanade.tachiyomi.data.library

import android.content.Context
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.coil.MangaCoverFetcher
import eu.kanade.tachiyomi.data.download.DownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.track.repository.TrackRepository
import java.io.File
import java.text.Normalizer

/**
 * SY-specific file
 */
@Inject
class FindLibraryDuplicates(
    private val context: Context,
    private val getLibraryManga: GetLibraryManga,
    private val trackRepository: TrackRepository,
    private val coverCache: CoverCache,
    private val downloadManager: DownloadManager,
    private val favouritesRepository: FavouritesRepository,
) {
    suspend fun prepare(): Scan = withContext(Dispatchers.IO) {
        val manga = getLibraryManga.await().map { it.manga }.distinctBy { it.id }
        val missing = manga.filter { entry ->
            val url = entry.ogThumbnailUrl
            url != null && (url.startsWith("https://", true) || url.startsWith("http://", true)) &&
                coverCache.getCoverFile(url)?.isFile != true
        }.distinctBy { it.ogThumbnailUrl }
        Scan(manga, missing)
    }

    suspend fun downloadMissingCovers(scan: Scan, update: suspend (Progress) -> Unit): Int {
        var completed = 0L
        var failed = 0
        val total = scan.missingCoverCount.toLong()
        update(Progress(Stage.DOWNLOADING, 0, total))
        channelFlow {
            repeat(minOf(coverDownloadConcurrency, scan.missingCoverCount)) { offset ->
                launch {
                    for (index in offset until scan.missingCoverCount step coverDownloadConcurrency) {
                        send(downloadCover(scan.missingCovers[index]))
                    }
                }
            }
        }.collect { succeeded ->
            completed++
            if (!succeeded) failed++
            update(Progress(Stage.DOWNLOADING, completed, total))
        }
        return failed
    }

    private suspend fun downloadCover(manga: Manga): Boolean {
        val cover = MangaCover(
            mangaId = manga.id,
            sourceId = manga.source,
            isMangaFavorite = true,
            ogUrl = manga.ogThumbnailUrl,
            lastModified = manga.coverLastModified,
        )
        val request = ImageRequest.Builder(context)
            .data(cover)
            .size(64)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .apply { extras[MangaCoverFetcher.USE_CUSTOM_COVER_KEY] = false }
            .build()
        return context.imageLoader.execute(request) !is ErrorResult
    }

    suspend fun await(scan: Scan, update: suspend (Progress) -> Unit): Result = withContext(Dispatchers.IO) {
        val manga = scan.manga
        if (manga.isEmpty()) return@withContext Result(emptyList(), 0, 0)

        val total = manga.size.toLong()
        update(Progress(Stage.HASHING, 0, total))
        val tracks = trackRepository.getTracks().filter { it.remoteId != 0L }.groupBy { it.mangaId }
        val starred = favouritesRepository.snapshot().manga
            .filter { it.starred }
            .mapTo(mutableSetOf()) { it.source_id to it.manga_url }
        val downloadCounts = downloadManager.getDownloadCounts(manga)
        val covers = mutableMapOf<String, CachedCover?>()
        val entries = manga.mapIndexed { index, entry ->
            ensureActive()
            val cover = entry.ogThumbnailUrl?.takeIf { it.isNotBlank() }?.let { url ->
                if (url !in covers) {
                    covers[url] = coverCache.getCoverFile(url)?.takeIf { it.isFile }?.let { file ->
                        CoverPerceptualHash.read(file)?.let { CachedCover(file, it) }
                    }
                }
                covers[url]
            }
            update(Progress(Stage.HASHING, index + 1L, total))
            Entry(
                title = normalize(entry.ogTitle),
                author = normalize(entry.ogAuthor),
                artist = normalize(entry.ogArtist),
                description = normalize(entry.ogDescription)?.takeIf { it.length >= 100 },
                tracks = tracks[entry.id].orEmpty().map { TrackKey(it.trackerId, it.remoteId) }.toSet(),
                manga = entry,
                titleEntry = Title(
                    id = entry.id,
                    name = entry.title,
                    source = entry.source,
                    cachedCoverPath = cover?.file?.path,
                    starred = (entry.source to entry.url) in starred,
                    hasDownloads = (downloadCounts[entry.id] ?: 0) > 0,
                ),
                hash = cover?.hash,
            )
        }

        val matches = findMatches(entries, update)
        Result(matches, entries.count { it.hash != null }, entries.size)
    }

    private suspend fun findMatches(
        entries: List<Entry>,
        update: suspend (Progress) -> Unit,
    ): List<Match> = withContext(Dispatchers.Default) {
        val pairs = mutableMapOf<Pair<Int, Int>, MutableSet<Reason>>()
        val total = entries.size.toLong()
        update(Progress(Stage.METADATA, 0, total))

        fun addMatch(first: Int, second: Int, reason: Reason) {
            if (first == second) return
            val key = minOf(first, second) to maxOf(first, second)
            pairs.getOrPut(key) { linkedSetOf() }.add(reason)
        }

        val trackedGroups = entries.indices.flatMap { index ->
            entries[index].tracks.map { track -> track to index }
        }.groupBy({ it.first }, { it.second })
        for (group in trackedGroups.values) {
            ensureActive()
            for ((position, first) in group.withIndex()) {
                for (other in position + 1 until group.size) addMatch(first, group[other], Reason.TRACKER)
            }
        }

        // Index title prefixes so the library-wide substring search avoids comparing every pair of titles.
        val queries = entries.map { it.manga.title.lowercase() }
        val titleIndex = queries.indices.filter { queries[it].isNotBlank() }
            .groupBy { queries[it].take(3) }
        val prefixLengths = titleIndex.keys.map { it.length }.toSet()
        val descriptions = entries.indices.filter { entries[it].description != null }
            .groupBy { entries[it].description }
        for ((index, entry) in entries.withIndex()) {
            ensureActive()
            val remoteTitle = entry.manga.ogTitle.lowercase()
            for (length in prefixLengths) {
                for (offset in 0..remoteTitle.length - length) {
                    val prefix = remoteTitle.substring(offset, offset + length)
                    for (candidate in titleIndex[prefix].orEmpty()) {
                        if (remoteTitle.startsWith(queries[candidate], offset)) addMatch(index, candidate, Reason.TITLE)
                    }
                }
            }
            for (other in descriptions[entry.description].orEmpty()) {
                if (other > index && entry.sharesCredit(entries[other])) addMatch(index, other, Reason.DESCRIPTION)
            }
            update(Progress(Stage.METADATA, index + 1L, total))
        }

        val covered = entries.indices.filter { entries[it].hash != null }
        val hashes = LongArray(covered.size) { entries[covered[it]].hash!! }
        val pairCount = hashes.size.toLong() * (hashes.size - 1) / 2
        var compared = 0L
        update(Progress(Stage.COMPARING, compared, pairCount))
        for (first in hashes.indices) {
            ensureActive()
            for (second in first + 1 until hashes.size) {
                if ((hashes[first] xor hashes[second]).countOneBits() <= 8) {
                    addMatch(covered[first], covered[second], Reason.COVER)
                }
            }
            compared += hashes.lastIndex - first
            update(Progress(Stage.COMPARING, compared, pairCount))
        }

        update(Progress(Stage.SAVING))
        pairs.map { (pair, reasons) ->
            ensureActive()
            val first = entries[pair.first]
            val second = entries[pair.second]
            if (first.title != null && first.title == second.title) reasons.add(Reason.TITLE)
            if (first.sharesCredit(second)) reasons.add(Reason.CREDIT)
            if (first.description != null && first.description == second.description) reasons.add(Reason.DESCRIPTION)
            Match(first.titleEntry, second.titleEntry, Reason.entries.filter { it in reasons })
        }.sortedWith(compareByDescending<Match> { Reason.TRACKER in it.reasons }.thenByDescending { it.reasons.size })
    }

    private fun normalize(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase()
            .replace(wordSeparators, " ")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    class Scan internal constructor(internal val manga: List<Manga>, internal val missingCovers: List<Manga>) {
        val missingCoverCount: Int get() = missingCovers.size
    }

    data class Progress(val stage: Stage, val completed: Long = 0, val total: Long = 0)

    enum class Stage { PREPARING, DOWNLOADING, HASHING, METADATA, COMPARING, SAVING }

    @Serializable
    data class Result(
        val matches: List<Match>,
        val coversChecked: Int,
        val titlesChecked: Int,
        val failedDownloads: Int = 0,
    )

    @Serializable
    data class Match(val first: Title, val second: Title, val reasons: List<Reason>)

    /**
     * Titles linked to each other through one or more [Match]es, so a chain of pairs becomes a single group.
     */
    data class Group(val titles: List<Title>, val reasons: List<Reason>)

    @Serializable
    data class Title(
        val id: Long,
        val name: String,
        val source: Long,
        val cachedCoverPath: String?,
        val starred: Boolean = false,
        val hasDownloads: Boolean = false,
    )

    enum class Reason { TRACKER, COVER, TITLE, CREDIT, DESCRIPTION }

    private data class CachedCover(val file: File, val hash: Long)

    private data class TrackKey(val trackerId: Long, val remoteId: Long)

    private data class Entry(
        val title: String?,
        val author: String?,
        val artist: String?,
        val description: String?,
        val tracks: Set<TrackKey>,
        val manga: Manga,
        val titleEntry: Title,
        val hash: Long?,
    ) {
        fun sharesCredit(other: Entry): Boolean {
            return (author != null && author == other.author) || (artist != null && artist == other.artist)
        }
    }

    private companion object {
        const val coverDownloadConcurrency = 4
        val wordSeparators = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    }
}

/**
 * Folds [matches] into groups with union-find, so A–B and B–C become one A/B/C group instead of two pairs.
 *
 * Only evidence that is strong on its own joins titles: one tracker entry, a cover together with another
 * signal, or a matching title together with a shared credit or description. Chaining on a title match alone
 * links half the library through a generic name, and a cover alone links every title that shares a
 * placeholder, so those stay pairs. A group also stops growing at [maxGroupSize], since a larger component
 * means the evidence is generic rather than a set of duplicates.
 *
 * Groups are ordered by how strong their evidence is: a shared tracker first, then the largest group.
 */
internal fun clusterDuplicates(matches: List<FindLibraryDuplicates.Match>): List<FindLibraryDuplicates.Group> {
    if (matches.isEmpty()) return emptyList()

    val titles = LinkedHashMap<Long, FindLibraryDuplicates.Title>()
    for (match in matches) {
        titles.putIfAbsent(match.first.id, match.first)
        titles.putIfAbsent(match.second.id, match.second)
    }
    val positions = titles.keys.withIndex().associate { (position, id) -> id to position }
    val parent = IntArray(titles.size) { it }
    val sizes = IntArray(titles.size) { 1 }

    fun find(node: Int): Int {
        var root = node
        while (parent[root] != root) root = parent[root]
        var current = node
        while (parent[current] != current) {
            val next = parent[current]
            parent[current] = root
            current = next
        }
        return root
    }

    val strongestFirst = matches.sortedWith(
        compareByDescending<FindLibraryDuplicates.Match> { it.strength() }
            .thenBy { it.first.id }
            .thenBy { it.second.id },
    )
    for (match in strongestFirst) {
        if (!match.joinsTitles()) continue
        val first = find(positions.getValue(match.first.id))
        val second = find(positions.getValue(match.second.id))
        if (first == second) continue
        val merged = sizes[first] + sizes[second]
        if (merged > maxGroupSize) continue
        val root = minOf(first, second)
        parent[maxOf(first, second)] = root
        sizes[root] = merged
    }

    val members = LinkedHashMap<Int, MutableList<FindLibraryDuplicates.Title>>()
    for ((id, title) in titles) {
        members.getOrPut(find(positions.getValue(id))) { mutableListOf() }.add(title)
    }
    val reasons = mutableMapOf<Int, MutableSet<FindLibraryDuplicates.Reason>>()
    for (match in matches) {
        val root = find(positions.getValue(match.first.id))
        reasons.getOrPut(root) { linkedSetOf() }.addAll(match.reasons)
    }

    val grouped = members.filterValues { it.size > 1 }
        .map { (root, groupTitles) ->
            val groupReasons = reasons.getValue(root)
            FindLibraryDuplicates.Group(
                titles = groupTitles,
                reasons = FindLibraryDuplicates.Reason.entries.filter { it in groupReasons },
            )
        }

    // Evidence too weak to chain still names a pair, as long as neither of its titles already sits in a group.
    val pairs = LinkedHashMap<String, FindLibraryDuplicates.Group>()
    for (match in matches) {
        val firstRoot = find(positions.getValue(match.first.id))
        val secondRoot = find(positions.getValue(match.second.id))
        if (firstRoot == secondRoot) continue
        if (members.getValue(firstRoot).size > 1 || members.getValue(secondRoot).size > 1) continue
        val key = "${minOf(match.first.id, match.second.id)}:${maxOf(match.first.id, match.second.id)}"
        pairs.putIfAbsent(
            key,
            FindLibraryDuplicates.Group(
                titles = listOf(match.first, match.second),
                reasons = FindLibraryDuplicates.Reason.entries.filter { it in match.reasons },
            ),
        )
    }

    return (grouped + pairs.values)
        .sortedWith(
            compareByDescending<FindLibraryDuplicates.Group> {
                FindLibraryDuplicates.Reason.TRACKER in it.reasons
            }
                .thenByDescending { it.titles.size }
                .thenByDescending { it.reasons.size },
        )
}

private const val maxGroupSize = 10

private fun FindLibraryDuplicates.Match.joinsTitles(): Boolean = when {
    FindLibraryDuplicates.Reason.TRACKER in reasons -> true
    reasons.size > 1 -> true
    else -> false
}

private fun FindLibraryDuplicates.Match.strength(): Int = reasons.sumOf { reason ->
    when (reason) {
        FindLibraryDuplicates.Reason.TRACKER -> 8
        FindLibraryDuplicates.Reason.COVER -> 4
        FindLibraryDuplicates.Reason.TITLE -> 2
        FindLibraryDuplicates.Reason.CREDIT -> 1
        FindLibraryDuplicates.Reason.DESCRIPTION -> 1
    }
}
