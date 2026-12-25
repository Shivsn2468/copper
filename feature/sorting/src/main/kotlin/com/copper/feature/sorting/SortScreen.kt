package com.copper.feature.sorting

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.CopperTheme
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.SignedAmount
import com.copper.core.designsystem.categoryName
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Category
import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.PayeeGroup
import com.copper.core.model.Rule
import com.copper.core.model.Transaction
import com.copper.core.model.categoryKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMM", IndianEnglish)
private val WHEN = DateTimeFormatter.ofPattern("EEE, d MMM, h:mm a", IndianEnglish)

@Composable
internal fun SortRoute(navigator: AppNavigator, viewModel: SortViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<PayeeGroup?>(null) }

    SortScreen(state, onBack = navigator::back, onChoose = { chosen = it })

    chosen?.let { group ->
        SortSheet(
            group = group,
            categories = state?.categories.orEmpty(),
            onPick = { target, remember ->
                viewModel.sort(group, target, remember)
                chosen = null
            },
            onOpen = { id ->
                chosen = null
                navigator.openTransactionEditor(id)
            },
            onDismiss = { chosen = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortScreen(state: SortState?, onBack: () -> Unit, onChoose: (PayeeGroup) -> Unit) {
    val zone = ZoneId.systemDefault()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.sorting_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.sorting_back))
                }
            },
        )
        when {
            state == null -> Unit
            state.groups.isEmpty() -> Text(
                text = stringResource(R.string.sorting_done),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(24.dp),
            )
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "explainer") {
                    Text(
                        text = stringResource(R.string.sorting_explainer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                items(state.groups, key = { it.transactions.first().id }) { group ->
                    ListItem(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .clickable(role = Role.Button) { onChoose(group) },
                        leadingContent = { CategoryIcon(category = null) },
                        supportingContent = {
                            Text(
                                stringResource(
                                    R.string.sorting_group_detail,
                                    pluralStringResource(R.plurals.sorting_count, group.transactions.size, group.transactions.size),
                                    DAY.format(group.transactions.first().occurredAt.atZone(zone)),
                                ),
                            )
                        },
                        trailingContent = { SignedAmount(group.total, group.direction) },
                    ) {
                        Text(groupName(group), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun groupName(group: PayeeGroup): String {
    val payee = group.payee ?: return stringResource(R.string.sorting_no_name)
    return if (group.direction == Direction.CREDIT) stringResource(R.string.sorting_received_from, payee) else payee
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(
    group: PayeeGroup,
    categories: List<Category>,
    onPick: (target: Long, remember: Boolean) -> Unit,
    onOpen: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SortSheetContent(group, categories, onPick, onOpen)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SortSheetContent(
    group: PayeeGroup,
    categories: List<Category>,
    onPick: (target: Long, remember: Boolean) -> Unit,
    onOpen: (Long) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    // Without a name there is nothing to recognise next time.
    var rememberChoice by remember(group) { mutableStateOf(group.payee != null) }
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(groupName(group), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            SignedAmount(group.total, group.direction)
        }
        if (group.payee != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = rememberChoice, role = Role.Switch, onValueChange = { rememberChoice = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.sorting_remember), modifier = Modifier.weight(1f))
                Switch(checked = rememberChoice, onCheckedChange = null)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.filter { it.kind == group.direction.categoryKind }.forEach { category ->
                AssistChip(
                    onClick = { onPick(category.id, rememberChoice) },
                    label = { Text(categoryName(category)) },
                    leadingIcon = { CategoryIcon(category, Modifier.size(24.dp)) },
                )
            }
            AssistChip(
                onClick = { onPick(Rule.OWN_TRANSFER, rememberChoice) },
                label = { Text(stringResource(R.string.sorting_own_account)) },
                leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(24.dp)) },
            )
        }
        Text(
            text = stringResource(R.string.sorting_own_account_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.sorting_payments),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        group.transactions.forEach { payment ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onOpen(payment.id) }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(WHEN.format(payment.occurredAt.atZone(zone)), style = MaterialTheme.typography.bodyMedium)
                SignedAmount(payment.amount, payment.direction)
            }
        }
    }
}

private val previewGroup = PayeeGroup(
    payee = "Ramesh Kirana",
    direction = Direction.DEBIT,
    transactions = listOf(340_00L, 120_00L).mapIndexed { index, paise ->
        Transaction(
            id = index + 1L,
            amount = Money(paise),
            direction = Direction.DEBIT,
            accountId = DefaultAccount.KOTAK.id,
            categoryId = null,
            occurredAt = Instant.parse("2026-12-2${2 - index}T06:30:00Z"),
            merchant = "Ramesh Kirana",
        )
    },
)
private val previewCategories = DefaultCategory.entries.map { it.toCategory() }

@Preview
@Composable
private fun SortPreview() = CopperTheme(darkTheme = false) {
    Surface { SortScreen(SortState(listOf(previewGroup), previewCategories), onBack = {}, onChoose = {}) }
}

@Preview(heightDp = 900)
@Composable
private fun SheetPreview() = CopperTheme(darkTheme = true) {
    Surface { SortSheetContent(previewGroup, previewCategories, onPick = { _, _ -> }, onOpen = {}) }
}
