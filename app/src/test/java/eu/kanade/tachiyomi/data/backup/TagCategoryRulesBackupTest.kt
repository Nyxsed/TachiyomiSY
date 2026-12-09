package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.create.creators.CategoriesBackupCreator
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.restore.restorers.CategoriesRestorer
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.protobuf.ProtoBuf
import okio.Buffer
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.NewCategory
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.model.TagCategoryRule
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * SY-specific file
 */
class TagCategoryRulesBackupTest {

    @Test
    fun `backup remaps the default and custom source rules to restored categories`() = runTest {
        val default = Category(0, "", -1, 0)
        val inbox = Category(1, "Inbox", 0, 0, uid = 10)
        val reading = Category(2, "Reading", 1, 0, uid = 20)
        val exportRepository = mockk<CategoryRepository> {
            coEvery { getAll() } returns listOf(default, inbox, reading)
        }
        val exportPreferences = preferences(
            default to mapOf("action" to TagCategoryRule(inbox.id, inbox.uid)),
            inbox to mapOf(
                "drama" to TagCategoryRule(reading.id, reading.uid, isPriority = true),
                "deleted target" to TagCategoryRule(reading.id, categoryUid = 999),
            ),
            reading to emptyMap(),
        )

        val (categories, rules) = CategoriesBackupCreator(GetCategories(exportRepository), exportPreferences)
            .createWithTagCategoryRules()
        val buffer = Buffer()
        BackupWriter(buffer, ProtoBuf).writeMetadata(Backup(backupCategories = categories, backupTagCategoryRules = rules))
        val backup = BackupReader(buffer, ProtoBuf).readMetadata()
        backup.backupTagCategoryRules.map { it.tag } shouldBe listOf("action", "drama")

        val restoredInbox = inbox.copy(id = 3, uid = 30)
        val restoredReading = reading.copy(id = 4, uid = 40)
        val restoreRepository = mockk<CategoryRepository> {
            coEvery { getAll() } returnsMany listOf(listOf(default, restoredInbox), listOf(default, restoredInbox, restoredReading))
            coEvery { insertAll(listOf(NewCategory(name = "Reading", flags = 0))) } returns Unit
        }
        val restorePreferences = preferences(
            default to emptyMap(),
            restoredInbox to mapOf("comedy" to TagCategoryRule(restoredReading.id, restoredReading.uid)),
        )
        CategoriesRestorer(false, restoreRepository, GetCategories(restoreRepository), restorePreferences)(
            backup.backupCategories,
            backup.backupTagCategoryRules,
        )

        restorePreferences.tagCategoryRules(default).get() shouldBe
            mapOf("action" to TagCategoryRule(restoredInbox.id, restoredInbox.uid))
        restorePreferences.tagCategoryRules(restoredInbox).get() shouldBe mapOf(
            "comedy" to TagCategoryRule(restoredReading.id, restoredReading.uid),
            "drama" to TagCategoryRule(restoredReading.id, restoredReading.uid, isPriority = true),
        )
    }

    private fun preferences(vararg rules: Pair<Category, Map<String, TagCategoryRule>>): LibraryPreferences {
        return mockk(relaxed = true) {
            rules.forEach { (category, entries) ->
                val preference = InMemoryPreference("rules", entries, emptyMap())
                every { tagCategoryRules(category) } returns preference
            }
        }
    }
}
