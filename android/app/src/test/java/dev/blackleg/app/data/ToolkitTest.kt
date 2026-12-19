package dev.blackleg.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class ToolkitTest {

    @Test
    fun `sha256 of abc matches the published digest`() {
        val digest = Toolkit.hashes("abc").first { it.label == "SHA-256" }.value
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", digest)
    }

    @Test
    fun `md5 and sha1 match the published digests`() {
        val digests = Toolkit.hashes("abc").associate { it.label to it.value }
        assertEquals("900150983cd24fb0d6963f7d28e17f72", digests["MD5"])
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", digests["SHA-1"])
    }

    @Test
    fun `base64 round trip`() {
        val encoded = Toolkit.encodings("hello world").first { it.label == "Base64" }.value
        assertEquals("aGVsbG8gd29ybGQ=", encoded)
        assertEquals("hello world", Toolkit.decodeBase64(encoded))
    }

    @Test
    fun `hex round trip`() {
        assertEquals("hi", Toolkit.decodeHex("6869"))
        assertEquals("6869", Toolkit.encodings("hi").first { it.label == "Hex" }.value)
    }

    @Test
    fun `rot13 is its own inverse`() {
        assertEquals("Uryyb", Toolkit.rot13("Hello"))
        assertEquals("Hello", Toolkit.rot13(Toolkit.rot13("Hello")))
    }

    @Test
    fun `malformed hex is rejected`() {
        try {
            Toolkit.decodeHex("zz")
            fail("Expected ApiException")
        } catch (expected: ApiException) {
            assertTrue(expected.message!!.isNotBlank())
        }
    }

    @Test
    fun `jwt flags unsigned and expired tokens`() {
        val header = encode("""{"alg":"none","typ":"JWT"}""")
        val payload = encode("""{"sub":"1234","exp":1}""")
        val info = Toolkit.jwt("$header.$payload.")

        assertTrue(info.header.contains("none"))
        assertTrue(info.payload.contains("1234"))
        assertTrue(info.warnings.any { it.contains("none") })
        assertTrue(info.warnings.any { it.contains("expired") })
        assertTrue(info.claims.any { it.label == "sub" && it.value == "1234" })
    }

    @Test
    fun `jwt rejects input without two segments`() {
        try {
            Toolkit.jwt("not-a-token")
            fail("Expected ApiException")
        } catch (expected: ApiException) {
            assertTrue(expected.message!!.contains("segments"))
        }
    }

    @Test
    fun `entropy grows with length and character variety`() {
        val short = Toolkit.entropy("abc")
        val long = Toolkit.entropy("aB3!aB3!aB3!aB3!")
        assertTrue(long.bits > short.bits)
        assertEquals("Very weak", short.label)
        assertEquals("Empty", Toolkit.entropy("").label)
    }

    @Test
    fun `passphrase uses the requested number of words`() {
        val phrase = Toolkit.passphrase(5, "-", appendDigits = false)
        assertEquals(5, phrase.split("-").size)
        assertTrue(Toolkit.passphraseBits(5) > Toolkit.passphraseBits(4))
        assertTrue(Toolkit.wordCount > 500)
    }

    private fun encode(json: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8))
}

class TargetsTest {

    @Test
    fun `scheme path query and port are stripped`() {
        assertEquals("example.com", Targets.clean("https://example.com/path?x=1"))
        assertEquals("example.com", Targets.clean("http://example.com:8080/"))
        assertEquals("example.com", Targets.clean("EXAMPLE.com."))
        assertEquals("example.com", Targets.clean("  example.com  "))
    }

    @Test
    fun `bracketed ipv6 is unwrapped`() {
        assertEquals("2001:db8::1", Targets.clean("https://[2001:db8::1]:443/x"))
    }

    @Test
    fun `address families are recognised`() {
        assertTrue(Targets.isIp("8.8.8.8"))
        assertTrue(Targets.isIp("2001:db8::1"))
        assertFalse(Targets.isIp("example.com"))
    }

    @Test
    fun `host rejects input that is not a name or address`() {
        try {
            Targets.host("not a host!")
            fail("Expected ApiException")
        } catch (expected: ApiException) {
            assertTrue(expected.message!!.isNotBlank())
        }
        try {
            Targets.host("")
            fail("Expected ApiException")
        } catch (expected: ApiException) {
            assertTrue(expected.message!!.isNotBlank())
        }
    }

    @Test
    fun `url always upgrades to https`() {
        assertEquals("https://example.com", Targets.url("http://example.com/login"))
    }
}
