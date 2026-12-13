package com.youssef.sukun.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A missing secret must never break a release, and a stray value must never be treated as
 * an address.
 */
class ResolverConfigTest {

    @Test
    fun anAbsentSecretLeavesTheResolverOff() {
        assertNull(ResolverConfig.parse(null))
        assertNull(ResolverConfig.parse(""))
        assertNull(ResolverConfig.parse("   "))
    }

    @Test
    fun anythingThatIsNotAnHttpAddressIsTreatedAsAbsent() {
        assertNull(ResolverConfig.parse("resolver.example.com"))
        assertNull(ResolverConfig.parse("ftp://resolver.example.com"))
        assertNull(ResolverConfig.parse("not a url"))
    }

    @Test
    fun aRealAddressIsKeptWithoutATrailingSlash() {
        assertEquals(
            "https://resolver.example.com",
            ResolverConfig.parse("https://resolver.example.com/")
        )
        assertEquals(
            "https://resolver.example.com/api",
            ResolverConfig.parse("  https://resolver.example.com/api  ")
        )
    }
}
