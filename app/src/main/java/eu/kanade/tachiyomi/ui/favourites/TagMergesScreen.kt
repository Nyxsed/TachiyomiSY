package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.DeleteSweep
import tachiyomi.i18n.sy.SYMR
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
    val dismissed by remember(libraryPreferences) { libraryPreferences.dismissedTagMerges() }.collectAsState()
    val suggestions by produceState(initialValue = null as List<TagMergeSuggestion>?, data, dismissed) {
        value = withContext(Dispatchers.Default) { data?.tagMergeSuggestions(dismissed) }
    }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(SYMR.strings.favourites_merges),
                navigateUp = navigator::pop,
                actions = {
                    if (dismissed.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                graph.appScope.launch(Dispatchers.IO) { libraryPreferences.dismissedTagMerges().set(emptySet()) }
                            },
                        ) {
                            Icon(
                                MaterialSymbols.Rounded.DeleteSweep,
                                contentDescription = stringResource(SYMR.strings.favourites_merges_reset),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        val scan = suggestions
        when {
            data == null || scan == null -> LoadingScreen(Modifier.padding(padding))
            scan.isEmpty() -> Text(
                stringResource(SYMR.strings.favourites_merges_empty),
                modifier = Modifier.padding(padding).padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(Modifier.padding(padding)) {
                items(scan, key = { it.key }) { suggestion ->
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
                                TextButton(
                                    onClick = {
                                        graph.appScope.launch(Dispatchers.IO) {
                                            libraryPreferences.mergeTags(suggestion.first, suggestion.second)
                                        }
                                    },
                                ) {
                                    Text(stringResource(SYMR.strings.merge))
                                }
                                TextButton(
                                    onClick = {
                                        graph.appScope.launch(Dispatchers.IO) {
                                            libraryPreferences.dismissedTagMerges().set(dismissed + suggestion.key)
                                        }
                                    },
                                ) {
                                    Text(stringResource(SYMR.strings.favourites_merges_different))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
