package com.limelight.preferences

import java.net.URI
import java.net.URISyntaxException

/** Parses the manual host field without treating an IPv6 address segment as a port. */
internal object ManualComputerAddressParser {
    fun parse(rawUserInput: String): URI? {
        // The form already has a separate port field. A bare IPv6 literal always denotes
        // the complete address; inline IPv6 ports must use the unambiguous [address]:port form.
        val authority = if (!rawUserInput.startsWith("[") && rawUserInput.count { it == ':' } >= 2) {
            "[$rawUserInput]"
        } else {
            rawUserInput
        }

        return try {
            URI("moonlight://$authority").takeIf { !it.host.isNullOrEmpty() }
        } catch (_: URISyntaxException) {
            null
        }
    }

    fun buildConnectionTarget(hostAddress: String, portTextValue: String): String {
        return if (portTextValue.isEmpty()) {
            hostAddress
        } else if (hostAddress.startsWith("[") || hostAddress.count { it == ':' } < 2) {
            "$hostAddress:$portTextValue"
        } else {
            "[$hostAddress]:$portTextValue"
        }
    }
}
