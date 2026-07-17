package com.feng.suixinji.web

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeWebAddressPolicyTest {
    @Test
    fun acceptsPublicHttpsAndRejectsPrivateOrMixedDnsAnswers() {
        val public = InetAddress.getByName("8.8.8.8")
        val private = InetAddress.getByName("192.168.1.10")
        val answers = mapOf(
            "public.example" to listOf(public),
            "private.example" to listOf(private),
            "mixed.example" to listOf(public, private),
        )
        val policy = SafeWebAddressPolicy(NetworkAddressResolver { answers[it].orEmpty() })

        assertEquals(listOf(public), policy.resolvePublicAddresses("public.example"))
        assertFails { policy.resolvePublicAddresses("private.example") }
        assertFails { policy.resolvePublicAddresses("mixed.example") }
        assertEquals("public.example", policy.validateUrl("https://public.example/page").host)
    }

    @Test
    fun rejectsUnsafeSchemesCredentialsPortsAndInternalNames() {
        val policy = SafeWebAddressPolicy(NetworkAddressResolver { listOf(InetAddress.getByName("8.8.8.8")) })

        assertFails { policy.validateUrl("http://example.com/") }
        assertFails { policy.validateUrl("https://user:secret@example.com/") }
        assertFails { policy.validateUrl("https://example.com:8443/") }
        assertFails { policy.validateUrl("https://service.internal/") }
        assertFails { policy.validateUrl("file:///data/data/secret") }
    }

    @Test
    fun addressClassifierCoversReservedIpv4AndIpv6Ranges() {
        assertTrue(isUnsafeAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(isUnsafeAddress(InetAddress.getByName("100.64.0.1")))
        assertTrue(isUnsafeAddress(InetAddress.getByName("198.51.100.9")))
        assertTrue(isUnsafeAddress(InetAddress.getByName("fc00::1")))
        assertTrue(isUnsafeAddress(InetAddress.getByName("2001:db8::1")))
        assertFalse(isUnsafeAddress(InetAddress.getByName("8.8.4.4")))
        assertFalse(isUnsafeAddress(InetAddress.getByName("2606:4700:4700::1111")))
    }

    private fun assertFails(block: () -> Unit) {
        val failed = runCatching(block).isFailure
        assertTrue("Expected operation to fail", failed)
    }
}
