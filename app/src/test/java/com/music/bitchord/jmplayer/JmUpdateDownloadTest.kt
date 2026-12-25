package com.music.bitchord.jmplayer

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmUpdateDownloadTest {
    @Test fun onlyTheExactDownloadIsUsedAgain() {
        val file = File.createTempFile("update", ".apk")
        try {
            file.writeBytes(ByteArray(300_000) { it.toByte() })
            val sha = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            assertTrue(JmUpdateService.isWhole(file, 300_000, sha))
            assertTrue(JmUpdateService.isWhole(file, null, sha.uppercase()))
            assertFalse(JmUpdateService.isWhole(file, 300_001, sha))
            assertFalse(JmUpdateService.isWhole(file, 300_000, null))
            file.appendBytes(byteArrayOf(1))
            assertFalse(JmUpdateService.isWhole(file, null, sha))
        } finally {
            file.delete()
        }
        assertFalse(JmUpdateService.isWhole(file, null, "0".repeat(64)))
    }
}
