package com.trop.android.network

import android.content.Context
import android.os.Build
import com.trop.android.R
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Provides an OkHttpClient hardened for Android 5.1 (API 22):
 * - Explicitly forces TLS 1.2 support via Tls12SocketFactory on API 22.
 * - Combines system root CAs with the bundled cacert.pem so modern HTTPS certs
 *   (e.g. ISRG Root X1 for Let's Encrypt) continue working on old Lollipop ROMs.
 */
object HttpClientProvider {

    @Volatile
    private var cachedClient: OkHttpClient? = null

    val client: OkHttpClient
        get() = cachedClient ?: OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()

    fun init(context: Context) {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        try {
            val trustManager = buildCombinedTrustManager(context)
            val sslContext = SSLContext.getInstance("TLSv1.2")
            sslContext.init(null, arrayOf(trustManager), null)

            val socketFactory = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.LOLLIPOP_MR1) {
                Tls12SocketFactory(sslContext.socketFactory)
            } else {
                sslContext.socketFactory
            }
            builder.sslSocketFactory(socketFactory, trustManager)

            val tlsSpec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                .tlsVersions(TlsVersion.TLS_1_2, TlsVersion.TLS_1_3)
                .build()
            builder.connectionSpecs(listOf(tlsSpec, ConnectionSpec.COMPATIBLE_TLS))
        } catch (_: Exception) {
            // Fall back to default system TLS stack if custom trust store init fails.
        }

        cachedClient = builder.build()
    }

    private fun buildCombinedTrustManager(context: Context): X509TrustManager {
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        var certIndex = 0

        // Load system trust anchors first.
        val systemTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        systemTmf.init(null as KeyStore?)
        for (tm in systemTmf.trustManagers) {
            if (tm is X509TrustManager) {
                for (cert in tm.acceptedIssuers) {
                    keyStore.setCertificateEntry("sys_$certIndex", cert)
                    certIndex++
                }
            }
        }

        // Load bundled cacert.pem from res/raw.
        val cf = CertificateFactory.getInstance("X.509")
        val rawStream: InputStream = context.resources.openRawResource(R.raw.cacert)
        rawStream.use { stream ->
            val certs = cf.generateCertificates(stream)
            for (cert in certs) {
                if (cert is X509Certificate) {
                    keyStore.setCertificateEntry("bundled_$certIndex", cert)
                    certIndex++
                }
            }
        }

        val combinedTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        combinedTmf.init(keyStore)
        return combinedTmf.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    private class Tls12SocketFactory(
        private val delegate: SSLSocketFactory
    ) : SSLSocketFactory() {

        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
            patch(delegate.createSocket(s, host, port, autoClose))

        override fun createSocket(host: String?, port: Int): Socket =
            patch(delegate.createSocket(host, port))

        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            patch(delegate.createSocket(host, port, localHost, localPort))

        override fun createSocket(host: InetAddress?, port: Int): Socket =
            patch(delegate.createSocket(host, port))

        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            patch(delegate.createSocket(address, port, localAddress, localPort))

        private fun patch(socket: Socket): Socket {
            if (socket is SSLSocket) {
                socket.enabledProtocols = arrayOf("TLSv1.2")
            }
            return socket
        }
    }
}
