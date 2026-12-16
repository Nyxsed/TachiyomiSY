package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import mihon.icons.materialsymbols.automirroredrounded.Sort
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.DeleteSweep
import tachiyomi.core.common.preference.minusAssign
import tachiyomi.core.common.preference.plusAssign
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
    val suggestions by produceState(initialValue = null as List<TagMergeSuggestion>?, data, dismissed) {
        value = withContext(Dispatchers.Default) { data?.tagMergeSuggestions(dismissed) }
    }
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showDismissedDialog by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val query = searchQuery.orEmpty().trim()
    val visible = remember(suggestions, sort, descending, query) {
        val ordered = suggestions.orEmpty().let { list ->
            when (sort) {
                TagMergeSort.RELEVANCE -> list
                TagMergeSort.NAME ->
                    list
                        .sortedWith(compareBy({ it.first }, { it.second }))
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
            ordered.filter {
                it.first.contains(query, ignoreCase = true) || it.second.contains(query, ignoreCase = true)
            }
        }
    }

    Scaffold(
        topBar = {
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
            else -> LazyColumn(Modifier.padding(padding)) {
                items(visible, key = { it.key }) { suggestion ->
                    ListItem(
                        headlineContent = {
                            Text(stringResource(SYMR.strings.favourites_merge_pair, suggestion.first, suggestion.second))
                        },
                        supportingContent = {
                            Text(
                                pluralStringResource(
                                    SYMR.plurals.favourites_merges_shared,
                                    suggestion.shared,
                                    suggestion.shared,
                                ),
                            )
                        },
                        trailingContent = {
                            Row {
                                IconButton(
                                    onClick = {
                                        graph.appScope.launch(Dispatchers.IO) {
                                            libraryPreferences.mergeTags(suggestion.second, suggestion.first)
                                        }
                                    },
                                ) {
                                    Icon(
                                        MaterialSymbols.AutoMirroredRounded.ArrowBack,
                                        contentDescription = stringResource(
                                            SYMR.strings.favourites_merges_into,
                                            suggestion.first,
                                        ),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        graph.appScope.launch(Dispatchers.IO) {
                                            libraryPreferences.mergeTags(suggestion.first, suggestion.second)
                                        }
                                    },
                                ) {
                                    Icon(
                                        MaterialSymbols.AutoMirroredRounded.ArrowForward,
                                        contentDescription = stringResource(
                                            SYMR.strings.favourites_merges_into,
                                            suggestion.second,
                                        ),
                                    )
                                }
                                TextButton(onClick = { dismissedPreference += suggestion.key }) {
                                    Text(stringResource(SYMR.strings.favourites_merges_different))
                                }
                            }
                        },
                    )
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
