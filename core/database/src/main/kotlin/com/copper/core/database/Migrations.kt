package com.copper.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Steps that bring an older database up to date without losing anything. Each one runs once, inside
 * a transaction: if it fails, the database stays as it was.
 */
internal val MIGRATIONS: Array<Migration> = arrayOf(AddBudgets)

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
