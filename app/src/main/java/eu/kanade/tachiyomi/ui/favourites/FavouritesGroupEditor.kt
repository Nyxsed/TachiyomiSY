package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.ArrowDownward
import mihon.icons.materialsymbols.rounded.ArrowUpward
import mihon.icons.materialsymbols.rounded.Close
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.i18n.stringResource

/**
 * SY-specific file
 */
@Composable
internal fun FavouritesGroupEditor(
    kind: FavouritesKind,
    data: FavouritesData,
    group: FavouritesLabel,
    onDismiss: () -> Unit,
    onOpenMember: (Member) -> Unit,
    onSave: (String, List<Member>, List<Member>, Boolean) -> Unit,
) {
    val isTagGroup = kind == FavouritesKind.TAGS
    var name by rememberSaveable { mutableStateOf(group.name) }
    var included by rememberSaveable { mutableStateOf(ArrayList(group.members.sortedBy { it.name.lowercase() })) }
    var excluded by rememberSaveable { mutableStateOf(ArrayList(group.excluded)) }
    var requireAll by rememberSaveable { mutableStateOf(group.requireAll) }
    var pickingExcluded by rememberSaveable { mutableStateOf<Boolean?>(null) }

    if (pickingExcluded != null) {
        val addToExcluded = pickingExcluded == true
        val selectedKeys = (included + excluded).mapTo(mutableSetOf()) { it.key }
        LabelPicker(
            title = stringResource(
                when {
                    addToExcluded -> SYMR.strings.favourites_add_excluded
                    isTagGroup -> SYMR.strings.favourites_add_tags
                    else -> SYMR.strings.favourites_add_authors
                },
            ),
            names = data.allLabels(kind).filterNot { Member(it).key in selectedKeys },
            added = data.addedLabels(kind),
            groups = if (isTagGroup) {
                data.referenceableGroups().filter { it.groupId != group.groupId && it.asMember.key !in selectedKeys }
            } else {
                null
            },
            onDismiss = { pickingExcluded = null },
            onAdd = {
                if (addToExcluded) {
                    excluded = ArrayList((excluded + it).sortedBy { member -> member.name.lowercase() })
                } else {
                    included = ArrayList((included + it).sortedBy { member -> member.name.lowercase() })
                }
                pickingExcluded = null
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (group.groupId == null) SYMR.strings.favourites_create_group else SYMR.strings.favourites_edit_group))
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(SYMR.strings.favourites_group_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isTagGroup) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !requireAll,
                            onClick = { requireAll = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_any))
                        }
                        SegmentedButton(
                            selected = requireAll,
                            onClick = { requireAll = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text(stringResource(SYMR.strings.favourites_all_labels))
                        }
                    }
                }
                Row {
                    TextButton(onClick = { pickingExcluded = false }) {
                        Text(stringResource(if (isTagGroup) SYMR.strings.favourites_add_included else MR.strings.action_add))
                    }
                    if (isTagGroup) {
                        TextButton(onClick = { pickingExcluded = true }) {
                            Text(stringResource(SYMR.strings.favourites_add_excluded))
                        }
                    }
                }
                FastScrollLazyColumn(Modifier.heightIn(min = 280.dp, max = 360.dp)) {
                    for ((isExcluded, members) in listOf(false to included, true to excluded)) {
                        if (isTagGroup && members.isNotEmpty()) {
                            item(key = isExcluded) {
                                Text(
                                    stringResource(if (isExcluded) SYMR.strings.favourites_excluded else SYMR.strings.favourites_included),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }
                        items(members, key = { it.key }) { member ->
                            val referenced = member.referencedGroupId?.let(data::tagGroup)
                            val missing = member.referencedGroupId != null && referenced == null
                            val shownMember = if (referenced == null) member else referenced.asMember
                            val onMove: (() -> Unit)? = if (isTagGroup) {
                                {
                                    if (isExcluded) {
                                        excluded = ArrayList(excluded - member)
                                        included = ArrayList((included + member).sortedBy { it.name.lowercase() })
                                    } else {
                                        included = ArrayList(included - member)
                                        excluded = ArrayList((excluded + member).sortedBy { it.name.lowercase() })
                                    }
                                }
                            } else {
                                null
                            }
                            GroupMemberRow(
                                member = if (missing) {
                                    stringResource(SYMR.strings.favourites_missing_group, member.name)
                                } else {
                                    shownMember.displayName()
                                },
                                count = data.memberCount(kind, member),
                                isExcluded = isExcluded,
                                canOpen = !missing,
                                onOpen = { onOpenMember(shownMember) },
                                onMove = onMove,
                                onRemove = {
                                    if (isExcluded) {
                                        excluded = ArrayList(excluded - member)
                                    } else {
                                        included = ArrayList(included - member)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = included.isNotEmpty() && name.isNotBlank(),
                onClick = { onSave(name.trim(), included, excluded, requireAll) },
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}

@Composable
private fun GroupMemberRow(
    member: String,
    count: Int,
    isExcluded: Boolean,
    canOpen: Boolean,
    onOpen: () -> Unit,
    onMove: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(member) },
        modifier = Modifier.clickable(enabled = canOpen, onClick = onOpen),
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(count.toString())
                if (onMove != null) {
                    IconButton(onClick = onMove) {
                        Icon(
                            if (isExcluded) MaterialSymbols.Rounded.ArrowUpward else MaterialSymbols.Rounded.ArrowDownward,
                            contentDescription = stringResource(
                                if (isExcluded) SYMR.strings.favourites_include_member else SYMR.strings.favourites_exclude_member,
                                member,
                            ),
                        )
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        MaterialSymbols.Rounded.Close,
                        contentDescription = stringResource(SYMR.strings.favourites_detach_member, member),
                    )
                }
            }
        },
    )
}
