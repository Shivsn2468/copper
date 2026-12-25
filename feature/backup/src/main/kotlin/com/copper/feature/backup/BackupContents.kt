package com.copper.feature.backup

import com.copper.core.database.DatabaseDump
import com.copper.core.model.BackupException
import com.copper.core.model.BackupProblem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.Instant
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * What is inside a backup once it is unlocked: the whole database, which features were off, and how far
 * bank SMS had been read. The app lock isn't in it, because that depends on the phone.
 */
internal data class BackupContents(
    val madeAt: Instant,
    val featuresOff: Set<String>,
    val smsReadUpTo: Long?,
    val database: DatabaseDump,
) {
    fun toBytes(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(bytes)).use { out ->
            out.writeInt(LAYOUT)
            out.writeLong(madeAt.toEpochMilli())
            out.writeInt(featuresOff.size)
            featuresOff.sorted().forEach(out::writeUTF)
            out.writeBoolean(smsReadUpTo != null)
            out.writeLong(smsReadUpTo ?: 0)
            database.writeTo(out)
        }
        return bytes.toByteArray()
    }

    companion object {
        private const val LAYOUT = 1

        fun of(bytes: ByteArray): BackupContents = try {
            DataInputStream(GZIPInputStream(ByteArrayInputStream(bytes))).use { input ->
                if (input.readInt() > LAYOUT) throw BackupException(BackupProblem.NEWER)
                val madeAt = Instant.ofEpochMilli(input.readLong())
                val featuresOff = List(input.readInt().also { if (it !in 0..1_000) throw IOException("Wrong size") }) { input.readUTF() }.toSet()
                val hasMark = input.readBoolean()
                val mark = input.readLong()
                BackupContents(madeAt, featuresOff, mark.takeIf { hasMark }, DatabaseDump.readFrom(input))
            }
        } catch (e: IOException) {
            throw BackupException(BackupProblem.DAMAGED, e)
        }
    }
}
