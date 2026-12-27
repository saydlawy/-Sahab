package com.saydlawy.sahab.feature.instantwatch.sync

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean

class QrSyncReceiverSession(
    private val scope: CoroutineScope,
    private val onReceived: (InstantWatchTransferPayload, String) -> Unit,
) {
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var lanJob: Job? = null
    @Volatile
    private var firestoreListener: ListenerRegistration? = null
    private val handled = AtomicBoolean(false)

    fun start(onReady: (QrPairSession) -> Unit) {
        close()
        handled.set(false)
        val code = InstantWatchQrSync.randomCode(6)
        val token = InstantWatchQrSync.randomCode(10)

        lanJob = scope.launch(Dispatchers.IO) {
            val lanIp = InstantWatchQrSync.findLocalIpv4()
            var boundPort: Int? = null
            if (lanIp != null) {
                runCatching {
                    val ss = ServerSocket(0)
                    serverSocket = ss
                    boundPort = ss.localPort
                }
            }
            val session = QrPairSession(code = code, token = token, lanIp = lanIp, lanPort = boundPort)
            withContext(Dispatchers.Main) { onReady(session) }

            startFirestoreListener(code, token)
            listenLanSocket(code, token)
        }
    }

    private fun startFirestoreListener(code: String, token: String) = runCatching {
        val docRef = FirebaseFirestore.getInstance().collection(InstantWatchQrSync.COLLECTION).document(code)
        docRef.set(mapOf("status" to "waiting", "token" to token, "createdAt" to System.currentTimeMillis()))
        firestoreListener = docRef.addSnapshotListener { snap, _ ->
            if (handled.get()) return@addSnapshotListener
            val raw = snap?.getString("payload") ?: return@addSnapshotListener
            val parsed = runCatching { qrSyncJson.decodeFromString<InstantWatchTransferPayload>(raw) }.getOrNull()
                ?: return@addSnapshotListener
            if (handled.compareAndSet(false, true)) {
                runCatching { docRef.delete() }
                close()
                scope.launch(Dispatchers.Main) { onReceived(parsed, "أونلاين (السحابة)") }
            }
        }
    }

    private fun listenLanSocket(code: String, token: String) {
        val ss = serverSocket ?: return
        while (!handled.get() && !ss.isClosed) {
            val accepted = runCatching { ss.accept() }.getOrNull() ?: break
            runCatching {
                accepted.use { client ->
                    client.soTimeout = 4000
                    val rawText = readHttpRequest(BufferedInputStream(client.getInputStream())).toString(Charsets.UTF_8)
                    val idx = rawText.indexOf("\r\n\r\n")
                    val headers = if (idx >= 0) rawText.substring(0, idx) else rawText
                    val body = if (idx >= 0) rawText.substring(idx + 4) else ""
                    if (headers.contains("t=$token") && body.isNotBlank()) {
                        val parsed = qrSyncJson.decodeFromString<InstantWatchTransferPayload>(body)
                        client.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".toByteArray())
                        if (handled.compareAndSet(false, true)) {
                            runCatching { FirebaseFirestore.getInstance().collection(InstantWatchQrSync.COLLECTION).document(code).delete() }
                            close()
                            scope.launch(Dispatchers.Main) { onReceived(parsed, "أوفلاين (Wi-Fi)") }
                        }
                    } else {
                        client.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    }
                }
            }
        }
    }

    private fun readHttpRequest(input: BufferedInputStream): ByteArray {
        val buf = ByteArrayOutputStream()
        var p3 = 0; var p2 = 0; var p1 = 0
        while (true) {
            val b = input.read()
            if (b == -1) break
            buf.write(b)
            if (p3 == '\r'.code && p2 == '\n'.code && p1 == '\r'.code && b == '\n'.code) break
            p3 = p2; p2 = p1; p1 = b
            if (buf.size() > 16_384) break
        }
        val len = Regex("(?i)Content-Length:\\s*(\\d+)").find(buf.toString("UTF-8"))?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (len in 1..2_000_000) {
            val body = ByteArray(len)
            var read = 0
            while (read < len) {
                val n = input.read(body, read, len - read)
                if (n <= 0) break
                read += n
            }
            buf.write(body, 0, read)
        }
        return buf.toByteArray()
    }

    fun close() {
        firestoreListener?.remove()
        firestoreListener = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        lanJob?.cancel()
        lanJob = null
    }
}
