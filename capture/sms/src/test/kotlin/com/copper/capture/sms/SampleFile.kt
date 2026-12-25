package com.copper.capture.sms

import java.io.File

/** One masked SMS from `samples/<bank>.txt`. */
data class Sample(val id: String, val sender: String, val body: String)

/**
 * Reads the masked sample files in the repository's `samples` folder. Gradle passes the folder's
 * path in the `copper.samples` system property (see this module's build file).
 *
 * Layout: lines starting with `#` are notes; each message starts with
 * `=== id | type guess | sender | date` and its text follows on the next lines.
 */
object SampleFile {

    fun load(name: String): List<Sample> {
        val dir = System.getProperty("copper.samples") ?: error("copper.samples is not set")
        val samples = mutableListOf<Sample>()
        var header: List<String>? = null
        val body = StringBuilder()

        fun finish() {
            val h = header ?: return
            samples += Sample(id = h[0], sender = h[2], body = body.toString().trim())
            body.clear()
        }

        File(dir, name).readLines(Charsets.UTF_8).forEach { line ->
            when {
                line.startsWith("===") -> {
                    finish()
                    header = line.removePrefix("===").split("|").map { it.trim() }
                }
                line.startsWith("#") && header == null -> Unit
                else -> if (header != null) body.appendLine(line)
            }
        }
        finish()
        return samples
    }
}
