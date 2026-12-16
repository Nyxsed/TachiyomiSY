package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.SearchToolbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Sort
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.DeleteSweep
import tachiyomi.core.common.preference.minusAssign
import tachiyomi.core.common.preference.plusAssign
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.BaseSortItem
import tachiyomi.presentation.core.components.SortItem
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/**
 * SY-specific file
 */
@Composable
fun TagMergesScreen() {
    val data = favouritesData()
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val graph = context.appGraph
    val libraryPreferences = graph.libraryPreferences
    val preferences = graph.favouritesPreferences
    val dismissedPreference = remember(libraryPreferences) { libraryPreferences.dismissedTagMerges() }
    val dismissed by dismissedPreference.collectAsState()
    val sort by remember(preferences) { preferences.tagMergeSort() }.collectAsState()
    val descending by remember(preferences, sort) { preferences.tagMergeSortDescending(sort) }.collectAsState()
    val favouritesOnly by remember(preferences) { preferences.tagMergeFavouritesOnly() }.collectAsState()
    val suggestions by produceState(
        initialValue = null as List<TagMergeSuggestion>?,
        data,
        dismissed,
        favouritesOnly,
    ) {
        value = withContext(Dispatchers.Default) { data?.tagMergeSuggestions(dismissed, favouritesOnly) }
    }
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showDismissedDialog by rememberSaveable { mutableStateOf(false) }
    val query = searchQuery.orEmpty().trim()
    val visible = remember(suggestions, sort, descending, query) {
        val ordered = suggestions.orEmpty().let { list ->
            when (sort) {
                TagMergeSort.RELEVANCE -> list
                TagMergeSort.NAME ->
                    list
                        .sortedWith(
                            compareBy<TagMergeSuggestion> {
                                when (it) {
                                    is TagGroupSuggestion -> it.tag
                                }
                            }.thenBy {
                                when (it) {
                                    is TagGroupSuggestion -> it.groupName
                                }
                            },
                        )
                        .let { if (descending) it.reversed() else it }
                TagMergeSort.SHARED ->
                    list
                        .sortedBy { it.shared }
                        .let { if (descending) it.reversed() else it }
            }
        }
        if (query.isEmpty()) {
            ordered
        } else {
            ordered.filter { suggestion ->
                when (suggestion) {
                    is TagGroupSuggestion ->
                        suggestion.tag.contains(query, ignoreCase = true) ||
                            suggestion.groupName.contains(query, ignoreCase = true)
                }
            }
        }
    }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            Column {
                SearchToolbar(
                    searchQuery = searchQuery,
                    onChangeSearchQuery = { searchQuery = it },
                    titleContent = { Text(stringResource(SYMR.strings.favourites_merges)) },
                    navigateUp = navigator::pop,
                    searchEnabled = true,
                    actions = {
                        if (dismissed.isNotEmpty()) {
                            IconButton(onClick = { showDismissedDialog = true }) {
                                Icon(
                                    MaterialSymbols.Rounded.DeleteSweep,
                                    contentDescription = stringResource(SYMR.strings.favourites_merges_dismissed),
                                )
                            }
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                MaterialSymbols.AutoMirroredRounded.Sort,
                                contentDescription = stringResource(MR.strings.action_sort),
                            )
                        }
                    },
                )
                SingleChoiceSegmentedButtonRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    SegmentedButton(
                        selected = favouritesOnly,
                        onClick = {
                            coroutineScope.launch { listState.scrollToItem(0) }
                            graph.appScope.launch(Dispatchers.IO) { preferences.tagMergeFavouritesOnly().set(true) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text(stringResource(SYMR.strings.favourites_tag_graph_favourites))
                    }
                    SegmentedButton(
                        selected = !favouritesOnly,
                        onClick = {
                            coroutineScope.launch { listState.scrollToItem(0) }
                            graph.appScope.launch(Dispatchers.IO) { preferences.tagMergeFavouritesOnly().set(false) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text(stringResource(SYMR.strings.favourites_tag_graph_all_tags))
                    }
                }
            }
        },
    ) { padding ->
        when {
            data == null || suggestions == null -> LoadingScreen(Modifier.padding(padding))
            visible.isEmpty() -> Text(
                stringResource(
                    if (suggestions.isNullOrEmpty()) {
                        SYMR.strings.favourites_merges_empty
                    } else {
                        SYMR.strings.favourites_no_matches
                    },
                ),
                modifier = Modifier.padding(padding).padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                state = listState,
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visible, key = { it.key }) { suggestion ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            when (suggestion) {
                                is TagGroupSuggestion -> TagGroupSuggestionItem(
                                    suggestion = suggestion,
                                    onAdd = {
                                        val group = data.tagGroup(suggestion.groupId)
                                        if (group != null) {
                                            graph.appScope.launch(Dispatchers.IO) {
                                                val included = (group.members + Member(suggestion.tag))
                                                    .distinctBy { it.key }
                                                graph.favouritesRepository.saveGroup(
                                                    kind = FavouritesKind.TAGS.key,
                                                    groupId = group.groupId,
                                                    name = group.name,
                                                    included = included,
                                                    excluded = group.excluded,
                                                    requireAll = group.requireAll,
                                                )
                                            }
                                        }
                                    },
                                    onDifferent = { dismissedPreference += suggestion.key },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        TagMergeSortDialog(
            sort = sort,
            descending = descending,
            onSortSelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) { preferences.tagMergeSort().set(mode) }
            },
            onDirectionToggled = {
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.tagMergeSortDescending(sort).set(!descending)
                }
            },
            onDismissRequest = { showSettings = false },
        )
    }

    if (showDismissedDialog && data != null && dismissed.isNotEmpty()) {
        DismissedTagMergesDialog(
            suggestions = remember(data, dismissed) { data.dismissedTagMerges(dismissed) },
            onRestore = { key ->
                dismissedPreference -= key
                if (dismissedPreference.get().isEmpty()) showDismissedDialog = false
            },
            onDismissRequest = { showDismissedDialog = false },
        )
    }
}

@Composable
private fun DismissedTagMergesDialog(
    suggestions: List<DismissedTagMerge>,
    onRestore: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(SYMR.strings.favourites_merges_dismissed)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(suggestions, key = { it.key }) { suggestion ->
                    ListItem(
                        headlineContent = { Text(suggestion.tag) },
                        supportingContent = {
                            Text(suggestion.target ?: stringResource(SYMR.strings.favourites_merges_deleted_group))
                        },
                        trailingContent = {
                            IconButton(onClick = { onRestore(suggestion.key) }) {
                                Icon(
                                    MaterialSymbols.Rounded.Close,
                                    contentDescription = stringResource(MR.strings.action_remove),
                                )
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}

@Composable
private fun TagGroupSuggestionItem(
    suggestion: TagGroupSuggestion,
    onAdd: () -> Unit,
    onDifferent: () -> Unit,
) {
    Text(
        text = suggestion.tag,
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        text = stringResource(SYMR.strings.favourites_merges_add_to, suggestion.groupName),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
    )
    SuggestionActions(
        shared = suggestion.shared,
        confirmLabel = stringResource(MR.strings.action_add),
        onConfirm = onAdd,
        onDifferent = onDifferent,
    )
}

@Composable
private fun SuggestionActions(
    shared: Int,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDifferent: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pluralStringResource(
                SYMR.plurals.favourites_merges_shared,
                shared,
                shared,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        TextButton(onClick = onConfirm) {
            Text(confirmLabel)
        }
        TextButton(onClick = onDifferent) {
            Text(stringResource(SYMR.strings.favourites_merges_different))
        }
    }
}

@Composable
private fun TagMergeSortDialog(
    sort: TagMergeSort,
    descending: Boolean,
    onSortSelected: (TagMergeSort) -> Unit,
    onDirectionToggled: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(MR.strings.action_sort)) },
        text = {
            Column {
                BaseSortItem(
                    label = stringResource(SYMR.strings.favourites_merges_sort_relevance),
                    icon = MaterialSymbols.Rounded.Check.takeIf { sort == TagMergeSort.RELEVANCE },
                    onClick = { onSortSelected(TagMergeSort.RELEVANCE) },
                )
                SortItem(
                    label = stringResource(MR.strings.action_sort_alpha),
                    sortDescending = descending.takeIf { sort == TagMergeSort.NAME },
                    onClick = {
                        if (sort == TagMergeSort.NAME) onDirectionToggled() else onSortSelected(TagMergeSort.NAME)
                    },
                )
                SortItem(
                    label = stringResource(SYMR.strings.favourites_merges_sort_shared),
                    sortDescending = descending.takeIf { sort == TagMergeSort.SHARED },
                    onClick = {
                        if (sort == TagMergeSort.SHARED) onDirectionToggled() else onSortSelected(TagMergeSort.SHARED)
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}
