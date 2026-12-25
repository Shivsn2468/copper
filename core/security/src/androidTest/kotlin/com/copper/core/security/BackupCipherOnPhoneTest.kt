package com.copper.core.security

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real cost of a password on a real phone: it must fit in memory and not take forever. */
@RunWith(AndroidJUnit4::class)
class BackupCipherOnPhoneTest {
    @Test
    fun lockingAndOpeningAtFullStrengthWorksInReasonableTime() {
        val plain = ByteArray(500_000) { (it % 251).toByte() }
        val cipher = BackupCipher()
        val start = System.nanoTime()
        val file = cipher.lock(plain, "made-up password")
        val locked = System.nanoTime()
        assertArrayEquals(plain, cipher.unlock(file, "made-up password"))
        val opened = System.nanoTime()
        val runtime = Runtime.getRuntime()
        Log.i("CopperTiming", "lock ${(locked - start) / 1_000_000} ms, open ${(opened - locked) / 1_000_000} ms, memory limit ${runtime.maxMemory() shr 20} MB")
        assertTrue("Too slow to use", opened - start < 60_000_000_000)
    }
}
