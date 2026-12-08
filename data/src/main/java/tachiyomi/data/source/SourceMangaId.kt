package tachiyomi.data.source

import java.math.BigInteger
import java.net.URI
import java.net.URISyntaxException

/**
 * SY-specific file
 */
internal data class SourceMangaId(val format: Format, val value: BigInteger) {
    data class Format(val path: List<String>, val queryParameter: String?, val isUuid: Boolean)

    companion object {
        private val idParameters = setOf("id", "manga_id", "mangaId", "comic_id", "comicId", "book_id", "bookId")
        private val uuid = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)

        fun fromUrl(url: String): SourceMangaId? {
            val uri = try {
                URI(url)
            } catch (_: URISyntaxException) {
                return null
            }
            val path = uri.path?.split('/')?.filter(String::isNotEmpty) ?: return null
            val queryIds = uri.rawQuery.orEmpty().split('&').mapNotNull { parameter ->
                val name = parameter.substringBefore('=')
                if (name in idParameters) {
                    parameter.substringAfter('=', "").parseId(path, name)
                } else {
                    null
                }
            }
            if (queryIds.isNotEmpty()) return queryIds.singleOrNull()

            val pathIds = path.mapIndexedNotNull { index, segment ->
                segment.parseId(path.take(index), null)
            }
            return pathIds.singleOrNull()
        }

        private fun String.parseId(path: List<String>, queryParameter: String?): SourceMangaId? {
            if (uuid.matches(this)) {
                return SourceMangaId(Format(path, queryParameter, isUuid = true), replace("-", "").toBigInteger(16))
            }
            if (isEmpty() || any { it !in '0'..'9' }) return null
            val value = toBigInteger()
            return SourceMangaId(Format(path, queryParameter, isUuid = false), value)
        }
    }
}
