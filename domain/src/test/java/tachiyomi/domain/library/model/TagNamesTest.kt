package tachiyomi.domain.library.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

/**
 * SY-specific file
 */
class TagNamesTest {

    @Test
    fun `case, spacing and separators fold into one spelling`() {
        TagNames.canonical("  Sci-Fi ") shouldBe "sci fi"
        TagNames.canonical("Sci  Fi") shouldBe "sci fi"
        TagNames.canonical("sci_fi") shouldBe "sci fi"
        TagNames.canonical("slice-of-life") shouldBe "slice of life"
        TagNames.canonical("boys.love") shouldBe "boys love"
        TagNames.canonical("yaoi/bl") shouldBe "yaoi bl"
        TagNames.canonical("C++") shouldBe "c++"
    }

    @Test
    fun `an alias points at the canonical tag and chains follow to the end`() {
        val aliases = mapOf(
            "sci fi" to "science fiction",
            "sf" to "science fiction",
            "science fiction" to "scifi",
        )

        TagNames.resolve("Sci-Fi", aliases) shouldBe "scifi"
        TagNames.resolve("SF", aliases) shouldBe "scifi"
        TagNames.resolve("Horror", aliases) shouldBe "horror"
    }

    @Test
    fun `an alias written with separators still lands on the canonical tag`() {
        TagNames.resolve("sf", mapOf("sf" to "Science-Fiction")) shouldBe "science fiction"
    }

    @Test
    fun `a loop resolves to the last name before it repeats`() {
        val aliases = mapOf("a" to "b", "b" to "a")

        TagNames.resolve("a", aliases) shouldBe "b"
        TagNames.resolve("b", aliases) shouldBe "a"
    }
}
