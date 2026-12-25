package com.copper.core.database

import android.content.Context
import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** One table: the SQL that builds it and its indices, and every row. A value is a Long, a String or null. */
data class TableDump(val name: String, val createSql: List<String>, val columns: List<String>, val rows: List<List<Any?>>) {
    /** Never the rows: a text like this can end up in an error message. */
    override fun toString() = "TableDump($name, ${rows.size} rows)"
}

/**
 * Everything in the database, held in memory, for a backup. It carries the SQL of its own tables, so a
 * backup from an older Copper can be rebuilt as it was and then updated with the usual migrations.
 */
data class DatabaseDump(
    val version: Int,
    val tables: List<TableDump>,
    /** The last id each table gave out, so an id that was deleted is never used again. */
    val lastIds: Map<String, Long>,
) {
    /** How many payments, bills or people are in here, to show before a restore. */
    val payments: Int get() = count("transactions")
    val bills: Int get() = count("bills")
    val people: Int get() = count("people")

    private fun count(table: String) = tables.firstOrNull { it.name == table }?.rows?.size ?: 0

    override fun toString() = "DatabaseDump(version $version, $tables)"

    fun writeTo(out: DataOutputStream) {
        out.writeInt(version)
        out.writeList(tables) { table ->
            writeText(table.name)
            writeList(table.createSql) { writeText(it) }
            writeList(table.columns) { writeText(it) }
            writeList(table.rows) { row ->
                row.forEach { value ->
                    when (value) {
                        null -> writeByte(NULL)
                        is Long -> { writeByte(NUMBER); writeLong(value) }
                        is String -> { writeByte(TEXT); writeText(value) }
                        else -> error("Unexpected value in ${table.name}")
                    }
                }
            }
        }
        out.writeList(lastIds.toSortedMap().entries.toList()) { (table, id) -> writeText(table); writeLong(id) }
    }

    companion object {
        private const val NULL = 0
        private const val NUMBER = 1
        private const val TEXT = 2

        /** Throws an [IOException] when the data isn't what [writeTo] wrote. */
        fun readFrom(input: DataInputStream): DatabaseDump {
            val version = input.readInt()
            // Newer tables may be written in ways this Copper doesn't know, so it doesn't try.
            if (version > CopperDatabase.VERSION) throw BackupException(BackupProblem.NEWER)
            val tables = input.readList {
                val name = readText()
                val sql = readList { readText() }
                val columns = readList { readText() }
                val rows = readList {
                    columns.map {
                        when (readByte().toInt()) {
                            NULL -> null
                            NUMBER -> readLong()
                            TEXT -> readText()
                            else -> throw IOException("Unknown kind of value")
                        }
                    }
                }
                TableDump(name, sql, columns, rows)
            }
            return DatabaseDump(version, tables, input.readList { readText() to readLong() }.toMap())
        }

        private fun DataOutputStream.writeText(text: String) {
            val bytes = text.toByteArray()
            writeInt(bytes.size)
            write(bytes)
        }

        private fun DataInputStream.readText(): String {
            val size = readInt()
            val bytes = if (size < 0) ByteArray(0) else readNBytes(size)
            if (bytes.size != size) throw IOException("Text cut short")
            return String(bytes)
        }

        private inline fun <T> DataOutputStream.writeList(items: List<T>, write: DataOutputStream.(T) -> Unit) {
            writeInt(items.size)
            items.forEach { write(it) }
        }

        // The list grows as it is read, so a wrong size runs out of data instead of out of memory.
        private inline fun <T> DataInputStream.readList(readItem: DataInputStream.() -> T): List<T> {
            val size = readInt()
            if (size < 0) throw IOException("Wrong size")
            return buildList { repeat(size) { add(readItem()) } }
        }
    }
}

/** Tables that belong to Android and Room, not to your data. */
private val NOT_YOURS = setOf("android_metadata", "room_master_table")

private fun SupportSQLiteDatabase.tableNames(): List<String> =
    query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { it.rows() }
        .map { it.single() as String }
        .filterNot { it in NOT_YOURS || it.startsWith("sqlite_") }

private fun SupportSQLiteDatabase.columnsOf(table: String): List<String> =
    query("SELECT name FROM pragma_table_info('$table') ORDER BY cid").use { it.rows() }.map { it.single() as String }

private fun SupportSQLiteDatabase.rowsOf(table: String, columns: List<String>): List<List<Any?>> =
    query("SELECT ${columns.quoted()} FROM `$table` ORDER BY rowid").use { it.rows() }

private fun SupportSQLiteDatabase.lastIds(): Map<String, Long> =
    query("SELECT name, seq FROM sqlite_sequence").use { it.rows() }.associate { (name, id) -> name as String to id as Long }

private fun List<String>.quoted() = joinToString { "`$it`" }

private fun Cursor.rows(): List<List<Any?>> = buildList {
    while (moveToNext()) {
        add(
            (0 until columnCount).map { column ->
                when (getType(column)) {
                    Cursor.FIELD_TYPE_NULL -> null
                    Cursor.FIELD_TYPE_INTEGER -> getLong(column)
                    Cursor.FIELD_TYPE_STRING -> getString(column)
                    // Copper has no such columns; leaving one out silently would be a bad backup.
                    else -> error("Unexpected kind of value")
                }
            },
        )
    }
}

/** Reads everything. Call it inside a transaction, so nothing changes halfway. */
internal fun SupportSQLiteDatabase.dump(version: Int): DatabaseDump = DatabaseDump(
    version = version,
    tables = tableNames().map { table ->
        val sql = query("SELECT sql FROM sqlite_master WHERE tbl_name = '$table' AND type IN ('table', 'index') AND sql IS NOT NULL ORDER BY type DESC, name")
            .use { it.rows() }.map { it.single() as String }
        val columns = columnsOf(table)
        TableDump(table, sql, columns, rowsOf(table, columns))
    },
    lastIds = lastIds(),
)

/**
 * Replaces everything with [dump], then reads it all back and compares. Call it inside a transaction:
 * if anything throws, or the phone dies, the data from before is still there.
 */
internal fun SupportSQLiteDatabase.replaceWith(dump: DatabaseDump) {
    val tables = dump.tables.associateBy { it.name }
    val fits = tables.size == dump.tables.size && tables.keys == tableNames().toSet() &&
        tables.values.all { it.columns.toSet() == columnsOf(it.name).toSet() && it.columns.distinct().size == it.columns.size }
    if (!fits) throw BackupException(BackupProblem.DAMAGED)
    tables.keys.forEach { execSQL("DELETE FROM `$it`") }
    fill(dump)
    val same = tables.values.all { it.rows == rowsOf(it.name, it.columns) } && dump.lastIds == lastIds()
    if (!same) throw BackupException(BackupProblem.DAMAGED)
}

private fun SupportSQLiteDatabase.fill(dump: DatabaseDump) {
    for (table in dump.tables) {
        if (table.rows.isEmpty()) continue
        val marks = table.columns.joinToString { "?" }
        compileStatement("INSERT INTO `${table.name}` (${table.columns.quoted()}) VALUES ($marks)").use { insert ->
            for (row in table.rows) {
                insert.clearBindings()
                row.forEachIndexed { index, value ->
                    when (value) {
                        null -> insert.bindNull(index + 1)
                        is Long -> insert.bindLong(index + 1, value)
                        else -> insert.bindString(index + 1, value as String)
                    }
                }
                insert.executeInsert()
            }
        }
    }
    // Last, because every insert above moves these.
    execSQL("DELETE FROM sqlite_sequence")
    dump.lastIds.forEach { (table, id) -> execSQL("INSERT INTO sqlite_sequence (name, seq) VALUES (?, ?)", arrayOf<Any>(table, id)) }
}

/**
 * Brings a dump from an older Copper up to date. It is rebuilt in a database that exists only in memory
 * and updated there with the same migrations an app update uses, so your own database isn't touched.
 */
internal fun DatabaseDump.upgraded(context: Context): DatabaseDump {
    if (version == CopperDatabase.VERSION) return this
    if (version > CopperDatabase.VERSION) throw BackupException(BackupProblem.NEWER)
    val sql = tables.flatMap { it.createSql }
    if (version < 1 || !sql.all { it.startsWith("CREATE TABLE") || it.startsWith("CREATE INDEX") || it.startsWith("CREATE UNIQUE INDEX") }) {
        throw BackupException(BackupProblem.DAMAGED)
    }
    val callback = object : SupportSQLiteOpenHelper.Callback(version) {
        override fun onCreate(db: SupportSQLiteDatabase) = Unit
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
    val inMemory = SupportSQLiteOpenHelper.Configuration.builder(context).name(null).callback(callback).build()
    return FrameworkSQLiteOpenHelperFactory().create(inMemory).use { helper ->
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            sql.forEach(db::execSQL)
            db.fill(this)
            var at = version
            while (at < CopperDatabase.VERSION) {
                val step = MIGRATIONS.single { it.startVersion == at }
                step.migrate(db)
                at = step.endVersion
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        db.dump(CopperDatabase.VERSION)
    }
}
