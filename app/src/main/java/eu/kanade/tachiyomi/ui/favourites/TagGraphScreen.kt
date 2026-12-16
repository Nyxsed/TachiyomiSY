package eu.kanade.tachiyomi.ui.favourites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.SearchToolbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Label
import mihon.icons.materialsymbols.automirroredrounded.Sort
import mihon.icons.materialsymbols.rounded.BookmarkAdd
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.Group
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.library.model.TagGraphNode
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import kotlin.random.Random

/**
 * SY-specific file
 */
@Composable
fun TagGraphScreen(route: TagGraphRoute) {
    val data = favouritesData()
    val context = LocalContext.current
    val graph = context.appGraph
    val preferences = graph.favouritesPreferences
    val repository = graph.favouritesRepository
    val navigator = LocalNavigator.current
    val savedGraph = remember(data, route.id) { data?.graphs?.firstOrNull { it.id == route.id } }

    val favouritesOnly by remember(preferences) { preferences.tagGraphFavouritesOnly() }.collectAsState()
    val sort by remember(preferences) { preferences.graphEditorSort() }.collectAsState()
    val descending by remember(preferences, sort) {
        preferences.graphEditorSortDescending(sort)
    }.collectAsState()
    val randomSeed by remember(preferences) { preferences.graphEditorRandomSeed() }.collectAsState()
    val display by remember(preferences) { preferences.graphEditorDisplay() }.collectAsState()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showSaveGraph by rememberSaveable { mutableStateOf(false) }
    var showUnsaved by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var excludeMode by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable(route.id, stateSaver = tagNodesSaver) {
        mutableStateOf(emptyList<TagGraphNode>())
    }
    var loadedGraphId by rememberSaveable(route.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(savedGraph?.id) {
        val saved = savedGraph ?: return@LaunchedEffect
        if (loadedGraphId == saved.id) return@LaunchedEffect
        selected = saved.nodes
        loadedGraphId = saved.id
        graph.appScope.launch(Dispatchers.IO) { preferences.tagGraphFavouritesOnly().set(saved.favouritesOnly) }
    }

    val loaded = savedGraph != null && loadedGraphId == savedGraph.id
    val dirty = if (savedGraph == null) selected.isNotEmpty() else loaded && selected != savedGraph.nodes

    fun leave() {
        if (dirty) showUnsaved = true else navigator.pop()
    }

    fun save(name: String, exit: Boolean) {
        val isNew = route.id == null
        graph.appScope.launch(Dispatchers.IO) {
            repository.saveGraph(route.id, name.trim(), favouritesOnly, selected.toList())
        }
        showSaveGraph = false
        if (exit || isNew) navigator.pop()
    }

    BackHandler(enabled = !showSaveGraph && !showUnsaved && !showDelete) {
        if (searchQuery != null) searchQuery = null else leave()
    }

    val entries = remember(data, favouritesOnly, selected, sort, descending, randomSeed) {
        data?.tagGraphEntries(
            favouritesOnly = favouritesOnly,
            nodes = selected,
            sort = sort,
            descending = descending,
            randomSeed = randomSeed,
        ).orEmpty()
    }
    val matches = remember(data, selected) { data?.tagGraphManga(selected).orEmpty() }
    val query = searchQuery.orEmpty().trim()
    val visibleEntries = remember(entries, query) {
        if (query.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                entry.label.name.contains(query, ignoreCase = true) ||
                    entry.label.members.any { it.name.contains(query, ignoreCase = true) }
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                SearchToolbar(
                    searchQuery = searchQuery,
                    onChangeSearchQuery = { searchQuery = it },
                    titleContent = {
                        Text(
                            savedGraph?.name ?: stringResource(SYMR.strings.favourites_tag_graph),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigateUp = { leave() },
                    searchEnabled = true,
                    actions = {
                        if (selected.isNotEmpty()) {
                            IconButton(onClick = { showSaveGraph = true }) {
                                Icon(
                                    MaterialSymbols.Rounded.BookmarkAdd,
                                    contentDescription = stringResource(SYMR.strings.favourites_tag_graph_save),
                                )
                            }
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                MaterialSymbols.AutoMirroredRounded.Sort,
                                contentDescription = stringResource(MR.strings.action_sort),
                            )
                        }
                        if (savedGraph != null) {
                            IconButton(onClick = { showDelete = true }) {
                                Icon(
                                    MaterialSymbols.Rounded.Delete,
                                    contentDescription = stringResource(SYMR.strings.favourites_tag_graph_delete),
                                )
                            }
                        }
                    },
                )
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = favouritesOnly,
                            onClick = {
                                coroutineScope.launch { listState.scrollToItem(0) }
                                graph.appScope.launch(Dispatchers.IO) { preferences.tagGraphFavouritesOnly().set(true) }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_tag_graph_favourites))
                        }
                        SegmentedButton(
                            selected = !favouritesOnly,
                            onClick = {
                                coroutineScope.launch { listState.scrollToItem(0) }
                                graph.appScope.launch(Dispatchers.IO) { preferences.tagGraphFavouritesOnly().set(false) }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_tag_graph_all_tags))
                        }
                    }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !excludeMode,
                            onClick = { excludeMode = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_tag_graph_include))
                        }
                        SegmentedButton(
                            selected = excludeMode,
                            onClick = { excludeMode = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_tag_graph_exclude))
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (selected.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                pluralStringResource(
                                    SYMR.plurals.favourites_tag_graph_selected,
                                    selected.size,
                                    selected.size,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                pluralStringResource(SYMR.plurals.favourites_tag_graph_manga, matches.size, matches.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                savedGraph?.let { saved ->
                                    graph.appScope.launch(Dispatchers.IO) { repository.recordGraphVisit(saved.id) }
                                }
                                navigator.push(
                                    FavouritesTitlesRoute(
                                        list = FavouritesListRoute(FavouritesKind.TAGS, frequent = false),
                                        name = selected.joinToString { it.name },
                                        tagNodes = selected.toList(),
                                    ),
                                )
                            },
                        ) {
                            Text(stringResource(SYMR.strings.favourites_tag_graph_show_manga))
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (selected.isNotEmpty()) {
                // One scrolling line whatever the graph holds, so the tag list keeps the room it needs.
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(selected, key = { node -> "${node.groupId.orEmpty()}\u0000${node.name}" }) { node ->
                        InputChip(
                            selected = true,
                            onClick = { selected = selected - node },
                            label = { Text(node.displayName()) },
                            colors = if (node.excluded) {
                                InputChipDefaults.inputChipColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    labelColor = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            } else {
                                InputChipDefaults.inputChipColors()
                            },
                            trailingIcon = {
                                Icon(
                                    MaterialSymbols.Rounded.Close,
                                    contentDescription = stringResource(MR.strings.action_remove),
                                    modifier = Modifier.size(InputChipDefaults.IconSize),
                                )
                            },
                        )
                    }
                }
            }
            if (data == null) {
                LoadingScreen(Modifier.weight(1f))
            } else {
                FastScrollLazyColumn(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    if (visibleEntries.isEmpty()) {
                        item {
                            Text(
                                stringResource(
                                    if (entries.isEmpty() && selected.isEmpty()) {
                                        SYMR.strings.favourites_empty
                                    } else {
                                        SYMR.strings.favourites_no_matches
                                    },
                                ),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(
                        visibleEntries,
                        key = { entry -> entry.label.groupId?.let { "group/$it" } ?: "label/${entry.label.name}" },
                    ) { entry ->
                        val label = entry.label
                        val existing = selected.firstOrNull { it.name == label.name && it.groupId == label.groupId }
                        val isSelected = existing != null
                        // Excluding every title still in the graph would leave nothing to show.
                        val emptiesSelection = excludeMode && !isSelected && entry.count == matches.size
                        Column {
                            ListItem(
                                headlineContent = { Text(label.name) },
                                supportingContent = if (label.groupId != null) {
                                    {
                                        Column {
                                            Text(
                                                stringResource(
                                                    if (label.requireAll) {
                                                        SYMR.strings.favourites_match_all
                                                    } else {
                                                        SYMR.strings.favourites_match_any
                                                    },
                                                    label.members.joinToString { it.name },
                                                ),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (label.excluded.isNotEmpty()) {
                                                Text(
                                                    stringResource(
                                                        SYMR.strings.favourites_excluding,
                                                        label.excluded.joinToString { it.name },
                                                    ),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                                leadingContent = {
                                    Icon(
                                        imageVector = when {
                                            isSelected -> MaterialSymbols.Rounded.Check
                                            label.groupId != null -> MaterialSymbols.Rounded.Group
                                            else -> MaterialSymbols.AutoMirroredRounded.Label
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                trailingContent = {
                                    Text(
                                        stringResource(
                                            if (excludeMode) {
                                                SYMR.strings.favourites_tag_graph_removes
                                            } else {
                                                SYMR.strings.favourites_tag_graph_keeps
                                            },
                                            entry.count,
                                        ),
                                    )
                                },
                                colors = ListItemDefaults.colors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                ),
                                modifier = Modifier
                                    .alpha(if (emptiesSelection) 0.4f else 1f)
                                    .clickable(enabled = !emptiesSelection, role = Role.Button) {
                                        selected = if (existing != null) {
                                            selected - existing
                                        } else {
                                            selected + TagGraphNode(label.name, label.groupId, excludeMode)
                                        }
                                    },
                            )
                            if (display == FavouritesDisplay.PREVIEWS) {
                                LabelPreviews(entry.manga.take(3), onOpenManga = { navigator.push(MangaRoute(it)) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        FavouritesSettingsDialog(
            sort = sort,
            descending = descending,
            display = display,
            onSortSelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.graphEditorSort().set(mode)
                    if (mode == FavouritesSort.RANDOM) {
                        preferences.graphEditorRandomSeed().set(Random.nextInt())
                    }
                }
            },
            onDirectionToggled = {
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.graphEditorSortDescending(sort).set(!descending)
                }
            },
            onReshuffled = {
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.graphEditorRandomSeed().set(Random.nextInt())
                }
            },
            onDisplaySelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) { preferences.graphEditorDisplay().set(mode) }
            },
            onDismissRequest = { showSettings = false },
        )
    }

    if (showSaveGraph) {
        SaveTagGraphDialog(
            initialName = savedGraph?.name
                ?: selected.joinToString(" + ") { if (it.excluded) "−${it.name}" else it.name },
            onSave = { name -> save(name, exit = false) },
            onDismiss = { showSaveGraph = false },
        )
    }

    if (showUnsaved) {
        AlertDialog(
            onDismissRequest = { showUnsaved = false },
            title = { Text(stringResource(SYMR.strings.favourites_tag_graph_unsaved)) },
            text = { Text(stringResource(SYMR.strings.favourites_tag_graph_unsaved_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnsaved = false
                        val saved = savedGraph
                        if (saved == null) showSaveGraph = true else save(saved.name, exit = true)
                    },
                ) {
                    Text(stringResource(MR.strings.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showUnsaved = false
                        navigator.pop()
                    },
                ) {
                    Text(stringResource(SYMR.strings.favourites_tag_graph_discard))
                }
            },
        )
    }

    val pendingDelete = savedGraph
    if (showDelete && pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(SYMR.strings.favourites_tag_graph_delete)) },
            text = { Text(pendingDelete.name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        graph.appScope.launch(Dispatchers.IO) { repository.deleteGraph(pendingDelete.id) }
                        navigator.pop()
                    },
                ) {
                    Text(stringResource(MR.strings.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

@Composable
private fun SaveTagGraphDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SYMR.strings.favourites_tag_graph_save)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(SYMR.strings.favourites_tag_graph_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}

@Composable
internal fun SavedTagGraph.nodeNames(): String {
    val names = mutableListOf<String>()
    for (node in nodes) {
        val name = if (node.groupId == null) node.name else stringResource(SYMR.strings.favourites_group_member, node.name)
        names += if (node.excluded) "−$name" else name
    }
    return names.joinToString()
}

private val tagNodesSaver = listSaver<List<TagGraphNode>, String>(
    save = { nodes ->
        nodes.map { node -> "${node.groupId.orEmpty()}\u0000${node.excluded}\u0000${node.name}" }
    },
    restore = { saved ->
        saved.map { encoded ->
            val groupId = encoded.substringBefore('\u0000')
            val rest = encoded.substringAfter('\u0000')
            TagGraphNode(
                name = rest.substringAfter('\u0000'),
                groupId = groupId.ifEmpty { null },
                excluded = rest.substringBefore('\u0000').toBoolean(),
            )
        }
    },
)

@Composable
private fun TagGraphNode.displayName(): String =
    if (groupId == null) name else stringResource(SYMR.strings.favourites_group_member, name)
