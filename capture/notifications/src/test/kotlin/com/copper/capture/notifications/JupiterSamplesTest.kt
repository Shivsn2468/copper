package com.copper.capture.notifications

import com.copper.core.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every masked notification in `samples/notifications.txt` (never `samples/raw`), with what it must read as. */
class JupiterSamplesTest {

    private val expected = mapOf("jupiter-01" to Money(2_00))

    @Test
    fun `every sample reads as expected`() {
        val samples = load()
        assertTrue("no samples found", samples.isNotEmpty())
        assertEquals(expected, samples.mapValues { (_, f) ->
            val notification = PaymentNotifications.accept(JUPITER_PACKAGE, f["title"], f["text"], f["big"], 0)
            notification?.let(JupiterReader::moneyReceived)
        })
    }

    /** Id to fields. Each block: `=== id | type | date`, then `title:`, `text:` and maybe `big:` lines. */
    private fun load(): Map<String, Map<String, String>> {
        val dir = System.getProperty("copper.samples") ?: error("copper.samples is not set")
        return File(dir, "notifications.txt").readText(Charsets.UTF_8)
            .split(Regex("(?m)^=== ")).drop(1)
            .associate { block ->
                val lines = block.lines()
                lines.first().substringBefore('|').trim() to
                    lines.drop(1).filter { ": " in it }.associate { it.substringBefore(": ") to it.substringAfter(": ") }
            }
    }
}
