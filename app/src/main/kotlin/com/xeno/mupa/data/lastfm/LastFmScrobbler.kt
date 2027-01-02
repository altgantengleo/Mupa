package com.xeno.mupa.data.lastfm

import android.content.Context
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class LastFmState(
    val username: String = "",
    val scrobbleEnabled: Boolean = true,
    /** Halaman izin sudah dibuka di peramban, tetapi belum disetujui. */
    val isWaitingForApproval: Boolean = false,
) {
    val isConnected: Boolean get() = username.isNotBlank()
}

/**
 * Mencatat lagu yang didengar ke Last.fm. Catatan yang gagal terkirim karena jaringan disimpan dan dikirim bersama lagu berikutnya.
 */
@Singleton
class LastFmScrobbler internal constructor(
    private val client: OkHttpClient,
    private val vault: LastFmVault,
    private val pendingFile: File,
    private val apiKey: String,
    private val apiSecret: String,
    private val endpoint: String = "https://ws.audioscrobbler.com/2.0/",
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    @Inject
    constructor(@ApplicationContext context: Context, client: OkHttpClient) : this(
        client = client,
        vault = KeystoreLastFmVault(context),
        pendingFile = File(context.filesDir, "mupa_lastfm_pending.json"),
        apiKey = BuildConfig.LASTFM_API_KEY,
        apiSecret = BuildConfig.LASTFM_API_SECRET,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val sendLock = Mutex()
    private val _state = MutableStateFlow(readState())
    val state: StateFlow<LastFmState> = _state.asStateFlow()

    private fun readState() = LastFmState(
        username = vault.username.takeIf { vault.sessionKey != null }.orEmpty(),
        scrobbleEnabled = vault.scrobbleEnabled,
        isWaitingForApproval = vault.pendingToken != null,
    )

    /** Meminta token lalu mengembalikan alamat halaman izin Last.fm. */
    suspend fun startSignIn(): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val token = call("auth.getToken", emptyMap())["token"]?.jsonPrimitive?.contentOrNull ?: throw IOException("Last.fm: no token")
            vault.pendingToken = token
            _state.value = readState()
            "https://www.last.fm/api/auth/?api_key=$apiKey&token=$token"
        }
    }

    /** Dipanggil sesudah pengguna memberi izin di peramban. */
    suspend fun finishSignIn(): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val token = vault.pendingToken ?: throw IOException("Last.fm: sign-in not started")
            val session = try {
                call("auth.getSession", mapOf("token" to token))["session"]!!.jsonObject
            } catch (error: LastFmException) {
                if (error.code != ERROR_NOT_APPROVED_YET) cancelSignIn()
                throw error
            }
            val name = session["name"]!!.jsonPrimitive.contentOrNull.orEmpty()
            vault.sessionKey = session["key"]!!.jsonPrimitive.contentOrNull
            if (vault.sessionKey == null) throw IOException("Last.fm: session could not be stored")
            // Catatan milik akun sebelumnya tidak boleh masuk ke akun ini.
            if (vault.username != name) sendLock.withLock { pendingFile.delete() }
            vault.username = name
            cancelSignIn()
            name
        }
    }

    fun cancelSignIn() {
        vault.pendingToken = null
        _state.value = readState()
    }

    fun signOut() {
        vault.sessionKey = null
        vault.username = ""
        cancelSignIn()
        scope.launch { sendLock.withLock { pendingFile.delete() } }
    }

    fun setScrobbleEnabled(enabled: Boolean) {
        vault.scrobbleEnabled = enabled
        _state.value = readState()
    }

    private fun canSend(track: Track): Boolean =
        _state.value.isConnected && _state.value.scrobbleEnabled && track.title.isNotBlank() && track.artistName.isNotBlank()

    fun nowPlaying(track: Track): Job? {
        if (!canSend(track)) return null
        return scope.launch {
            runSuspendCatching {
                callSigned(
                    "track.updateNowPlaying",
                    buildMap {
                        put("artist", track.artistName)
                        put("track", track.title)
                        track.albumTitle?.takeIf { it.isNotBlank() }?.let { put("album", it) }
                        if (track.durationMs > 0L) put("duration", (track.durationMs / 1000L).toString())
                    },
                )
            }
        }
    }

    /** Last.fm menolak lagu yang panjangnya 30 detik atau kurang. */
    fun scrobble(track: Track, startedAtEpochSec: Long, durationSec: Int): Job? {
        if (!canSend(track) || durationSec in 1..30) return null
        val listen = PendingListen(track.artistName, track.title, track.albumTitle?.takeIf { it.isNotBlank() }, startedAtEpochSec, durationSec)
        return scope.launch {
            sendLock.withLock {
                val waiting = (readPending() + listen).takeLast(MAX_PENDING)
                writePending(waiting)
                sendPending(waiting)
            }
        }
    }

    private suspend fun sendPending(all: List<PendingListen>) {
        var rest = all
        while (rest.isNotEmpty()) {
            val batch = rest.take(BATCH)
            val params = buildMap {
                batch.forEachIndexed { i, it ->
                    put("artist[$i]", it.artist)
                    put("track[$i]", it.title)
                    put("timestamp[$i]", it.startedAtEpochSec.toString())
                    it.album?.let { album -> put("album[$i]", album) }
                    if (it.durationSec > 0) put("duration[$i]", it.durationSec.toString())
                }
            }
            val error = runSuspendCatching { callSigned("track.scrobble", params) }.exceptionOrNull()
            // Galat jaringan dan gangguan sementara dicoba lagi nanti; penolakan tetap tidak akan pernah berhasil.
            if (error != null && (error !is LastFmException || error.code in TEMPORARY_ERRORS || error.code == ERROR_SESSION_EXPIRED)) return
            rest = rest.drop(batch.size)
            writePending(rest)
        }
    }

    private suspend fun callSigned(method: String, params: Map<String, String>): JsonObject {
        val key = vault.sessionKey ?: throw IOException("Last.fm: not signed in")
        return try {
            call(method, params + ("sk" to key))
        } catch (error: LastFmException) {
            if (error.code == ERROR_SESSION_EXPIRED && vault.sessionKey == key) {
                // Nama pengguna disimpan supaya catatan yang tertunda tetap terkirim bila akun yang sama masuk lagi.
                vault.sessionKey = null
                _state.value = readState()
            }
            throw error
        }
    }

    private suspend fun call(method: String, params: Map<String, String>): JsonObject {
        val all = params + mapOf("method" to method, "api_key" to apiKey)
        val form = FormBody.Builder().apply {
            all.forEach { (name, value) -> add(name, value) }
            add("api_sig", sign(all, apiSecret))
            add("format", "json")
        }.build()
        val request = Request.Builder().url(endpoint).header("User-Agent", "Mupa/${BuildConfig.VERSION_NAME}").post(form).build()
        return client.newCall(request).awaitResponse().use { response ->
            val body = runCatching { json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject }.getOrNull()
            body?.get("error")?.jsonPrimitive?.intOrNull?.let { code ->
                throw LastFmException(code, body["message"]?.jsonPrimitive?.contentOrNull ?: "error $code")
            }
            if (!response.isSuccessful || body == null) throw IOException("Last.fm HTTP ${response.code}")
            body
        }
    }

    private fun readPending(): List<PendingListen> =
        if (!pendingFile.exists()) emptyList() else runCatching { json.decodeFromString<List<PendingListen>>(pendingFile.readText()) }.getOrDefault(emptyList())

    private fun writePending(listens: List<PendingListen>) {
        if (listens.isEmpty()) {
            pendingFile.delete()
            return
        }
        quietly {
            val partial = File(pendingFile.parentFile, pendingFile.name + ".tmp")
            partial.writeText(json.encodeToString(listens))
            partial.renameTo(pendingFile)
        }
    }

    @Serializable
    private data class PendingListen(
        val artist: String,
        val title: String,
        val album: String? = null,
        val startedAtEpochSec: Long,
        val durationSec: Int = 0,
    )

    internal companion object {
        private const val BATCH = 50
        private const val MAX_PENDING = 500
        private const val ERROR_SESSION_EXPIRED = 9
        const val ERROR_NOT_APPROVED_YET = 14

        /** Layanan mati, gangguan sementara, dan terlalu banyak permintaan. */
        private val TEMPORARY_ERRORS = setOf(8, 11, 16, 29)

        val isAvailable: Boolean = BuildConfig.LASTFM_API_KEY.isNotEmpty() && BuildConfig.LASTFM_API_SECRET.isNotEmpty()

        /** Tanda tangan Last.fm: nama dan nilai diurutkan menurut nama, disambung, lalu rahasia aplikasi. */
        fun sign(params: Map<String, String>, secret: String): String {
            val text = params.toSortedMap().entries.joinToString("") { it.key + it.value } + secret
            return MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}

class LastFmException(val code: Int, message: String) : IOException("Last.fm: $message")
