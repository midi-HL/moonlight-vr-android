package com.limelight.computers

import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvHTTP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegacyComputerAddressParserTest {
    @Test
    fun v3AddressBlobPreservesTrailingEmptyFields() {
        val parsed = LegacyComputerAddressParser.parseV3("192.168.1.20_47989;;;")

        assertEquals(4, parsed.size)
        assertEquals(ComputerDetails.AddressTuple("192.168.1.20", 47989), parsed[0])
        assertNull(parsed[1])
        assertNull(parsed[2])
        assertNull(parsed[3])
    }

    @Test
    fun v3AddressBlobParsesExplicitPortsAndIpv6Field() {
        val parsed = LegacyComputerAddressParser.parseV3(
            "192.168.1.20_47989;203.0.113.4_50000;;2001:db8::1_48010"
        )

        assertEquals(4, parsed.size)
        assertEquals(ComputerDetails.AddressTuple("192.168.1.20", 47989), parsed[0])
        assertEquals(ComputerDetails.AddressTuple("203.0.113.4", 50000), parsed[1])
        assertNull(parsed[2])
        assertEquals(ComputerDetails.AddressTuple("2001:db8::1", 48010), parsed[3])
    }

    @Test
    fun v3AddressWithoutPortUsesDefaultHttpPort() {
        assertEquals(
            listOf(ComputerDetails.AddressTuple("192.168.1.20", NvHTTP.DEFAULT_HTTP_PORT)),
            LegacyComputerAddressParser.parseV3("192.168.1.20")
        )
    }
}
