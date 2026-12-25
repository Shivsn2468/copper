package com.copper.core.database

import org.json.JSONObject

/**
 * The SQL that builds an older database, taken from the schema file saved when that version was in
 * use, so a migration is tested against the real thing and not against a copy typed by hand.
 */
internal object OldVersion {
    /** Inside the `schemas` folder. Tests on the laptop read it from there, tests on the phone as an asset. */
    fun schema(version: Int) = "com.copper.core.database.CopperDatabase/$version.json"

    fun createSql(schema: String): List<String> {
        val database = JSONObject(schema).getJSONObject("database")
        val entities = database.getJSONArray("entities")
        val tables = (0 until entities.length()).map { entities.getJSONObject(it) }.flatMap { entity ->
            val name = entity.getString("tableName")
            val indices = entity.optJSONArray("indices")
            val statements = listOf(entity.getString("createSql")) +
                (0 until (indices?.length() ?: 0)).map { indices!!.getJSONObject(it).getString("createSql") }
            statements.map { it.replace("\${TABLE_NAME}", name) }
        }
        val setup = database.getJSONArray("setupQueries")
        return tables + (0 until setup.length()).map { setup.getString(it) }
    }
}
