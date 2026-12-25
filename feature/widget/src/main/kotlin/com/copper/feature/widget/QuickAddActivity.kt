package com.copper.feature.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.copper.core.database.LedgerRepository
import com.copper.core.designsystem.CopperTheme
import com.copper.core.feature.AppLinks
import com.copper.core.feature.SharedRoutes
import com.copper.core.model.Category
import com.copper.core.model.DefaultAccount
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import com.copper.core.model.balanceOf
import com.copper.core.model.cashCountEntry
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * The quick-add sheet: a see-through window over your home screen, opened by the widget's
 * buttons. It asks for no fingerprint even with the app lock on, because it shows none of your
 * entries or totals (D-048); "More" opens Copper itself, which still asks.
 *
 * Leaving it (Home, another app, the screen turning off) closes it without saving, so a
 * half-typed entry never waits in the background.
 */
class QuickAddActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val deps = EntryPointAccessors.fromApplication(applicationContext, WidgetDependencies::class.java)
        val presetCategory = intent.getLongExtra(EXTRA_CATEGORY_ID, SharedRoutes.NONE).takeIf { it != SharedRoutes.NONE }
        val counting = intent.getBooleanExtra(EXTRA_COUNT, false)
        val atmNote = getString(R.string.quick_add_atm_note)
        val countNote = getString(R.string.quick_add_count_note)

        setContent {
            CopperTheme {
                val viewModel = viewModel { QuickAddViewModel(deps.ledger(), presetCategory, counting, atmNote, countNote) }
                QuickAddRoute(
                    viewModel = viewModel,
                    onClose = ::finish,
                    onSaved = { message ->
                        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onMore = { form, cashAccountId ->
                        startActivity(
                            AppLinks.newEntryIntent(
                                context = this,
                                accountId = cashAccountId,
                                categoryId = form.categoryId,
                                amountPaise = form.amount?.paise,
                                received = form.direction == Direction.CREDIT,
                                note = form.note.trim().ifEmpty { null },
                            ),
                        )
                        finish()
                    },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Turning the phone sideways stops and restarts the window; that is not leaving.
        if (!isChangingConfigurations && !isFinishing) finish()
    }

    companion object {
        private const val EXTRA_CATEGORY_ID = "com.copper.extra.QUICK_ADD_CATEGORY_ID"
        private const val EXTRA_COUNT = "com.copper.extra.QUICK_ADD_COUNT"

        /** Opens the sheet for one category, or with every category when [categoryId] is null (the "+" button). */
        internal fun intent(context: Context, categoryId: Long?): Intent =
            Intent(context, QuickAddActivity::class.java)
                .putExtra(EXTRA_CATEGORY_ID, categoryId ?: SharedRoutes.NONE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Opens the sheet as "Cash in hand": you type what is in your wallet. */
        internal fun countIntent(context: Context): Intent =
            Intent(context, QuickAddActivity::class.java)
                .putExtra(EXTRA_COUNT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** What was saved, for the message shown as the sheet closes. */
internal data class SavedEntry(
    /** Null when a cash count already matched, so nothing needed adding. */
    val transaction: Transaction?,
    /** Set for "Cash in hand": what you counted. */
    val counted: Money? = null,
)

/** Holds the sheet's form while it is open, and saves it. Lives through turning the phone sideways. */
internal class QuickAddViewModel(
    private val ledger: LedgerRepository,
    /** The widget button's category; null for the "+" button. */
    val presetCategoryId: Long?,
    /** "Cash in hand": you type what is in your wallet, and the balance is set to it. */
    val counting: Boolean = false,
    /** Saved as the note of an ATM withdrawal you gave no note of your own. */
    private val atmNote: String? = null,
    /** Saved as the note of the entry a cash count adds. */
    private val countNote: String? = null,
) : ViewModel() {

    private val _form = MutableStateFlow(QuickAddForm(categoryId = presetCategoryId))
    val form: StateFlow<QuickAddForm> = _form.asStateFlow()

    /** True once you've tried to save with an amount that isn't valid. */
    private val _showAmountError = MutableStateFlow(false)
    val showAmountError: StateFlow<Boolean> = _showAmountError.asStateFlow()

    /** Set once the entry is in the ledger; the sheet then closes. */
    private val _saved = MutableStateFlow<SavedEntry?>(null)
    val saved: StateFlow<SavedEntry?> = _saved.asStateFlow()

    private var saving = false

    val categories: StateFlow<List<Category>> =
        ledger.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val cashAccountId: StateFlow<Long> =
        ledger.observeAccounts().map(CashSummaries::cashAccountId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, DefaultAccount.CASH.id)

    /** For "Cash in hand": the balance Copper expects. Null while loading, and when not counting. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val inHand: StateFlow<Money?> =
        if (counting) {
            ledger.observeAccounts().map(CashSummaries::cashAccountId).distinctUntilChanged()
                .flatMapLatest { id -> ledger.observeAccountTransactions(id).map { it.balanceOf(id) } }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)
        } else {
            MutableStateFlow(null)
        }

    fun setAmount(text: String) {
        val next = _form.value.withAmountText(text) ?: return
        _form.value = next
        val valid = if (counting) next.counted != null else next.amount != null
        if (_showAmountError.value && valid) _showAmountError.value = false
    }

    fun setDirection(direction: Direction) = _form.update { it.withDirection(direction, categories.value) }

    fun setAtm() = _form.update { it.withAtm() }

    fun setCategory(id: Long) = _form.update { it.withCategory(id) }

    fun setNote(text: String) = _form.update { it.withNote(text) }

    fun save() {
        if (saving) return // A double tap saves once.
        if (counting) return saveCount()
        val transaction = _form.value.toTransaction(cashAccountId.value, Instant.now(), atmNote)
        if (transaction == null) {
            _showAmountError.value = true
            return
        }
        saving = true
        viewModelScope.launch {
            ledger.save(transaction)
            _saved.value = SavedEntry(transaction)
        }
    }

    /** Adds the one entry that makes the balance match what you counted (none if it already does). */
    private fun saveCount() {
        val counted = _form.value.counted
        if (counted == null) {
            _showAmountError.value = true
            return
        }
        val current = inHand.value ?: return // Still reading the balance; the next tap works.
        val entry = cashCountEntry(counted, current, cashAccountId.value, Instant.now(), countNote, TransactionSource.WIDGET)
        saving = true
        viewModelScope.launch {
            if (entry != null) ledger.save(entry)
            _saved.value = SavedEntry(entry, counted)
        }
    }
}
