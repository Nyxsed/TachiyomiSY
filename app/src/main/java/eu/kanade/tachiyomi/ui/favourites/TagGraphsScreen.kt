package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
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
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Delete
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/**
 * SY-specific file
 */
@Composable
fun TagGraphsScreen() {
    val data = favouritesData()
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val graph = context.appGraph
    val preferences = graph.favouritesPreferences
    val savedGraphsRaw by remember(preferences) { preferences.savedTagGraphs() }.collectAsState()
    val savedGraphs = remember(savedGraphsRaw) { decodeSavedTagGraphs(savedGraphsRaw) }
    var deleting by remember { mutableStateOf<SavedTagGraph?>(null) }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(SYMR.strings.favourites_tag_graph),
                navigateUp = navigator::pop,
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item {
                ListItem(
                    headlineContent = { Text(stringResource(SYMR.strings.favourites_tag_graph_new)) },
                    leadingContent = { Icon(MaterialSymbols.Rounded.Add, contentDescription = null) },
                    modifier = Modifier.clickable(role = Role.Button) { navigator.push(TagGraphRoute()) },
                )
            }
            if (savedGraphs.isEmpty()) {
                item {
                    Text(
                        stringResource(SYMR.strings.favourites_tag_graph_no_saved),
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(savedGraphs, key = { it.name }) { saved ->
                val count = remember(data, saved) { data?.tagGraphManga(saved.nodes)?.size }
                ListItem(
                    headlineContent = { Text(saved.name) },
                    overlineContent = { Text(saved.nodeNames(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = count?.let {
                        {
                            Text(
                                pluralStringResource(
                                    SYMR.plurals.favourites_tag_graph_manga,
                                    it,
                                    it,
                                ),
                            )
                        }
                    },
                    trailingContent = {
                        IconButton(onClick = { deleting = saved }) {
                            Icon(
                                MaterialSymbols.Rounded.Delete,
                                contentDescription = stringResource(SYMR.strings.favourites_tag_graph_delete),
                            )
                        }
                    },
                    modifier = Modifier.clickable(role = Role.Button) { navigator.push(TagGraphRoute(saved.name)) },
                )
            }
        }
    }

    val pending = deleting
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(SYMR.strings.favourites_tag_graph_delete)) },
            text = { Text(pending.name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = savedGraphs - pending
                        graph.appScope.launch(Dispatchers.IO) {
                            preferences.savedTagGraphs().set(encodeSavedTagGraphs(updated))
                        }
                        deleting = null
                    },
                ) {
                    Text(stringResource(MR.strings.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}
