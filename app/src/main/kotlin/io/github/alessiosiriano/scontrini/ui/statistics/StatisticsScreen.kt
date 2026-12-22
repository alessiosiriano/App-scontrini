package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.statistics.CategoryRef
import io.github.alessiosiriano.scontrini.core.statistics.SpendingSummary
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors

/** Spending by month, category, store and product over a period chosen by the user (M5). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel,
    productCorrection: ProductCorrectionViewModel,
    onBack: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val detail = state?.detail
    BackHandler(enabled = detail != null) { viewModel.closeDetail() }
    val snackbarHostState = productCorrectionMessages(productCorrection, viewModel)
    val goBack = { if (detail != null) viewModel.closeDetail() else onBack() }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { StatsTopBar(detail?.detail, onBack = goBack) },
    ) { innerPadding ->
        // The charts keep their own scroll position while a detail is open; each detail starts from the top.
        val chartsList = rememberLazyListState()
        val listState = if (detail == null) chartsList else key(detail.detail) { rememberLazyListState() }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val current = state
            when {
                current == null -> {
                    item { Loading() }
                }

                detail != null -> {
                    detailItems(
                        content = detail,
                        period = period,
                        onOpenReceipt = onOpenReceipt,
                        onOpenProduct = { viewModel.openDetail(StatsDetail.OfProduct(it)) },
                        onEditProduct = productCorrection::open,
                    )
                }

                else -> {
                    item {
                        StatsPeriodPicker(
                            period = period,
                            today = viewModel.today(),
                            onSelect = viewModel::selectPeriod,
                            onShift = viewModel::shiftPeriod,
                        )
                    }
                    summaryItems(current, viewModel)
                }
            }
        }
    }
}

/** The title of the open detail, or of the charts, with the back arrow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsTopBar(
    detail: StatsDetail?,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = { Text(detail?.title() ?: stringResource(R.string.stats_title)) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
    )
}

private fun LazyListScope.summaryItems(
    state: StatisticsState,
    viewModel: StatisticsViewModel,
) {
    val summary = state.summary
    item { TotalCard(summary) }
    if (summary.toCheck.isNotEmpty()) {
        item { ToCheckCard(count = summary.toCheck.size, onOpen = { viewModel.openDetail(StatsDetail.ToCheck) }) }
    }
    if (summary.isEmpty) {
        item { Text(stringResource(R.string.stats_empty), style = MaterialTheme.typography.bodyLarge) }
        return
    }
    if (summary.months.size > 1) {
        item { SectionTitle(R.string.stats_by_month) }
        item { Text(stringResource(R.string.stats_by_month_hint), style = MaterialTheme.typography.bodySmall) }
        item { MonthChart(months = summary.months, onSelect = viewModel::selectMonth) }
    }
    categoryItems(summary, state.styles) { viewModel.openDetail(StatsDetail.OfCategory(it)) }
    storeItems(summary) { viewModel.openDetail(StatsDetail.OfStore(it)) }
    item {
        ProductsSection(summary = summary, onOpen = { viewModel.openDetail(StatsDetail.OfProduct(it)) })
    }
}

private fun LazyListScope.categoryItems(
    summary: SpendingSummary,
    styles: Map<Long, CategoryStyle>,
    onOpen: (CategoryRef?) -> Unit,
) {
    if (summary.categories.isEmpty()) return
    item { SectionTitle(R.string.stats_by_category) }
    val largest = summary.categories.first().amount
    val all = summary.categories.fold(EuroAmount.ZERO) { sum, bar -> sum + bar.amount }
    items(summary.categories, key = { "category-${it.key?.id}" }) { bar ->
        val lines = pluralStringResource(R.plurals.details_items_title, bar.count, bar.count)
        HorizontalBar(
            label = bar.key?.name ?: stringResource(R.string.item_category_unassigned),
            amount = bar.amount,
            largest = largest,
            detail = stringResource(R.string.stats_bar_detail, lines, share(bar.amount, all)),
            look = BarLook.OfCategory(bar.key?.let { styles[it.id] ?: CategoryStyle.fallback(it.id) }),
            onClick = { onOpen(bar.key) },
            onClickLabel = stringResource(R.string.stats_open_detail),
        )
    }
    if (summary.receiptDiscounts.cents != 0L) {
        item {
            Text(
                text = stringResource(R.string.stats_receipt_discounts, euro(summary.receiptDiscounts)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun LazyListScope.storeItems(
    summary: SpendingSummary,
    onOpen: (String?) -> Unit,
) {
    if (summary.stores.isEmpty()) return
    item { SectionTitle(R.string.stats_by_store) }
    val largest = summary.stores.first().amount
    items(summary.stores, key = { "store-${it.key}" }) { bar ->
        HorizontalBar(
            label = bar.key ?: stringResource(R.string.stats_store_unknown),
            amount = bar.amount,
            largest = largest,
            detail = pluralStringResource(R.plurals.stats_receipt_count, bar.count, bar.count),
            onClick = { onOpen(bar.key) },
            onClickLabel = stringResource(R.string.stats_open_detail),
        )
    }
}

@Composable
private fun TotalCard(summary: SpendingSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.stats_total, euro(summary.total)),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = pluralStringResource(R.plurals.stats_receipt_count, summary.receiptCount, summary.receiptCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Scelta E1: receipts to check are counted, and this warning lists them. */
@Composable
private fun ToCheckCard(
    count: Int,
    onOpen: () -> Unit,
) {
    val colors = LocalStateColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.warning, contentColor = colors.onWarning),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = pluralStringResource(R.plurals.stats_to_check, count, count),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = onOpen,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onWarning),
            ) { Text(stringResource(R.string.stats_to_check_open)) }
        }
    }
}

@Composable
fun SectionTitle(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun Loading() {
    val description = stringResource(R.string.loading)
    CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
}

/** "30%" of [all]; nothing to share out gives 0%. */
@Composable
private fun share(
    amount: EuroAmount,
    all: EuroAmount,
): String {
    val percent = if (all.cents <= 0) 0 else Math.round(amount.cents * PERCENT / all.cents).toInt()
    return stringResource(R.string.stats_share, percent)
}

private const val PERCENT = 100.0
