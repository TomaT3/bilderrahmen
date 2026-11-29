package de.tomat3.bilderrahmen

import java.io.InputStream
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Android 6 kennt die Roots von Let's Encrypt (ISRG) und Google Trust Services nicht, mit denen Cloudflare
 * seine Edge-Zertifikate ausstellt. Die App bringt sie deshalb in res/raw/extra_roots.pem mit (aus dem
 * Mozilla-Bundle) und vertraut ihnen zusätzlich zum System-Store. Die Hostnamenprüfung bleibt unverändert.
 */
object Tls {
    fun loadCertificates(pem: InputStream): List<X509Certificate> =
        pem.use { CertificateFactory.getInstance("X.509").generateCertificates(it).map { c -> c as X509Certificate } }

    fun trustManagerFor(keyStore: KeyStore?): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(keyStore)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    fun trustManagerForRoots(roots: List<X509Certificate>): X509TrustManager {
        val store = KeyStore.getInstance(KeyStore.getDefaultType())
        store.load(null, null)
        roots.forEachIndexed { i, cert -> store.setCertificateEntry("extra-$i", cert) }
        return trustManagerFor(store)
    }

    fun socketFactory(extraRootsPem: InputStream): SSLSocketFactory {
        val trust = CompositeTrustManager(trustManagerFor(null), trustManagerForRoots(loadCertificates(extraRootsPem)))
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(trust), null)
        return context.socketFactory
    }
}

/** Vertraut einer Kette, wenn der System-Store ([primary]) oder die mitgelieferten Roots ([fallback]) ihr vertrauen. */
class CompositeTrustManager(
    private val primary: X509TrustManager,
    private val fallback: X509TrustManager,
) : X509TrustManager {

    override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
        try {
            primary.checkServerTrusted(chain, authType)
        } catch (first: CertificateException) {
            try {
                fallback.checkServerTrusted(chain, authType)
            } catch (second: CertificateException) {
                second.addSuppressed(first)
                throw second
            }
        }
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
        throw CertificateException("Client-Zertifikate werden nicht unterstützt")

    override fun getAcceptedIssuers(): Array<X509Certificate> = primary.acceptedIssuers + fallback.acceptedIssuers
}
