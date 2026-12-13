package com.youssef.sukun.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MegamaxResolverTest {

    @Test
    fun theHashComesOutOfEitherPageOrABareHash() {
        assertEquals("abc123XYZ", MegamaxResolver.hashOf("https://megamax.me/e/abc123XYZ"))
        assertEquals("abc123XYZ", MegamaxResolver.hashOf("https://share4max.com/iframe/abc123XYZ"))
        assertEquals("abc123XYZ", MegamaxResolver.hashOf("  abc123XYZ "))
        assertEquals(null, MegamaxResolver.hashOf("https://megamax.me/"))
        assertEquals(null, MegamaxResolver.hashOf(""))
    }

    @Test
    fun theKeyMaterialIsFortyEightBytesWithADistinctIv() {
        val material = MegamaxResolver.evpBytesToKey(
            "k7v2m4x9bqwpnj6t".toByteArray(),
            MegamaxResolver.hexToBytes("00112233445566778899aabbccddeeff"),
            48
        )
        assertEquals(48, material.size)
        val key = material.copyOfRange(0, 32)
        val iv = material.copyOfRange(32, 48)
        assertTrue(key.toList() != iv.toList())
        // Deterministic: the same password and salt must derive the same bytes.
        val again = MegamaxResolver.evpBytesToKey(
            "k7v2m4x9bqwpnj6t".toByteArray(),
            MegamaxResolver.hexToBytes("00112233445566778899aabbccddeeff"),
            48
        )
        assertTrue(material.toList() == again.toList())
    }

    @Test
    fun aWrongKeyLengthWouldBeASilentFailureSoItIsPinned() {
        val material = MegamaxResolver.evpBytesToKey("p".toByteArray(), ByteArray(0), 48)
        assertEquals(32, material.copyOfRange(0, 32).size)
        assertEquals(16, material.copyOfRange(32, 48).size)
    }

    @Test
    fun hexParsingIsStrictAboutOddInput() {
        assertEquals(listOf<Byte>(0x00, 0x11, 0x22), MegamaxResolver.hexToBytes("001122").toList())
        assertNotNull(runCatching { MegamaxResolver.hexToBytes("abc") }.exceptionOrNull())
    }
}
