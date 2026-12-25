package com.copper.feature.statements

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

internal sealed interface StatementsState {
    /** [problem] says why the last file couldn't be used. */
    data class Choose(@param:StringRes val problem: Int? = null) : StatementsState

    data object Reading : StatementsState

    /** Nothing is saved yet: [chosen] holds the rows you ticked. */
    data class Review(
        val first: LocalDate,
        val last: LocalDate,
        val found: Comparison,
        val chosen: Set<StatementRow>,
    ) : StatementsState

    data object Adding : StatementsState

    data class Added(val count: Int) : StatementsState
}

@HiltViewModel
internal class StatementsViewModel @Inject constructor(
    private val keeper: StatementKeeper,
    @param:ApplicationContext private val appContext: Context,
) : ViewModel() {
    private val _state = MutableStateFlow<StatementsState>(StatementsState.Choose())
    val state: StateFlow<StatementsState> = _state.asStateFlow()

    private var statement: Statement? = null

    /** [uri] is the statement you chose; null if you left without choosing. */
    fun open(uri: Uri?) {
        if (uri == null || _state.value is StatementsState.Reading || _state.value is StatementsState.Adding) return
        work(StatementsState.Reading) {
            val read = keeper.read(read(uri))
            val found = keeper.compare(read)
            statement = read
            // Anything doubtful starts unticked, so nothing is added twice unless you say so.
            StatementsState.Review(read.first, read.last, found, found.new.toSet())
        }
    }

    fun tick(row: StatementRow, on: Boolean) {
        val review = _state.value as? StatementsState.Review ?: return
        _state.value = review.copy(chosen = if (on) review.chosen + row else review.chosen - row)
    }

    fun add() {
        val review = _state.value as? StatementsState.Review ?: return
        val read = statement ?: return
        work(StatementsState.Adding) { StatementsState.Added(keeper.add(read, review.chosen)) }
    }

    fun noPicker() {
        _state.value = StatementsState.Choose(R.string.statements_problem_no_picker)
    }

    private fun work(busy: StatementsState, step: suspend () -> StatementsState) {
        _state.value = busy
        viewModelScope.launch {
            _state.value = try {
                step()
            } catch (e: CancellationException) {
                throw e
            } catch (e: StatementException) {
                StatementsState.Choose(e.problem.text)
            } catch (e: Exception) {
                // Nothing is logged: a message could hold what is on the statement.
                StatementsState.Choose(if (busy == StatementsState.Adding) R.string.statements_problem_add else R.string.statements_problem_read)
            }
        }
    }

    private suspend fun read(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val stream = appContext.contentResolver.openInputStream(uri) ?: throw IOException("No file to read")
        // Years of payments fit in this; anything cut off here is refused as incomplete.
        stream.use { it.readNBytes(MAX_BYTES) }
    }

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}

@get:StringRes
private val StatementProblem.text: Int
    get() = when (this) {
        StatementProblem.NOT_CSV -> R.string.statements_problem_not_csv
        StatementProblem.NOT_KOTAK -> R.string.statements_problem_not_kotak
        StatementProblem.INCOMPLETE -> R.string.statements_problem_incomplete
        StatementProblem.EMPTY -> R.string.statements_problem_empty
    }
