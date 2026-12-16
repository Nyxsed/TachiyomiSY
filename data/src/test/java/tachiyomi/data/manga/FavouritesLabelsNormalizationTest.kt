package tachiyomi.data.manga

import app.cash.sqldelight.async.coroutines.awaitAsList
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import tachiyomi.data.InMemoryDatabase
import tachiyomi.data.manga.FavouritesRepository.Label
import tachiyomi.data.manga.FavouritesRepository.Member

class FavouritesLabelsNormalizationTest {

    private val db = InMemoryDatabase()
    private val database = db.database
    private val repository = FavouritesRepository(database)

    @AfterEach
    fun close() {
        db.close()
    }

    @Test
    fun `labels differing only by case become one lower case label`() = runTest {
        db.create()
        listOf("Drama", "drama", "DrAMa").forEach { database.favouritesQueries.addLabel("tag", it) }

        repository.normalizeLabels()

        database.favouritesQueries.labels().awaitAsList().map { it.name } shouldContainExactlyInAnyOrder listOf("drama")
    }

    @Test
    fun `non ascii labels are folded as well`() = runTest {
        db.create()
        listOf("Драма", "ДРАМА").forEach { database.favouritesQueries.addLabel("tag", it) }

        repository.normalizeLabels()

        database.favouritesQueries.labels().awaitAsList().map { it.name } shouldContainExactlyInAnyOrder listOf("драма")
    }

    @Test
    fun `a group left with one member becomes a label`() = runTest {
        db.create()
        addGroupMember("Stephen King")
        addGroupMember("stephen king")

        repository.normalizeLabels()

        val rows = database.favouritesQueries.labels().awaitAsList()
        rows.map { it.name } shouldContainExactlyInAnyOrder listOf("stephen king")
        rows.single().group_id shouldBe ""
    }

    @Test
    fun `a group with distinct members keeps them lower cased`() = runTest {
        db.create()
        addGroupMember("Drama")
        addGroupMember("Comedy")

        repository.normalizeLabels()

        database.favouritesQueries.labels().awaitAsList()
            .map { it.name to it.group_id } shouldContainExactlyInAnyOrder
            listOf("drama" to "authors", "comedy" to "authors")
    }

    @Test
    fun `an included spelling wins over an excluded duplicate`() = runTest {
        db.create()
        addGroupMember("Drama")
        addGroupMember("drama", excluded = true)
        addGroupMember("Comedy")

        repository.normalizeLabels()

        database.favouritesQueries.labels().awaitAsList()
            .map { it.name to it.excluded } shouldContainExactlyInAnyOrder
            listOf("drama" to false, "comedy" to false)
    }

    @Test
    fun `a single group reference stays a group`() = runTest {
        db.create()
        addGroupMember("Drama aliases", referencedGroupId = "drama")

        repository.normalizeLabels()

        database.favouritesQueries.labels().awaitAsList().single().group_id shouldBe "authors"
    }

    @Test
    fun `a single member group referenced elsewhere stays a group`() = runTest {
        db.create()
        addGroupMember("Drama", groupId = "first")
        addGroupMember("Drama alias", referencedGroupId = "first", groupId = "second")
        addGroupMember("Comedy", groupId = "second")

        repository.normalizeLabels()

        database.favouritesQueries.labels().awaitAsList()
            .map { it.group_id } shouldContainExactlyInAnyOrder listOf("first", "second", "second")
    }

    @Test
    fun `normalizing twice keeps the folded labels`() = runTest {
        db.create()
        addGroupMember("Drama")
        addGroupMember("Comedy")
        repository.normalizeLabels()

        val first = labels()

        repository.normalizeLabels()

        labels() shouldBe first
    }

    @Test
    fun `merged labels stop being favourites of their own`() = runTest {
        db.create()
        repository.addLabels("tag", listOf("Drama", "Comedy"))

        repository.saveGroup("tag", null, "Merged", listOf(Member("Drama"), Member("Comedy")), emptyList(), false)

        val rows = labels()
        rows.filter { it.groupId == null }.shouldBeEmpty()
        rows.map { it.name } shouldContainExactlyInAnyOrder listOf("drama", "comedy")
    }

    @Test
    fun `merging groups removes the absorbed one`() = runTest {
        db.create()
        repository.saveGroup("tag", "first", "First", listOf(Member("Drama")), emptyList(), false)
        repository.saveGroup("tag", "second", "Second", listOf(Member("Comedy")), emptyList(), false)

        repository.saveGroup(
            kind = "tag",
            groupId = "first",
            name = "First",
            included = listOf(Member("Drama"), Member("Comedy")),
            excluded = emptyList(),
            requireAll = false,
            absorbedGroupIds = listOf("second"),
        )

        labels().map { it.name to it.groupId } shouldContainExactlyInAnyOrder
            listOf("drama" to "first", "comedy" to "first")
    }

    @Test
    fun `removing a member from a group keeps it as a favourite label`() = runTest {
        db.create()
        repository.saveGroup(
            "tag",
            "group",
            "Group",
            listOf(Member("Drama"), Member("Comedy")),
            emptyList(),
            false,
        )

        repository.saveGroup("tag", "group", "Group", listOf(Member("Drama")), emptyList(), false)

        labels().map { it.name to it.groupId } shouldContainExactlyInAnyOrder
            listOf("drama" to "group", "comedy" to null)
    }

    @Test
    fun `resetting visits clears every manga`() = runTest {
        db.create()
        database.favouritesQueries.restoreManga(1, "/a", true, 7)
        database.favouritesQueries.restoreManga(2, "/b", false, 3)

        repository.resetVisits()

        database.favouritesQueries.allManga().awaitAsList().all { it.visits == 0L } shouldBe true
    }

    @Test
    fun `adding labels case insensitive spellings stores one label`() = runTest {
        db.create()
        repository.addLabels("tag", listOf("Drama", " drama "))
        repository.addLabels("tag", listOf("DRAMA"))

        database.favouritesQueries.labels().awaitAsList().map { it.name } shouldContainExactlyInAnyOrder listOf("drama")
    }

    private suspend fun addGroupMember(
        name: String,
        excluded: Boolean = false,
        referencedGroupId: String = "",
        groupId: String = "authors",
    ) {
        database.favouritesQueries.addGroupMember(
            kind = "author",
            name = name,
            groupId = groupId,
            groupName = "Merged authors",
            requireAll = false,
            isExcluded = excluded,
            referencedGroupId = referencedGroupId,
        )
    }

    private suspend fun labels(): List<Label> = database.favouritesQueries.labels { kind, name, groupId, groupName, requireAll, excluded, referencedGroupId ->
        Label(kind, name, groupId.ifEmpty { null }, groupName, requireAll, excluded, referencedGroupId.ifEmpty { null })
    }.awaitAsList()
}
