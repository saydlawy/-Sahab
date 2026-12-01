package com.saydlawy.sahab.feature.torrent.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class TorrServerDiscovery(
    @Suppress("UNUSED_PARAMETER") client: OkHttpClient,
) {
    // Dedicated client without RetryInterceptor or shared disk cache for fast, reliable LAN probing.
    private val fastClient = OkHttpClient.Builder()
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 64
        })
        .connectTimeout(900, TimeUnit.MILLISECONDS)
        .readTimeout(1_200, TimeUnit.MILLISECONDS)
        .callTimeout(1_500, TimeUnit.MILLISECONDS)
        .build()

    suspend fun findWorkingServer(
        savedUrl: String,
        headers: Map<String, String> = emptyMap(),
    ): String? = withContext(Dispatchers.IO) {
        val cleanSaved = savedUrl.trim().trimEnd('/')
        if (cleanSaved.toHttpUrlOrNull() != null && isServerAlive(cleanSaved, headers)) {
            return@withContext cleanSaved
        }

        val savedPort = cleanSaved.toHttpUrlOrNull()?.port ?: DEFAULT_PORT
        val localUrl = "http://127.0.0.1:$savedPort"
        if (localUrl != cleanSaved && isServerAlive(localUrl, headers)) {
            return@withContext localUrl
        }

        if (savedPort != DEFAULT_PORT) {
            val defaultLocal = "http://127.0.0.1:$DEFAULT_PORT"
            if (defaultLocal != cleanSaved && isServerAlive(defaultLocal, headers)) {
                return@withContext defaultLocal
            }
        }

        scanLanSubnets(port = savedPort, headers = headers)
            ?: if (savedPort != DEFAULT_PORT) scanLanSubnets(port = DEFAULT_PORT, headers = headers) else null
    }

    private suspend fun scanLanSubnets(
        port: Int,
        headers: Map<String, String>,
    ): String? = coroutineScope {
        val prefixes = localIpv4Prefixes()
        if (prefixes.isEmpty()) return@coroutineScope null

        val found = AtomicReference<String?>(null)
        for (prefix in prefixes) {
            val candidates = (1..254).map { host -> "http://$prefix.$host:$port" }
            for (batch in candidates.chunked(48)) {
                if (found.get() != null) return@coroutineScope found.get()
                batch.map { url ->
                    async(Dispatchers.IO) {
                        if (found.get() == null && isServerAlive(url, headers)) {
                            found.compareAndSet(null, url)
                        }
                    }
                }.awaitAll()
            }
            if (found.get() != null) return@coroutineScope found.get()
        }
        found.get()
    }

    private fun isServerAlive(baseUrl: String, headers: Map<String, String>): Boolean {
        return runCatching {
            val req = Request.Builder()
                .url("$baseUrl/echo")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            fastClient.newCall(req).execute().use { resp ->
                resp.isSuccessful || resp.code == 401
            }
        }.getOrDefault(false)
    }

    private fun localIpv4Prefixes(): List<String> {
        val prefixes = LinkedHashSet<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val lastDot = ip.lastIndexOf('.')
                        if (lastDot > 0) prefixes.add(ip.substring(0, lastDot))
                    }
                }
            }
        }
        return prefixes.toList()
    }

    companion object {
        private const val DEFAULT_PORT = 8090
    }
}
