package com.limelight.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ManualComputerAddressParserTest {
    @Test
    fun bareIpv6NumericSuffixRemainsPartOfTheHost() {
        for (host in listOf("::1234", "2001:db8::1:1234", "2001:db8:0:1::1234:5678")) {
            val uri = ManualComputerAddressParser.parse(host)

            assertNotNull(host, uri)
            assertEquals(host, uri!!.host.removeSurrounding("[", "]"))
            assertEquals(-1, uri.port)
        }
    }

    @Test
    fun separatePortFieldIsAppliedToTheCompleteIpv6Host() {
        for (host in listOf("2001:db8::1:1234", "[2001:db8::1:1234]")) {
            val target = ManualComputerAddressParser.buildConnectionTarget(host, "48010")
            val uri = ManualComputerAddressParser.parse(target)

            assertEquals("[2001:db8::1:1234]:48010", target)
            assertEquals("2001:db8::1:1234", uri!!.host.removeSurrounding("[", "]"))
            assertEquals(48010, uri.port)
        }
    }

    @Test
    fun blankPortFieldKeepsTheDefaultPortAvailable() {
        val target = ManualComputerAddressParser.buildConnectionTarget("2001:db8::1:1234", "")
        val uri = ManualComputerAddressParser.parse(target)

        assertEquals("2001:db8::1:1234", uri!!.host.removeSurrounding("[", "]"))
        assertEquals(-1, uri.port)
    }

    @Test
    fun bracketedIpv6CanCarryAnExplicitInlinePort() {
        val uri = ManualComputerAddressParser.parse("[2001:db8::1]:48010")

        assertEquals("2001:db8::1", uri!!.host.removeSurrounding("[", "]"))
        assertEquals(48010, uri.port)
    }

    @Test
    fun retainsIpv4AndDomainInputsWithOptionalPorts() {
        for (host in listOf("192.168.1.2", "duoipad.local")) {
            val noPort = ManualComputerAddressParser.parse(host)
            assertEquals(host, noPort!!.host)
            assertEquals(-1, noPort.port)

            val target = ManualComputerAddressParser.buildConnectionTarget(host, "48010")
            val withPort = ManualComputerAddressParser.parse(target)
            assertEquals(host, withPort!!.host)
            assertEquals(48010, withPort.port)
        }
    }

    @Test
    fun malformedBareIpv6DoesNotGuessAnInlinePort() {
        // 47989 is not a valid IPv6 segment. Use the separate port field or [address]:port.
        assertNull(ManualComputerAddressParser.parse("2001:db8::1:47989"))
        assertNull(ManualComputerAddressParser.parse("[2001:db8::1"))
        assertNull(ManualComputerAddressParser.parse(""))
    }
}
