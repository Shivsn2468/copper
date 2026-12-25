package com.copper.feature.backup

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.copper.core.database.DatabaseDump
import com.copper.core.feature.DailyChecks
import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** How much a backup, or Copper itself, holds. */
internal data class Amounts(val payments: Int, val bills: Int, val people: Int) {
    constructor(dump: DatabaseDump) : this(dump.payments, dump.bills, dump.people)
}

/** The step a restore is at. */
internal sealed interface Restore {
    data class AskPassword(val wrong: Boolean = false) : Restore

    data class Confirm(val madeAt: Instant, val backup: Amounts, val now: Amounts) : Restore
}

internal data class BackupState(
    val lastBackup: Instant? = null,
    val undoFrom: Instant? = null,
    val canRemind: Boolean = true,
    /** What Copper is doing, as a text to show; null when it isn't busy. */
    @param:StringRes val busy: Int? = null,
    val restore: Restore? = null,
    @param:StringRes val message: Int? = null,
)

@HiltViewModel
internal class BackupViewModel @Inject constructor(
    private val keeper: BackupKeeper,
    private val reminder: BackupReminder,
    private val daily: DailyChecks,
    settings: SettingsRepository,
    @param:ApplicationContext private val appContext: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = _state.asStateFlow()

    /** Held only while Android's "save" screen is open. */
    private var newPassword: String? = null
    private var chosenFile: ByteArray? = null
    private var opened: BackupContents? = null

    init {
        viewModelScope.launch {
            settings.backupTimes.collectLatest { times -> _state.update { it.copy(lastBackup = times.madeAt?.let(Instant::ofEpochMilli)) } }
        }
        refresh()
    }

    /** Also when you come back from Android's settings, where notifications may have changed. */
    fun refresh() {
        viewModelScope.launch {
            val undoFrom = keeper.undoFrom()
            _state.update { it.copy(undoFrom = undoFrom, canRemind = reminder.canNotify()) }
            daily.refresh()
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    fun suggestedFileName(): String = appContext.getString(R.string.backup_file_name, LocalDate.now(ZoneId.systemDefault()).toString())

    /** Called just before Android's "save" screen opens. */
    fun prepareSave(password: String) {
        newPassword = password
    }

    /** [uri] is the file you chose in Android's "save" screen; null if you left without choosing. */
    fun saveTo(uri: Uri?) {
        val password = newPassword
        newPassword = null
        if (uri == null) return
        busy(R.string.backup_busy_saving) {
            // No password means Android closed Copper meanwhile; you are asked to start again.
            if (password == null) return@busy R.string.backup_failed_save
            val file = try {
                keeper.make(password).also { write(uri, it) }
            } catch (e: IOException) {
                return@busy R.string.backup_failed_save
            } catch (e: SecurityException) {
                return@busy R.string.backup_failed_save
            }
            if (!isWritten(uri, file)) return@busy R.string.backup_failed_check
            keeper.saved()
            reminder.clear()
            R.string.backup_done_saved
        }
    }

    fun noPicker() {
        newPassword = null
        _state.update { it.copy(message = R.string.backup_failed_no_picker) }
    }

    /** [uri] is the backup you chose; null if you left without choosing. */
    fun openFile(uri: Uri?) {
        if (uri == null) return
        busy(R.string.backup_busy_opening) {
            val file = try {
                read(uri)
            } catch (e: IOException) {
                return@busy R.string.backup_failed_read
            } catch (e: SecurityException) {
                return@busy R.string.backup_failed_read
            }
            keeper.check(file)
            chosenFile = file
            _state.update { it.copy(restore = Restore.AskPassword()) }
            null
        }
    }

    fun unlock(password: String) {
        val file = chosenFile ?: return cancelRestore()
        busy(R.string.backup_busy_opening) {
            try {
                val contents = keeper.open(file, password)
                val now = Amounts(keeper.current().database)
                opened = contents
                _state.update { it.copy(restore = Restore.Confirm(contents.madeAt, Amounts(contents.database), now)) }
                null
            } catch (e: BackupException) {
                if (e.problem != BackupProblem.WRONG_PASSWORD) throw e
                _state.update { it.copy(restore = Restore.AskPassword(wrong = true)) }
                null
            }
        }
    }

    fun confirmRestore() {
        val contents = opened ?: return cancelRestore()
        cancelRestore()
        busy(R.string.backup_busy_restoring) {
            keeper.restore(contents)
            R.string.backup_done_restored
        }
    }

    fun cancelRestore() {
        chosenFile = null
        opened = null
        _state.update { it.copy(restore = null) }
    }

    fun undo() = busy(R.string.backup_busy_restoring) {
        keeper.undo()
        R.string.backup_done_undone
    }

    /** One thing at a time. [work] returns what to tell you, if anything. */
    private fun busy(@StringRes what: Int, work: suspend () -> Int?) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = what, message = null) }
        viewModelScope.launch {
            val message = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                cancelRestore()
                e.problem.text
            } catch (e: Exception) {
                // Nothing is logged: a message could hold what is in the backup.
                cancelRestore()
                if (what == R.string.backup_busy_saving) R.string.backup_failed_save else R.string.backup_failed_restore
            }
            _state.update { it.copy(busy = null, message = message) }
            refresh()
        }
    }

    private suspend fun write(uri: Uri, file: ByteArray) = withContext(Dispatchers.IO) {
        val stream = appContext.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No file to write to")
        stream.use { it.write(file) }
    }

    /** Reads the file back. A cloud app may need a moment to take it in, so it gets a few tries. */
    private suspend fun isWritten(uri: Uri, file: ByteArray): Boolean {
        repeat(CHECKS) { attempt ->
            if (attempt > 0) delay(1_000)
            val same = try {
                read(uri).contentEquals(file)
            } catch (e: IOException) {
                false
            } catch (e: SecurityException) {
                false
            }
            if (same) return true
        }
        return false
    }

    private suspend fun read(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val stream = appContext.contentResolver.openInputStream(uri) ?: throw IOException("No file to read")
        // Far more than years of payments; anything larger isn't a backup and could fill the memory.
        stream.use { it.readNBytes(MAX_BYTES) }
    }

    private companion object {
        const val CHECKS = 4
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}

@get:StringRes
internal val BackupProblem.text: Int
    get() = when (this) {
        BackupProblem.NOT_A_BACKUP -> R.string.backup_problem_not_backup
        BackupProblem.DAMAGED -> R.string.backup_problem_damaged
        BackupProblem.WRONG_PASSWORD -> R.string.backup_problem_password
        BackupProblem.NEWER -> R.string.backup_problem_newer
    }
