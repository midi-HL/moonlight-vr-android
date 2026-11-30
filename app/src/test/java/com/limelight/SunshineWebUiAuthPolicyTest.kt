package com.limelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SunshineWebUiAuthPolicyTest {
    @Test
    fun rejectedCachedCredentialsAreNotReused() {
        assertNull(
            reusableHttpAuthCredentials(
                handlerAllowsReuse = false,
                savedCredentials = arrayOf("user", "rejected-password")
            )
        )
    }

    @Test
    fun acceptedCachedCredentialsRemainReusable() {
        assertEquals(
            "user" to "saved-password",
            reusableHttpAuthCredentials(
                handlerAllowsReuse = true,
                savedCredentials = arrayOf("user", "saved-password")
            )
        )
    }

    @Test
    fun incompleteCachedCredentialsAreNotReused() {
        assertNull(
            reusableHttpAuthCredentials(
                handlerAllowsReuse = true,
                savedCredentials = arrayOf("user")
            )
        )
    }
}
