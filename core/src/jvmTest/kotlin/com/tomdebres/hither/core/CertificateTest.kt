package com.tomdebres.hither.core

import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.KeyStore
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** A server whose certificate nobody signed, over the app's own engine: told as such, and never asked over http instead. */
class CertificateTest {
    @get:Rule val folder = TemporaryFolder()
    private val servers = mutableListOf<HttpServer>()
    private val here = InetSocketAddress(InetAddress.getLoopbackAddress(), 0)

    @After
    fun stop() = servers.forEach { it.stop(0) }

    private fun HttpServer.answering(): HttpServer = apply {
        createContext("/") { exchange ->
            val body = """{"initialized":true,"localLogin":true}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        start()
        servers += this
    }

    private fun selfSigned(): HttpServer {
        val store = File(folder.root, "self-signed.p12")
        val made = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-alias", "it", "-keyalg", "RSA", "-dname", "CN=localhost",
            "-ext", "san=dns:localhost,ip:127.0.0.1", "-storetype", "PKCS12", "-keystore", store.path, "-storepass", "changeit", "-validity", "2",
        ).redirectErrorStream(true).start()
        val said = made.inputStream.bufferedReader().readText()
        assertEquals(said, 0, made.waitFor())
        val keys = KeyStore.getInstance("PKCS12").apply { store.inputStream().use { load(it, "changeit".toCharArray()) } }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, "changeit".toCharArray()) }
        val tls = SSLContext.getInstance("TLS").apply { init(managers.keyManagers, null, null) }
        return HttpsServer.create(here, 0).apply { httpsConfigurator = HttpsConfigurator(tls) }.answering()
    }

    private fun failure(typed: String): SignInFailure = runBlocking {
        try {
            val found = ServerFinder({ SeerrClient(OkHttp.create(), it, AcceptAllCookiesStorage()) }, null).find(typed)
            fail("found ${found.baseUrl}")
            throw AssertionError()
        } catch (e: SeerrException) {
            signInFailure(e)
        }
    }

    @Test
    fun `a certificate nobody signed is told`() {
        assertEquals(SignInFailure.BAD_CERTIFICATE, failure("https://localhost:${selfSigned().address.port}"))
    }

    @Test
    fun `http on the port asked over https is no certificate's fault`() {
        assertEquals(SignInFailure.UNREACHABLE, failure("https://localhost:${HttpServer.create(here, 0).answering().address.port}"))
    }

    @Test
    fun `in the home http is found where https has nobody`() = runBlocking {
        val port = HttpServer.create(here, 0).answering().address.port
        val found = ServerFinder({ SeerrClient(OkHttp.create(), it, AcceptAllCookiesStorage()) }, null).find("localhost:$port")
        assertTrue(found.baseUrl, found.baseUrl == "http://localhost:$port")
    }
}
