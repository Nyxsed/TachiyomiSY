package eu.kanade.presentation.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TagActionsMenu
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.ArrowUpward
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.model.TagCategoryRule
import tachiyomi.domain.library.model.TagNames
import tachiyomi.domain.library.model.TagOrganizerViewState
import tachiyomi.domain.library.model.organizerTags
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.i18n.stringResource

/**
 * SY-specific file
 */
@Composable
fun OrganizeByTagDialog(
    source: Category,
    categories: List<Category>,
    libraryEntries: List<LibraryManga>,
    savedRules: Map<String, TagCategoryRule>,
    savedViewState: TagOrganizerViewState,
    tagAliases: Map<String, String>,
    onDismissRequest: () -> Unit,
    onSaveRules: (Map<String, TagCategoryRule>) -> Unit,
    onSaveViewState: (TagOrganizerViewState) -> Unit,
    onSearch: (String) -> Unit,
    onGlobalSearch: (String) -> Unit,
    onCopyTag: (String) -> Unit,
    onApply: suspend (Map<Long, Set<Long>>) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var rules by rememberSaveable(
        source.id,
        stateSaver = Saver(
            save = { Json.encodeToString(it) },
            restore = { Json.decodeFromString<Map<String, TagCategoryRule>>(it) },
        ),
    ) { mutableStateOf(savedRules) }
    var query by rememberSaveable(source.id) { mutableStateOf("") }
    var applying by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val targets = remember(categories, source.id) {
        categories.filter { !it.isSystemCategory && it.id != source.id }
    }
    val sourceEntries = remember(libraryEntries, source.id) {
        libraryEntries.filter { source.id in it.categories }
    }
    val categoryTags = remember(sourceEntries, tagAliases) { sourceEntries.organizerTags(tagAliases) }
    val libraryTags = remember(libraryEntries, tagAliases) { libraryEntries.organizerTags(tagAliases) }
    var viewState by remember { mutableStateOf(savedViewState) }
    // Rules saved before tags were folded to one spelling still name the tags they were made for.
    val resolvedRules = remember(rules, tagAliases) {
        rules.mapKeys { (tag, _) -> TagNames.resolve(tag, tagAliases) }
    }
    fun setRule(key: String, rule: TagCategoryRule?) {
        val withoutStale = rules.filterKeys { TagNames.resolve(it, tagAliases) != key }
        rules = if (rule == null) withoutStale else withoutStale + (key to rule)
    }
    val showAllTags = viewState.showAllTags
    val categoryListTags = remember(categoryTags, resolvedRules) { categoryTags.sortedTags(resolvedRules.keys) }
    val libraryListTags = remember(libraryTags, resolvedRules) { libraryTags.sortedTags(resolvedRules.keys) }
    val tags = if (showAllTags) libraryListTags else categoryListTags
    val search = query.trim()
    val visibleTags = remember(tags, search) { tags.filter { it.contains(search, ignoreCase = true) } }
    val categoryListState = rememberTagListState(categoryListTags, viewState.category, targets.isEmpty())
    val libraryListState = rememberTagListState(libraryListTags, viewState.library, targets.isEmpty())
    val listState = when {
        search.isNotEmpty() -> remember(showAllTags, search) { LazyListState() }
        showAllTags -> libraryListState
        else -> categoryListState
    }

    fun saveViewState(updated: TagOrganizerViewState) {
        if (viewState == updated) return
        viewState = updated
        onSaveViewState(updated)
    }

    if (search.isEmpty()) {
        fun savePosition(position: TagOrganizerViewState.ListPosition) {
            val updated = if (showAllTags) {
                viewState.copy(library = position.copy(knownTags = viewState.library.knownTags))
            } else {
                viewState.copy(category = position.copy(knownTags = viewState.category.knownTags))
            }
            saveViewState(updated)
        }

        LaunchedEffect(listState) {
            snapshotFlow { if (listState.isScrollInProgress) null else listState.currentTagPosition() }
                .filterNotNull()
                .collect(::savePosition)
        }
        DisposableEffect(listState) {
            onDispose { listState.currentTagPosition()?.let(::savePosition) }
        }
    }
    val moves = remember(sourceEntries, targets, rules, tagAliases) {
        val targetUids = targets.associate { it.id to it.uid }
        sourceEntries.mapNotNull { entry ->
            val matches = entry.manga.genre.orEmpty().mapNotNull { genre ->
                rules[TagNames.resolve(genre, tagAliases)]?.takeIf { targetUids[it.categoryId] == it.categoryUid }
            }
            val priorityMatches = matches.filter { it.isPriority }
            val destinations = priorityMatches.ifEmpty { matches }.mapTo(mutableSetOf()) { it.categoryId }
            if (destinations.isEmpty()) null else entry.manga.id to destinations.toSet()
        }.toMap()
    }
    val hasUnsavedRules = rules != savedRules

    Dialog(
        onDismissRequest = { if (!applying) onDismissRequest() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                AppBar(
                    title = stringResource(SYMR.strings.library_organize_by_tag),
                    subtitle = if (source.isSystemCategory) stringResource(MR.strings.label_default) else source.name,
                    navigateUp = onDismissRequest.takeUnless { applying },
                    actions = {
                        IconButton(
                            onClick = { scope.launch { listState.scrollToItem(0) } },
                            enabled = !applying && listState.canScrollBackward,
                        ) {
                            Icon(
                                imageVector = MaterialSymbols.Rounded.ArrowUpward,
                                contentDescription = stringResource(SYMR.strings.library_organize_by_tag_scroll_to_top),
                            )
                        }
                    },
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    SegmentedButton(
                        selected = !showAllTags,
                        onClick = { saveViewState(viewState.copy(showAllTags = false)) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        enabled = !applying,
                    ) {
                        Text(stringResource(SYMR.strings.library_organize_by_tag_current_tab))
                    }
                    SegmentedButton(
                        selected = showAllTags,
                        onClick = { saveViewState(viewState.copy(showAllTags = true)) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        enabled = !applying,
                    ) {
                        Text(stringResource(SYMR.strings.library_organize_by_tag_entire_library))
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    enabled = !applying && tags.isNotEmpty(),
                    label = { Text(stringResource(SYMR.strings.library_organize_by_tag_search)) },
                    singleLine = true,
                )
                FastScrollLazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                    state = listState,
                ) {
                    if (targets.isEmpty()) {
                        item { Text(stringResource(SYMR.strings.library_organize_by_tag_no_categories)) }
                    } else if (tags.isEmpty()) {
                        val message = if (showAllTags) {
                            SYMR.strings.library_organize_by_tag_no_library_tags
                        } else {
                            SYMR.strings.library_organize_by_tag_no_tags
                        }
                        item { Text(stringResource(message)) }
                    } else if (visibleTags.isEmpty()) {
                        item { Text(stringResource(SYMR.strings.library_organize_by_tag_no_matches)) }
                    }
                    items(visibleTags, key = { it }) { key ->
                        val rule = resolvedRules[key]
                        val destination = rule?.let {
                            targets.firstOrNull { category -> category.id == it.categoryId && category.uid == it.categoryUid }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            var showTagMenu by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier.weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable(enabled = !applying, role = Role.Button) { showTagMenu = true },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(key, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TagActionsMenu(
                                    expanded = showTagMenu,
                                    title = key,
                                    onDismissRequest = { showTagMenu = false },
                                    onSearch = { onSearch(key) },
                                    onGlobalSearch = { onGlobalSearch(key) },
                                    onCopy = { onCopyTag(key) },
                                )
                            }
                            CategoryMenu(
                                selected = destination,
                                options = targets,
                                placeholder = stringResource(SYMR.strings.library_organize_by_tag_destination),
                                enabled = !applying,
                                modifier = Modifier.weight(1f),
                                canClear = rule != null,
                                onSelect = { category ->
                                    setRule(
                                        key,
                                        category?.let { TagCategoryRule(it.id, it.uid, rule?.isPriority == true) },
                                    )
                                    failed = false
                                },
                            )
                            if (rule != null && destination != null) {
                                FilledTonalIconToggleButton(
                                    checked = rule.isPriority,
                                    onCheckedChange = { priority ->
                                        setRule(key, rule.copy(isPriority = priority))
                                        failed = false
                                    },
                                    enabled = !applying,
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbols.Rounded.ArrowUpward,
                                        contentDescription = stringResource(SYMR.strings.library_organize_by_tag_priority),
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(48.dp))
                            }
                        }
                        HorizontalDivider()
                    }
                }
                HorizontalDivider()
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (failed) {
                        Text(
                            text = stringResource(SYMR.strings.library_organize_by_tag_failed),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(SYMR.strings.library_organize_by_tag_count, moves.size),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(enabled = !applying && hasUnsavedRules, onClick = { onSaveRules(rules) }) {
                            Text(stringResource(SYMR.strings.library_organize_by_tag_save_rules), maxLines = 1)
                        }
                        Button(
                            enabled = !applying && !hasUnsavedRules && moves.isNotEmpty(),
                            onClick = {
                                applying = true
                                scope.launch {
                                    failed = !onApply(moves)
                                    applying = false
                                }
                            },
                        ) {
                            Text(stringResource(SYMR.strings.library_organize_by_tag_move), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun Set<String>.sortedTags(ruleTags: Set<String>): List<String> {
    return (this + ruleTags)
        .sortedWith(compareBy<String> { it.lowercase() !in ruleTags }.then(String.CASE_INSENSITIVE_ORDER))
}

@Composable
private fun rememberTagListState(
    tags: List<String>,
    position: TagOrganizerViewState.ListPosition,
    hasLeadingMessage: Boolean,
): LazyListState {
    val index = remember { tags.indexOfFirst { it.lowercase() == position.tag } }
    val firstTagIndex = if (hasLeadingMessage) 1 else 0
    return rememberLazyListState(
        initialFirstVisibleItemIndex = if (index >= 0) firstTagIndex + index else position.index,
        initialFirstVisibleItemScrollOffset = position.offset,
    )
}

private fun LazyListState.currentTagPosition(): TagOrganizerViewState.ListPosition? {
    val index = firstVisibleItemIndex
    val offset = firstVisibleItemScrollOffset
    val firstItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    if (index == 0 && offset == 0) return TagOrganizerViewState.ListPosition()
    val tag = firstItem.key as? String ?: return null
    return TagOrganizerViewState.ListPosition(tag, index, offset)
}

@Composable
private fun CategoryMenu(
    selected: Category?,
    options: List<Category>,
    placeholder: String,
    enabled: Boolean,
    onSelect: (Category?) -> Unit,
    modifier: Modifier = Modifier,
    canClear: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    val defaultCategory = stringResource(MR.strings.label_default)
    Box(modifier) {
        TextButton(onClick = { expanded = true }, enabled = enabled && (options.isNotEmpty() || canClear)) {
            Text(
                text = when {
                    selected == null -> placeholder
                    selected.isSystemCategory -> defaultCategory
                    else -> selected.name
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (canClear) {
                DropdownMenuItem(
                    text = { Text(stringResource(SYMR.strings.library_organize_by_tag_keep)) },
                    onClick = {
                        expanded = false
                        onSelect(null)
                    },
                )
            }
            options.forEach { category ->
                DropdownMenuItem(
                    text = { Text(if (category.isSystemCategory) defaultCategory else category.name) },
                    onClick = {
                        expanded = false
                        onSelect(category)
                    },
                )
            }
        }
    }
}
