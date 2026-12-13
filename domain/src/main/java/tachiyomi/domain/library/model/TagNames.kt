package tachiyomi.domain.library.model

/**
 * SY-specific file
 */
object TagNames {

    private val separators = Regex("[\\s\\-–—_./·]+")

    /** Tags differing only by case, spacing or a separator are the same tag. */
    fun canonical(name: String): String = separators.replace(name.lowercase(), " ").trim()

    /**
     * Folds [name] into its canonical spelling and then follows aliases to the tag they point at.
     * Aliases are stored in canonical spelling; a chain that loops back resolves to the last name before the loop.
     */
    fun resolve(name: String, aliases: Map<String, String>): String {
        var current = canonical(name)
        if (aliases.isEmpty()) return current
        val seen = mutableSetOf(current)
        while (true) {
            val next = canonical(aliases[current] ?: return current)
            if (!seen.add(next)) return current
            current = next
        }
    }
}
