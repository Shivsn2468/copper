package com.copper.core.database

import androidx.sqlite.db.SupportSQLiteDatabase
import com.copper.core.model.DefaultAccount
import com.copper.core.model.DefaultCategory

/**
 * Inserts the default accounts and categories that are not there yet. Existing rows are
 * never changed, so a renamed account or an archived category stays as you left it.
 */
internal fun seedDefaults(db: SupportSQLiteDatabase) {
    db.beginTransaction()
    try {
        DefaultAccount.entries.forEach {
            db.execSQL(
                "INSERT OR IGNORE INTO accounts (id, key, name, kind) VALUES (?, ?, ?, ?)",
                arrayOf<Any>(it.id, it.key, it.displayName, it.kind.name),
            )
        }
        DefaultCategory.entries.forEach {
            db.execSQL(
                "INSERT OR IGNORE INTO categories (id, kind, defaultKey, customName, archived) " +
                    "VALUES (?, ?, ?, NULL, 0)",
                arrayOf<Any>(it.id, it.kind.name, it.name),
            )
        }
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
}
