package com.limelight.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressPrefixMatcherTest {
    @Test
    fun slash23TreatsTheLowBitOfTheThirdOctetAsAHostBit() {
        assertTrue(AddressPrefixMatcher.matches(ipv4(192, 168, 0, 10), ipv4(192, 168, 1, 10), 23))
        assertFalse(AddressPrefixMatcher.matches(ipv4(192, 168, 0, 10), ipv4(192, 168, 2, 10), 23))
    }

    @Test
    fun slash25TreatsTheHighBitOfTheLastOctetAsANetworkBit() {
        assertTrue(AddressPrefixMatcher.matches(ipv4(192, 168, 0, 10), ipv4(192, 168, 0, 126), 25))
        assertFalse(AddressPrefixMatcher.matches(ipv4(192, 168, 0, 10), ipv4(192, 168, 0, 138), 25))
    }

    @Test
    fun everyIpv4PrefixDistinguishesEachNetworkBitFromEachHostBit() {
        val address = ipv4(192, 168, 0, 10)
        for (prefix in 0..32) {
            assertTrue(AddressPrefixMatcher.matches(address, address.copyOf(), prefix))
            for (bitFromMostSignificant in 0 until 32) {
                val peer = address.copyOf()
                val octet = bitFromMostSignificant / 8
                peer[octet] = (peer[octet].toInt() xor
                    (0x80 ushr (bitFromMostSignificant % 8))).toByte()
                assertEquals("prefix /$prefix, changed bit $bitFromMostSignificant",
                    bitFromMostSignificant >= prefix,
                    AddressPrefixMatcher.matches(address, peer, prefix))
            }
        }
    }

    @Test
    fun zeroAndFullLengthPrefixesUseTheWholeAddressDomain() {
        assertTrue(AddressPrefixMatcher.matches(ipv4(0, 0, 0, 0), ipv4(255, 255, 255, 255), 0))
        assertTrue(AddressPrefixMatcher.matches(ipv4(255, 255, 255, 255), ipv4(255, 255, 255, 255), 32))
        assertFalse(AddressPrefixMatcher.matches(ipv4(255, 255, 255, 255), ipv4(255, 255, 255, 254), 32))
    }

    @Test
    fun invalidPrefixesAndDifferentAddressFamiliesDoNotMatch() {
        assertFalse(AddressPrefixMatcher.matches(byteArrayOf(), byteArrayOf(), 0))
        assertFalse(AddressPrefixMatcher.matches(ByteArray(4), ByteArray(16), 0))
        assertFalse(AddressPrefixMatcher.matches(ByteArray(4), ByteArray(4), -1))
        assertFalse(AddressPrefixMatcher.matches(ByteArray(4), ByteArray(4), 33))
    }

    private fun ipv4(vararg octets: Int): ByteArray = octets.map { it.toByte() }.toByteArray()
}
