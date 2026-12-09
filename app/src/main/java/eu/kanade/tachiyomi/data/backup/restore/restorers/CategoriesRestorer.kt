package eu.kanade.tachiyomi.data.backup.restore.restorers

import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupTagCategoryRule
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.NewCategory
import tachiyomi.domain.category.model.SyncedCategory
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.model.TagCategoryRule
import tachiyomi.domain.library.service.LibraryPreferences

@AssistedInject
class CategoriesRestorer(
// SY -->
    @Assisted private val isSync: Boolean,
    private val categoryRepository: CategoryRepository,
    // SY <--
    private val getCategories: GetCategories,
    private val libraryPreferences: LibraryPreferences,
) {
    // SY -->
    @AssistedFactory
    fun interface Factory {
        fun create(isSync: Boolean): CategoriesRestorer
    }
    // SY <--

    suspend operator fun invoke(
        backupCategories: List<BackupCategory>,
        // SY -->
        tagCategoryRules: List<BackupTagCategoryRule>,
        // SY <--
    ) {
        if (backupCategories.isEmpty()) return

        val dbCategories = getCategories.await()

        // SY -->
        if (isSync) {
            categoryRepository.applySynced(
                backupCategories.map {
                    SyncedCategory(
                        name = it.name,
                        order = it.order,
                        flags = it.flags,
                        version = it.version,
                        uid = it.uid,
                        lastModifiedAt = it.lastModifiedAt,
                    )
                },
            )
            categoryRepository.resetIsSyncing()
            return
        }
        // SY <--

        val dbCategoryNames = dbCategories.mapTo(HashSet()) { it.name }

        val newCategories = backupCategories
            .filter { it.name !in dbCategoryNames }
            .sortedBy { it.order }
        categoryRepository.insertAll(newCategories.map { NewCategory(name = it.name, flags = it.flags) })

        val flags = buildSet {
            dbCategories.mapTo(this) { it.flags }
            newCategories.mapTo(this) { it.flags }
        }
        libraryPreferences.categorizedDisplaySettings.set(flags.size > 1)
        // SY -->
        if (tagCategoryRules.isNotEmpty()) restoreTagCategoryRules(tagCategoryRules)
        // SY <--
    }

    // SY -->
    private suspend fun restoreTagCategoryRules(backupRules: List<BackupTagCategoryRule>) {
        val categories = getCategories.await().associateBy { if (it.isSystemCategory) null else it.name }
        backupRules.groupBy { it.sourceCategoryName }.forEach { (sourceName, rules) ->
            val source = categories[sourceName] ?: return@forEach
            val restoredRules = buildMap {
                rules.forEach { rule ->
                    val destination = categories[rule.destinationCategoryName]
                    val tag = rule.tag.trim().lowercase()
                    if (destination != null && destination.id != source.id && tag.isNotEmpty()) {
                        put(tag, TagCategoryRule(destination.id, destination.uid, rule.isPriority))
                    }
                }
            }
            if (restoredRules.isNotEmpty()) {
                val preference = libraryPreferences.tagCategoryRules(source)
                preference.set(preference.get() + restoredRules)
            }
        }
    }
    // SY <--
}
