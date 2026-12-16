package eu.kanade.tachiyomi.ui.favourites

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.BaseSortItem
import tachiyomi.presentation.core.components.RadioItem
import tachiyomi.presentation.core.components.SortItem
import tachiyomi.presentation.core.i18n.stringResource

/**
 * SY-specific file
 */
@Composable
internal fun FavouritesSettingsDialog(
    sort: FavouritesSort,
    descending: Boolean,
    display: FavouritesDisplay,
    showVisitsSort: Boolean = false,
    onSortSelected: (FavouritesSort) -> Unit,
    onDirectionToggled: () -> Unit,
    onReshuffled: () -> Unit,
    onDisplaySelected: (FavouritesDisplay) -> Unit,
    onDismissRequest: () -> Unit,
) {
    TabbedDialog(
        onDismissRequest = onDismissRequest,
        tabTitles = listOf(stringResource(MR.strings.action_sort), stringResource(MR.strings.action_display)),
    ) { page ->
        Column(
            modifier = Modifier
                .padding(vertical = TabbedDialogPaddings.Vertical)
                .verticalScroll(rememberScrollState()),
        ) {
            if (page == 0) {
                SortItem(
                    label = stringResource(MR.strings.action_sort_alpha),
                    sortDescending = descending.takeIf { sort == FavouritesSort.NAME },
                    onClick = {
                        if (sort == FavouritesSort.NAME) onDirectionToggled() else onSortSelected(FavouritesSort.NAME)
                    },
                )
                SortItem(
                    label = stringResource(SYMR.strings.favourites_sort_manga_count),
                    sortDescending = descending.takeIf { sort == FavouritesSort.MANGA_COUNT },
                    onClick = {
                        if (sort == FavouritesSort.MANGA_COUNT) {
                            onDirectionToggled()
                        } else {
                            onSortSelected(FavouritesSort.MANGA_COUNT)
                        }
                    },
                )
                if (showVisitsSort) {
                    SortItem(
                        label = stringResource(SYMR.strings.favourites_sort_visits),
                        sortDescending = descending.takeIf { sort == FavouritesSort.VISITS },
                        onClick = {
                            if (sort == FavouritesSort.VISITS) {
                                onDirectionToggled()
                            } else {
                                onSortSelected(FavouritesSort.VISITS)
                            }
                        },
                    )
                }
                BaseSortItem(
                    label = stringResource(MR.strings.action_sort_random),
                    icon = MaterialSymbols.Rounded.Refresh.takeIf { sort == FavouritesSort.RANDOM },
                    onClick = {
                        if (sort == FavouritesSort.RANDOM) onReshuffled() else onSortSelected(FavouritesSort.RANDOM)
                    },
                )
            } else {
                RadioItem(
                    label = stringResource(MR.strings.action_display_list),
                    selected = display == FavouritesDisplay.LIST,
                    onClick = { onDisplaySelected(FavouritesDisplay.LIST) },
                )
                RadioItem(
                    label = stringResource(SYMR.strings.favourites_display_covers),
                    selected = display == FavouritesDisplay.PREVIEWS,
                    onClick = { onDisplaySelected(FavouritesDisplay.PREVIEWS) },
                )
            }
        }
    }
}
