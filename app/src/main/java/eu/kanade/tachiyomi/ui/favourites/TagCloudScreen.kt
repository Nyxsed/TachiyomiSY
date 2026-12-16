package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * SY-specific file
 */
@Composable
fun TagCloudScreen() {
    val data = favouritesData()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val preferences = context.appGraph.favouritesPreferences
    val favouritesOnly by remember(preferences) { preferences.tagCloudFavouritesOnly() }.collectAsState()
    val settings = rememberTagCloudSettings(preferences)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val cloud by produceState(initialValue = null as TagCloud?, data, favouritesOnly, settings.options) {
        value = withContext(Dispatchers.Default) { data?.tagCloud(favouritesOnly, settings.options) }
    }
    fun openTags(name: String, tags: List<String>, starredOnly: Boolean) {
        navigator.push(
            FavouritesTitlesRoute(
                list = FavouritesListRoute(FavouritesKind.TAGS, frequent = false),
                name = name,
                anyTags = tags,
                starredOnly = starredOnly,
            ),
        )
    }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(SYMR.strings.favourites_tag_cloud),
                navigateUp = navigator::pop,
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            MaterialSymbols.Rounded.Settings,
                            contentDescription = stringResource(MR.strings.action_settings),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
            ) {
                SegmentedButton(
                    selected = favouritesOnly,
                    onClick = {
                        coroutineScope.launch { listState.scrollToItem(0) }
                        context.appGraph.appScope.launch(Dispatchers.IO) {
                            preferences.tagCloudFavouritesOnly().set(true)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text(stringResource(SYMR.strings.favourites_tag_cloud_favourites))
                }
                SegmentedButton(
                    selected = !favouritesOnly,
                    onClick = {
                        coroutineScope.launch { listState.scrollToItem(0) }
                        context.appGraph.appScope.launch(Dispatchers.IO) {
                            preferences.tagCloudFavouritesOnly().set(false)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text(stringResource(SYMR.strings.favourites_tag_cloud_library))
                }
            }
            val current = cloud
            when {
                data == null || current == null -> LoadingScreen(Modifier.weight(1f))
                current.tags.isEmpty() -> Text(
                    text = stringResource(SYMR.strings.favourites_tag_cloud_empty),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    val blocks = current.blocks.take(settings.blockLimit)
                    if (blocks.isNotEmpty()) {
                        item { SectionHeader(stringResource(SYMR.strings.favourites_tag_cloud_blocks)) }
                        items(blocks, key = { block -> block.tags.joinToString("\u0000") }) { block ->
                            TagCloudBlockItem(
                                block = block,
                                nameTags = settings.nameTags,
                                onClick = {
                                    openTags(
                                        name = block.topTags(settings.nameTags).joinToString(" · "),
                                        tags = block.tags,
                                        starredOnly = favouritesOnly,
                                    )
                                },
                            )
                        }
                    }
                    item { SectionHeader(stringResource(SYMR.strings.favourites_tag_cloud_tags)) }
                    item {
                        TagCloudTags(
                            tags = current.tags,
                            onOpen = { tag -> openTags(tag.name, listOf(tag.name), favouritesOnly) },
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        TagCloudSettingsDialog(
            settings = settings,
            onBlockLimitChange = { value ->
                context.appGraph.appScope.launch(Dispatchers.IO) { preferences.setTagCloudBlockLimit(value) }
            },
            onSettingsChange = { updated ->
                context.appGraph.appScope.launch(Dispatchers.IO) {
                    preferences.saveTagCloudChanges(settings, updated)
                }
            },
            onPresetSelected = { preset ->
                context.appGraph.appScope.launch(Dispatchers.IO) { preferences.applyTagCloudPreset(preset) }
            },
            onReset = {
                context.appGraph.appScope.launch(Dispatchers.IO) { preferences.resetTagCloudSettings() }
            },
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun TagCloudSettingsDialog(
    settings: TagCloudSettings,
    onBlockLimitChange: (Int) -> Unit,
    onSettingsChange: (TagCloudSettings) -> Unit,
    onPresetSelected: (TagCloudPreset) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    TabbedDialog(
        onDismissRequest = onDismiss,
        tabTitles = listOf(
            stringResource(SYMR.strings.favourites_tag_cloud_presets),
            stringResource(MR.strings.action_settings),
        ),
    ) { page ->
        if (page == 0) {
            TagCloudPresetsPage(settings, onPresetSelected, onReset)
        } else {
            TagCloudOptionsPage(settings, onBlockLimitChange, onSettingsChange, onReset)
        }
    }
}

@Composable
private fun TagCloudPresetsPage(
    settings: TagCloudSettings,
    onPresetSelected: (TagCloudPreset) -> Unit,
    onReset: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = TabbedDialogPaddings.Vertical),
    ) {
        if (settings.preset == TagCloudPreset.CUSTOM) {
            Text(
                text = stringResource(SYMR.strings.favourites_tag_cloud_manual),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        for (preset in tagCloudPresets) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.RadioButton) { onPresetSelected(preset) }
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = settings.preset == preset, onClick = null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(presetTitle(preset), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = presetDescription(preset),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        TextButton(
            onClick = onReset,
            modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp),
        ) {
            Text(stringResource(SYMR.strings.favourites_tag_cloud_reset))
        }
    }
}

@Composable
private fun TagCloudOptionsPage(
    settings: TagCloudSettings,
    onBlockLimitChange: (Int) -> Unit,
    onSettingsChange: (TagCloudSettings) -> Unit,
    onReset: () -> Unit,
) {
    val enabled = !settings.locked
    val options = settings.options
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(vertical = TabbedDialogPaddings.Vertical),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (settings.locked) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(SYMR.strings.favourites_tag_cloud_locked, presetTitle(settings.preset)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onReset) {
                    Text(stringResource(SYMR.strings.favourites_tag_cloud_reset))
                }
            }
        }
        SettingsSectionTitle(stringResource(SYMR.strings.favourites_tag_cloud_display))
        SliderSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_limit, settings.blockLimit),
            value = settings.blockLimit,
            range = 1..maxTagCloudBlocks,
            enabled = true,
            onChange = onBlockLimitChange,
        )
        SliderSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_name_tags, settings.nameTags),
            value = settings.nameTags,
            range = 1..maxTagCloudNameTags,
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(nameTags = it)) },
        )
        val allTagsLabel = stringResource(SYMR.strings.favourites_tag_cloud_all)
        ChoiceSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_tag_limit),
            options = listOf(20 to "20", 40 to "40", 80 to "80", 0 to allTagsLabel),
            selected = options.tagLimit,
            enabled = enabled,
            onSelect = { onSettingsChange(settings.copy(options = options.copy(tagLimit = it))) },
        )
        ChoiceSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_min_titles),
            options = listOf(1, 2, 3, 5).map { it to it.toString() },
            selected = options.minTagTitles,
            enabled = enabled,
            onSelect = { onSettingsChange(settings.copy(options = options.copy(minTagTitles = it))) },
        )

        SettingsSectionTitle(stringResource(SYMR.strings.favourites_tag_cloud_weights))
        SliderSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_frequency_weight, options.frequencyWeight),
            value = options.frequencyWeight,
            range = 0..maxTagCloudWeight,
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(options = options.copy(frequencyWeight = it))) },
        )
        SliderSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_favourite_weight, options.favouriteWeight),
            value = options.favouriteWeight,
            range = 0..maxTagCloudWeight,
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(options = options.copy(favouriteWeight = it))) },
        )
        SliderSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_reading_weight, options.readingWeight),
            value = options.readingWeight,
            range = 0..maxTagCloudWeight,
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(options = options.copy(readingWeight = it))) },
        )
        SliderSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_rarity_weight, options.rarityWeight),
            value = options.rarityWeight,
            range = 0..maxTagCloudWeight,
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(options = options.copy(rarityWeight = it))) },
        )

        SettingsSectionTitle(stringResource(SYMR.strings.favourites_tag_cloud_blocks_section))
        ChoiceSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_strictness),
            options = listOf(
                TagCloudStrictness.LOOSE to stringResource(SYMR.strings.favourites_tag_cloud_strictness_loose),
                TagCloudStrictness.NORMAL to stringResource(SYMR.strings.favourites_tag_cloud_strictness_normal),
                TagCloudStrictness.STRICT to stringResource(SYMR.strings.favourites_tag_cloud_strictness_strict),
            ),
            selected = options.strictness,
            enabled = enabled,
            onSelect = { onSettingsChange(settings.copy(options = options.copy(strictness = it))) },
        )
        ChoiceSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_block_size),
            options = listOf(
                TagCloudBlockSize.SMALL to stringResource(SYMR.strings.favourites_tag_cloud_block_size_small),
                TagCloudBlockSize.MEDIUM to stringResource(SYMR.strings.favourites_tag_cloud_block_size_medium),
                TagCloudBlockSize.LARGE to stringResource(SYMR.strings.favourites_tag_cloud_block_size_large),
            ),
            selected = options.blockSize,
            enabled = enabled,
            onSelect = { onSettingsChange(settings.copy(options = options.copy(blockSize = it))) },
        )
        ChoiceSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_max_block_tags),
            options = listOf(4, 6, 8, 12).map { it to it.toString() },
            selected = options.maxBlockTags,
            enabled = enabled,
            onSelect = { onSettingsChange(settings.copy(options = options.copy(maxBlockTags = it))) },
        )
        SwitchSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_hide_common),
            checked = options.hideCommonTags,
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(options = options.copy(hideCommonTags = it))) },
        )
        ChoiceSetting(
            label = stringResource(SYMR.strings.favourites_tag_cloud_sort),
            options = listOf(
                TagCloudSort.SIZE to stringResource(SYMR.strings.favourites_tag_cloud_sort_size),
                TagCloudSort.SPECIFICITY to stringResource(SYMR.strings.favourites_tag_cloud_sort_specificity),
                TagCloudSort.INTERESTING to stringResource(SYMR.strings.favourites_tag_cloud_sort_interesting),
                TagCloudSort.RANDOM to stringResource(SYMR.strings.favourites_tag_cloud_sort_random),
            ),
            selected = options.sort,
            enabled = enabled,
            onSelect = { sort ->
                onSettingsChange(
                    settings.copy(
                        options = options.copy(
                            sort = sort,
                            randomSeed = if (sort == TagCloudSort.RANDOM) Random.nextInt() else options.randomSeed,
                        ),
                    ),
                )
            },
        )
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SliderSetting(
    label: String,
    value: Int,
    range: IntRange,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    var pending by remember(value) { mutableStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = settingLabelColor(enabled),
        )
        Slider(
            value = pending.coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { if (enabled) pending = it },
            onValueChangeFinished = {
                if (enabled) onChange(pending.roundToInt().coerceIn(range.first, range.last))
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            enabled = enabled,
        )
    }
}

@Composable
private fun <T> ChoiceSetting(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = settingLabelColor(enabled),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, text) ->
                SegmentedButton(
                    selected = value == selected,
                    enabled = enabled,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) {
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SwitchSetting(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = settingLabelColor(enabled),
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun settingLabelColor(enabled: Boolean): Color =
    if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)

@Composable
private fun presetTitle(preset: TagCloudPreset): String = stringResource(
    when (preset) {
        TagCloudPreset.CUSTOM -> SYMR.strings.favourites_tag_cloud_manual
        TagCloudPreset.BALANCED -> SYMR.strings.favourites_tag_cloud_preset_balanced
        TagCloudPreset.WIDE -> SYMR.strings.favourites_tag_cloud_preset_wide
        TagCloudPreset.NICHE -> SYMR.strings.favourites_tag_cloud_preset_niche
        TagCloudPreset.READING -> SYMR.strings.favourites_tag_cloud_preset_reading
        TagCloudPreset.SURPRISE -> SYMR.strings.favourites_tag_cloud_preset_surprise
    },
)

@Composable
private fun presetDescription(preset: TagCloudPreset): String = stringResource(
    when (preset) {
        TagCloudPreset.CUSTOM -> SYMR.strings.favourites_tag_cloud_manual
        TagCloudPreset.BALANCED -> SYMR.strings.favourites_tag_cloud_preset_balanced_desc
        TagCloudPreset.WIDE -> SYMR.strings.favourites_tag_cloud_preset_wide_desc
        TagCloudPreset.NICHE -> SYMR.strings.favourites_tag_cloud_preset_niche_desc
        TagCloudPreset.READING -> SYMR.strings.favourites_tag_cloud_preset_reading_desc
        TagCloudPreset.SURPRISE -> SYMR.strings.favourites_tag_cloud_preset_surprise_desc
    },
)

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
internal fun TagCloudBlockItem(
    block: TagCloudBlock,
    nameTags: Int = defaultTagCloudNameTags,
    onClick: () -> Unit,
    containerColor: Color? = null,
) {
    val shownTags = block.topTags(nameTags)
    val extra = block.tags.size - shownTags.size
    val name = shownTags.joinToString(" · ") +
        if (extra > 0) " " + stringResource(SYMR.strings.favourites_tag_cloud_more, extra) else ""
    ListItem(
        headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(pluralStringResource(SYMR.plurals.favourites_tag_graph_manga, block.count, block.count))
        },
        trailingContent = { Icon(MaterialSymbols.AutoMirroredRounded.ArrowForward, contentDescription = null) },
        colors = if (containerColor == null) {
            ListItemDefaults.colors()
        } else {
            ListItemDefaults.colors(containerColor = containerColor)
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun TagCloudTags(tags: List<TagCloudTag>, onOpen: (TagCloudTag) -> Unit) {
    val maxWeight = tags.maxOf { it.weight }
    val minWeight = tags.minOf { it.weight }
    val weightSpan = (maxWeight - minWeight).takeIf { it > 0.0 } ?: 1.0
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (tag in tags) {
            val weightShare = ((tag.weight - minWeight) / weightSpan).toFloat()
            val fontSize = (12f + 8f * weightShare).sp
            FilterChip(
                selected = false,
                onClick = { onOpen(tag) },
                label = { Text(text = "${tag.name} · ${tag.count}", fontSize = fontSize) },
            )
        }
    }
}
