package com.xeno.mupa.testing

import okhttp3.HttpUrl
import okhttp3.Interceptor
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Server HTTP sungguhan di komputer ini yang bisa dibuat seperti sinyal jelek: jeda panjang, pelan, putus di tengah,
 * atau diam total. Semua alamat internet diarahkan ke sini lewat [route], jadi kode yang diuji tetap memakai
 * OkHttp, batas waktu, dan kumpulan koneksinya yang asli.
 */
class BadSignalServer(private val answer: (Request) -> Answer) : Closeable {

    class Request(
        val host: String,
        val path: String,
        val query: Map<String, String>,
        val range: LongRange?,
        val body: String,
        val atMs: Long = System.nanoTime() / 1_000_000L,
    )

    class Answer(val code: Int, val body: ByteArray, val headers: Map<String, String> = emptyMap())

    /** Waktu pulang-pergi ke server. Sambungan baru membayar [NEW_CONNECTION_TRIPS] kali lebih dulu, seperti TCP + TLS. */
    @Volatile
    var roundTripMs: Long = 0L

    /** Kecepatan total untuk semua sambungan; 0 berarti tidak dibatasi. */
    @Volatile
    var bytesPerSecond: Int = 0

    /** Memutus sambungan setelah sekian byte isi; 0 berarti tidak pernah. */
    @Volatile
    var cutEveryBytes: Int = 0

    /** Sinyal tampak ada, tetapi tidak ada satu byte pun yang lewat. */
    @Volatile
    var isSilent: Boolean = false

    val requests = CopyOnWriteArrayList<Request>()

    private val server = ServerSocket(0, 64, InetAddress.getLoopbackAddress())
    private val open = ConcurrentHashMap.newKeySet<Connection>()
    private val pipe = Any()

    private class Connection(val socket: Socket) {
        @Volatile
        var isFrozen = false
    }

    init {
        thread(isDaemon = true, name = "sinyal-jelek") {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                val connection = Connection(socket.apply { tcpNoDelay = true })
                open.add(connection)
                thread(isDaemon = true) {
                    runCatching { serve(connection) }
                    open.remove(connection)
                    runCatching { socket.close() }
                }
            }
        }
    }

    /** Pindah jaringan: sambungan lama diam selamanya tanpa pernah ditutup, sambungan baru normal. */
    fun switchNetwork() = open.forEach { it.isFrozen = true }

    fun route(): Interceptor = Interceptor { chain ->
        val original = chain.request()
        val local = HttpUrl.Builder().scheme("http").host(server.inetAddress.hostAddress!!).port(server.localPort)
            .encodedPath(original.url.encodedPath).encodedQuery(original.url.encodedQuery).build()
        val response = chain.proceed(original.newBuilder().url(local).header(HOST_HEADER, original.url.host).build())
        response.newBuilder().request(original).build()
    }

    override fun close() {
        server.close()
        open.forEach { runCatching { it.socket.close() } }
    }

    private fun serve(connection: Connection) {
        val input = BufferedInputStream(connection.socket.getInputStream())
        val output = connection.socket.getOutputStream()
        var isNew = true
        while (true) {
            val request = read(input) ?: return
            requests.add(request)
            Thread.sleep(roundTripMs * if (isNew) 1 + NEW_CONNECTION_TRIPS else 1)
            isNew = false
            val reply = answer(request)
            waitForSignal(connection)
            val head = buildString {
                append("HTTP/1.1 ${reply.code} x\r\nContent-Length: ${reply.body.size}\r\n")
                reply.headers.forEach { (k, v) -> append("$k: $v\r\n") }
                append("\r\n")
            }
            output.write(head.toByteArray())
            if (!write(connection, output, reply.body)) return
        }
    }

    /** False bila sambungan diputus di tengah. */
    private fun write(connection: Connection, output: OutputStream, body: ByteArray): Boolean {
        var at = 0
        while (at < body.size) {
            waitForSignal(connection)
            var n = minOf(PIECE_BYTES, body.size - at)
            val cut = cutEveryBytes
            if (cut > 0) n = minOf(n, cut - at)
            if (n <= 0) return false
            val speed = bytesPerSecond
            if (speed > 0) synchronized(pipe) { Thread.sleep(n * 1_000L / speed) }
            output.write(body, at, n)
            output.flush()
            at += n
        }
        output.flush()
        return true
    }

    private fun waitForSignal(connection: Connection) {
        while ((isSilent || connection.isFrozen) && !server.isClosed) Thread.sleep(10L)
    }

    private fun read(input: InputStream): Request? {
        fun line(): String? {
            val sb = StringBuilder()
            while (true) {
                val c = input.read()
                if (c < 0) return null
                if (c == '\n'.code) return sb.toString().trimEnd('\r')
                sb.append(c.toChar())
            }
        }
        val target = (line() ?: return null).split(' ')[1]
        val headers = HashMap<String, String>()
        while (true) {
            val header = line() ?: return null
            if (header.isEmpty()) break
            headers[header.substringBefore(':').lowercase()] = header.substringAfter(':').trim()
        }
        val body = input.readNBytes(headers["content-length"]?.toInt() ?: 0).decodeToString()
        val query = target.substringAfter('?', "").split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        val range = headers["range"]?.removePrefix("bytes=")?.let {
            it.substringBefore('-').toLong()..(it.substringAfter('-').toLongOrNull() ?: Long.MAX_VALUE)
        }
        return Request(headers[HOST_HEADER.lowercase()].orEmpty(), target.substringBefore('?'), query, range, body)
    }

    companion object {
        const val NEW_CONNECTION_TRIPS = 2
        private const val PIECE_BYTES = 8 * 1024
        private const val HOST_HEADER = "X-Original-Host"

        fun json(text: String) = Answer(200, text.toByteArray(), mapOf("Content-Type" to "application/json"))

        /** Menjawab permintaan rentang seperti server audio YouTube. */
        fun audio(audio: ByteArray, request: Request): Answer {
            val from = (request.range?.first ?: 0L).toInt()
            if (from >= audio.size) return Answer(416, ByteArray(0))
            val to = minOf(request.range?.last ?: Long.MAX_VALUE, audio.size - 1L).toInt()
            return Answer(
                if (request.range == null) 200 else 206,
                audio.copyOfRange(from, to + 1),
                mapOf("Content-Type" to "audio/mp4", "Content-Range" to "bytes $from-$to/${audio.size}"),
            )
        }
    }
}
