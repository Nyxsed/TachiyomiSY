package eu.kanade.tachiyomi.ui.favourites

import tachiyomi.domain.library.model.TagNames
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * SY-specific file
 * Points [from] at [to], so every spelling of both tags resolves to the same one.
 */
internal suspend fun LibraryPreferences.mergeTags(from: String, to: String) {
    tagAliases().set(tagAliases().get() + (TagNames.canonical(from) to TagNames.canonical(to)))
}
