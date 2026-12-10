package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.library.LibraryTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import mihon.icons.materialsymbols.automirroredrounded.Label
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Edit
import mihon.icons.materialsymbols.rounded.Person
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

/**
 * SY-specific file
 */
@Composable
fun FavouritesTab() {
    val data = favouritesData()
    val navigator = LocalNavigator.current
    FavouritesScaffold(title = stringResource(SYMR.strings.favourites)) { padding ->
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
            }
        }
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
                    val preview = data.labels(kind, frequent).take(2).joinToString { it.name }
                    PreviewRow(kind, preview, onClick = { onOpenList(kind) })
                }
            }
        }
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
    val navigator = LocalNavigator.current
    val canEditLabels = !route.frequent
    val isTagList = route.kind == FavouritesKind.TAGS
    val mergeTitle = stringResource(
        if (isTagList) SYMR.strings.favourites_merge_tags else SYMR.strings.favourites_merge_authors,
    )
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<FavouritesLabel>()) }
    var editingGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var newGroupMembers by rememberSaveable { mutableStateOf<ArrayList<Member>?>(null) }
    val labels = remember(data, route) { data?.labels(route.kind, route.frequent).orEmpty() }
    val selection = labels.filter { label ->
        selected.any { if (label.groupId != null) it.groupId == label.groupId else it.groupId == null && it.name == label.name }
    }
    val selectedGroup = selection.singleOrNull()?.groupId

    FavouritesScaffold(
        title = title,
        onBack = navigator::pop,
        actions = {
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
                        if (selection.size >= 2 && (!isTagList || selection.all { it.groupId == null || it.canBeReferenced })) {
                            TextButton(
                                onClick = {
                                    val members = if (isTagList) selection.map { it.asMember } else selection.flatMap { it.members }
                                    newGroupMembers = ArrayList(members.distinctBy { it.key })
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
                if (labels.isEmpty()) item { EmptyFavourites() }
                items(labels, key = { it.groupId?.let { id -> "group/$id" } ?: "label/${it.name}" }) { label ->
                    val checked = label in selection
                    ListItem(
                        headlineContent = { Text(label.name) },
                        supportingContent = if (label.groupId != null) {
                            {
                                val included = label.members.map { it.displayName() }.joinToString()
                                Column {
                                    Text(
                                        if (isTagList) {
                                            val mode = if (label.requireAll) SYMR.strings.favourites_match_all else SYMR.strings.favourites_match_any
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
                            {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selected = if (it) (selection + label).toSet() else (selection - label).toSet()
                                    },
                                )
                            }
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
                        modifier = Modifier.clickable {
                            navigator.push(FavouritesTitlesRoute(route, label.name, label.groupId))
                        },
                    )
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

    val editingGroup = labels.firstOrNull { it.groupId != null && it.groupId == editingGroupId }
    val group = editingGroup ?: newGroupMembers?.let { FavouritesLabel("", it, emptyList()) }
    if (data != null && group != null) {
        key(group.groupId) {
            FavouritesGroupEditor(
                kind = route.kind,
                data = data,
                group = group,
                onDismiss = {
                    editingGroupId = null
                    newGroupMembers = null
                },
                onOpenMember = { member ->
                    navigator.push(
                        FavouritesTitlesRoute(route, member.name, member.referencedGroupId, individual = member.referencedGroupId == null),
                    )
                },
                onSave = { name, included, excluded, requireAll ->
                    graph.appScope.launch(Dispatchers.IO) {
                        repository.saveGroup(route.kind.key, group.groupId, name, included, excluded, requireAll)
                    }
                    editingGroupId = null
                    newGroupMembers = null
                    selected = emptySet()
                },
            )
        }
    }
}

@Composable
fun FavouritesTitlesScreen(route: FavouritesTitlesRoute) {
    LibraryTab(collection = route, collectionTitle = route.name.orEmpty())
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
                FastScrollLazyColumn(Modifier.heightIn(max = if (groups == null) 280.dp else 240.dp), state = listState) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavouritesScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                MaterialSymbols.AutoMirroredRounded.ArrowBack,
                                contentDescription = stringResource(MR.strings.action_webview_back),
                            )
                        }
                    }
                },
                actions = { actions() },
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
private fun AllTimeLabel() {
    Text(
        stringResource(SYMR.strings.favourites_all_time),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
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
