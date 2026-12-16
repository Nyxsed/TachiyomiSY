package tachiyomi.domain.library.model

/**
 * SY-specific file
 */
object TagNames {

    private val separators = Regex("[\\s\\-–—_./·]+")

    /** Tags differing only by case, spacing or a separator are the same tag. */
    fun canonical(name: String): String = separators.replace(name.lowercase(), " ").trim()
}
