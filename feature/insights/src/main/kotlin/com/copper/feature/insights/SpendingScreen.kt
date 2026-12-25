package com.copper.feature.insights

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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
import com.copper.core.model.Category
import com.copper.core.model.CategorySpend
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Money
import com.copper.core.model.Totals
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", IndianEnglish)
private val MONTH_NAME = DateTimeFormatter.ofPattern("MMMM", IndianEnglish)
private const val TOP_PAYEES = 5
private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM", IndianEnglish)

@Composable
internal fun SpendingRoute(navigator: AppNavigator, viewModel: SpendingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // From one category or payee, back returns to everything first.
    BackHandler(enabled = state?.chosen != null) { viewModel.choose(null) }
    state?.let { s ->
        SpendingScreen(
            state = s,
            zone = viewModel.zone,
            onBack = { if (s.chosen != null) viewModel.choose(null) else navigator.back() },
            onMonthView = viewModel::showMonth,
            onThreeMonthsView = viewModel::showThreeMonths,
            onYearView = viewModel::showYear,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onMonth = viewModel::open,
            onCategory = { viewModel.choose(ChosenCategory(it)) },
            onPayee = { viewModel.choose(ChosenPayee(it.key, it.name)) },
            onOpen = { navigator.openTransactionEditor(it) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpendingScreen(
    state: SpendingState,
    zone: ZoneId,
    onBack: () -> Unit,
    onMonthView: () -> Unit,
    onThreeMonthsView: () -> Unit,
    onYearView: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMonth: (YearMonth) -> Unit,
    onCategory: (Long?) -> Unit,
    onPayee: (PayeeSpend) -> Unit,
    onOpen: (Long) -> Unit,
) {
    val chosenCategory = (state.chosen as? ChosenCategory)?.categoryId?.let(state.categories::get)
    // The full list keeps its own place, so back returns to where you were; what you tap starts at its top.
    val allScroll = rememberLazyListState()
    val chosenScroll = key(state.chosen) { rememberLazyListState() }
    var allPayees by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = when (state.chosen) {
                        null -> stringResource(R.string.insights_title)
                        is ChosenCategory -> categoryName(chosenCategory)
                        is ChosenPayee -> state.chosen.name
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.insights_back))
                }
            },
        )
        LazyColumn(
            state = if (state.chosen == null) allScroll else chosenScroll,
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "period") { PeriodPicker(state, onMonthView, onThreeMonthsView, onYearView, onPrevious, onNext) }
            item(key = "totals") { TotalsRow(state.totals, showReceived = state.chosen == null) }
            state.comparison?.let { comparison ->
                val before = if (state.chosen is ChosenCategory) comparison.spentOn(state.chosen.categoryId) else comparison.spent
                item(key = "comparison") { ComparisonLine(state.totals.spent, before, comparison.days) }
            }

            if (state.totals.spent == Money.ZERO) {
                item(key = "none") {
                    Text(
                        text = stringResource(R.string.insights_none),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
                return@LazyColumn
            }

            if (state.byCategory.isNotEmpty()) {
                item(key = "categories") { SectionTitle(stringResource(R.string.insights_categories)) }
                val largest = state.byCategory.first().spent
                items(state.byCategory, key = { "category-${it.categoryId}" }) { spend ->
                    CategoryRow(
                        spend = spend,
                        category = spend.categoryId?.let(state.categories::get),
                        largest = largest,
                        total = state.totals.spent,
                        comparison = state.comparison,
                        onClick = { onCategory(spend.categoryId) },
                    )
                }
            }

            if (state.byPayee.isNotEmpty()) {
                item(key = "payees") { SectionTitle(stringResource(R.string.insights_payees)) }
                val largest = state.byPayee.first().spent
                val shown = if (allPayees) state.byPayee else state.byPayee.take(TOP_PAYEES)
                items(shown, key = { "payee-${it.key}" }) { payee ->
                    val category = payee.categoryId?.let(state.categories::get)
                    BarRow(
                        amount = payee.spent,
                        largest = largest,
                        colour = category.barColour(),
                        onClick = { onPayee(payee) },
                        icon = { CategoryIcon(category) },
                        note = pluralStringResource(R.plurals.insights_payee_payments, payee.payments, payee.payments),
                    ) {
                        Text(
                            text = payee.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (state.byPayee.size > TOP_PAYEES) {
                    item(key = "payees-more") {
                        TextButton(onClick = { allPayees = !allPayees }, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                if (allPayees) {
                                    stringResource(R.string.insights_payees_fewer)
                                } else {
                                    stringResource(R.string.insights_payees_all, state.byPayee.size)
                                },
                            )
                        }
                    }
                }
            }

            if (state.byMonth.isNotEmpty()) {
                item(key = "months") { SectionTitle(stringResource(R.string.insights_months)) }
                val largest = state.byMonth.maxOf { it.spent }
                items(state.byMonth, key = { "month-${it.month}" }) { month ->
                    BarRow(
                        amount = month.spent,
                        largest = largest,
                        colour = if (state.chosen is ChosenCategory) chosenCategory.barColour() else MaterialTheme.colorScheme.primary,
                        onClick = { onMonth(month.month) },
                    ) {
                        Text(MONTH_NAME.format(month.month), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }

            if (state.days.isNotEmpty()) {
                item(key = "payments") { SectionTitle(stringResource(R.string.insights_payments)) }
            }
            state.days.forEach { day ->
                item(key = "day-${day.date}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(DAY.format(day.date), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(day.spent.format(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(
    state: SpendingState,
    onMonthView: () -> Unit,
    onThreeMonthsView: () -> Unit,
    onYearView: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val period = state.period
    Column(Modifier.padding(horizontal = 8.dp)) {
        SingleChoiceSegmentedButtonRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SegmentedButton(
                selected = period is SpendingPeriod.Month,
                onClick = onMonthView,
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
            ) { Text(stringResource(R.string.insights_month)) }
            SegmentedButton(
                selected = period is SpendingPeriod.ThreeMonths,
                onClick = onThreeMonthsView,
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
            ) { Text(stringResource(R.string.insights_three_months), maxLines = 1) }
            SegmentedButton(
                selected = period is SpendingPeriod.Year,
                onClick = onYearView,
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
            ) { Text(stringResource(R.string.insights_year)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.insights_previous))
            }
            Text(
                text = when (period) {
                    is SpendingPeriod.Month -> MONTH.format(period.month)
                    is SpendingPeriod.ThreeMonths -> period.label()
                    is SpendingPeriod.Year -> period.year.toString()
                },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onNext, enabled = state.hasNext) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.insights_next))
            }
        }
    }
}

/** "October – December 2026"; both years are named when they differ. */
@Composable
private fun SpendingPeriod.ThreeMonths.label(): String {
    val start = YearMonth.from(first)
    return stringResource(
        R.string.insights_period_range,
        (if (start.year == last.year) MONTH_NAME else MONTH).format(start),
        MONTH.format(last),
    )
}

@Composable
private fun TotalsRow(totals: Totals, showReceived: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(stringResource(R.string.insights_spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(totals.spent.format(), style = AmountType.Medium)
        }
        if (showReceived) {
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.insights_received), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = stringResource(R.string.insights_credit_amount, totals.received.format()),
                    style = AmountType.Medium,
                    color = LocalMoneyColors.current.credit,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun CategoryRow(
    spend: CategorySpend,
    category: Category?,
    largest: Money,
    total: Money,
    comparison: Comparison?,
    onClick: () -> Unit,
) {
    val percent = percentOf(spend.spent, total)
    BarRow(
        amount = spend.spent,
        largest = largest,
        colour = category.barColour(),
        onClick = onClick,
        icon = { CategoryIcon(category) },
        note = comparison?.let { categoryChange(spend.spent, it.spentOn(spend.categoryId), it.days) },
    ) {
        Text(
            text = categoryName(category),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (spend.spent > Money.ZERO) {
            Text(
                text = if (percent == 0) stringResource(R.string.insights_percent_small) else stringResource(R.string.insights_percent, percent),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "₹500 more than 1–10 November": the total against the days it is compared with. */
@Composable
private fun ComparisonLine(now: Money, before: Money, days: EarlierDays) {
    val change = now.paise - before.paise
    Text(
        text = when {
            change > 0 -> stringResource(R.string.insights_more_than, Money(change).format(), days.label())
            change < 0 -> stringResource(R.string.insights_less_than, Money(-change).format(), days.label())
            else -> stringResource(R.string.insights_same_as, days.label())
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

@Composable
private fun categoryChange(now: Money, before: Money, days: EarlierDays): String {
    val change = now.paise - before.paise
    return when {
        before == Money.ZERO -> stringResource(R.string.insights_none_before, days.label())
        change > 0 -> stringResource(R.string.insights_more, Money(change).format())
        change < 0 -> stringResource(R.string.insights_less, Money(-change).format())
        else -> stringResource(R.string.insights_same)
    }
}

/** "November" for a whole month, otherwise "1–10 November". */
@Composable
private fun EarlierDays.label(): String {
    val name = MONTH_NAME.format(month)
    return when {
        wholeMonth -> name
        lastDay == 1 -> stringResource(R.string.insights_first_day, name)
        else -> stringResource(R.string.insights_first_days, lastDay, name)
    }
}

/** A line with an amount and a bar as long as its share of the [largest] one. */
@Composable
private fun BarRow(
    amount: Money,
    largest: Money,
    colour: Color,
    onClick: () -> Unit,
    icon: (@Composable () -> Unit)? = null,
    note: String? = null,
    label: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        icon?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                label()
                Text(amount.format(), style = AmountType.Small)
            }
            LinearProgressIndicator(
                progress = { if (largest <= Money.ZERO) 0f else (amount.paise.toFloat() / largest.paise).coerceIn(0f, 1f) },
                color = colour,
                trackColor = colour.copy(alpha = 0.14f),
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Category?.barColour(): Color = this?.default?.style?.color ?: MaterialTheme.colorScheme.onSurfaceVariant

private val previewState = SpendingState(
    period = SpendingPeriod.Year(2026),
    hasNext = false,
    chosen = null,
    totals = Totals(spent = Money(86_400_00), received = Money(1_20_000_00)),
    comparison = null,
    byCategory = listOf(
        CategorySpend(DefaultCategory.GROCERIES.id, Money(48_000_00)),
        CategorySpend(DefaultCategory.FOOD.id, Money(38_100_00)),
        CategorySpend(null, Money(300_00)),
    ),
    byPayee = listOf(
        PayeeSpend("ramesh kirana", "Ramesh Kirana", Money(31_000_00), 24, DefaultCategory.GROCERIES.id),
        PayeeSpend("swiggy", "Swiggy", Money(12_400_00), 1, DefaultCategory.FOOD.id),
    ),
    byMonth = listOf(MonthSpend(YearMonth.of(2026, 1), Money(40_000_00)), MonthSpend(YearMonth.of(2026, 2), Money(46_400_00))),
    days = emptyList(),
    accounts = emptyMap(),
    categories = DefaultCategory.entries.map { it.toCategory() }.associateBy { it.id },
)

@Composable
private fun SpendingPreview(darkTheme: Boolean) = CopperTheme(darkTheme) {
    Surface { SpendingScreen(previewState, ZoneId.of("Asia/Kolkata"), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(heightDp = 900)
@Composable
private fun SpendingLight() = SpendingPreview(darkTheme = false)

private val previewMonth = previewState.copy(
    period = SpendingPeriod.Month(YearMonth.of(2026, 12)),
    comparison = Comparison(
        days = EarlierDays(YearMonth.of(2026, 11), 10),
        spent = Money(80_000_00),
        byCategory = mapOf(DefaultCategory.GROCERIES.id to Money(50_000_00), DefaultCategory.FOOD.id to Money(30_000_00)),
    ),
    byMonth = emptyList(),
)

@Preview(heightDp = 700)
@Composable
private fun SpendingMonthCompared() = CopperTheme(false) {
    Surface { SpendingScreen(previewMonth, ZoneId.of("Asia/Kolkata"), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(heightDp = 900)
@Composable
private fun SpendingDark() = SpendingPreview(darkTheme = true)
