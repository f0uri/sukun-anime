package com.youssef.sukun.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The DNS-over-HTTPS answer, read the way Cloudflare writes it.
 *
 * This is the piece that has to be right for a blocked name to work again, and it is the only
 * piece of the fallback that can be checked without a network: a body with both record types
 * must give only the addresses of the type that was asked for, and a body with no answers must
 * give nothing rather than a wrong address.
 */
class DohDnsTest {

    private val body = """
        {
          "Status": 0,
          "TC": false,
          "RD": true,
          "RA": true,
          "AD": false,
          "CD": false,
          "Question": [{"name": "anime4up.xyz", "type": 1}],
          "Answer": [
            {"name": "anime4up.xyz", "type": 1, "TTL": 300, "data": "185.244.36.144"},
            {"name": "anime4up.xyz", "type": 28, "TTL": 300, "data": "2606:4700::6810:2490"}
          ]
        }
    """.trimIndent()

    @Test
    fun theAnswerCarriesTheAddressOfTheTypeThatWasAskedFor() {
        val addresses = DohDns.parseAddresses(body, 1)

        assertEquals(1, addresses.size)
        assertEquals("185.244.36.144", addresses.first().hostAddress)
    }

    @Test
    fun anIpv6AnswerIsNotHandedBackAsAnIpv4One() {
        val addresses = DohDns.parseAddresses(body, 28)

        assertEquals(1, addresses.size)
        assertTrue(addresses.first().hostAddress.contains(':'))
    }

    @Test
    fun aBodyWithNoAnswersIsNoAddressRatherThanAGuess() {
        assertTrue(DohDns.parseAddresses("""{"Status":3,"Answer":[]}""", 1).isEmpty())
        assertTrue(DohDns.parseAddresses("""{"Status":3}""", 1).isEmpty())
        assertTrue(DohDns.parseAddresses(null, 1).isEmpty())
        assertTrue(DohDns.parseAddresses("not json", 1).isEmpty())
    }
}
