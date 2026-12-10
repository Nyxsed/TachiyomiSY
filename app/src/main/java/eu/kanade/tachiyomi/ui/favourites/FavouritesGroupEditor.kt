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
import androidx.compose.material3.OutlinedTextField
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
import mihon.icons.materialsymbols.rounded.Close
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
    groups: List<FavouritesLabel>,
    onDismiss: () -> Unit,
    onOpenMember: (String) -> Unit,
    onSave: (String, List<String>) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(group.name) }
    var members by rememberSaveable { mutableStateOf(ArrayList(group.members)) }
    var choosingMembers by rememberSaveable { mutableStateOf(false) }
    var confirmingTransfer by rememberSaveable { mutableStateOf(false) }
    val transfers = groups
        .filter { it.groupId != null && it.groupId != group.groupId }
        .mapNotNull { other -> other.members.filter { it in members }.takeIf { it.isNotEmpty() }?.let { other.name to it } }

    if (choosingMembers) {
        LabelPicker(
            title = stringResource(
                if (kind == FavouritesKind.TAGS) SYMR.strings.favourites_add_tags else SYMR.strings.favourites_add_authors,
            ),
            names = (data.libraryLabels(kind) + group.members).distinct().filterNot { it in members },
            onDismiss = { choosingMembers = false },
            onAdd = {
                members = ArrayList((members + it).sortedBy(String::lowercase))
                choosingMembers = false
            },
        )
        return
    }

    if (confirmingTransfer) {
        AlertDialog(
            onDismissRequest = { confirmingTransfer = false },
            title = { Text(stringResource(SYMR.strings.favourites_move_members)) },
            text = {
                Text(
                    transfers.map { (groupName, names) ->
                        stringResource(SYMR.strings.favourites_move_members_from, names.joinToString(), groupName)
                    }.joinToString("\n"),
                )
            },
            confirmButton = {
                TextButton(onClick = { onSave(name.trim(), members) }) {
                    Text(stringResource(SYMR.strings.favourites_move_members))
                }
            },
            dismissButton = { TextButton(onClick = { confirmingTransfer = false }) { Text(stringResource(MR.strings.action_cancel)) } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SYMR.strings.favourites_edit_group)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(SYMR.strings.favourites_group_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { choosingMembers = true }) { Text(stringResource(MR.strings.action_add)) }
                FastScrollLazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(members, key = { it }) { member ->
                        ListItem(
                            headlineContent = { Text(member) },
                            modifier = Modifier.clickable { onOpenMember(member) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(data.labelCount(kind, member).toString())
                                    IconButton(onClick = { members = ArrayList(members - member) }) {
                                        Icon(
                                            MaterialSymbols.Rounded.Close,
                                            contentDescription = stringResource(SYMR.strings.favourites_detach_member, member),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = members.size < 2 || name.isNotBlank(),
                onClick = {
                    if (transfers.isNotEmpty()) confirmingTransfer = true else onSave(name.trim(), members)
                },
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}
