package de.tomat3.bilderrahmen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

class FrameConfigTest {
    private val pw = "a".repeat(24)

    @Test fun buildsImageUrl() {
        val config = FrameConfig.create("https://rahmen.example.org/", "oma-opa", pw)
        assertEquals("https://rahmen.example.org/frame/oma-opa/image.jpg", config.imageUrl)
    }

    @Test fun rejectsPlainHttpBadIdAndShortPassword() {
        assertThrows(IllegalArgumentException::class.java) { FrameConfig.create("http://x.org", "oma", pw) }
        assertThrows(IllegalArgumentException::class.java) { FrameConfig.create("https://x.org", "Oma/../x", pw) }
        assertThrows(IllegalArgumentException::class.java) { FrameConfig.create("https://x.org", "oma", "kurz") }
        assertThrows(IllegalArgumentException::class.java) { FrameConfig.create(null, null, null) }
    }

    @Test fun passwordNotInToString() {
        assertFalse(FrameConfig.create("https://x.org", "oma", pw).toString().contains(pw))
    }
}

class TlsTest {
    @Test fun bundledRootsAreTheSixCloudflareIssuers() {
        // Gradle führt Unit-Tests im Modulordner aus
        val certs = Tls.loadCertificates(File("src/main/res/raw/extra_roots.pem").inputStream())
        val names = certs.map { it.subjectX500Principal.name }
        val expected = listOf(
            "ISRG Root X1", "ISRG Root X2", "GTS Root R1", "GTS Root R4",
            "SSL.com TLS RSA Root CA 2022", "SSL.com TLS ECC Root CA 2022",
        )
        assertEquals(expected.size, certs.size)
        for (cn in expected) assertTrue(cn, names.any { it.contains("CN=$cn,") })
        certs.forEach { it.checkValidity() } // keines abgelaufen
    }

    private class Fake(val accept: Boolean) : X509TrustManager {
        var calls = 0
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            calls++
            if (!accept) throw CertificateException("nein")
        }
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    @Test fun systemStoreFirstThenBundledRoots() {
        val system = Fake(accept = true)
        val bundled = Fake(accept = true)
        CompositeTrustManager(system, bundled).checkServerTrusted(emptyArray(), "RSA")
        assertEquals(0, bundled.calls)

        val systemNo = Fake(accept = false)
        CompositeTrustManager(systemNo, bundled).checkServerTrusted(emptyArray(), "RSA")
        assertEquals(1, bundled.calls)
    }

    @Test fun rejectsWhenNeitherTrusts() {
        assertThrows(CertificateException::class.java) {
            CompositeTrustManager(Fake(false), Fake(false)).checkServerTrusted(emptyArray(), "RSA")
        }
    }
}
