package com.copper.feature.widget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.copper.core.designsystem.AmountType
import com.copper.core.designsystem.CategoryIcon
import com.copper.core.designsystem.categoryName
import com.copper.core.model.Category
import com.copper.core.model.Direction
import com.copper.core.model.Money
import kotlin.math.roundToInt

@Composable
internal fun QuickAddRoute(
    viewModel: QuickAddViewModel,
    onClose: () -> Unit,
    onSaved: (message: String) -> Unit,
    onMore: (form: QuickAddForm, cashAccountId: Long) -> Unit,
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val showAmountError by viewModel.showAmountError.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val inHand by viewModel.inHand.collectAsStateWithLifecycle()

    val done = saved
    if (done != null) {
        val entry = done.transaction
        val category = categories.firstOrNull { it.id == entry?.categoryId }
        val message = when {
            done.counted != null -> stringResource(R.string.quick_add_count_saved, done.counted.format())
            entry == null -> "" // Not reached: only a count can save nothing.
            entry.isTransfer -> stringResource(R.string.quick_add_saved, entry.amount.format(), stringResource(R.string.quick_add_atm))
            category != null -> stringResource(R.string.quick_add_saved, entry.amount.format(), categoryName(category))
            else -> stringResource(R.string.quick_add_saved_plain, entry.amount.format())
        }
        LaunchedEffect(done) { onSaved(message) }
        return
    }

    if (viewModel.counting) {
        CountSheet(
            form = form,
            inHand = inHand,
            showAmountError = showAmountError,
            onAmountChange = viewModel::setAmount,
            onSave = viewModel::save,
            onClose = onClose,
        )
        return
    }

    val preset = viewModel.presetCategoryId
    val presetCategory = categories.firstOrNull { it.id == preset }
    // A widget button shows just its category. The "+" button (or a category that has since
    // been archived) shows them all, with spent/received and a note.
    val compact = preset != null && (categories.isEmpty() || presetCategory != null)

    QuickAddSheet(
        form = form,
        compact = compact,
        presetCategory = presetCategory,
        choices = form.choices(categories),
        showAmountError = showAmountError,
        onAmountChange = viewModel::setAmount,
        onDirectionChange = viewModel::setDirection,
        onAtm = viewModel::setAtm,
        onCategoryClick = viewModel::setCategory,
        onNoteChange = viewModel::setNote,
        onSave = viewModel::save,
        onMore = { onMore(form, viewModel.cashAccountId.value) },
        onClose = onClose,
    )
}

@Composable
private fun QuickAddSheet(
    form: QuickAddForm,
    compact: Boolean,
    presetCategory: Category?,
    choices: List<Category>,
    showAmountError: Boolean,
    onAmountChange: (String) -> Unit,
    onDirectionChange: (Direction) -> Unit,
    onAtm: () -> Unit,
    onCategoryClick: (Long) -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    onMore: () -> Unit,
    onClose: () -> Unit,
) {
    SheetFrame(onClose) { amountFocus ->
        Header(
            title = when {
                !compact -> stringResource(R.string.quick_add_title)
                presetCategory != null -> categoryName(presetCategory)
                else -> "" // Still loading: the name appears a moment later.
            },
            subtitle = stringResource(R.string.quick_add_cash_now),
            category = presetCategory.takeIf { compact },
            // The full add screen can't record an ATM withdrawal, so "More" waits for spent or received.
            onMore = onMore.takeIf { !form.atm },
        )
        AmountField(
            text = form.amountText,
            label = stringResource(R.string.quick_add_amount),
            error = stringResource(R.string.quick_add_amount_error).takeIf { showAmountError },
            focus = amountFocus,
            onChange = onAmountChange,
            onSave = onSave,
        )
        if (!compact) {
            Details(form, choices, onDirectionChange, onAtm, onCategoryClick, onNoteChange, onSave)
        }
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.quick_add_save))
        }
    }
}

/** "Cash in hand": what Copper expects, and a box for what is really in your wallet. */
@Composable
private fun CountSheet(
    form: QuickAddForm,
    inHand: Money?,
    showAmountError: Boolean,
    onAmountChange: (String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    SheetFrame(onClose) { amountFocus ->
        Header(
            title = stringResource(R.string.quick_add_count_title),
            // Blank for the moment it takes to add up your cash entries.
            subtitle = inHand?.let { stringResource(R.string.quick_add_count_expected, it.format()) }.orEmpty(),
            category = null,
            onMore = null,
        )
        AmountField(
            text = form.amountText,
            label = stringResource(R.string.quick_add_count_amount),
            error = stringResource(R.string.quick_add_count_error).takeIf { showAmountError },
            focus = amountFocus,
            onChange = onAmountChange,
            onSave = onSave,
        )
        Text(
            text = stringResource(R.string.quick_add_count_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.quick_add_save))
        }
    }
}

/**
 * The dimmed home screen with the sheet sliding up over it, the number keyboard already up.
 * Tapping outside or dragging the sheet down closes it without saving.
 */
@Composable
private fun SheetFrame(onClose: () -> Unit, content: @Composable ColumnScope.(amountFocus: FocusRequester) -> Unit) {
    val amountFocus = remember { FocusRequester() }
    // The number keyboard is up as soon as the sheet opens.
    LaunchedEffect(Unit) { amountFocus.requestFocus() }

    // Slides up once when it opens; dragging it down far enough closes it.
    val appeared = remember { MutableTransitionState(false).apply { targetState = true } }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val closeDistance = with(LocalDensity.current) { 120.dp.toPx() }

    Box(Modifier.fillMaxSize()) {
        // Tapping the dimmed home screen closes the sheet without saving.
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = stringResource(R.string.quick_add_close),
                    onClick = onClose,
                ),
        )
        AnimatedVisibility(
            visibleState = appeared,
            enter = slideInVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, dragOffset.roundToInt()) }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta -> dragOffset = (dragOffset + delta).coerceAtLeast(0f) },
                        onDragStopped = { if (dragOffset > closeDistance) onClose() else dragOffset = 0f },
                    ),
            ) {
                Column(
                    modifier = Modifier
                        // Above the keyboard and the gesture bar, which the sheet's colour still reaches behind.
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DragHandle(Modifier.align(Alignment.CenterHorizontally))
                    content(amountFocus)
                }
            }
        }
    }
}

/** The amount box. The keyboard's ✓ key saves, so a button entry is: button, amount, ✓. */
@Composable
private fun AmountField(
    text: String,
    label: String,
    error: String?,
    focus: FocusRequester,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = { Text("₹", style = AmountType.Medium) },
        textStyle = AmountType.Medium,
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSave() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus),
    )
}

@Composable
private fun DragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 12.dp)
            .size(width = 32.dp, height = 4.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
    )
}

/** The sheet's title (with the category's icon for a widget button), and "More" when [onMore] is given. */
@Composable
private fun Header(title: String, subtitle: String, category: Category?, onMore: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (category != null) {
            CategoryIcon(category)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onMore != null) {
            TextButton(onClick = onMore) { Text(stringResource(R.string.quick_add_more)) }
        }
    }
}

/** For the "+" button: spent, received or ATM withdrawal, every category, and a note. */
@Composable
private fun Details(
    form: QuickAddForm,
    choices: List<Category>,
    onDirectionChange: (Direction) -> Unit,
    onAtm: () -> Unit,
    onCategoryClick: (Long) -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        val options = listOf(
            Triple(!form.atm && form.direction == Direction.DEBIT, { onDirectionChange(Direction.DEBIT) }, R.string.quick_add_spent),
            Triple(!form.atm && form.direction == Direction.CREDIT, { onDirectionChange(Direction.CREDIT) }, R.string.quick_add_received),
            Triple(form.atm, onAtm, R.string.quick_add_atm_short),
        )
        options.forEachIndexed { index, (selected, onClick, label) ->
            SegmentedButton(
                selected = selected,
                onClick = onClick,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
    if (choices.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(choices, key = { it.id }) { category ->
                FilterChip(
                    selected = form.categoryId == category.id,
                    onClick = { onCategoryClick(category.id) },
                    label = { Text(categoryName(category)) },
                    leadingIcon = { CategoryIcon(category, Modifier.size(24.dp)) },
                )
            }
        }
    }
    OutlinedTextField(
        value = form.note,
        onValueChange = onNoteChange,
        label = { Text(stringResource(R.string.quick_add_note)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSave() }),
        modifier = Modifier.fillMaxWidth(),
    )
}
