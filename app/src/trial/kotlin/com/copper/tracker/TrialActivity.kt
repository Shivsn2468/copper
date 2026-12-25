package com.copper.tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.copper.core.database.BackupRepository
import com.copper.core.database.BillRepository
import com.copper.core.database.BudgetRepository
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRepository
import com.copper.core.model.Bill
import com.copper.core.model.Budget
import com.copper.core.model.BudgetAlert
import com.copper.core.model.DefaultCategory
import com.copper.core.model.Direction
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.model.TransactionSource
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import javax.inject.Inject

/**
 * Only in "Copper Test". From the laptop:
 *   adb shell am start -n com.copper.tracker.trial/com.copper.tracker.TrialActivity --es do fill
 *   adb shell am start -n com.copper.tracker.trial/com.copper.tracker.TrialActivity --es do summary --es name before
 * "fill" adds made-up data to every kind of table. "summary" writes each table's row count and a
 * fingerprint to files/<name>.txt, so two summaries can be compared without showing any data.
 */
@AndroidEntryPoint
class TrialActivity : ComponentActivity() {
    @Inject lateinit var ledger: LedgerRepository
    @Inject lateinit var budgets: BudgetRepository
    @Inject lateinit var bills: BillRepository
    @Inject lateinit var lending: LendingRepository
    @Inject lateinit var backups: BackupRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            when (intent.getStringExtra("do")) {
                "fill" -> fill()
                "summary" -> summary(intent.getStringExtra("name").orEmpty().filter(Char::isLetterOrDigit))
            }
            finish()
        }
    }

    private suspend fun fill() {
        val now = Instant.now()
        val spending = DefaultCategory.entries.filter { it.kind.name == "SPENDING" }
        ledger.addAll(
            (1..PAYMENTS).map { number ->
                Transaction(
                    amount = Money(number * 1_37L),
                    direction = if (number % 9 == 0) Direction.CREDIT else Direction.DEBIT,
                    accountId = number % 3 + 1L,
                    categoryId = if (number % 9 == 0 || number % 5 == 0) null else spending[number % spending.size].id,
                    occurredAt = now.minus(Duration.ofHours(number * 4L)),
                    merchant = "Made-up shop ${number % 40} ₹ \"é\"",
                    note = if (number % 7 == 0) "Line one\nline two, नमस्ते 🎉" else null,
                    source = TransactionSource.entries[number % 4],
                    upiReference = if (number % 2 == 0) "%012d".format(400_000_000_000 + number) else null,
                    isTransfer = number % 50 == 0,
                    isIgnored = number % 77 == 0,
                )
            },
        )
        ledger.rememberPayee("Made-up shop 5", DefaultCategory.GROCERIES.id)
        val month = YearMonth.now()
        budgets.put(Budget(DefaultCategory.GROCERIES.id, month, Money(5_000_00), rollover = true))
        budgets.recordAlerts(month, listOf(BudgetAlert(DefaultCategory.GROCERIES.id, 80)))
        val rent = bills.save(Bill(name = "Made-up rent", amount = Money(9_000_00), from = month, dueDay = 31, payee = "Made-up landlord"))
        bills.markPaid(rent, month, month.atDay(1), null)
        bills.reject(rent, 1)
        bills.dismiss("made-up gym", "Made-up gym")
        val asha = lending.addPerson("Asha (made up)")
        val lent = ledger.save(Transaction(amount = Money(600_00), direction = Direction.DEBIT, accountId = 1, categoryId = null, occurredAt = now, merchant = "ASHA MADEUP"))
        lending.mark(lent, listOf(LoanPart(asha, Money(600_00))))
    }

    private suspend fun summary(name: String) {
        val dump = backups.read()
        val lines = dump.tables.map { table ->
            val bytes = ByteArrayOutputStream().also { dump.copy(tables = listOf(table), lastIds = emptyMap()).writeTo(DataOutputStream(it)) }
            "${table.name} ${table.rows.size} ${fingerprint(bytes.toByteArray())}"
        }
        File(filesDir, "$name.txt").writeText((lines + "last ids ${fingerprint(dump.lastIds.toSortedMap().toString().toByteArray())}").joinToString("\n", postfix = "\n"))
    }

    private fun fingerprint(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).take(8).joinToString("") { "%02x".format(it) }

    private companion object {
        const val PAYMENTS = 2_000
    }
}
