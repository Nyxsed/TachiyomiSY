package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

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
    val cloud by produceState(initialValue = null as TagCloud?, data, favouritesOnly) {
        value = withContext(Dispatchers.Default) { data?.tagCloud(favouritesOnly) }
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
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    if (current.blocks.isNotEmpty()) {
                        item { SectionHeader(stringResource(SYMR.strings.favourites_tag_cloud_blocks)) }
                        items(current.blocks, key = { block -> block.tags.joinToString("\u0000") }) { block ->
                            BlockRow(
                                block = block,
                                onOpen = {
                                    openTags(
                                        name = block.topTags.joinToString(" · "),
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
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun BlockRow(block: TagCloudBlock, onOpen: () -> Unit) {
    val extra = block.tags.size - block.topTags.size
    val name = block.topTags.joinToString(" · ") +
        if (extra > 0) " " + stringResource(SYMR.strings.favourites_tag_cloud_more, extra) else ""
    ListItem(
        headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(pluralStringResource(SYMR.plurals.favourites_tag_graph_manga, block.count, block.count))
        },
        trailingContent = { Icon(MaterialSymbols.AutoMirroredRounded.ArrowForward, contentDescription = null) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpen),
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
