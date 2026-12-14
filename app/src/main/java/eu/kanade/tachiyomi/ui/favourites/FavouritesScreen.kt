package eu.kanade.tachiyomi.ui.favourites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.library.LibraryTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import mihon.icons.materialsymbols.automirroredrounded.Label
import mihon.icons.materialsymbols.automirroredrounded.Sort
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.DeleteSweep
import mihon.icons.materialsymbols.rounded.Edit
import mihon.icons.materialsymbols.rounded.Explore
import mihon.icons.materialsymbols.rounded.Person
import mihon.icons.sy.materialsymbols.SYMaterialSymbols
import mihon.icons.sy.materialsymbols.automirroredrounded.CallMerge
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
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
fun FavouritesTab() {
    val data = favouritesData()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val repository = context.appGraph.favouritesRepository
    var showResetVisits by rememberSaveable { mutableStateOf(false) }
    FavouritesScaffold(
        title = stringResource(SYMR.strings.favourites),
        actions = {
            IconButton(onClick = { showResetVisits = true }) {
                Icon(
                    MaterialSymbols.Rounded.DeleteSweep,
                    contentDescription = stringResource(SYMR.strings.favourites_reset_visits),
                )
            }
        },
    ) { padding ->
        if (data == null) {
            LoadingScreen(modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for (frequent in listOf(false, true)) {
                    item {
                        FavouritesPreview(
                            data = data,
                            frequent = frequent,
                            onOpenList = { navigator.push(FavouritesListRoute(it, frequent)) },
                            onOpenManga = { navigator.push(MangaRoute(it)) },
                        )
                    }
                }
                item {
                    TagGraphPreview(
                        data = data,
                        onOpenAll = { navigator.push(TagGraphsRoute) },
                        onOpenGraph = { graph ->
                            context.appGraph.appScope.launch(Dispatchers.IO) { repository.recordGraphVisit(graph.id) }
                            navigator.push(
                                FavouritesTitlesRoute(
                                    list = FavouritesListRoute(FavouritesKind.TAGS, frequent = false),
                                    name = graph.name,
                                    tagNodes = graph.nodes,
                                ),
                            )
                        },
                    )
                }
                item {
                    TagCloudPreview(onOpen = { navigator.push(TagCloudRoute) })
                }
            }
        }
    }
    if (showResetVisits) {
        ResetVisitsDialog(
            onConfirm = {
                context.appGraph.appScope.launch(Dispatchers.IO) { repository.resetVisits() }
                showResetVisits = false
            },
            onDismiss = { showResetVisits = false },
        )
    }
}

@Composable
private fun FavouritesPreview(
    data: FavouritesData,
    frequent: Boolean,
    onOpenList: (FavouritesKind) -> Unit,
    onOpenManga: (Long) -> Unit,
) {
    val titles = if (frequent) data.frequentManga else data.starredManga
    val mangaPreview = titles.take(3)
    val context = LocalContext.current
    val preferences = context.appGraph.favouritesPreferences
    Column {
        Text(
            text = sectionName(frequent),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                PreviewRow(FavouritesKind.MANGA, onClick = { onOpenList(FavouritesKind.MANGA) })
                if (mangaPreview.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        mangaPreview.forEach { entry ->
                            LocalMangaCover(
                                manga = entry.manga,
                                modifier = Modifier.weight(1f, fill = false).widthIn(max = 96.dp).fillMaxWidth(),
                                onClick = { onOpenManga(entry.manga.id) },
                            )
                        }
                        repeat(3 - mangaPreview.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                for (kind in listOf(FavouritesKind.TAGS, FavouritesKind.AUTHORS)) {
                    val sort by remember(preferences, kind) { preferences.sort(kind) }.collectAsState()
                    val descending by remember(preferences, kind, sort) { preferences.sortDescending(kind, sort) }.collectAsState()
                    val randomSeed by remember(preferences, kind) { preferences.randomSeed(kind) }.collectAsState()
                    val preview = remember(data, kind, frequent, sort, descending, randomSeed) {
                        data.labels(kind, frequent, sort, descending, randomSeed).take(2).joinToString { it.name }
                    }
                    PreviewRow(kind, preview, onClick = { onOpenList(kind) })
                }
            }
        }
    }
}

@Composable
private fun TagGraphPreview(
    data: FavouritesData,
    onOpenAll: () -> Unit,
    onOpenGraph: (SavedTagGraph) -> Unit,
) {
    val graphs = data.topGraphs(graphPreviewCount)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(SYMR.strings.favourites_tag_graph),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(bottom = 8.dp),
            )
            IconButton(onClick = onOpenAll) {
                Icon(MaterialSymbols.AutoMirroredRounded.ArrowForward, contentDescription = null)
            }
        }
        if (graphs.isNotEmpty()) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    for (graph in graphs) {
                        val count = remember(data, graph) { data.tagGraphManga(graph.nodes).size }
                        ListItem(
                            headlineContent = { Text(graph.name) },
                            supportingContent = {
                                Text(pluralStringResource(SYMR.plurals.favourites_tag_graph_manga, count, count))
                            },
                            trailingContent = {
                                Icon(MaterialSymbols.AutoMirroredRounded.ArrowForward, contentDescription = null)
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.clickable(role = Role.Button) { onOpenGraph(graph) },
                        )
                    }
                }
            }
        }
    }
}

private const val graphPreviewCount = 3

@Composable
private fun TagCloudPreview(onOpen: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        ListItem(
            headlineContent = { Text(stringResource(SYMR.strings.favourites_tag_cloud)) },
            supportingContent = { Text(stringResource(SYMR.strings.favourites_tag_cloud_summary)) },
            leadingContent = { Icon(MaterialSymbols.Rounded.Explore, contentDescription = null) },
            trailingContent = { Icon(MaterialSymbols.AutoMirroredRounded.ArrowForward, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpen),
        )
    }
}

@Composable
private fun PreviewRow(kind: FavouritesKind, preview: String = "", onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(kindName(kind)) },
        leadingContent = { Icon(kind.icon(), contentDescription = null) },
        trailingContent = {
            Row {
                if (preview.isNotEmpty()) {
                    Text(
                        text = preview,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.widthIn(max = 136.dp).padding(end = 4.dp),
                    )
                }
                Icon(MaterialSymbols.AutoMirroredRounded.ArrowForward, contentDescription = null)
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
fun FavouritesListScreen(route: FavouritesListRoute) {
    val title = stringResource(
        SYMR.strings.favourites_section_title,
        sectionName(route.frequent),
        kindName(route.kind),
    )
    if (route.kind == FavouritesKind.MANGA) {
        LibraryTab(collection = FavouritesTitlesRoute(route), collectionTitle = title)
        return
    }

    val data = favouritesData()
    val context = LocalContext.current
    val graph = context.appGraph
    val repository = graph.favouritesRepository
    val preferences = graph.favouritesPreferences
    val libraryPreferences = graph.libraryPreferences
    val navigator = LocalNavigator.current
    val haptic = LocalHapticFeedback.current
    val canEditLabels = !route.frequent
    val isTagList = route.kind == FavouritesKind.TAGS
    val mergeTitle = stringResource(
        if (isTagList) SYMR.strings.favourites_merge_tags else SYMR.strings.favourites_merge_authors,
    )
    val tagAliases by remember(libraryPreferences) { libraryPreferences.tagAliases() }.collectAsState()
    val dismissedMerges by remember(libraryPreferences) { libraryPreferences.dismissedTagMerges() }.collectAsState()
    val sort by remember(preferences, route.kind) { preferences.sort(route.kind) }.collectAsState()
    val descending by remember(preferences, route.kind, sort) {
        preferences.sortDescending(route.kind, sort)
    }.collectAsState()
    val randomSeed by remember(preferences, route.kind) { preferences.randomSeed(route.kind) }.collectAsState()
    val display by remember(preferences, route.kind) { preferences.display(route.kind) }.collectAsState()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<FavouritesLabel>()) }
    var editingGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var newGroupMembers by rememberSaveable { mutableStateOf<ArrayList<Member>?>(null) }
    var merging by remember { mutableStateOf<MergingGroups?>(null) }
    var aliasSource by rememberSaveable { mutableStateOf<String?>(null) }
    var showAliases by rememberSaveable { mutableStateOf(false) }
    val labels = remember(data, route, sort, descending, randomSeed) {
        data?.labels(route.kind, route.frequent, sort, descending, randomSeed).orEmpty()
    }
    val query = searchQuery.orEmpty().trim()
    val visibleLabels = remember(labels, query) {
        if (query.isEmpty()) {
            labels
        } else {
            labels.filter { label ->
                label.name.contains(query, ignoreCase = true) ||
                    label.members.any { it.name.contains(query, ignoreCase = true) }
            }
        }
    }
    val selection = labels.filter { label ->
        selected.any { if (label.groupId != null) it.groupId == label.groupId else it.groupId == null && it.name == label.name }
    }
    val selectedGroup = selection.singleOrNull()?.groupId
    // Counting pairs walks every tag of the library, so it stays off the main thread.
    val mergeCount by produceState(initialValue = null as Int?, data, dismissedMerges) {
        value = withContext(Dispatchers.Default) { data?.tagMergeSuggestions(dismissedMerges)?.size }
    }

    BackHandler(enabled = selection.isNotEmpty()) { selected = emptySet() }

    FavouritesScaffold(
        title = title,
        onBack = navigator::pop,
        searchQuery = searchQuery,
        onChangeSearchQuery = { searchQuery = it },
        searchEnabled = true,
        actions = {
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    MaterialSymbols.AutoMirroredRounded.Sort,
                    contentDescription = stringResource(MR.strings.action_sort),
                )
            }
            if (canEditLabels && data != null) {
                IconButton(onClick = { showPicker = true }) {
                    Icon(MaterialSymbols.Rounded.Add, contentDescription = stringResource(MR.strings.action_add))
                }
            }
        },
        bottomBar = {
            if (selection.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (selection.size >= 2) {
                            TextButton(
                                onClick = {
                                    editingGroupId = null
                                    val merged = mergeSelection(selection, isTagList, data?.referencedGroupIds().orEmpty())
                                    if (merged != null) {
                                        merging = merged
                                        newGroupMembers = null
                                    } else {
                                        merging = null
                                        newGroupMembers = ArrayList(
                                            selection.flatMap { if (isTagList) listOf(it.asMember) else it.members }
                                                .distinctBy { it.key },
                                        )
                                    }
                                },
                            ) {
                                Text(mergeTitle)
                            }
                        }
                        if (selectedGroup != null) {
                            TextButton(
                                onClick = {
                                    graph.appScope.launch(Dispatchers.IO) { repository.splitLabels(route.kind.key, selectedGroup) }
                                    selected = emptySet()
                                },
                            ) {
                                Text(stringResource(SYMR.strings.favourites_split_tags))
                            }
                        }
                        val plainTag = selection.singleOrNull()?.takeIf { isTagList && it.groupId == null }
                        if (plainTag != null) {
                            TextButton(
                                onClick = {
                                    aliasSource = plainTag.name
                                    selected = emptySet()
                                },
                            ) {
                                Text(stringResource(SYMR.strings.favourites_alias_merge_into))
                            }
                        }
                        TextButton(
                            onClick = {
                                val names = selection.filter { it.groupId == null }.map { it.name }
                                val groupIds = selection.mapNotNull { it.groupId }
                                graph.appScope.launch(Dispatchers.IO) { repository.removeLabels(route.kind.key, names, groupIds) }
                                selected = emptySet()
                            },
                        ) {
                            Text(stringResource(MR.strings.action_remove))
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (data == null) {
            LoadingScreen(modifier = Modifier.padding(padding))
        } else {
            FastScrollLazyColumn(Modifier.padding(padding)) {
                if (route.frequent) item { AllTimeLabel() }
                if (isTagList) {
                    item { MergesRow(mergeCount, onClick = { navigator.push(TagMergesRoute) }) }
                }
                if (isTagList && tagAliases.isNotEmpty()) {
                    item { AliasesRow(tagAliases.size, onClick = { showAliases = true }) }
                }
                if (visibleLabels.isEmpty()) {
                    item {
                        if (labels.isEmpty()) EmptyFavourites() else NoMatches()
                    }
                }
                items(visibleLabels, key = { it.groupId?.let { id -> "group/$id" } ?: "label/${it.name}" }) { label ->
                    val isSelected = label in selection
                    val previews = if (display == FavouritesDisplay.PREVIEWS) label.manga.take(3) else emptyList()
                    Column {
                        ListItem(
                            headlineContent = { Text(label.name) },
                            supportingContent = if (label.groupId != null) {
                                {
                                    val included = label.members.map { it.displayName() }.joinToString()
                                    Column {
                                        Text(
                                            if (isTagList) {
                                                val mode = if (label.requireAll) {
                                                    SYMR.strings.favourites_match_all
                                                } else {
                                                    SYMR.strings.favourites_match_any
                                                }
                                                stringResource(mode, included)
                                            } else {
                                                included
                                            },
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (label.excluded.isNotEmpty()) {
                                            Text(
                                                stringResource(
                                                    SYMR.strings.favourites_excluding,
                                                    label.excluded.map { it.displayName() }.joinToString(),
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
                            leadingContent = if (canEditLabels) {
                                null
                            } else {
                                { Icon(route.kind.icon(), contentDescription = null) }
                            },
                            trailingContent = {
                                if (route.frequent) {
                                    Text(visitsText(label.visits))
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(label.manga.size.toString())
                                        if (label.groupId != null) {
                                            IconButton(onClick = { editingGroupId = label.groupId }) {
                                                Icon(
                                                    MaterialSymbols.Rounded.Edit,
                                                    contentDescription = stringResource(MR.strings.action_edit),
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .selectionOutline(isSelected)
                                .combinedClickable(
                                    onClick = {
                                        if (selection.isNotEmpty()) {
                                            selected = if (isSelected) {
                                                (selection - label).toSet()
                                            } else {
                                                (selection + label).toSet()
                                            }
                                        } else {
                                            navigator.push(FavouritesTitlesRoute(route, label.name, label.groupId))
                                        }
                                    },
                                    onLongClick = if (canEditLabels) {
                                        {
                                            if (!isSelected) selected = (selection + label).toSet()
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                    } else {
                                        null
                                    },
                                ),
                        )
                        if (previews.isNotEmpty()) {
                            LabelPreviews(previews, onOpenManga = { navigator.push(MangaRoute(it)) })
                        }
                    }
                }
            }
        }
    }

    if (showPicker && canEditLabels && data != null) {
        LabelPicker(
            title = stringResource(
                if (isTagList) SYMR.strings.favourites_add_tags else SYMR.strings.favourites_add_authors,
            ),
            names = data.allLabels(route.kind),
            added = data.addedLabels(route.kind),
            groups = if (isTagList) data.referenceableGroups() else null,
            onDismiss = { showPicker = false },
            onAdd = { members ->
                val names = members.map { it.name }
                graph.appScope.launch(Dispatchers.IO) { repository.addLabels(route.kind.key, names) }
                showPicker = false
            },
            onCreateGroup = { members ->
                newGroupMembers = ArrayList(members)
                showPicker = false
            },
        )
    }

    if (showSettings) {
        FavouritesSettingsDialog(
            sort = sort,
            descending = descending,
            display = display,
            onSortSelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.sort(route.kind).set(mode)
                    if (mode == FavouritesSort.RANDOM) preferences.randomSeed(route.kind).set(Random.nextInt())
                }
            },
            onDirectionToggled = {
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.sortDescending(route.kind, sort).set(!descending)
                }
            },
            onReshuffled = {
                graph.appScope.launch(Dispatchers.IO) { preferences.randomSeed(route.kind).set(Random.nextInt()) }
            },
            onDisplaySelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) { preferences.display(route.kind).set(mode) }
            },
            onDismissRequest = { showSettings = false },
        )
    }

    val aliasTag = aliasSource
    if (data != null && aliasTag != null) {
        TagAliasPicker(
            source = aliasTag,
            names = data.tagNames(),
            onPick = { target ->
                graph.appScope.launch(Dispatchers.IO) { libraryPreferences.mergeTags(aliasTag, target) }
                aliasSource = null
            },
            onDismiss = { aliasSource = null },
        )
    }

    if (showAliases) {
        TagAliasesDialog(
            aliases = tagAliases,
            onRemove = { from ->
                graph.appScope.launch(Dispatchers.IO) {
                    libraryPreferences.tagAliases().set(libraryPreferences.tagAliases().get() - from)
                }
            },
            onDismiss = { showAliases = false },
        )
    }

    val editingGroup = labels.firstOrNull { it.groupId != null && it.groupId == editingGroupId }
    val group = merging?.group
        ?: editingGroup
        ?: newGroupMembers?.let { FavouritesLabel(defaultGroupName(it), it, emptyList()) }
    if (data != null && group != null) {
        key(group.groupId) {
            FavouritesGroupEditor(
                kind = route.kind,
                data = data,
                group = group,
                onDismiss = {
                    editingGroupId = null
                    newGroupMembers = null
                    merging = null
                },
                onOpenMember = { member ->
                    navigator.push(
                        FavouritesTitlesRoute(route, member.name, member.referencedGroupId, individual = member.referencedGroupId == null),
                    )
                },
                onSave = { name, included, excluded, requireAll ->
                    graph.appScope.launch(Dispatchers.IO) {
                        repository.saveGroup(
                            kind = route.kind.key,
                            groupId = group.groupId,
                            name = name,
                            included = included,
                            excluded = excluded,
                            requireAll = requireAll,
                            absorbedGroupIds = merging?.absorbedGroupIds.orEmpty(),
                        )
                    }
                    editingGroupId = null
                    newGroupMembers = null
                    merging = null
                    selected = emptySet()
                },
            )
        }
    }
}

@Composable
fun FavouritesTitlesScreen(route: FavouritesTitlesRoute) {
    val title = if (route.tagNodes.isNotEmpty()) {
        stringResource(SYMR.strings.favourites_tag_graph)
    } else {
        route.name.orEmpty()
    }
    LibraryTab(collection = route, collectionTitle = title)
}

@Composable
internal fun LabelPicker(
    title: String,
    names: List<String>,
    added: Set<String>,
    groups: List<FavouritesLabel>? = null,
    onDismiss: () -> Unit,
    onAdd: (List<Member>) -> Unit,
    onCreateGroup: ((List<Member>) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var showGroups by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    val tagOptions = remember(names) { names.map { Member(it) } }
    val groupOptions = remember(groups) { groups.orEmpty().map { it.asMember } }
    val groupDetails = remember(groups) { groups.orEmpty().associateBy { it.groupId } }
    val options = remember(tagOptions, groupOptions) { (tagOptions + groupOptions).associateBy { it.key } }
    val validSelection = remember(options, selected) { selected.mapNotNull(options::get) }
    val visible = remember(tagOptions, groupOptions, added, query, showAll, showGroups) {
        val list = if (showGroups) groupOptions else tagOptions
        list.filter { (showGroups || showAll || it.name !in added) && it.name.contains(query.trim(), ignoreCase = true) }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, showAll, showGroups) { listState.scrollToItem(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(SYMR.strings.favourites_search_library)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (groups != null) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showGroups,
                            onClick = { showGroups = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_tags))
                        }
                        SegmentedButton(
                            selected = showGroups,
                            onClick = { showGroups = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_groups))
                        }
                    }
                }
                if (!showGroups) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showAll,
                            onClick = { showAll = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_not_added))
                        }
                        SegmentedButton(
                            selected = showAll,
                            onClick = { showAll = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_all_labels))
                        }
                    }
                }
                FastScrollLazyColumn(
                    Modifier.heightIn(
                        min = if (groups == null) 320.dp else 280.dp,
                        max = if (groups == null) 420.dp else 360.dp,
                    ),
                    state = listState,
                ) {
                    if (visible.isEmpty()) item { EmptyFavourites() }
                    items(visible, key = { it.key }) { member ->
                        val checked = member.key in selected
                        val details = groupDetails[member.referencedGroupId]
                        ListItem(
                            headlineContent = { Text(member.name) },
                            supportingContent = if (details != null) {
                                { Text(details.members.joinToString { it.name }, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            } else {
                                null
                            },
                            trailingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                            modifier = Modifier.clickable(role = Role.Checkbox) {
                                selected = ArrayList(if (checked) selected - member.key else selected + member.key)
                            },
                        )
                    }
                }
                if (onCreateGroup != null) {
                    TextButton(
                        enabled = validSelection.isNotEmpty(),
                        onClick = { onCreateGroup(validSelection) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(SYMR.strings.favourites_create_group))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validSelection.isNotEmpty() && (onCreateGroup == null || validSelection.none { it.referencedGroupId != null }),
                onClick = { onAdd(validSelection) },
            ) {
                Text(stringResource(if (onCreateGroup == null) MR.strings.action_add else SYMR.strings.favourites_add_separately))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}

@Composable
internal fun Member.displayName(): String = if (referencedGroupId == null) {
    name
} else {
    stringResource(SYMR.strings.favourites_group_member, name)
}

@Composable
private fun FavouritesScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    searchQuery: String? = null,
    onChangeSearchQuery: (String?) -> Unit = {},
    searchEnabled: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            SearchToolbar(
                searchQuery = searchQuery,
                onChangeSearchQuery = onChangeSearchQuery,
                navigateUp = onBack,
                searchEnabled = searchEnabled,
                titleContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = actions,
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

@Composable
private fun LocalMangaCover(manga: Manga, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    MangaCover.Book(
        data = manga.asMangaCover().copy(cacheOnly = true),
        modifier = modifier,
        contentDescription = manga.title,
        onClick = onClick,
    )
}

@Composable
internal fun LabelPreviews(previews: List<FavouritesManga>, onOpenManga: (Long) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    ) {
        previews.forEach { entry ->
            LocalMangaCover(
                manga = entry.manga,
                modifier = Modifier.weight(1f, fill = false).widthIn(max = 96.dp).fillMaxWidth(),
                onClick = { onOpenManga(entry.manga.id) },
            )
        }
        repeat(3 - previews.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** The shortest name of the merged labels, as the merged group is usually named after the narrowest one. */
private fun defaultGroupName(members: List<Member>): String =
    members.minWithOrNull(compareBy({ it.name.length }, { it.name }))?.name.orEmpty()

private data class MergingGroups(val group: FavouritesLabel, val absorbedGroupIds: List<String>)

/**
 * Merging into an existing group adds the rest of the selection to it instead of nesting one more group.
 * A group another group still points at cannot be folded away, so it joins as a reference.
 */
private fun mergeSelection(
    selection: List<FavouritesLabel>,
    isTagList: Boolean,
    referencedGroupIds: Set<String>,
): MergingGroups? {
    val groups = selection.filter { it.groupId != null }
    val target = groups.firstOrNull() ?: return null
    val added = selection.filter { it.groupId == null }.flatMap { if (isTagList) listOf(it.asMember) else it.members }
    val (folding, referenced) = groups.drop(1).partition { it.groupId !in referencedGroupIds }
    val included = (
        target.members +
            folding.flatMap { it.members } +
            referenced.map { it.asMember } +
            added
        ).distinctBy { it.key }
    val includedKeys = included.mapTo(mutableSetOf()) { it.key }
    val excluded = (target.excluded + folding.flatMap { it.excluded })
        .distinctBy { it.key }
        .filterNot { it.key in includedKeys }
    return MergingGroups(
        group = target.copy(members = included, excluded = excluded),
        absorbedGroupIds = folding.mapNotNull { it.groupId },
    )
}

@Composable
private fun ResetVisitsDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SYMR.strings.favourites_reset_visits)) },
        text = { Text(stringResource(SYMR.strings.favourites_reset_visits_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(MR.strings.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}

@Composable
private fun sectionName(frequent: Boolean) =
    stringResource(if (frequent) SYMR.strings.favourites_frequent else SYMR.strings.favourites)

@Composable
private fun kindName(kind: FavouritesKind) = stringResource(
    when (kind) {
        FavouritesKind.MANGA -> SYMR.strings.favourites_manga
        FavouritesKind.TAGS -> SYMR.strings.favourites_tags
        FavouritesKind.AUTHORS -> SYMR.strings.favourites_authors
    },
)

private fun FavouritesKind.icon(): ImageVector = when (this) {
    FavouritesKind.MANGA -> MaterialSymbols.Rounded.Book
    FavouritesKind.TAGS -> MaterialSymbols.AutoMirroredRounded.Label
    FavouritesKind.AUTHORS -> MaterialSymbols.Rounded.Person
}

@Composable
private fun visitsText(visits: Long) =
    pluralStringResource(SYMR.plurals.favourites_visits, visits.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), visits)

@Composable
private fun Modifier.selectionOutline(isSelected: Boolean): Modifier {
    if (!isSelected) return this
    val color = MaterialTheme.colorScheme.secondary
    // ListItem paints its own background, so the outline goes over its content to stay visible.
    return drawWithContent {
        drawContent()
        val stroke = 2.dp.toPx()
        drawRect(
            color = color,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke),
        )
    }
}

@Composable
private fun AllTimeLabel() {
    Text(
        stringResource(SYMR.strings.favourites_all_time),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun MergesRow(count: Int?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(SYMR.strings.favourites_merges)) },
        leadingContent = { Icon(SYMaterialSymbols.AutoMirroredRounded.CallMerge, contentDescription = null) },
        trailingContent = if (count != null) {
            { Text(count.toString()) }
        } else {
            null
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun AliasesRow(count: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(pluralStringResource(SYMR.plurals.favourites_aliases_count, count, count))
        },
        leadingContent = {
            Icon(SYMaterialSymbols.AutoMirroredRounded.CallMerge, contentDescription = null)
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun TagAliasPicker(
    source: String,
    names: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(names, source, query) {
        names.filter { it != source && it.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SYMR.strings.favourites_alias_pick, source)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(SYMR.strings.favourites_search_library)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (visible.isEmpty()) {
                    NoMatches()
                } else {
                    FastScrollLazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(visible, key = { it }) { name ->
                            ListItem(
                                headlineContent = { Text(name) },
                                modifier = Modifier.clickable(role = Role.Button) { onPick(name) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}

@Composable
private fun TagAliasesDialog(
    aliases: Map<String, String>,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SYMR.strings.favourites_aliases)) },
        text = {
            FastScrollLazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(aliases.entries.toList(), key = { it.key }) { (from, to) ->
                    ListItem(
                        headlineContent = { Text(stringResource(SYMR.strings.favourites_alias_pair, from, to)) },
                        trailingContent = {
                            IconButton(onClick = { onRemove(from) }) {
                                Icon(
                                    MaterialSymbols.Rounded.Delete,
                                    contentDescription = stringResource(MR.strings.action_remove),
                                )
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}

@Composable
private fun EmptyFavourites() {
    Text(
        stringResource(SYMR.strings.favourites_empty),
        modifier = Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NoMatches() {
    Text(
        stringResource(SYMR.strings.favourites_no_matches),
        modifier = Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
