package com.copper.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.LocalMoneyColors
import com.copper.core.designsystem.TransactionRow
import com.copper.core.designsystem.categoryName
import com.copper.core.designsystem.style
import com.copper.core.feature.AppNavigator
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Bill
import com.copper.core.model.BillStatus
import com.copper.core.model.CategorySpend
import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Totals
import com.copper.core.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM", IndianEnglish)

@Composable
internal fun HomeRoute(navigator: AppNavigator, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.checkAccess()
        onPauseOrDispose { }
    }
    Box(Modifier.fillMaxSize()) {
        state?.let {
            HomeScreen(
                state = it,
                zone = viewModel.zone,
                onOpen = { id -> navigator.openTransactionEditor(id) },
                onSeeAll = navigator::openTransactions,
                onSort = { navigator.open(SharedRoutes.SORT_PAYMENTS) },
                onSpending = { navigator.open(SharedRoutes.SPENDING) },
                onBudgets = { navigator.open(SharedRoutes.BUDGETS) },
                onBills = { navigator.open(SharedRoutes.BILLS) },
                onLending = { navigator.open(SharedRoutes.LENDING) },
            )
        }
        FloatingActionButton(
            onClick = { navigator.openTransactionEditor(null) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.home_add))
        }
    }
}

@Composable
internal fun HomeScreen(
    state: HomeState,
    zone: ZoneId,
    onOpen: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onSort: () -> Unit,
    onSpending: () -> Unit,
    onBudgets: () -> Unit,
    onBills: () -> Unit,
    onLending: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        // Room below the last row so the + button never covers it.
        contentPadding = PaddingValues(top = 32.dp, bottom = 96.dp),
    ) {
        item(key = "totals") { Totals(state.totals, state.cashInHand) }

        if (state.toSort > 0) {
            item(key = "sort") {
                LinkCard(
                    text = pluralStringResource(R.plurals.home_to_sort, state.toSort, state.toSort),
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onSort,
                )
            }
        }

        if (state.showBudgetsLink) {
            item(key = "budgets") {
                LinkCard(stringResource(R.string.home_budgets), MaterialTheme.colorScheme.surfaceContainerHigh, onBudgets)
            }
        }

        if (state.showBillsLink) {
            item(key = "bills") {
                LinkCard(billsText(state), MaterialTheme.colorScheme.surfaceContainerHigh, onBills)
            }
        }

        state.lending?.let { lending ->
            item(key = "lending") {
                val container = if (lending.toAnswer > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                LinkCard(stringResource(R.string.home_lending), container, onLending, lendingDetail(lending))
            }
        }

        // The link stays when this month is still empty, so earlier months can be opened from the 1st.
        if (state.topCategories.isNotEmpty() || state.showSpendingLink) {
            item(key = "where-title") { WhereItWentTitle(onSpending.takeIf { state.showSpendingLink }) }
        }
        if (state.topCategories.isNotEmpty()) {
            val largest = state.topCategories.first().spent.paise.toFloat()
            items(state.topCategories, key = { "cat-${it.categoryId}" }) { spend ->
                CategoryBar(spend, state, fraction = spend.spent.paise / largest)
            }
        }

        if (state.recent.isEmpty()) {
            item(key = "empty") { Empty() }
            return@LazyColumn
        }

        item(key = "recent-title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 12.dp, top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.home_recent), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSeeAll) { Text(stringResource(R.string.home_see_all)) }
            }
        }
        items(state.recent, key = { it.id }) { transaction ->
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

@Composable
private fun Totals(totals: Totals, cashInHand: Money?) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(R.string.home_spent_this_month),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = totals.spent.format(), style = AmountType.Large)
        Text(
            text = stringResource(R.string.home_received),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = stringResource(R.string.home_credit_amount, totals.received.format()),
            style = AmountType.Medium,
            color = LocalMoneyColors.current.credit,
        )
        // Not a monthly figure: what should be in your wallet, from every cash entry ever.
        if (cashInHand != null) {
            Text(
                text = stringResource(R.string.home_cash_in_hand),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(text = cashInHand.format(), style = AmountType.Medium)
        }
    }
}

/** "Bills", with the next one and its date once there is one. */
@Composable
private fun billsText(state: HomeState): String {
    val next = state.nextBill ?: return stringResource(R.string.home_bills)
    val late = !next.isPaid && next.nextDue.isBefore(state.today)
    return stringResource(if (late) R.string.home_bills_late else R.string.home_bills_next, next.bill.name, DAY.format(next.nextDue))
}

/** A question comes first; otherwise both totals, or nothing when all is settled. */
@Composable
private fun lendingDetail(lending: LendingSummary): String? {
    if (lending.toAnswer > 0) return pluralStringResource(R.plurals.home_lending_answer, lending.toAnswer, lending.toAnswer)
    val owed = lending.owedToYou.takeIf { it > Money.ZERO }?.let { stringResource(R.string.home_lending_owed, it.format()) }
    val owing = lending.youOwe.takeIf { it > Money.ZERO }?.let { stringResource(R.string.home_lending_owing, it.format()) }
    return listOfNotNull(owed, owing).joinToString("\n").ifEmpty { null }
}

/** A line that opens another screen: payments to sort (the list below is only right once they are), budgets, bills or people. */
@Composable
private fun LinkCard(text: String, container: Color, onClick: () -> Unit, detail: String? = null) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = container),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = text, style = MaterialTheme.typography.titleMedium)
                if (detail != null) Text(text = detail, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** "Where it went", with a link to other months and the year unless [onOpen] is null. */
@Composable
private fun WhereItWentTitle(onOpen: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 24.dp, bottom = 4.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.home_where_it_went), style = MaterialTheme.typography.titleMedium)
        if (onOpen != null) TextButton(onClick = onOpen) { Text(stringResource(R.string.home_by_month_and_year)) }
    }
}

@Composable
private fun CategoryBar(spend: CategorySpend, state: HomeState, fraction: Float) {
    val category = spend.categoryId?.let(state.categories::get)
    val colour = category?.default?.style?.color ?: MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CategoryIcon(category)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(categoryName(category), style = MaterialTheme.typography.bodyLarge)
                Text(spend.spent.format(), style = AmountType.Small)
            }
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                color = colour,
                trackColor = colour.copy(alpha = 0.14f),
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Empty() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 96.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private val previewState = run {
    val categories = DefaultCategory.entries.map { it.toCategory() }.associateBy { it.id }
    val accounts = DefaultAccount.entries.map { it.toAccount() }.associateBy { it.id }
    val recent = listOf(
        Transaction(1, Money(340_00), Direction.DEBIT, DefaultAccount.CASH.id, DefaultCategory.GROCERIES.id, Instant.parse("2026-12-21T04:00:00Z"), merchant = "Ramesh Kirana"),
        Transaction(2, Money(50_000_00), Direction.CREDIT, DefaultAccount.KOTAK.id, DefaultCategory.SALARY.id, Instant.parse("2026-12-20T04:00:00Z")),
        Transaction(3, Money(249_50), Direction.DEBIT, DefaultAccount.JUPITER.id, DefaultCategory.FOOD.id, Instant.parse("2026-12-19T14:00:00Z"), merchant = "Swiggy"),
    )
    HomeState(
        month = YearMonth.of(2026, 12),
        totals = Totals(spent = Money(589_50), received = Money(50_000_00)),
        topCategories = listOf(CategorySpend(DefaultCategory.GROCERIES.id, Money(340_00)), CategorySpend(DefaultCategory.FOOD.id, Money(249_50))),
        recent = recent,
        accounts = accounts,
        categories = categories,
        cashInHand = Money(1_230_00),
        toSort = 12,
        showSpendingLink = true,
        showBudgetsLink = true,
        showBillsLink = true,
        nextBill = BillStatus(Bill(1, "Rent", Money(10_000_00), from = YearMonth.of(2027, 1), dueDay = 5), YearMonth.of(2027, 1), null),
        lending = LendingSummary(owedToYou = Money(1_200_00), youOwe = Money(250_00), toAnswer = 0),
        today = LocalDate.of(2026, 12, 21),
    )
}

@Preview(heightDp = 900)
@Composable
private fun HomeLight() = CopperTheme(darkTheme = false) {
    Surface { HomeScreen(previewState, ZoneId.of("Asia/Kolkata"), {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(heightDp = 900)
@Composable
private fun HomeDark() = CopperTheme(darkTheme = true) {
    Surface { HomeScreen(previewState, ZoneId.of("Asia/Kolkata"), {}, {}, {}, {}, {}, {}, {}) }
}
