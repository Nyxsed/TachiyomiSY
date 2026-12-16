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
}
