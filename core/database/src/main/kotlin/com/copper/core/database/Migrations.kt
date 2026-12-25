package com.copper.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Steps that bring an older database up to date without losing anything. Each one runs once, inside
 * a transaction: if it fails, the database stays as it was.
 */
internal val MIGRATIONS: Array<Migration> = arrayOf(AddBudgets, AddBills, AddLending)

/** Phase 7: two new tables. The existing ones aren't touched. */
private object AddBudgets : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budgets` (`categoryId` INTEGER NOT NULL, `fromMonth` INTEGER NOT NULL, " +
                "`limitPaise` INTEGER NOT NULL, `rollover` INTEGER NOT NULL, PRIMARY KEY(`categoryId`, `fromMonth`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budget_alerts` (`categoryId` INTEGER NOT NULL, `month` INTEGER NOT NULL, " +
                "`percent` INTEGER NOT NULL, PRIMARY KEY(`categoryId`, `month`, `percent`))",
        )
    }
}

/** Phase 8: four new tables. The existing ones aren't touched. */
private object AddBills : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bills` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`amountPaise` INTEGER, `amountChanges` INTEGER NOT NULL, `repeats` TEXT NOT NULL, " +
                "`fromMonth` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `categoryId` INTEGER, `payee` TEXT, " +
                "`remindDays` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bill_months` (`billId` INTEGER NOT NULL, `month` INTEGER NOT NULL, " +
                "`paidOnDay` INTEGER, `transactionId` INTEGER, `reminded` INTEGER NOT NULL, " +
                "`amountBeforePaise` INTEGER, `payeeBefore` TEXT, PRIMARY KEY(`billId`, `month`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bill_rejections` (`billId` INTEGER NOT NULL, `transactionId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`billId`, `transactionId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `dismissed_repeats` (`payeeKey` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "PRIMARY KEY(`payeeKey`))",
        )
    }
}

/** Phase 9: four new tables. The existing ones aren't touched; `people` has been there since version 1. */
private object AddLending : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `personId` INTEGER NOT NULL, " +
                "`kind` TEXT NOT NULL, `transactionId` INTEGER, `amountPaise` INTEGER NOT NULL, `direction` TEXT NOT NULL, " +
                "`atMillis` INTEGER NOT NULL, `isSpending` INTEGER NOT NULL, `note` TEXT, `wasTransfer` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_personId` ON `debts` (`personId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_transactionId` ON `debts` (`transactionId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `person_settings` (`personId` INTEGER NOT NULL, `hidden` INTEGER NOT NULL, " +
                "`remindOnDay` INTEGER, `reminded` INTEGER NOT NULL, PRIMARY KEY(`personId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `person_payees` (`payeeKey` TEXT NOT NULL, `personId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`payeeKey`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS `loan_rejections` (`transactionId` INTEGER NOT NULL, PRIMARY KEY(`transactionId`))")
    }
}
