package io.github.alessiosiriano.scontrini.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceViewModel
import io.github.alessiosiriano.scontrini.ui.statistics.toMonthYearLabel
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors
import kotlinx.coroutines.launch

/** Start screen: the saved receipts and the button to add one; everything else is in the side menu. */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    space: PhotoSpaceViewModel,
    versionName: String,
    onAdd: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
) {
    val months by viewModel.months.collectAsStateWithLifecycle()
    val photoSpace by space.space.collectAsStateWithLifecycle()
    // Measured again whenever the list changes and whenever Home comes back on screen.
    LaunchedEffect(months) { space.refresh() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = drawerState,
        // Opened by its button only: a swipe from the edge is Android's "back".
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            HomeDrawer(
                drawerState = drawerState,
                space = photoSpace,
                versionName = versionName,
                onOpen = { section ->
                    scope.launch {
                        // Closed first, or it would still be open when coming back to Home.
                        drawerState.close()
                        section?.let(onOpenSection)
                    }
                },
            )
        },
    ) {
        HomeContent(
            months = months,
            photosOverLimit = photoSpace?.overLimit == true,
            onOpenMenu = { scope.launch { drawerState.open() } },
            onAdd = onAdd,
            onOpenReceipt = onOpenReceipt,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    months: List<ReceiptMonth>?,
    photosOverLimit: Boolean,
    onOpenMenu: () -> Unit,
    onAdd: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // Darker than the cards, so that each receipt stands out.
        containerColor = MaterialTheme.colorScheme.surfaceDim,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_receipts), fontWeight = FontWeight.Bold) },
                navigationIcon = { MenuButton(warning = photosOverLimit, onClick = onOpenMenu) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceDim),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.home_add)) },
                // Screen readers skip the text of this button and read its icon.
                icon = { Icon(painterResource(R.drawable.ic_camera), stringResource(R.string.camera_title)) },
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            // The last receipt can scroll above the button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                months == null -> item { Loading() }
                months.isEmpty() -> item { Empty() }
                else -> months.forEach { month -> monthItems(month, onOpenReceipt) }
            }
        }
    }
}

/** Opens the side menu; a dot says that a warning waits there. */
@Composable
private fun MenuButton(
    warning: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(if (warning) R.string.home_menu_warning else R.string.home_menu)
    IconButton(onClick = onClick) {
        BadgedBox(badge = { if (warning) Badge(containerColor = LocalStateColors.current.warningDot) }) {
            Icon(painter = painterResource(R.drawable.ic_menu), contentDescription = description)
        }
    }
}

private fun LazyListScope.monthItems(
    month: ReceiptMonth,
    onOpenReceipt: (Long) -> Unit,
) {
    item(key = "month-${month.month}") { MonthBand(month) }
    items(month.receipts, key = { it.id }) { receipt ->
        ReceiptCard(receipt = receipt, onClick = { onOpenReceipt(receipt.id) })
    }
}

/** Month and what was spent in it, on a band that stands out from the receipts below. */
@Composable
private fun MonthBand(month: ReceiptMonth) {
    val locale = LocalConfiguration.current.locales[0]
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(14.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .semantics(mergeDescendants = true) { heading() },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = month.month.toMonthYearLabel(locale),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = euro(month.total),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun Empty() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(stringResource(R.string.home_empty), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.home_description), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Loading() {
    val description = stringResource(R.string.loading)
    CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
}
