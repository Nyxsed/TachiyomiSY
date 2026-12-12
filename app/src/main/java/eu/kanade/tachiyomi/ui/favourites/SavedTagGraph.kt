package eu.kanade.tachiyomi.ui.favourites

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * SY-specific file
 */
@Serializable
internal data class SavedTagGraph(
    val name: String,
    val favouritesOnly: Boolean = true,
    val nodes: List<FavouritesTagNode> = emptyList(),
)

private val json = Json { ignoreUnknownKeys = true }

internal fun decodeSavedTagGraphs(value: String): List<SavedTagGraph> =
    runCatching { json.decodeFromString<List<SavedTagGraph>>(value) }.getOrDefault(emptyList())

internal fun encodeSavedTagGraphs(graphs: List<SavedTagGraph>): String = json.encodeToString(graphs)
