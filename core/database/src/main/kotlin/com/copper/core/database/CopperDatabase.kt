package com.copper.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    version = CopperDatabase.VERSION,
    exportSchema = true,
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        RuleEntity::class,
        PersonEntity::class,
        BudgetEntity::class,
        BudgetAlertEntity::class,
        BillEntity::class,
        BillMonthEntity::class,
        BillRejectionEntity::class,
        DebtEntity::class,
        PersonSettingsEntity::class,
        PersonPayeeEntity::class,
        LoanRejectionEntity::class,
        DismissedRepeatEntity::class,
    ],
)
abstract class CopperDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun ruleDao(): RuleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun billDao(): BillDao
    abstract fun lendingDao(): LendingDao

    companion object {
        const val FILE_NAME = "copper.db"

        /** Goes up by one with every change to the tables; each step has a migration in [MIGRATIONS]. */
        const val VERSION = 4

        /**
         * Opens the database, encrypted on disk with SQLCipher (AES-256) using [passphrase].
         * Every schema change adds a tested migration to [MIGRATIONS]; there is deliberately no
         * destructive fallback, so an update can never wipe your history.
         */
        fun openEncrypted(context: Context, passphrase: ByteArray, name: String = FILE_NAME): CopperDatabase {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context.applicationContext, CopperDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .addMigrations(*MIGRATIONS)
                .addCallback(SeedDefaults)
                .build()
        }
    }
}

/** Adds any missing default accounts and categories each time the database opens. */
internal object SeedDefaults : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) = seedDefaults(db)
}
