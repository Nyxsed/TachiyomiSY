package eu.kanade.presentation.library

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.work.WorkInfo
import eu.kanade.domain.manga.interactor.MergeLibraryEntries
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.theme.favouritesGold
import eu.kanade.tachiyomi.data.library.FindLibraryDuplicates
import eu.kanade.tachiyomi.data.library.LibraryDuplicatesWorker
import eu.kanade.tachiyomi.data.library.clusterDuplicates
import eu.kanade.tachiyomi.data.library.message
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.roundedfilled.Favorite
import mihon.icons.sy.materialsymbols.SYMaterialSymbols
import mihon.icons.sy.materialsymbols.automirroredrounded.CallMerge
import mihon.icons.sy.materialsymbols.roundedfilled.Star
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File

/**
 * SY-specific file
 */
@Serializable
data object LibraryDuplicatesRoute : NavKey

@Composable
fun LibraryDuplicatesScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val graph = context.appGraph
    val workManager = context.workManager
    val workInfos by remember(workManager) { workManager.getWorkInfosForUniqueWorkFlow(LibraryDuplicatesWorker.NAME) }
        .collectAsStateWithLifecycle(initialValue = null)
    val work = workInfos?.firstOrNull()
    val active = work?.state?.isFinished == false
    val workReady = workInfos != null
    val scope = rememberCoroutineScope()
    var scanRequest by rememberSaveable { mutableStateOf(0) }
    val newSearch = scanRequest > 0
    var missingCovers by remember { mutableStateOf<Int?>(null) }
    var pendingPermission by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FindLibraryDuplicates.Result?>(null) }
    var sourceLabels by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var failed by remember { mutableStateOf(false) }
    var handledIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var requestedMerge by remember { mutableStateOf<FindLibraryDuplicates.Group?>(null) }

    fun enqueue(download: Boolean) {
        submitting = true
        scope.launch {
            try {
                LibraryDuplicatesWorker.enqueue(context, download)
                scanRequest = 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                submitting = false
                failed = true
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val download = pendingPermission
        pendingPermission = null
        if (download != null) enqueue(download)
    }

    fun start(download: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingPermission = download
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enqueue(download)
        }
    }

    fun removeFromLibrary(title: FindLibraryDuplicates.Title) {
        scope.launch {
            try {
                graph.updateManga.awaitUpdateFavorite(title.id, false)
                handledIds = handledIds + title.id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                context.toast(SYMR.strings.library_duplicates_remove_failed)
            }
        }
    }

    fun merge(group: FindLibraryDuplicates.Group) {
        requestedMerge = null
        scope.launch {
            try {
                val manga = group.titles.mapNotNull { graph.getManga.await(it.id) }
                when (val mergeResult = graph.mergeLibraryEntries.await(manga)) {
                    is MergeLibraryEntries.Result.Success -> {
                        for (entry in mergeResult.removableEntries) {
                            graph.updateManga.awaitUpdateFavorite(entry.id, false)
                        }
                        handledIds = handledIds + group.titles.map { it.id }
                        context.toast(SYMR.strings.library_duplicates_merged)
                    }
                    is MergeLibraryEntries.Result.Nothing -> {
                        context.toast(SYMR.strings.merged_references_invalid)
                    }
                    is MergeLibraryEntries.Result.Error -> {
                        context.toast(context.stringResource(SYMR.strings.failed_merge, mergeResult.message))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                context.toast(SYMR.strings.library_duplicates_failed)
            }
        }
    }

    LaunchedEffect(work?.id) {
        submitting = false
        if (active) scanRequest = 0
    }

    LaunchedEffect(workReady, work?.id, work?.state, scanRequest) {
        if (!workReady || active) return@LaunchedEffect
        failed = false
        result = null
        missingCovers = null
        try {
            if (!newSearch && (work == null || work.state == WorkInfo.State.SUCCEEDED)) {
                val saved = LibraryDuplicatesWorker.readResult(context, work?.id?.toString())
                if (saved != null) {
                    // Entries removed since the scan are gone from the library; drop their pairs too.
                    val libraryIds = graph.getFavorites.await().mapTo(mutableSetOf()) { it.id }
                    val scanResult = saved.copy(
                        matches = saved.matches.filter { it.first.id in libraryIds && it.second.id in libraryIds },
                    )
                    val sourceIds = buildSet {
                        for (match in scanResult.matches) {
                            add(match.first.source)
                            add(match.second.source)
                        }
                    }
                    sourceLabels = sourceIds.associateWith { id ->
                        val source = graph.sourceManager.getOrStub(id)
                        listOf(source.name.ifBlank { id.toString() }, source.lang.uppercase())
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                    }
                    handledIds = emptySet()
                    result = scanResult
                    return@LaunchedEffect
                }
                if (work != null) {
                    failed = true
                    return@LaunchedEffect
                }
            }
            if (newSearch || work == null) {
                missingCovers = graph.findLibraryDuplicates.prepare().missingCoverCount
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            failed = true
        }
    }

    LaunchedEffect(missingCovers) {
        if (missingCovers == 0 && pendingPermission == null && !submitting) start(false)
    }

    val scan = result
    val missing = missingCovers
    val canChoose = !submitting && pendingPermission == null
    val scanAgain: () -> Unit = {
        failed = false
        missingCovers = null
        scanRequest++
    }
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        AppBar(
            title = stringResource(SYMR.strings.library_find_duplicates),
            navigateUp = { navigator.pop() },
        )
        when {
            active -> {
                val progress = LibraryDuplicatesWorker.progress(work.progress)
                ScanProgress(progress, progress.message(context))
                ScanMessage(stringResource(SYMR.strings.library_duplicates_background))
                TextButton(onClick = { workManager.cancelWorkById(work.id) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(MR.strings.action_cancel))
                }
            }
            submitting || pendingPermission != null -> {
                ScanProgress(FindLibraryDuplicates.Progress(FindLibraryDuplicates.Stage.PREPARING))
            }
            failed || (!newSearch && work?.state == WorkInfo.State.FAILED) -> {
                ScanMessage(stringResource(SYMR.strings.library_duplicates_failed))
                ScanAgain(scanAgain)
            }
            !newSearch && work?.state == WorkInfo.State.CANCELLED -> {
                ScanMessage(stringResource(SYMR.strings.library_duplicates_cancelled))
                ScanAgain(scanAgain)
            }
            scan != null && !newSearch -> {
                ScanAgain(scanAgain)
                ScanMessage(
                    stringResource(SYMR.strings.library_duplicates_covers_checked, scan.coversChecked, scan.titlesChecked),
                )
                if (scan.failedDownloads > 0) {
                    ScanMessage(stringResource(SYMR.strings.library_duplicates_failed_downloads, scan.failedDownloads))
                }
                val groups = remember(scan.matches, handledIds) {
                    clusterDuplicates(scan.matches)
                        .mapNotNull { group ->
                            val remaining = group.titles.filterNot { it.id in handledIds }
                            group.copy(titles = remaining).takeIf { remaining.size > 1 }
                        }
                }
                if (groups.isEmpty()) {
                    ScanMessage(stringResource(SYMR.strings.library_duplicates_empty))
                } else {
                    LazyColumn {
                        items(groups, key = { group -> group.titles.minOf { it.id } }) { group ->
                            DuplicateGroup(
                                group = group,
                                sourceLabels = sourceLabels,
                                onOpenManga = { navigator.push(MangaRoute(it)) },
                                onRemove = ::removeFromLibrary,
                                onMerge = { requestedMerge = group },
                            )
                        }
                    }
                }
            }
            missing != null && missing > 0 -> {
                ScanMessage(stringResource(SYMR.strings.library_duplicates_missing_covers, missing))
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = { start(true) }, enabled = canChoose) {
                        Text(stringResource(SYMR.strings.library_duplicates_download_covers))
                    }
                    TextButton(onClick = { start(false) }, enabled = canChoose) {
                        Text(stringResource(SYMR.strings.library_duplicates_skip_download))
                    }
                }
            }
            else -> ScanProgress(FindLibraryDuplicates.Progress(FindLibraryDuplicates.Stage.PREPARING))
        }
    }

    val pendingMerge = requestedMerge
    if (pendingMerge != null) {
        AlertDialog(
            onDismissRequest = { requestedMerge = null },
            title = { Text(stringResource(SYMR.strings.merge)) },
            text = {
                Text(stringResource(SYMR.strings.library_duplicates_merge_confirm, pendingMerge.titles.size))
            },
            confirmButton = {
                TextButton(onClick = { merge(pendingMerge) }) {
                    Text(stringResource(SYMR.strings.merge))
                }
            },
            dismissButton = {
                TextButton(onClick = { requestedMerge = null }) {
                    Text(stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ScanProgress(
    progress: FindLibraryDuplicates.Progress,
    label: String = stringResource(SYMR.strings.library_duplicates_preparing),
) {
    ScanMessage(label)
    val modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    if (progress.total > 0) {
        LinearProgressIndicator(progress = { (progress.completed.toDouble() / progress.total).toFloat() }, modifier = modifier)
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
}

@Composable
private fun ScanAgain(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(stringResource(SYMR.strings.library_duplicates_scan_again))
    }
}

@Composable
private fun ScanMessage(message: String) {
    Text(
        text = message,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun DuplicateGroup(
    group: FindLibraryDuplicates.Group,
    sourceLabels: Map<Long, String>,
    onOpenManga: (Long) -> Unit,
    onRemove: (FindLibraryDuplicates.Title) -> Unit,
    onMerge: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(
                        text = pluralStringResource(SYMR.plurals.library_duplicates_group, group.titles.size, group.titles.size),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = group.reasons.joinToStringForDisplay(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = onMerge) {
                    Icon(
                        imageVector = SYMaterialSymbols.AutoMirroredRounded.CallMerge,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = stringResource(SYMR.strings.merge), modifier = Modifier.padding(start = 8.dp))
                }
            }
            HorizontalDivider()
            group.titles.forEachIndexed { index, title ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 12.dp))
                DuplicateTitle(
                    title = title,
                    sourceLabel = sourceLabels.getValue(title.source),
                    onOpenManga = { onOpenManga(title.id) },
                    onRemove = { onRemove(title) },
                )
            }
        }
    }
}

@Composable
private fun DuplicateTitle(
    title: FindLibraryDuplicates.Title,
    sourceLabel: String,
    onOpenManga: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpenManga)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MangaCover.Book(title.cachedCoverPath?.let(::File), modifier = Modifier.width(40.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (title.starred) {
                    Icon(
                        imageVector = SYMaterialSymbols.RoundedFilled.Star,
                        contentDescription = stringResource(SYMR.strings.favourites_starred),
                        modifier = Modifier.size(16.dp),
                        tint = favouritesGold(),
                    )
                }
                if (title.hasDownloads) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Download,
                        contentDescription = stringResource(MR.strings.label_downloaded),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = MaterialSymbols.RoundedFilled.Favorite,
                contentDescription = stringResource(SYMR.strings.library_duplicates_remove),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun List<FindLibraryDuplicates.Reason>.joinToStringForDisplay(): String {
    val labels = map { reason ->
        val resource = when (reason) {
            FindLibraryDuplicates.Reason.TRACKER -> SYMR.strings.library_duplicates_reason_tracker
            FindLibraryDuplicates.Reason.COVER -> SYMR.strings.library_duplicates_reason_cover
            FindLibraryDuplicates.Reason.TITLE -> SYMR.strings.library_duplicates_reason_title
            FindLibraryDuplicates.Reason.CREDIT -> SYMR.strings.library_duplicates_reason_credit
            FindLibraryDuplicates.Reason.DESCRIPTION -> SYMR.strings.library_duplicates_reason_description
        }
        stringResource(resource)
    }
    return labels.joinToString(" · ")
}
