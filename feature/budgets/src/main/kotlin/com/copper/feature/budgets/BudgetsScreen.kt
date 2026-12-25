package com.copper.feature.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.categoryName
import com.copper.core.designsystem.style
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Budget
import com.copper.core.model.Category
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Money
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", IndianEnglish)
private val MONTH_NAME = DateTimeFormatter.ofPattern("MMMM", IndianEnglish)

/** No dialog, as a saved number; real ids and [Budget.OVERALL] are never negative. */
private const val NOTHING = -1L

@Composable
internal fun BudgetsRoute(navigator: AppNavigator, viewModel: BudgetsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let {
        BudgetsScreen(state = it, onBack = navigator::back, onSave = viewModel::save, onRemove = viewModel::remove)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetsScreen(
    state: BudgetsState,
    onBack: () -> Unit,
    onSave: (Long, Money, Boolean) -> Unit,
    onRemove: (Long) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(NOTHING) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.budgets_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.budgets_back))
                }
            },
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (state.budgets.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.budgets_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(R.string.budgets_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                item(key = "month") {
                    Text(
                        text = MONTH.format(state.month),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
            }
            items(state.budgets, key = { it.categoryId }) { budget ->
                BudgetRow(budget, state.categories[budget.categoryId], state.month, onClick = { editing = budget.categoryId })
            }
            if (state.available.isNotEmpty()) {
                item(key = "add") {
                    Button(onClick = { choosing = true }, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                        Text(stringResource(R.string.budgets_add))
                    }
                }
            }
        }
    }

    if (choosing) {
        ChooseDialog(
            state = state,
            onChosen = {
                choosing = false
                editing = it
            },
            onDismiss = { choosing = false },
        )
    }
    if (editing != NOTHING) {
        val id = editing
        EditDialog(
            name = budgetName(id, state.categories[id]),
            current = state.budgets.firstOrNull { it.categoryId == id },
            onSave = { limit, rollover ->
                editing = NOTHING
                onSave(id, limit, rollover)
            },
            onRemove = {
                editing = NOTHING
                onRemove(id)
            },
            onDismiss = { editing = NOTHING },
        )
    }
}

@Composable
private fun BudgetRow(budget: BudgetStatus, category: Category?, month: YearMonth, onClick: () -> Unit) {
    // Red only once the budget is over; until then the category keeps its own colour.
    val colour = when {
        budget.isOver -> MaterialTheme.colorScheme.error
        else -> category?.default?.style?.color ?: MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BudgetIcon(budget.categoryId, category)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = budgetName(budget.categoryId, category),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (budget.isOver) {
                        stringResource(R.string.budgets_over, Money(-budget.left.paise).format())
                    } else {
                        stringResource(R.string.budgets_left, budget.left.format())
                    },
                    style = AmountType.Small,
                    color = if (budget.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            LinearProgressIndicator(
                progress = { budget.used.coerceIn(0f, 1f) },
                color = colour,
                trackColor = colour.copy(alpha = 0.14f),
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.budgets_spent_of, budget.spent.format(), budget.available.format()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (budget.carried > Money.ZERO) {
                Text(
                    text = stringResource(R.string.budgets_carried, budget.carried.format(), MONTH_NAME.format(month.minusMonths(1))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun budgetName(categoryId: Long, category: Category?): String =
    if (categoryId == Budget.OVERALL) stringResource(R.string.budgets_overall) else categoryName(category)

@Composable
private fun BudgetIcon(categoryId: Long, category: Category?) {
    if (categoryId != Budget.OVERALL) {
        CategoryIcon(category)
        return
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ChooseDialog(state: BudgetsState, onChosen: (Long) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.budgets_choose)) },
        text = {
            LazyColumn {
                items(state.available, key = { it }) { id ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClick = { onChosen(id) })
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BudgetIcon(id, state.categories[id])
                        Text(budgetName(id, state.categories[id]), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.budgets_cancel)) } },
    )
}

@Composable
private fun EditDialog(
    name: String,
    current: BudgetStatus?,
    onSave: (Money, Boolean) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf(current?.limit?.toInput().orEmpty()) }
    var rollover by rememberSaveable { mutableStateOf(current?.rollover ?: false) }
    var showError by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.budgets_limit)) },
                    prefix = { Text("₹", style = AmountType.Medium) },
                    textStyle = AmountType.Medium,
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.budgets_limit_error)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = rollover, role = Role.Switch, onValueChange = { rollover = it }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.budgets_rollover), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.budgets_rollover_detail), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = rollover, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val limit = Money.parse(amount)
                if (limit == null) showError = true else onSave(limit, rollover)
            }) { Text(stringResource(R.string.budgets_save)) }
        },
        dismissButton = {
            if (current != null) {
                TextButton(onClick = onRemove) { Text(stringResource(R.string.budgets_remove)) }
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.budgets_cancel)) }
        },
    )
}

private val previewState = BudgetsState(
    month = YearMonth.of(2026, 12),
    budgets = listOf(
        BudgetStatus(Budget.OVERALL, Money(40_000_00), rollover = false, carried = Money.ZERO, spent = Money(21_500_00)),
        BudgetStatus(DefaultCategory.FOOD.id, Money(5_000_00), rollover = false, carried = Money.ZERO, spent = Money(5_640_00)),
        BudgetStatus(DefaultCategory.GROCERIES.id, Money(6_000_00), rollover = true, carried = Money(450_00), spent = Money(5_300_00)),
    ),
    categories = DefaultCategory.entries.map { it.toCategory() }.associateBy { it.id },
    available = listOf(DefaultCategory.FUEL.id),
)

@Preview
@Composable
private fun BudgetsLight() = CopperTheme(darkTheme = false) { Surface { BudgetsScreen(previewState, {}, { _, _, _ -> }, {}) } }

@Preview
@Composable
private fun BudgetsDark() = CopperTheme(darkTheme = true) { Surface { BudgetsScreen(previewState, {}, { _, _, _ -> }, {}) } }
