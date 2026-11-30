package com.limelight.preferences

/** Network prefixes count the most significant bits of each address byte first. */
internal object AddressPrefixMatcher {
    fun matches(first: ByteArray, second: ByteArray, prefixLength: Int): Boolean {
        if (first.isEmpty() || first.size != second.size ||
            prefixLength !in 0..first.size * 8) return false

        val wholeBytes = prefixLength / 8
        for (index in 0 until wholeBytes) {
            if (first[index] != second[index]) return false
        }
        val remainingBits = prefixLength % 8
        if (remainingBits == 0) return true

        val mask = (0xff shl (8 - remainingBits)) and 0xff
        return (first[wholeBytes].toInt() and mask) == (second[wholeBytes].toInt() and mask)
    }
}
