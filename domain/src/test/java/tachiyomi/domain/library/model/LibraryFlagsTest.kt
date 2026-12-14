package tachiyomi.domain.library.model

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class LibraryFlagsTest {

    @Test
    fun `Check the amount of flags`() {
        LibraryDisplayMode.values.size shouldBe 4
        /* SY --> */LibrarySort.types.size shouldBe 13/* SY <-- */
        LibrarySort.directions.size shouldBe 2
    }

    // SY -->
    @Test
    fun `Reading frequency survives category flags and preference serialization`() {
        val sort = LibrarySort(LibrarySort.Type.ReadingFrequency, LibrarySort.Direction.Descending)

        LibrarySort.valueOf(sort.flag) shouldBe sort
        LibrarySort.deserialize(sort.serialize()) shouldBe sort
    }

    @Test
    fun `Tag specificity survives category flags and preference serialization`() {
        val sort = LibrarySort(LibrarySort.Type.TagSpecificity, LibrarySort.Direction.Descending)

        LibrarySort.valueOf(sort.flag) shouldBe sort
        LibrarySort.deserialize(sort.serialize()) shouldBe sort
    }
    // SY <--

    @Test
    fun `Test Flag plus operator (LibrarySort)`() {
        val current = LibrarySort(LibrarySort.Type.LastRead, LibrarySort.Direction.Ascending)
        val new = LibrarySort(LibrarySort.Type.DateAdded, LibrarySort.Direction.Ascending)
        val flag = current + new

        flag shouldBe 0b01011100
    }

    @Test
    fun `Test Flag plus operator`() {
        val sort = LibrarySort(LibrarySort.Type.DateAdded, LibrarySort.Direction.Ascending)

        sort.flag shouldBe 0b01011100
    }

    @Test
    fun `Test Flag plus operator with old flag as base`() {
        val currentSort = LibrarySort(
            LibrarySort.Type.UnreadCount,
            LibrarySort.Direction.Descending,
        )
        currentSort.flag shouldBe 0b00001100

        val sort = LibrarySort(LibrarySort.Type.DateAdded, LibrarySort.Direction.Ascending)
        val flag = currentSort.flag + sort

        flag shouldBe 0b01011100
        flag shouldNotBe currentSort.flag
    }

    @Test
    fun `Test default flags`() {
        val sort = LibrarySort.default
        val flag = sort.type + sort.direction

        flag shouldBe 0b01000000
    }
}
