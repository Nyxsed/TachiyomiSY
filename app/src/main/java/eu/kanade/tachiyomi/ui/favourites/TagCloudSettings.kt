package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import tachiyomi.presentation.core.util.collectAsState
import kotlin.random.Random

/**
 * SY-specific file
 */
internal const val defaultTagCloudBlocks = 8
internal const val maxTagCloudBlocks = 30
internal const val defaultTagCloudNameTags = 3
internal const val maxTagCloudNameTags = 5
internal const val defaultTagCloudTagLimit = 40
internal const val defaultTagCloudMinTitles = 2
internal const val defaultTagCloudMaxBlockTags = 8
internal const val defaultTagCloudFrequencyWeight = 1
internal const val defaultTagCloudFavouriteWeight = 1
internal const val defaultTagCloudReadingWeight = 1
internal const val defaultTagCloudRarityWeight = 0
internal const val maxTagCloudWeight = 3

enum class TagCloudStrictness(val minShared: Int, val minJaccard: Double) {
    LOOSE(minShared = 2, minJaccard = 0.2),
    NORMAL(minShared = 3, minJaccard = 0.3),
    STRICT(minShared = 4, minJaccard = 0.45),
}

enum class TagCloudBlockSize(val minShare: Double, val maxShare: Double) {
    SMALL(minShare = 0.01, maxShare = 0.08),
    MEDIUM(minShare = 0.02, maxShare = 0.15),
    LARGE(minShare = 0.04, maxShare = 0.30),
}

enum class TagCloudSort {
    SIZE,
    SPECIFICITY,
    INTERESTING,
    RANDOM,
}

/** The computation settings of the cloud; display-only settings stay in [TagCloudSettings]. */
data class TagCloudOptions(
    /** 0 shows every tag. */
    val tagLimit: Int = defaultTagCloudTagLimit,
    val minTagTitles: Int = defaultTagCloudMinTitles,
    val frequencyWeight: Int = defaultTagCloudFrequencyWeight,
    val favouriteWeight: Int = defaultTagCloudFavouriteWeight,
    val readingWeight: Int = defaultTagCloudReadingWeight,
    val rarityWeight: Int = defaultTagCloudRarityWeight,
    val strictness: TagCloudStrictness = TagCloudStrictness.NORMAL,
    val blockSize: TagCloudBlockSize = TagCloudBlockSize.MEDIUM,
    val maxBlockTags: Int = defaultTagCloudMaxBlockTags,
    val hideCommonTags: Boolean = false,
    val sort: TagCloudSort = TagCloudSort.SIZE,
    val randomSeed: Int = 0,
)

data class TagCloudSettings(
    val blockLimit: Int = defaultTagCloudBlocks,
    val nameTags: Int = defaultTagCloudNameTags,
    val options: TagCloudOptions = TagCloudOptions(),
    val preset: TagCloudPreset = TagCloudPreset.CUSTOM,
) {
    val locked: Boolean get() = preset != TagCloudPreset.CUSTOM
}

enum class TagCloudPreset(val nameTags: Int, val options: TagCloudOptions) {
    CUSTOM(defaultTagCloudNameTags, TagCloudOptions()),

    BALANCED(
        nameTags = defaultTagCloudNameTags,
        options = TagCloudOptions(),
    ),

    WIDE(
        nameTags = 3,
        options = TagCloudOptions(
            tagLimit = 40,
            minTagTitles = 3,
            frequencyWeight = 2,
            favouriteWeight = 0,
            readingWeight = 0,
            rarityWeight = 0,
            strictness = TagCloudStrictness.LOOSE,
            blockSize = TagCloudBlockSize.LARGE,
            maxBlockTags = 12,
            hideCommonTags = false,
            sort = TagCloudSort.SIZE,
        ),
    ),

    NICHE(
        nameTags = 4,
        options = TagCloudOptions(
            tagLimit = 80,
            minTagTitles = 2,
            frequencyWeight = 1,
            favouriteWeight = 1,
            readingWeight = 1,
            rarityWeight = 3,
            strictness = TagCloudStrictness.STRICT,
            blockSize = TagCloudBlockSize.SMALL,
            maxBlockTags = 6,
            hideCommonTags = true,
            sort = TagCloudSort.SPECIFICITY,
        ),
    ),

    READING(
        nameTags = 3,
        options = TagCloudOptions(
            tagLimit = 80,
            minTagTitles = 3,
            frequencyWeight = 1,
            favouriteWeight = 2,
            readingWeight = 3,
            rarityWeight = 0,
            strictness = TagCloudStrictness.NORMAL,
            blockSize = TagCloudBlockSize.MEDIUM,
            maxBlockTags = 8,
            hideCommonTags = false,
            sort = TagCloudSort.SIZE,
        ),
    ),

    SURPRISE(
        nameTags = 3,
        options = TagCloudOptions(
            tagLimit = 80,
            minTagTitles = 1,
            frequencyWeight = 1,
            favouriteWeight = 0,
            readingWeight = 0,
            rarityWeight = 2,
            strictness = TagCloudStrictness.LOOSE,
            blockSize = TagCloudBlockSize.MEDIUM,
            maxBlockTags = 8,
            hideCommonTags = false,
            sort = TagCloudSort.RANDOM,
        ),
    ),
}

internal val tagCloudPresets = listOf(
    TagCloudPreset.BALANCED,
    TagCloudPreset.WIDE,
    TagCloudPreset.NICHE,
    TagCloudPreset.READING,
    TagCloudPreset.SURPRISE,
)

@Composable
internal fun rememberTagCloudSettings(preferences: FavouritesPreferences): TagCloudSettings {
    val preset by remember(preferences) { preferences.tagCloudPreset() }.collectAsState()
    val blockLimit by remember(preferences) { preferences.tagCloudBlockLimit() }.collectAsState()
    val nameTags by remember(preferences) { preferences.tagCloudNameTags() }.collectAsState()
    val tagLimit by remember(preferences) { preferences.tagCloudTagLimit() }.collectAsState()
    val minTagTitles by remember(preferences) { preferences.tagCloudMinTitles() }.collectAsState()
    val frequencyWeight by remember(preferences) { preferences.tagCloudFrequencyWeight() }.collectAsState()
    val favouriteWeight by remember(preferences) { preferences.tagCloudFavouriteWeight() }.collectAsState()
    val readingWeight by remember(preferences) { preferences.tagCloudReadingWeight() }.collectAsState()
    val rarityWeight by remember(preferences) { preferences.tagCloudRarityWeight() }.collectAsState()
    val strictness by remember(preferences) { preferences.tagCloudStrictness() }.collectAsState()
    val blockSize by remember(preferences) { preferences.tagCloudBlockSize() }.collectAsState()
    val maxBlockTags by remember(preferences) { preferences.tagCloudMaxBlockTags() }.collectAsState()
    val hideCommonTags by remember(preferences) { preferences.tagCloudHideCommonTags() }.collectAsState()
    val sort by remember(preferences) { preferences.tagCloudSort() }.collectAsState()
    val randomSeed by remember(preferences) { preferences.tagCloudRandomSeed() }.collectAsState()
    return TagCloudSettings(
        blockLimit = blockLimit.coerceIn(1, maxTagCloudBlocks),
        nameTags = nameTags.coerceIn(1, maxTagCloudNameTags),
        options = TagCloudOptions(
            tagLimit = tagLimit,
            minTagTitles = minTagTitles,
            frequencyWeight = frequencyWeight.coerceIn(0, maxTagCloudWeight),
            favouriteWeight = favouriteWeight.coerceIn(0, maxTagCloudWeight),
            readingWeight = readingWeight.coerceIn(0, maxTagCloudWeight),
            rarityWeight = rarityWeight.coerceIn(0, maxTagCloudWeight),
            strictness = strictness,
            blockSize = blockSize,
            maxBlockTags = maxBlockTags,
            hideCommonTags = hideCommonTags,
            sort = sort,
            randomSeed = randomSeed,
        ),
        preset = preset,
    )
}

internal fun FavouritesPreferences.setTagCloudBlockLimit(limit: Int) {
    tagCloudBlockLimit().set(limit.coerceIn(1, maxTagCloudBlocks))
}

internal fun FavouritesPreferences.saveTagCloudControlled(settings: TagCloudSettings) {
    val options = settings.options
    tagCloudNameTags().set(settings.nameTags.coerceIn(1, maxTagCloudNameTags))
    tagCloudTagLimit().set(options.tagLimit)
    tagCloudMinTitles().set(options.minTagTitles)
    tagCloudFrequencyWeight().set(options.frequencyWeight.coerceIn(0, maxTagCloudWeight))
    tagCloudFavouriteWeight().set(options.favouriteWeight.coerceIn(0, maxTagCloudWeight))
    tagCloudReadingWeight().set(options.readingWeight.coerceIn(0, maxTagCloudWeight))
    tagCloudRarityWeight().set(options.rarityWeight.coerceIn(0, maxTagCloudWeight))
    tagCloudStrictness().set(options.strictness)
    tagCloudBlockSize().set(options.blockSize)
    tagCloudMaxBlockTags().set(options.maxBlockTags)
    tagCloudHideCommonTags().set(options.hideCommonTags)
    tagCloudSort().set(options.sort)
    tagCloudRandomSeed().set(options.randomSeed)
}

internal fun FavouritesPreferences.saveTagCloudChanges(current: TagCloudSettings, updated: TagCloudSettings) {
    if (updated.nameTags != current.nameTags) {
        tagCloudNameTags().set(updated.nameTags.coerceIn(1, maxTagCloudNameTags))
    }
    val old = current.options
    val new = updated.options
    if (new.tagLimit != old.tagLimit) tagCloudTagLimit().set(new.tagLimit)
    if (new.minTagTitles != old.minTagTitles) tagCloudMinTitles().set(new.minTagTitles)
    if (new.frequencyWeight != old.frequencyWeight) {
        tagCloudFrequencyWeight().set(new.frequencyWeight.coerceIn(0, maxTagCloudWeight))
    }
    if (new.favouriteWeight != old.favouriteWeight) {
        tagCloudFavouriteWeight().set(new.favouriteWeight.coerceIn(0, maxTagCloudWeight))
    }
    if (new.readingWeight != old.readingWeight) {
        tagCloudReadingWeight().set(new.readingWeight.coerceIn(0, maxTagCloudWeight))
    }
    if (new.rarityWeight != old.rarityWeight) {
        tagCloudRarityWeight().set(new.rarityWeight.coerceIn(0, maxTagCloudWeight))
    }
    if (new.strictness != old.strictness) tagCloudStrictness().set(new.strictness)
    if (new.blockSize != old.blockSize) tagCloudBlockSize().set(new.blockSize)
    if (new.maxBlockTags != old.maxBlockTags) tagCloudMaxBlockTags().set(new.maxBlockTags)
    if (new.hideCommonTags != old.hideCommonTags) tagCloudHideCommonTags().set(new.hideCommonTags)
    if (new.sort != old.sort) tagCloudSort().set(new.sort)
    if (new.randomSeed != old.randomSeed) tagCloudRandomSeed().set(new.randomSeed)
}

internal fun FavouritesPreferences.applyTagCloudPreset(preset: TagCloudPreset) {
    val options = if (preset.options.sort == TagCloudSort.RANDOM) {
        preset.options.copy(randomSeed = Random.nextInt())
    } else {
        preset.options.copy(randomSeed = 0)
    }
    saveTagCloudControlled(TagCloudSettings(nameTags = preset.nameTags, options = options))
    tagCloudPreset().set(preset)
}

internal fun FavouritesPreferences.resetTagCloudSettings() {
    setTagCloudBlockLimit(defaultTagCloudBlocks)
    saveTagCloudControlled(TagCloudSettings())
    tagCloudPreset().set(TagCloudPreset.CUSTOM)
}
