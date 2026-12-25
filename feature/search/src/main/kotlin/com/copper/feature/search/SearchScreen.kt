package com.copper.feature.search

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.IndianEnglish
import com.copper.core.designsystem.LocalMoneyColors
import com.copper.core.designsystem.TransactionRow
import com.copper.core.designsystem.categoryName
import com.copper.core.feature.AppNavigator
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.CategoryKind
import com.copper.core.model.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM", IndianEnglish)
private val DAY_AND_YEAR = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", IndianEnglish)
private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", IndianEnglish)

@Composable
internal fun SearchRoute(navigator: AppNavigator, viewModel: SearchViewModel = hiltViewModel()) {
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    var pickingCategories by rememberSaveable { mutableStateOf(false) }
    var askingToSave by rememberSaveable { mutableStateOf(false) }
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val messages = remember { SnackbarHostState() }
    val resources = LocalResources.current
    // Android's own "save" screen: you pick the place, and Copper may write only that one file.
    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"), viewModel::saveTo)

    LaunchedEffect(saved) {
        val worked = saved ?: return@LaunchedEffect
        messages.showSnackbar(resources.getString(if (worked) R.string.search_save_done else R.string.search_save_failed))
        viewModel.savedShown()
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            SearchField(filters.text, viewModel::setText, navigator::back)
            FilterRow(
                filters = filters,
                accounts = state?.accounts.orEmpty(),
                categories = state?.categories.orEmpty(),
                onDates = viewModel::setDates,
                onPickDates = { pickingDates = true },
                onPickCategories = { pickingCategories = true },
                onAccount = viewModel::setAccount,
                onDirection = viewModel::setDirection,
            )
            state?.let {
                Results(
                    state = it,
                    filters = filters,
                    today = viewModel.today,
                    zone = viewModel.zone,
                    onClear = viewModel::clearFilters,
                    onSave = { askingToSave = true },
                    onOpen = navigator::openTransactionEditor,
                )
            }
        }
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
    }

    val count = state?.count ?: 0
    if (askingToSave && count > 0) {
        SaveDialog(
            count = count,
            onChoose = {
                askingToSave = false
                viewModel.prepareSave()
                try {
                    chooseFile.launch(viewModel.suggestedFileName())
                } catch (e: ActivityNotFoundException) {
                    viewModel.saveFailed()
                }
            },
            onClose = { askingToSave = false },
        )
    }

    if (pickingDates) {
        DatesDialog(
            chosen = filters.dates as? SearchDates.Between,
            onChoose = viewModel::setDates,
            onClose = { pickingDates = false },
        )
    }
    if (pickingCategories) {
        CategorySheet(
            categories = state?.categories.orEmpty(),
            chosen = filters.categories,
            onToggle = viewModel::toggleCategory,
            onClear = viewModel::clearCategories,
            onClose = { pickingCategories = false },
        )
    }
}

@Composable
private fun SearchField(text: String, onText: (String) -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Ready to type when it opens, but not again each time you come back from a payment.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!opened) focus.requestFocus()
        opened = true
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.search_back))
        }
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1) },
            trailingIcon = if (text.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onText("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.search_clear_text))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus),
        )
    }
}

@Composable
private fun FilterRow(
    filters: SearchFilters,
    accounts: List<Account>,
    categories: List<Category>,
    onDates: (SearchDates) -> Unit,
    onPickDates: () -> Unit,
    onPickCategories: () -> Unit,
    onAccount: (Long?) -> Unit,
    onDirection: (Direction?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MenuChip(filters.dates.label(), active = filters.dates != SearchDates.AnyTime) { close ->
            listOf(SearchDates.AnyTime, SearchDates.ThisMonth, SearchDates.ThreeMonths, SearchDates.ThisYear).forEach { dates ->
                Choice(dates.label()) { close(); onDates(dates) }
            }
            Choice(stringResource(R.string.search_choose_dates)) { close(); onPickDates() }
        }
        DropChip(
            label = when (filters.categories.size) {
                0 -> stringResource(R.string.search_category)
                1 -> filters.categories.first().let { id -> categoryName(categories.firstOrNull { it.id == id }) }
                else -> pluralStringResource(R.plurals.search_categories, filters.categories.size, filters.categories.size)
            },
            active = filters.categories.isNotEmpty(),
            onClick = onPickCategories,
        )
        val allAccounts = stringResource(R.string.search_all_accounts)
        MenuChip(accounts.firstOrNull { it.id == filters.accountId }?.name ?: allAccounts, active = filters.accountId != null) { close ->
            Choice(allAccounts) { close(); onAccount(null) }
            accounts.forEach { Choice(it.name) { close(); onAccount(it.id) } }
        }
        MenuChip(filters.direction.label(), active = filters.direction != null) { close ->
            listOf(null, Direction.DEBIT, Direction.CREDIT).forEach { Choice(it.label()) { close(); onDirection(it) } }
        }
    }
}

@Composable
private fun DropChip(label: String, active: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = active,
        onClick = onClick,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
    )
}

/** A chip that opens a small list; [choices] gets a function that closes it again. */
@Composable
private fun MenuChip(label: String, active: Boolean, choices: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        DropChip(label, active) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { choices { open = false } }
    }
}

@Composable
private fun Choice(label: String, onClick: () -> Unit) = DropdownMenuItem(text = { Text(label) }, onClick = onClick)

@Composable
private fun SearchDates.label(): String = when (this) {
    SearchDates.AnyTime -> stringResource(R.string.search_any_time)
    SearchDates.ThisMonth -> stringResource(R.string.search_this_month)
    SearchDates.ThreeMonths -> stringResource(R.string.search_three_months)
    SearchDates.ThisYear -> stringResource(R.string.search_this_year)
    is SearchDates.Between ->
        if (first == last) DATE.format(first) else stringResource(R.string.search_between, DATE.format(first), DATE.format(last))
}

@Composable
private fun Direction?.label(): String = stringResource(
    when (this) {
        null -> R.string.search_both
        Direction.DEBIT -> R.string.search_spent
        Direction.CREDIT -> R.string.search_received
    },
)

@Composable
private fun Results(
    state: SearchState,
    filters: SearchFilters,
    today: LocalDate,
    zone: ZoneId,
    onClear: () -> Unit,
    onSave: () -> Unit,
    onOpen: (Long) -> Unit,
) {
    val accounts = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val categories = remember(state.categories) { state.categories.associateBy { it.id } }
    // A new search starts at the top; coming back from a payment keeps your place.
    val scroll = rememberSaveable(filters, saver = LazyListState.Saver) { LazyListState() }
    LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "summary") { Summary(state, onClear.takeIf { filters.anySet }, onSave) }
        if (state.count == 0) {
            item(key = "none") {
                Text(
                    text = stringResource(R.string.search_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        state.days.forEach { day ->
            item(key = "day-${day.date}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = (if (day.date.year == today.year) DAY else DAY_AND_YEAR).format(day.date),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (day.spent.paise > 0) {
                        Text(day.spent.format(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(day.transactions, key = { it.id }) { transaction ->
                TransactionRow(
                    transaction = transaction,
                    category = transaction.categoryId?.let(categories::get),
                    accountName = accounts[transaction.accountId]?.name.orEmpty(),
                    zone = zone,
                    onClick = { onOpen(transaction.id) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/** How many were found and what they add up to; [onClear] is null when no filter is set. */
@Composable
private fun Summary(state: SearchState, onClear: (() -> Unit)?, onSave: () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(R.plurals.search_found, state.count, state.count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (onClear != null) TextButton(onClick = onClear) { Text(stringResource(R.string.search_clear_filters)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(stringResource(R.string.search_spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(state.totals.spent.format(), style = AmountType.Medium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.search_received), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = stringResource(R.string.search_credit_amount, state.totals.received.format()),
                    style = AmountType.Medium,
                    color = LocalMoneyColors.current.credit,
                )
            }
        }
        if (state.count > 0) {
            TextButton(onClick = onSave, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(20.dp))
                Text(stringResource(R.string.search_save))
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatesDialog(chosen: SearchDates.Between?, onChoose: (SearchDates) -> Unit, onClose: () -> Unit) {
    // The date picker works in UTC midnights; convert at the edges only.
    val picker = rememberDateRangePickerState(
        initialSelectedStartDateMillis = chosen?.first?.toPickerMillis(),
        initialSelectedEndDateMillis = chosen?.last?.toPickerMillis(),
    )
    val first = picker.selectedStartDateMillis?.toPickedDate()
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                enabled = first != null,
                onClick = {
                    // One day alone means just that day.
                    if (first != null) onChoose(SearchDates.Between(first, picker.selectedEndDateMillis?.toPickedDate() ?: first))
                    onClose()
                },
            ) { Text(stringResource(R.string.search_ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.search_cancel)) } },
    ) { DateRangePicker(picker, modifier = Modifier.weight(1f).padding(top = 16.dp)) }
}

/** Shown every time, before the place is chosen: the file is outside Copper's encryption. */
@Composable
private fun SaveDialog(count: Int, onChoose: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(pluralStringResource(R.plurals.search_save_title, count, count)) },
        text = { Text(stringResource(R.string.search_save_warning)) },
        confirmButton = { TextButton(onClick = onChoose) { Text(stringResource(R.string.search_save_choose)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.search_cancel)) } },
    )
}

private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickedDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Tick as many as you like; the list behind changes at once. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CategorySheet(
    categories: List<Category>,
    chosen: Set<Long?>,
    onToggle: (Long?) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    // Opened in full, so nothing is hidden below the edge.
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.search_category), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClear, enabled = chosen.isNotEmpty()) { Text(stringResource(R.string.search_all_categories)) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.search_done)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                // Spending first, then income; the last one is "Not sorted yet".
                (categories.sortedBy { it.kind != CategoryKind.SPENDING } + null).forEach { category ->
                    FilterChip(
                        selected = category?.id in chosen,
                        onClick = { onToggle(category?.id) },
                        label = { Text(categoryName(category)) },
                        leadingIcon = { CategoryIcon(category, Modifier.size(24.dp)) },
                    )
                }
            }
        }
    }
}
