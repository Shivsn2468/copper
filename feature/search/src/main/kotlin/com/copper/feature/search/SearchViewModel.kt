package com.copper.feature.search

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.LedgerRepository
import com.copper.core.designsystem.style
import com.copper.core.designsystem.R as DesignR
import com.copper.core.model.Account
import com.copper.core.model.Category
import com.copper.core.model.DayGroup
import com.copper.core.model.Direction
import com.copper.core.model.Totals
import com.copper.core.model.Transaction
import com.copper.core.model.byDay
import com.copper.core.model.totals
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

internal data class SearchState(
    val count: Int,
    /** Own transfers and ignored entries are listed but not added up, as everywhere in Copper. */
    val totals: Totals,
    val days: List<DayGroup>,
    val accounts: List<Account>,
    val categories: List<Category>,
)

@HiltViewModel
internal class SearchViewModel @Inject constructor(
    repository: LedgerRepository,
    @param:ApplicationContext private val appContext: Context,
) : ViewModel() {
    val zone: ZoneId = ZoneId.systemDefault()
    val today: LocalDate = LocalDate.now(zone)

    private val _filters = MutableStateFlow(SearchFilters())
    val filters: StateFlow<SearchFilters> = _filters.asStateFlow()

    /**
     * Null until the first read from the database. All entries are read once and looked through in
     * memory, off the main thread: one person's payments are few, and the database stays as it is.
     */
    val state: StateFlow<SearchState?> = combine(
        repository.observeTransactionsBetween(Instant.EPOCH, Instant.ofEpochMilli(Long.MAX_VALUE)),
        _filters,
        repository.observeAccounts(),
        repository.observeCategories(),
    ) { all, filters, accounts, categories ->
        val found = all.matching(filters, categories.associate { it.id to nameOf(it) }, today, zone)
        SearchState(found.size, found.totals(), found.byDay(zone), accounts, categories)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What was on the screen when you agreed to save it; the file holds exactly this. */
    private var toSave: SearchState? = null

    private val _saved = MutableStateFlow<Boolean?>(null)

    /** Whether the last file was saved; null when there is nothing to say. */
    val saved: StateFlow<Boolean?> = _saved.asStateFlow()

    fun savedShown() {
        _saved.value = null
    }

    fun suggestedFileName(): String = appContext.getString(R.string.search_file_name, LocalDate.now(zone).toString())

    /** Called just before Android's "save" screen opens. */
    fun prepareSave() {
        toSave = state.value
    }

    /** [uri] is the file you chose in Android's "save" screen; null if you left without choosing. */
    fun saveTo(uri: Uri?) {
        val chosen = toSave
        toSave = null
        if (uri == null) return
        viewModelScope.launch {
            // Nothing prepared means Android closed Copper meanwhile: better no file than the wrong list.
            _saved.value = withContext(Dispatchers.IO) { chosen != null && write(chosen, uri) }
        }
    }

    /** This phone has no "save" screen to open. */
    fun saveFailed() {
        toSave = null
        _saved.value = false
    }

    private fun write(chosen: SearchState, uri: Uri): Boolean = try {
        val text = chosen.days.flatMap { it.transactions }.asCsv(chosen)
        val stream = appContext.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No file to write to")
        stream.use { it.write(text.toByteArray()) }
        true
    } catch (e: IOException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun List<Transaction>.asCsv(chosen: SearchState): String = toCsv(
        words = CsvWords(
            header = appContext.resources.getStringArray(R.array.search_file_columns).toList(),
            transfer = appContext.getString(DesignR.string.category_transfer),
            loan = appContext.getString(R.string.search_file_loan),
            unsorted = appContext.getString(DesignR.string.category_unsorted),
        ),
        categoryNames = chosen.categories.associate { it.id to nameOf(it) },
        accountNames = chosen.accounts.associate { it.id to it.name },
        zone = zone,
    )

    private fun nameOf(category: Category): String =
        category.default?.let { appContext.getString(it.style.label) } ?: category.customName.orEmpty()

    fun setText(text: String) = _filters.update { it.copy(text = text) }

    fun setDates(dates: SearchDates) = _filters.update { it.copy(dates = dates) }

    fun toggleCategory(id: Long?) =
        _filters.update { it.copy(categories = if (id in it.categories) it.categories - id else it.categories + id) }

    fun clearCategories() = _filters.update { it.copy(categories = emptySet()) }

    fun setAccount(id: Long?) = _filters.update { it.copy(accountId = id) }

    fun setDirection(direction: Direction?) = _filters.update { it.copy(direction = direction) }

    /** Keeps what you typed. */
    fun clearFilters() = _filters.update { SearchFilters(text = it.text) }
}
