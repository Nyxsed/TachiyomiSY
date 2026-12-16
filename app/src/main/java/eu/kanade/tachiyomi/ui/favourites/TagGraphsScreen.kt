package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Sort
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Edit
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import kotlin.random.Random

/**
 * SY-specific file
 */
@Composable
fun TagGraphsScreen() {
    val data = favouritesData()
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val graph = context.appGraph
    val repository = graph.favouritesRepository
    val preferences = graph.favouritesPreferences
    val sort by remember(preferences) { preferences.graphsSort() }.collectAsState()
    val descending by remember(preferences, sort) { preferences.graphsSortDescending(sort) }.collectAsState()
    val randomSeed by remember(preferences) { preferences.graphsRandomSeed() }.collectAsState()
    val display by remember(preferences) { preferences.graphsDisplay() }.collectAsState()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val graphs = remember(data, sort, descending, randomSeed) {
        data?.sortedGraphs(sort, descending, randomSeed).orEmpty()
    }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(SYMR.strings.favourites_tag_graph),
                navigateUp = navigator::pop,
                actions = {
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
        if (data == null) {
            LoadingScreen(Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.padding(padding)) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(SYMR.strings.favourites_tag_graph_new)) },
                        leadingContent = { Icon(MaterialSymbols.Rounded.Add, contentDescription = null) },
                        modifier = Modifier.clickable(role = Role.Button) { navigator.push(TagGraphRoute()) },
                    )
                }
                if (graphs.isEmpty()) {
                    item {
                        Text(
                            stringResource(SYMR.strings.favourites_tag_graph_no_saved),
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(graphs, key = { it.graph.id }) { entry ->
                    val saved = entry.graph
                    Column {
                        ListItem(
                            headlineContent = { Text(saved.name) },
                            overlineContent = { Text(saved.nodeNames(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(pluralStringResource(SYMR.plurals.favourites_tag_graph_manga, entry.count, entry.count))
                            },
                            trailingContent = {
                                IconButton(onClick = { navigator.push(TagGraphRoute(saved.id)) }) {
                                    Icon(
                                        MaterialSymbols.Rounded.Edit,
                                        contentDescription = stringResource(MR.strings.action_edit),
                                    )
                                }
                            },
                            modifier = Modifier.clickable(role = Role.Button) {
                                graph.appScope.launch(Dispatchers.IO) { repository.recordGraphVisit(saved.id) }
                                navigator.push(
                                    FavouritesTitlesRoute(
                                        list = FavouritesListRoute(FavouritesKind.TAGS, frequent = false),
                                        name = saved.name,
                                        tagNodes = saved.nodes,
                                    ),
                                )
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

    if (showSettings) {
        FavouritesSettingsDialog(
            sort = sort,
            descending = descending,
            display = display,
            onSortSelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.graphsSort().set(mode)
                    if (mode == FavouritesSort.RANDOM) preferences.graphsRandomSeed().set(Random.nextInt())
                }
            },
            onDirectionToggled = {
                graph.appScope.launch(Dispatchers.IO) {
                    preferences.graphsSortDescending(sort).set(!descending)
                }
            },
            onReshuffled = {
                graph.appScope.launch(Dispatchers.IO) { preferences.graphsRandomSeed().set(Random.nextInt()) }
            },
            onDisplaySelected = { mode ->
                graph.appScope.launch(Dispatchers.IO) { preferences.graphsDisplay().set(mode) }
            },
            onDismissRequest = { showSettings = false },
        )
    }
}
