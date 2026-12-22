package io.github.alessiosiriano.scontrini.ui.home

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.ui.category.categoryColors
import io.github.alessiosiriano.scontrini.ui.category.toColor
import io.github.alessiosiriano.scontrini.ui.common.WarningPill
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors

/** The side menu. [onOpen] closes it and opens the section; null only closes it. */
@Composable
internal fun HomeDrawer(
    drawerState: DrawerState,
    space: PhotoSpace?,
    versionName: String,
    onOpen: (HomeSection?) -> Unit,
) {
    ModalDrawerSheet(drawerState = drawerState, drawerContainerColor = MaterialTheme.colorScheme.surface) {
        // Scrolls when it does not fit (large font, phone on its side).
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.home_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp).semantics { heading() },
            )
            NavigationDrawerItem(
                icon = { EntryIcon(R.drawable.ic_receipt, null) },
                label = { Text(stringResource(R.string.home_receipts)) },
                selected = true,
                onClick = { onOpen(null) },
            )
            HomeSection.entries.forEach { entry ->
                if (entry.startsGroup) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                NavigationDrawerItem(
                    icon = { EntryIcon(entry.icon, entry.color) },
                    label = { EntryLabel(entry, space) },
                    selected = false,
                    colors =
                        NavigationDrawerItemDefaults.colors(
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    onClick = { onOpen(entry) },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text =
                    stringResource(R.string.home_offline) + "\n" + stringResource(R.string.home_version, versionName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

/** The name of the entry; under "Backup e ripristino" also the warning on the space of photos (scelta D1). */
@Composable
private fun EntryLabel(
    entry: HomeSection,
    space: PhotoSpace?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Text(stringResource(entry.label))
        if (entry == HomeSection.BACKUP && space?.overLimit == true) {
            val used = Formatter.formatShortFileSize(LocalContext.current, space.usedBytes)
            WarningPill(stringResource(R.string.home_photos_space, used))
        }
    }
}

@Composable
private fun EntryIcon(
    @DrawableRes icon: Int,
    color: Int?,
) {
    val dark = LocalStateColors.current.dark
    val shades = remember(color, dark) { color?.let { categoryColors(it, dark) } }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(40.dp)
                .background(shades?.tile?.toColor() ?: MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = shades?.text?.toColor() ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}
