package eu.kanade.tachiyomi.data.backup.create.creators

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupTagCategoryRule
import eu.kanade.tachiyomi.data.backup.models.backupCategoryMapper
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.service.LibraryPreferences

@Inject
class CategoriesBackupCreator(
    private val getCategories: GetCategories,
    // SY -->
    private val libraryPreferences: LibraryPreferences,
    // SY <--
) {

    suspend operator fun invoke(): List<BackupCategory> {
        return getCategories.await()
            .filterNot(Category::isSystemCategory)
            .map(backupCategoryMapper)
    }

    // SY -->
    suspend fun createWithTagCategoryRules(): Pair<List<BackupCategory>, List<BackupTagCategoryRule>> {
        val categories = getCategories.await()
        val userCategories = categories.filterNot(Category::isSystemCategory)
        val destinations = userCategories.associateBy { it.id }
        val rules = categories.flatMap { source ->
            libraryPreferences.tagCategoryRules(source).get().mapNotNull { (tag, rule) ->
                val destination = destinations[rule.categoryId]
                if (destination == null || destination.uid != rule.categoryUid || destination.id == source.id) {
                    return@mapNotNull null
                }
                BackupTagCategoryRule(
                    sourceCategoryName = if (source.isSystemCategory) null else source.name,
                    tag = tag,
                    destinationCategoryName = destination.name,
                    isPriority = rule.isPriority,
                )
            }
        }
        return userCategories.map(backupCategoryMapper) to rules
    }
    // SY <--
}
