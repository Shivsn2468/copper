package com.copper.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.LocalMoneyColors
import com.copper.core.designsystem.TransactionRow
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.SharedRoutes
import java.time.format.DateTimeFormatter

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", IndianEnglish)
private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM", IndianEnglish)

@Composable
internal fun TransactionsRoute(navigator: AppNavigator, viewModel: TransactionsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val showSearch by viewModel.showSearch.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        state?.let { s ->
            TransactionsScreen(
                state = s,
                zone = viewModel.zone,
                onSearch = { navigator.open(SharedRoutes.SEARCH) }.takeIf { showSearch },
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onOpen = { navigator.openTransactionEditor(it) },
            )
        }
        FloatingActionButton(
            onClick = { navigator.openTransactionEditor(null) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.transactions_add))
        }
    }
}

@Composable
private fun TransactionsScreen(
    state: MonthListState,
    zone: java.time.ZoneId,
    onSearch: (() -> Unit)?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpen: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Room below the last row so the + button never covers it.
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = "header") {
            if (onSearch != null) TitleWithSearch(onSearch)
            MonthHeader(state, onPrevious, onNext)
        }
        if (state.days.isEmpty()) {
            item(key = "empty") { EmptyMonth() }
        }
        state.days.forEach { day ->
            item(key = "day-${day.date}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(DAY.format(day.date), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (day.spent.paise > 0) {
                        Text(day.spent.format(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(day.transactions, key = { it.id }) { transaction ->
                TransactionRow(
                    transaction = transaction,
                    category = transaction.categoryId?.let(state.categories::get),
                    accountName = state.accounts[transaction.accountId]?.name.orEmpty(),
                    zone = zone,
                    onClick = { onOpen(transaction.id) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun TitleWithSearch(onSearch: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 8.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.transactions_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onSearch) {
            Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.transactions_search))
        }
    }
}

@Composable
private fun MonthHeader(state: MonthListState, onPrevious: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.padding(horizontal = 8.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.transactions_previous_month))
            }
            Text(
                text = MONTH.format(state.month),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onNext, enabled = !state.isCurrentMonth) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.transactions_next_month))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(stringResource(R.string.transactions_spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(state.totals.spent.format(), style = AmountType.Medium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.transactions_received), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("+" + state.totals.received.format(), style = AmountType.Medium, color = LocalMoneyColors.current.credit)
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun EmptyMonth() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 64.dp, start = 32.dp, end = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ReceiptLong,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Text(stringResource(R.string.transactions_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.transactions_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
