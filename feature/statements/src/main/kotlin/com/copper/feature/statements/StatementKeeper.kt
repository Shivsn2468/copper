package com.copper.feature.statements

import com.copper.core.database.LedgerRepository
import com.copper.core.feature.FeatureIds
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/** Reads a statement, compares it with the ledger, and adds the payments you ticked. The file itself is never kept. */
@Singleton
internal class StatementKeeper @Inject constructor(
    private val ledger: LedgerRepository,
    private val settings: SettingsRepository,
) {
    /** Outlives the screen, so adding isn't cut off halfway. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val adding = Mutex()

    suspend fun read(file: ByteArray): Statement = withContext(Dispatchers.Default) { KotakStatement.read(file) }

    suspend fun compare(statement: Statement): Comparison {
        val from = statement.rows.minOf { it.paidAt }.minus(AROUND)
        val to = statement.rows.maxOf { it.paidAt }.plus(AROUND)
        val entries = ledger.transactionsBetween(from, to)
        return withContext(Dispatchers.Default) { StatementMatch.compare(statement.rows, entries) }
    }

    /**
     * Adds the [chosen] rows of [statement] and returns how many. It compares once more first: an SMS
     * may have brought one of them while you were looking at the list, or the button was tapped twice.
     */
    suspend fun add(statement: Statement, chosen: Set<StatementRow>): Int = scope.async {
        adding.withLock {
            val saved = compare(statement).saved.toSet()
            val added = ledger.addAll(statement.rows.filter { it in chosen && it !in saved }.map { it.toEntry() })
            if (added > 0 && FeatureIds.SORTING !in settings.switchedOffFeatures.first()) ledger.sortUnsorted()
            added
        }
    }.await()

    private companion object {
        /** Entries a day either side are compared too, and "a day" can be almost two in hours. */
        val AROUND: Duration = Duration.ofDays(2)
    }
}
