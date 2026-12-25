package com.copper.feature.backup

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.copper.core.database.BackupRepository
import com.copper.core.database.CopperDatabase
import com.copper.core.database.LedgerRepository
import com.copper.core.database.LendingRepository
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.FeatureCatalog
import com.copper.core.feature.FeatureEntry
import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import com.copper.core.model.Direction
import com.copper.core.model.LoanPart
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import com.copper.core.security.AesGcmKeyWrapper
import com.copper.core.security.Argon2Cost
import com.copper.core.security.BackupCipher
import com.copper.core.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.crypto.spec.SecretKeySpec

/** The whole way from one Copper through a locked file into another, as on two phones. */
@RunWith(RobolectricTestRunner::class)
class BackupKeeperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val noon = Instant.parse("2027-01-05T06:30:00Z")
    private val password = "made-up password"
    private val phones = mutableListOf<Phone>()

    /** One phone with Copper on it. */
    private inner class Phone(scope: TestScope, number: Int = phones.size) {
        val database = Room.inMemoryDatabaseBuilder(context, CopperDatabase::class.java).allowMainThreadQueries().build()
        val ledger = LedgerRepository(dagger.Lazy { database }, emptySet())
        val lending = LendingRepository(dagger.Lazy { database }, ledger)
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = scope.backgroundScope, produceFile = { File(folder.root, "$number.preferences_pb") }),
        )
        val switched = mutableListOf<Pair<String, Boolean>>()
        var refreshed = 0
        val copy = File(folder.root, "copy-$number.bin")
        val key = SecretKeySpec(ByteArray(32) { (it + number).toByte() }, "AES")

        private inner class Feature(override val id: String) : FeatureEntry {
            override val title = 0
            override val icon = Icons.Rounded.Save
            override val startRoute: String? = null
            override val canSwitchOff = true
            override suspend fun onSwitched(context: Context, on: Boolean) {
                switched += id to on
            }
        }

        val keeper = BackupKeeper(
            context, BackupRepository(context, dagger.Lazy { database }, ledger), settings,
            FeatureCatalog(listOf("bills", "insights", "backup").map { Feature(it) }),
            object : DailyChecks { override suspend fun refresh() { refreshed++ } },
            BackupCipher(Argon2Cost(memoryKib = 64, passes = 1, lanes = 1)), AesGcmKeyWrapper { key }, copy,
        ) { Clock.fixed(noon, ZoneOffset.UTC) }

        suspend fun data() = keeper.current().database

        init { phones += this }
    }

    @After
    fun close() = phones.forEach { it.database.close() }

    private fun payment(rupees: Long, payee: String = "Test Shop") = Transaction(
        amount = Money(rupees * 100), direction = Direction.DEBIT, accountId = 1, categoryId = null, occurredAt = noon, merchant = payee,
    )

    /** A new install has the default accounts and categories; reading its own data back in adds them here. */
    private suspend fun TestScope.installed() = Phone(this).also { phone ->
        BackupRepository(context, dagger.Lazy { phone.database }, phone.ledger).replaceWith(phone.data())
    }

    private suspend fun problem(block: suspend () -> Unit): BackupProblem = try {
        block()
        throw AssertionError("Nothing went wrong")
    } catch (e: BackupException) {
        e.problem
    }

    @Test
    fun `a backup restored on another phone gives the same data and settings`() = runTest {
        val old = installed()
        val id = old.ledger.save(payment(500, "ASHA TEST"))
        old.lending.mark(id, listOf(LoanPart(old.lending.addPerson("Asha"), Money(500_00))))
        old.settings.setFeatureOn("insights", false)
        old.settings.setSmsReadUpTo(1_000)
        old.settings.setAppLockEnabled(true)
        val file = old.keeper.make(password)

        val new = installed()
        new.settings.setSmsReadUpTo(9_000)
        new.settings.setFeatureOn("bills", false)
        new.keeper.check(file)
        val opened = new.keeper.open(file, password)
        assertEquals(noon, opened.madeAt)
        assertEquals(1, opened.database.payments)
        assertEquals(1, opened.database.people)
        new.keeper.restore(opened)

        assertEquals(old.data(), new.data())
        assertEquals(setOf("insights"), new.settings.switchedOffFeatures.first())
        assertEquals(1_000L, new.settings.smsReadUpTo.first())
        assertEquals(noon.toEpochMilli(), new.settings.backupTimes.first().madeAt)
        assertFalse("The app lock belongs to the phone", new.settings.appLock.first().enabled)
        // Only what changed is told: bills came back on, insights went off.
        assertEquals(setOf("bills" to true, "insights" to false), new.switched.toSet())
        assertEquals(1, new.refreshed)
    }

    @Test
    fun `nothing readable is in the file`() = runTest {
        val phone = installed()
        phone.ledger.save(payment(500, "Readable Marker"))
        val text = String(phone.keeper.make(password), Charsets.ISO_8859_1)
        assertFalse(text.contains("Readable"))
        assertFalse(text.contains("transactions"))
    }

    @Test
    fun `a wrong password or a damaged file changes nothing`() = runTest {
        val phone = installed()
        phone.ledger.save(payment(500))
        val file = phone.keeper.make(password)
        phone.ledger.save(payment(700))
        val before = phone.data()
        assertEquals(BackupProblem.WRONG_PASSWORD, problem { phone.keeper.open(file, "another password") })
        assertEquals(BackupProblem.DAMAGED, problem { phone.keeper.check(file.copyOf(file.size - 10)) })
        assertEquals(BackupProblem.NOT_A_BACKUP, problem { phone.keeper.check("a photo".toByteArray()) })
        assertEquals(before, phone.data())
        assertNull(phone.keeper.undoFrom())
    }

    @Test
    fun `a restore can be undone, once`() = runTest {
        val phone = installed()
        phone.ledger.save(payment(500))
        phone.settings.setSmsReadUpTo(1_000)
        val file = phone.keeper.make(password)
        phone.ledger.save(payment(700))
        phone.settings.setSmsReadUpTo(5_000)
        val before = phone.data()

        phone.keeper.restore(phone.keeper.open(file, password))
        assertEquals(1, phone.data().payments)
        assertNotNull(phone.keeper.undoFrom())
        assertFalse(String(phone.copy.readBytes(), Charsets.ISO_8859_1).contains("Test Shop"))

        phone.keeper.undo()
        assertEquals(before, phone.data())
        assertEquals(5_000L, phone.settings.smsReadUpTo.first())
        assertNull(phone.keeper.undoFrom())
    }

    @Test
    fun `a restore that fails changes nothing and keeps the earlier copy`() = runTest {
        val phone = installed()
        phone.ledger.save(payment(500))
        val good = phone.keeper.open(phone.keeper.make(password), password)
        phone.ledger.save(payment(700))
        phone.keeper.restore(good)
        val copy = phone.copy.readBytes()
        val before = phone.data()

        val broken = good.copy(featuresOff = setOf("bills"), smsReadUpTo = 1, database = good.database.copy(tables = good.database.tables.drop(1)))
        assertEquals(BackupProblem.DAMAGED, problem { phone.keeper.restore(broken) })
        assertEquals(before, phone.data())
        assertEquals(emptySet<String>(), phone.settings.switchedOffFeatures.first())
        assertNull(phone.settings.smsReadUpTo.first())
        assertTrue(copy.contentEquals(phone.copy.readBytes()))
        assertEquals(emptyList<File>(), folder.root.listFiles()!!.filter { it.name.endsWith(".new") })
    }

    @Test
    fun `without room for the copy there is no restore`() = runTest {
        val phone = installed()
        phone.ledger.save(payment(500))
        val good = phone.keeper.open(phone.keeper.make(password), password)
        phone.ledger.save(payment(700))
        val before = phone.data()
        // A folder in the way stands in for a full phone.
        File(phone.copy.path + ".new").mkdirs()
        val failed = runCatching { phone.keeper.restore(good) }.exceptionOrNull()
        assertTrue("$failed", failed is IOException)
        assertEquals(before, phone.data())
    }

    @Test
    fun `contents that were scrambled before locking are refused`() = runTest {
        val bytes = installed().keeper.current().toBytes()
        assertEquals(BackupProblem.DAMAGED, problem { BackupContents.of(bytes.copyOf(bytes.size / 2)) })
        assertEquals(BackupProblem.DAMAGED, problem { BackupContents.of(ByteArray(50)) })
    }
}
