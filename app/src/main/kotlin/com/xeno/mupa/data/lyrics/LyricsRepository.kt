package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState
import android.content.Context
import android.net.Uri
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.local.db.LyricsCacheDao
import com.xeno.mupa.data.local.db.LyricsCacheEntity
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class LyricsResolutionUpdate(
    val bestDocument: LyricsDocument? = null,
    val attempts: List<LyricsProviderAttempt> = emptyList(),
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Penyedia lirik lokal (prioritas tertinggi untuk lagu Lokal):
 * 1. Sidecar `.ttml` / `.lrc` di folder SAF yang sama.
 * 2. Lirik tertanam (USLT ID3v2 / Vorbis Comment LYRICS) di dalam file audio.
 */
@Singleton
class LocalLyricsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localLibraryRepository: LocalLibraryRepository,
) : LyricsProvider {

    override val providerId: String = "local"
    override val providerLabel: String = "Lokal"
    override val priority: Int = 10

    override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        if (request.sourceType != AudioSourceType.LOCAL || !request.trackId.startsWith("content://")) {
            return@withContext Result.failure(StreamingError.Unavailable("Bukan trek lokal SAF"))
        }

        // 1. Cek sidecar .ttml / .lrc di folder yang sama
        val sidecar = localLibraryRepository.readSidecarLrc(request.trackId)
        if (!sidecar.isNullOrBlank()) {
            val parsed = LrcParser.parseDetailed(sidecar)
            if (parsed.lines.isNotEmpty()) {
                val canonical = if (TtmlLyricsParser.looksLikeTtml(sidecar)) {
                    EnhancedLrcCodec.encode(parsed.lines, parsed.isSynced)
                } else {
                    sidecar
                }
                return@withContext Result.success(
                    LyricsDocument(
                        lines = parsed.lines,
                        rawText = canonical,
                        isSynced = parsed.isSynced,
                        providerId = "local_lrc",
                        providerLabel = if (TtmlLyricsParser.looksLikeTtml(sidecar)) "File .ttml" else "File .lrc",
                    ),
                )
            }
        }

        // 2. Cek lirik tertanam (USLT / Vorbis)
        val embedded = EmbeddedAudioLyricsReader.readEmbeddedLyrics(context, Uri.parse(request.trackId))
        if (!embedded.isNullOrBlank()) {
            val parsed = LrcParser.parseDetailed(embedded)
            if (parsed.lines.isNotEmpty()) {
                return@withContext Result.success(
                    LyricsDocument(
                        lines = parsed.lines,
                        rawText = embedded,
                        isSynced = parsed.isSynced,
                        providerId = "local_tag",
                        providerLabel = "Tag Audio",
                    ),
                )
            }
        }

        Result.failure(StreamingError.Unavailable("Tidak ada lirik lokal (.ttml / .lrc / tag)"))
    }
}

/**
 * Orkestrator lirik multi-provider Mupa V2.2 (Word-Sync First):
 * - Memprioritaskan sumber Word-Synced (`YouLyPlus`, `lrc.red`, `NetEase YRC`) di atas
 *   Line-Synced (`LRCLIB`) dan Plain (`YouTube Music`).
 * - Menjalankan pencarian eksternal secara paralel di `Dispatchers.IO`, menampilkan hasil tercepat lalu
 *   otomatis menaikkan kelas ke Word-Sync segera setelah penyedia word-sync merespons.
 * - Menyimpan hasil terbaik di Room (TTL 30 hari, maks 500 entri) dan mengizinkan impor `.lrc/.ttml/.txt`.
 */
@Singleton
class LyricsRepository internal constructor(
    private val cacheDao: LyricsCacheDao,
    private val localProvider: LyricsProvider,
    private val externalProviders: List<LyricsProvider>,
    private val offlineLyricsStore: OfflineLyricsStore? = null,
    private val resourceStore: MupaLyricsResourceStore? = null,
    internal var clockMs: () -> Long = { System.currentTimeMillis() },
) {
    /** Konstruktor kompatibilitas untuk pengujian unit R4 (1 provider eksternal). */
    internal constructor(
        cacheDao: LyricsCacheDao,
        localProvider: LyricsProvider,
        externalProvider: LyricsProvider,
        clockMs: () -> Long = { System.currentTimeMillis() },
    ) : this(
        cacheDao = cacheDao,
        localProvider = localProvider,
        externalProviders = listOf(externalProvider),
        offlineLyricsStore = null,
        resourceStore = null,
        clockMs = clockMs,
    )

    @Inject
    constructor(
        cacheDao: LyricsCacheDao,
        localProvider: LocalLyricsProvider,
        youLyPlus: LyricsPlusLyricsProvider,
        simpMusic: SimpMusicLyricsProvider,
        lrcRed: LrcRedBetterLyricsProvider,
        netEase: NetEaseLyricsProvider,
        kugouJp: KugouAndJapanLyricsProvider,
        lrcLib: LrcLibLyricsProvider,
        lyricsOvh: LyricsOvhProvider,
        ytMusic: YouTubeMusicLyricsProvider,
        offlineLyricsStore: OfflineLyricsStore,
        resourceStore: MupaLyricsResourceStore,
    ) : this(
        cacheDao = cacheDao,
        localProvider = localProvider as LyricsProvider,
        externalProviders = listOf(youLyPlus, simpMusic, lrcRed, netEase, kugouJp, lrcLib, lyricsOvh, ytMusic).sortedBy { it.priority },
        offlineLyricsStore = offlineLyricsStore,
        resourceStore = resourceStore,
    )

    private fun activeExternalProviders(): List<LyricsProvider> {
        val extras = resourceStore?.activeDynamicProviders().orEmpty()
        if (extras.isEmpty()) return externalProviders
        return (externalProviders + extras).distinctBy { it.providerId }.sortedBy { it.priority }
    }

    suspend fun getLyrics(
        request: LyricsRequest,
        forceRefresh: Boolean = false,
    ): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val now = clockMs()
        val key = buildCacheKey(request)

        if (isNoLyricsTrack(request.title, request.artistName)) {
            val manualCached = runSuspendCatching { cacheDao.getByKey(key) }.getOrNull()
            if (manualCached != null && !manualCached.isNegative && manualCached.providerId == MANUAL_IMPORT_ID && !manualCached.rawLrc.isNullOrBlank()) {
                val parsed = LrcParser.parseDetailed(manualCached.rawLrc)
                if (parsed.lines.isNotEmpty()) {
                    return@withContext Result.success(
                        LyricsDocument(
                            lines = parsed.lines,
                            rawText = manualCached.rawLrc,
                            isSynced = manualCached.isSynced && parsed.isSynced,
                            providerId = manualCached.providerId,
                            providerLabel = providerDisplayLabel(manualCached.providerId),
                        ),
                    )
                }
            }
            return@withContext Result.failure(StreamingError.Unavailable(INSTRUMENTAL_MESSAGE))
        }

        if (!forceRefresh) {
            // v5.0.0 Prioritas #1: Lirik Offline permanen (0 ms internet, bebas TTL 30 hari, jalan di Mode Pesawat!)
            val offlineDoc = runCatching { offlineLyricsStore?.read(request.trackId) }.getOrNull()
            if (offlineDoc != null && offlineDoc.lines.isNotEmpty()) {
                return@withContext Result.success(offlineDoc)
            }
            val cached = runSuspendCatching { cacheDao.getByKey(key) }.getOrNull()
            if (cached != null) {
                val ageMs = now - cached.cachedAtEpochMs
                if (cached.isNegative) {
                    val negativeRecognized = externalProviders.size <= 1 || cached.providerId == NEGATIVE_V2_ID
                    if (negativeRecognized && ageMs < NEGATIVE_CACHE_TTL_MS) {
                        return@withContext Result.failure(
                            StreamingError.Unavailable("Lirik tidak tersedia untuk lagu ini"),
                        )
                    }
                } else if (ageMs < POSITIVE_CACHE_TTL_MS && !cached.rawLrc.isNullOrBlank()) {
                    val parsed = LrcParser.parseDetailed(cached.rawLrc)
                    if (parsed.lines.isNotEmpty()) {
                        return@withContext Result.success(
                            LyricsDocument(
                                lines = parsed.lines,
                                rawText = cached.rawLrc,
                                isSynced = cached.isSynced && parsed.isSynced,
                                providerId = cached.providerId,
                                providerLabel = providerDisplayLabel(cached.providerId),
                            ),
                        )
                    }
                }
            }
        }

        if (request.sourceType == AudioSourceType.LOCAL) {
            localProvider.fetch(request).onSuccess { doc ->
                persistPositiveCache(key, doc, now)
                return@withContext Result.success(doc)
            }
        }

        val activeProviders = activeExternalProviders()
        if (activeProviders.size == 1) {
            val single = activeProviders.first()
            val res = single.fetch(request)
            if (res.isSuccess) {
                val doc = res.getOrThrow()
                persistPositiveCache(key, doc, now)
                return@withContext Result.success(doc)
            }
            val err = res.exceptionOrNull()
            if (err !is StreamingError.Network) {
                persistNegativeCache(key, now, singleMode = true)
            }
            return@withContext Result.failure(err ?: StreamingError.Unavailable("Lirik tidak tersedia"))
        }

        // Mode multi-provider: jalankan paralel dengan isolasi error + timeout per provider dan pilih Apple Word-Sync terbaik
        val results = coroutineScope {
            activeProviders.map { provider ->
                async(Dispatchers.IO) {
                    val outcome = try {
                        withTimeoutOrNull(10_000L) { provider.fetch(request) }
                            ?: Result.failure(StreamingError.Network("${provider.providerLabel} timeout"))
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    provider to outcome
                }
            }.awaitAll()
        }
        val bestPair = results
            .mapNotNull { (provider, r) -> r.getOrNull()?.let { doc -> provider to doc } }
            .maxByOrNull { (provider, doc) -> scoreDocument(doc, provider) }

        if (bestPair != null) {
            val (_, doc) = bestPair
            persistPositiveCache(key, doc, now)
            return@withContext Result.success(doc)
        }

        val hadNetworkFailure = results.any { (_, r) -> r.exceptionOrNull() is StreamingError.Network }
        if (!hadNetworkFailure) {
            persistNegativeCache(key, now, singleMode = false)
        }
        val lastErr = results.firstNotNullOfOrNull { (_, r) -> r.exceptionOrNull() }
        Result.failure(lastErr ?: StreamingError.Unavailable("Lirik tidak tersedia"))
    }

    /**
     * Aliran progresif multi-provider untuk UI pemutar:
     * - Mengembalikan cache instan (0ms), lalu otomatis meningkatkan ke Word-Sync bila versi cache lama masih Line-Sync/Plain.
     * - Melaporkan status tiap penyedia secara langsung (Word synced / Line synced / Plain / Not found) agar user bisa mengganti sumber manual.
     */
    fun observeLyricsResolution(
        request: LyricsRequest,
        forceRefresh: Boolean = false,
    ): Flow<LyricsResolutionUpdate> = channelFlow {
        val now = clockMs()
        val key = buildCacheKey(request)
        if (isNoLyricsTrack(request.title, request.artistName)) {
            val manualCached = runSuspendCatching { cacheDao.getByKey(key) }.getOrNull()
            if (manualCached != null && !manualCached.isNegative && manualCached.providerId == MANUAL_IMPORT_ID && !manualCached.rawLrc.isNullOrBlank()) {
                val parsed = LrcParser.parseDetailed(manualCached.rawLrc)
                if (parsed.lines.isNotEmpty()) {
                    send(
                        LyricsResolutionUpdate(
                            bestDocument = LyricsDocument(
                                lines = parsed.lines,
                                rawText = manualCached.rawLrc,
                                isSynced = manualCached.isSynced && parsed.isSynced,
                                providerId = manualCached.providerId,
                                providerLabel = providerDisplayLabel(manualCached.providerId),
                            ),
                            isSearching = false,
                        ),
                    )
                    return@channelFlow
                }
            }
            send(
                LyricsResolutionUpdate(
                    bestDocument = null,
                    isSearching = false,
                    errorMessage = INSTRUMENTAL_MESSAGE,
                ),
            )
            return@channelFlow
        }
        var bestEntry: Pair<LyricsProvider?, LyricsDocument>? = null
        val activeProviders = activeExternalProviders()

        // v5.0.0 Prioritas #1: Lirik Offline permanen (< 5 ms, jalan 100% di Mode Pesawat!)
        if (!forceRefresh) {
            val offlineDoc = runCatching { offlineLyricsStore?.read(request.trackId) }.getOrNull()
            if (offlineDoc != null && offlineDoc.lines.isNotEmpty()) {
                val quality = offlineDoc.syncQuality()
                val baseAttempts = activeProviders.map { p ->
                    val matched = p.providerId == offlineDoc.providerId
                    LyricsProviderAttempt(
                        providerId = p.providerId,
                        providerLabel = p.providerLabel,
                        isSearching = false,
                        isFound = matched,
                        syncQuality = if (matched) quality else null,
                        document = if (matched) offlineDoc else null,
                    )
                }
                send(
                    LyricsResolutionUpdate(
                        bestDocument = offlineDoc,
                        attempts = baseAttempts,
                        isSearching = false,
                    ),
                )
                return@channelFlow
            }
        }

        val cached = if (!forceRefresh) runSuspendCatching { cacheDao.getByKey(key) }.getOrNull() else null
        val cachedDoc: LyricsDocument? = if (
            cached != null &&
            !cached.isNegative &&
            (now - cached.cachedAtEpochMs) < POSITIVE_CACHE_TTL_MS &&
            !cached.rawLrc.isNullOrBlank()
        ) {
            val parsed = LrcParser.parseDetailed(cached.rawLrc)
            if (parsed.lines.isNotEmpty()) {
                LyricsDocument(
                    lines = parsed.lines,
                    rawText = cached.rawLrc,
                    isSynced = cached.isSynced && parsed.isSynced,
                    providerId = cached.providerId,
                    providerLabel = providerDisplayLabel(cached.providerId),
                )
            } else {
                null
            }
        } else {
            null
        }

        if (cachedDoc != null) {
            val cachedQuality = cachedDoc.syncQuality()
            val isAppleOrPinned = cachedDoc.providerId == MANUAL_IMPORT_ID ||
                cachedDoc.providerId.startsWith("local_") ||
                (cachedQuality == LyricsSyncQuality.WORD_SYNCED && (
                    cachedDoc.providerId == LrcRedBetterLyricsProvider.PROVIDER_ID ||
                        cachedDoc.providerId == LyricsPlusLyricsProvider.PROVIDER_ID
                    ))
            if (isAppleOrPinned) {
                val baseAttempts = activeProviders.map { p ->
                    val matched = p.providerId == cachedDoc.providerId
                    LyricsProviderAttempt(
                        providerId = p.providerId,
                        providerLabel = p.providerLabel,
                        isSearching = false,
                        isFound = matched,
                        syncQuality = if (matched) cachedQuality else null,
                        document = if (matched) cachedDoc else null,
                    )
                }
                send(
                    LyricsResolutionUpdate(
                        bestDocument = cachedDoc,
                        attempts = baseAttempts,
                        isSearching = false,
                    ),
                )
                return@channelFlow
            } else {
                // Cache lama masih Line-Synced / Plain: tampilkan instan sambil mencari upgrade Word-Sync!
                bestEntry = null to cachedDoc
            }
        } else if (cached != null && cached.isNegative && cached.providerId == NEGATIVE_V2_ID &&
            (now - cached.cachedAtEpochMs) < NEGATIVE_CACHE_TTL_MS
        ) {
            send(
                LyricsResolutionUpdate(
                    bestDocument = null,
                    attempts = activeProviders.map { p ->
                        LyricsProviderAttempt(providerId = p.providerId, providerLabel = p.providerLabel)
                    },
                    isSearching = false,
                ),
            )
            return@channelFlow
        }

        if (request.sourceType == AudioSourceType.LOCAL) {
            val localRes = localProvider.fetch(request).getOrNull()
            if (localRes != null) {
                persistPositiveCache(key, localRes, now)
                send(
                    LyricsResolutionUpdate(
                        bestDocument = localRes,
                        attempts = listOf(
                            LyricsProviderAttempt(
                                providerId = localRes.providerId,
                                providerLabel = localRes.providerLabel,
                                isSearching = false,
                                isFound = true,
                                syncQuality = localRes.syncQuality(),
                                document = localRes,
                            ),
                        ) + activeProviders.map { p ->
                            LyricsProviderAttempt(providerId = p.providerId, providerLabel = p.providerLabel)
                        },
                        isSearching = false,
                    ),
                )
                return@channelFlow
            }
        }

        val stateMutex = Mutex()
        val attemptsMap = LinkedHashMap<String, LyricsProviderAttempt>()
        activeProviders.forEach { p ->
            attemptsMap[p.providerId] = LyricsProviderAttempt(
                providerId = p.providerId,
                providerLabel = p.providerLabel,
                isSearching = true,
            )
        }
        send(
            LyricsResolutionUpdate(
                bestDocument = bestEntry?.second,
                attempts = attemptsMap.values.toList(),
                isSearching = true,
            ),
        )

        var hadNetworkFailure = false
        var finishedCount = 0

        coroutineScope {
            activeProviders.forEach { provider ->
                launch(Dispatchers.IO) {
                    val result = runSuspendCatching { provider.fetch(request) }.getOrElse { Result.failure(it) }
                    val doc = result.getOrNull()
                    val err = result.exceptionOrNull()

                    val snapshot = stateMutex.withLock {
                        finishedCount++
                        if (err is StreamingError.Network) hadNetworkFailure = true
                        attemptsMap[provider.providerId] = if (doc != null) {
                            LyricsProviderAttempt(
                                providerId = provider.providerId,
                                providerLabel = provider.providerLabel,
                                isSearching = false,
                                isFound = true,
                                syncQuality = doc.syncQuality(),
                                detailNote = doc.providerLabel.takeIf { it != provider.providerLabel },
                                document = doc,
                            )
                        } else {
                            LyricsProviderAttempt(
                                providerId = provider.providerId,
                                providerLabel = provider.providerLabel,
                                isSearching = false,
                                isFound = false,
                                syncQuality = null,
                                detailNote = if (err is StreamingError.Network) "Network error" else null,
                            )
                        }

                        if (doc != null) {
                            val currentBest = bestEntry
                            val newScore = scoreDocument(doc, provider)
                            val curScore = currentBest?.let { (curProv, curDoc) ->
                                val pseudoPriority = curProv?.priority ?: 35
                                scoreDocumentWithPriority(curDoc, pseudoPriority)
                            } ?: Int.MIN_VALUE
                            if (newScore > curScore) {
                                bestEntry = provider to doc
                            }
                        }

                        val allDone = finishedCount >= activeProviders.size
                        LyricsResolutionUpdate(
                            bestDocument = bestEntry?.second,
                            attempts = attemptsMap.values.toList(),
                            isSearching = !allDone,
                            errorMessage = if (allDone && bestEntry == null && hadNetworkFailure) {
                                "Gagal memuat lirik — cek koneksi internetmu."
                            } else {
                                null
                            },
                        )
                    }
                    send(snapshot)
                }
            }
        }

        val finalDoc = bestEntry?.second
        if (finalDoc != null) {
            persistPositiveCache(key, finalDoc, now)
            // Sinkronkan juga OfflineLyricsStore saat user menekan Muat Ulang agar lirik offline rusak tidak mengunci selamanya
            if (forceRefresh && offlineLyricsStore?.hasLyrics(request.trackId) == true) {
                offlineLyricsStore.save(request.trackId, finalDoc)
            }
        } else if (!hadNetworkFailure) {
            persistNegativeCache(key, now, singleMode = false)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Mengunduh lirik terbaik (prioritas Word-Sync > Line-Sync > Plain) untuk disimpan permanen ke [OfflineLyricsStore]
     * bersamaan dengan proses unduh lagu offline atau backfill lirik (Mupa v5.0.0).
     */
    suspend fun fetchBestLyricsForOffline(
        track: Track,
        timeoutMs: Long = 6_500L,
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        if (track.id.isBlank() || isNoLyricsTrack(track.title, track.artistName)) return@withContext null
        offlineLyricsStore?.read(track.id)?.let { existingDoc ->
            cacheOfflineLyricsExtras(track.id, existingDoc)
            return@withContext existingDoc
        }

        val req = LyricsRequest(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationMs = track.durationMs,
            sourceType = track.sourceType,
        )
        val key = buildCacheKey(req)
        val now = clockMs()

        // 1. Cek sidecar/embedded lokal dulu untuk trek LOCAL
        if (track.sourceType == AudioSourceType.LOCAL) {
            localProvider.fetch(req).getOrNull()?.let { doc ->
                offlineLyricsStore?.save(track.id, doc)
                persistPositiveCache(key, doc, now)
                cacheOfflineLyricsExtras(track.id, doc)
                return@withContext doc
            }
        }

        // 2. Cek apakah sudah ada Word-Sync di Room cache
        val cached = runSuspendCatching { cacheDao.getByKey(key) }.getOrNull()
        if (cached != null && !cached.isNegative && !cached.rawLrc.isNullOrBlank()) {
            val parsed = LrcParser.parseDetailed(cached.rawLrc)
            if (parsed.lines.isNotEmpty()) {
                val doc = LyricsDocument(
                    lines = parsed.lines,
                    rawText = cached.rawLrc,
                    isSynced = cached.isSynced && parsed.isSynced,
                    providerId = cached.providerId,
                    providerLabel = providerDisplayLabel(cached.providerId),
                )
                if (doc.syncQuality() == LyricsSyncQuality.WORD_SYNCED) {
                    offlineLyricsStore?.save(track.id, doc)
                    cacheOfflineLyricsExtras(track.id, doc)
                    return@withContext doc
                }
            }
        }

        // 3. Kueri paralel seluruh provider eksternal dengan timeout aman agar unduhan audio tidak terhambat
        var bestPair: Pair<LyricsProvider, LyricsDocument>? = null
        val mutex = Mutex()
        val activeProviders = activeExternalProviders()
        withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                activeProviders.map { provider ->
                    async(Dispatchers.IO) {
                        val doc = runSuspendCatching { provider.fetch(req).getOrNull() }.getOrNull() ?: return@async
                        if (doc.lines.isEmpty()) return@async
                        mutex.withLock {
                            val cur = bestPair
                            val newScore = scoreDocument(doc, provider)
                            val curScore = cur?.let { scoreDocument(it.second, it.first) } ?: Int.MIN_VALUE
                            if (newScore > curScore) {
                                bestPair = provider to doc
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        val winner = bestPair?.second ?: return@withContext null
        offlineLyricsStore?.save(track.id, winner)
        persistPositiveCache(key, winner, now)
        cacheOfflineLyricsExtras(track.id, winner)
        winner
    }

    /**
     * v5.8.0: Otomatis unduh & simpan permanen terjemahan ke bahasa aplikasi + Romaji akurat (Jepang/Korea/Mandarin)
     * ke [OfflineLyricsStore] agar terjemahan & romaji langsung tampil 0ms di Mode Pesawat!
     */
    private suspend fun cacheOfflineLyricsExtras(trackId: String, doc: LyricsDocument) {
        val store = offlineLyricsStore ?: return
        if (doc.lines.isEmpty()) return
        val lang = MupaAppLanguageState.current.bcp47Tag
        coroutineScope {
            val translationJob = async(Dispatchers.IO) {
                if (!store.hasTranslation(trackId, lang)) {
                    withTimeoutOrNull(8_000L) {
                        MupaLyricsTranslator.translateLines(doc.lines, targetLang = lang).getOrNull()?.let { tr ->
                            if (tr.size == doc.lines.size && tr.any { it.isNotBlank() }) {
                                store.saveTranslation(trackId, doc.lines, lang, tr)
                            }
                        }
                    }
                }
            }
            val romajiJob = async(Dispatchers.IO) {
                if (MupaLyricsRomanizer.hasRomanizableScript(doc.lines) && !store.hasRomaji(trackId)) {
                    withTimeoutOrNull(8_000L) {
                        MupaLyricsRomanizer.romanizeLinesOnline(doc.lines).getOrNull()?.let { rm ->
                            if (rm.size == doc.lines.size && rm.any { !it.isNullOrBlank() }) {
                                store.saveRomaji(trackId, doc.lines, rm)
                            }
                        }
                    }
                }
            }
            runSuspendCatching { translationJob.await() }
            runSuspendCatching { romajiJob.await() }
        }
    }

    /** Menyimpan lirik pilihan manual user ke cache agar otomatis dipakai saat lagu diputar lagi. */
    suspend fun pinSelectedDocument(request: LyricsRequest, doc: LyricsDocument) = withContext(Dispatchers.IO) {
        persistPositiveCache(buildCacheKey(request), doc, clockMs())
        if (offlineLyricsStore?.hasLyrics(request.trackId) == true) {
            offlineLyricsStore.save(request.trackId, doc)
        }
    }

    /** Mengimpor file `.lrc`, `.ttml`, atau `.txt` langsung untuk lagu yang sedang diputar. */
    suspend fun importManualLyrics(
        request: LyricsRequest,
        rawContent: String,
        fileName: String? = null,
    ): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        val parsed = LrcParser.parseDetailed(rawContent)
        if (parsed.lines.isEmpty()) {
            return@withContext Result.failure(StreamingError.Unavailable("File lirik kosong atau tidak terbaca"))
        }
        val canonical = EnhancedLrcCodec.encode(parsed.lines, parsed.isSynced)
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val label = when {
            ext == "ttml" -> "Impor .ttml"
            ext == "lrc" -> "Impor .lrc"
            ext == "txt" -> "Impor .txt"
            else -> "Lirik Impor"
        }
        val doc = LyricsDocument(
            lines = parsed.lines,
            rawText = canonical,
            isSynced = parsed.isSynced,
            providerId = MANUAL_IMPORT_ID,
            providerLabel = label,
        )
        persistPositiveCache(buildCacheKey(request), doc, clockMs())
        if (offlineLyricsStore?.hasLyrics(request.trackId) == true) {
            offlineLyricsStore.save(request.trackId, doc)
        }
        Result.success(doc)
    }

    private suspend fun persistPositiveCache(key: String, doc: LyricsDocument, now: Long) {
        persistCacheAndPrune(
            LyricsCacheEntity(
                cacheKey = key,
                rawLrc = doc.rawText,
                isSynced = doc.isSynced,
                providerId = doc.providerId,
                isNegative = false,
                cachedAtEpochMs = now,
            ),
            now = now,
        )
    }

    private suspend fun persistNegativeCache(key: String, now: Long, singleMode: Boolean) {
        persistCacheAndPrune(
            LyricsCacheEntity(
                cacheKey = key,
                rawLrc = null,
                isSynced = false,
                providerId = if (singleMode) "none" else NEGATIVE_V2_ID,
                isNegative = true,
                cachedAtEpochMs = now,
            ),
            now = now,
        )
    }

    private suspend fun persistCacheAndPrune(entry: LyricsCacheEntity, now: Long) {
        runSuspendCatching {
            cacheDao.upsert(entry)
            cacheDao.deleteOlderThan(now - POSITIVE_CACHE_TTL_MS)
            val total = cacheDao.count()
            if (total > MAX_CACHE_ENTRIES) {
                cacheDao.deleteOldest(total - MAX_CACHE_ENTRIES)
            }
        }
    }

    private fun scoreDocument(doc: LyricsDocument, provider: LyricsProvider): Int =
        scoreDocumentWithPriority(doc, provider.priority)

    private fun scoreDocumentWithPriority(doc: LyricsDocument, priority: Int): Int {
        val tier = when (doc.syncQuality()) {
            LyricsSyncQuality.WORD_SYNCED -> 3_000
            LyricsSyncQuality.LINE_SYNCED -> 2_000
            LyricsSyncQuality.PLAIN -> 1_000
        }
        val appleBonus = if (
            doc.providerId == LrcRedBetterLyricsProvider.PROVIDER_ID ||
            doc.providerLabel.contains("apple", ignoreCase = true)
        ) {
            20
        } else {
            0
        }
        return tier + appleBonus - priority
    }

    companion object {
        const val POSITIVE_CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1_000L
        const val NEGATIVE_CACHE_TTL_MS = 24L * 60 * 60 * 1_000L
        const val MAX_CACHE_ENTRIES = 500
        const val MANUAL_IMPORT_ID = "manual_import"
        private const val NEGATIVE_V2_ID = "none_v2"
        const val INSTRUMENTAL_MESSAGE = "Trek instrumental / phonk — tidak memiliki lirik vokal"

        private val INSTRUMENTAL_MARKER_REGEX = Regex(
            pattern = """(?i)(?:^|[\s(\[\-–—/|·,:])(?:inst\.?|instrumental|off[\s\-_]?vocal|minus[\s\-_]?one|karaoke|no[\s\-_]?vocal|backing[\s\-_]?track|tv[\s\-_]?size[\s\-_]?inst\.?|type[\s\-_]?beat)(?:$|[\s)\]\-–—/|·,:])""",
        )

        private val PHONK_NO_LYRICS_REGEX = Regex(
            pattern = """(?i)(?:^|[\s(\[\-–—/|·,:])(?:phonk|montagem|mtgm|automotivo|krushfunk|brazilian\s*funk|aura\s*funk|mega\s*funk|brega\s*funk|mandel[aã]o|bruxaria|ritmada|funk\s+(?:do|da|de|dos|das)\b|funk\s*\((?:super\s+|ultra\s+|extra\s+)?slowed)(?:$|[\s)\]\-–—/|·,:])""",
        )

        fun isInstrumentalTrack(title: String): Boolean {
            if (title.isBlank()) return false
            return INSTRUMENTAL_MARKER_REGEX.containsMatchIn(title)
        }

        /**
         * Mencegah penumpukan pencarian & cache lirik kosong/ngawur pada trek instrumental
         * maupun Brazilian Phonk / Montagem / Automotivo yang tidak memiliki lirik vokal jelas.
         */
        fun isNoLyricsTrack(title: String, artist: String = ""): Boolean {
            if (isInstrumentalTrack(title)) return true
            if (PHONK_NO_LYRICS_REGEX.containsMatchIn(title)) return true
            if (artist.isNotBlank() && PHONK_NO_LYRICS_REGEX.containsMatchIn(artist) &&
                (title.contains("slowed", ignoreCase = true) || title.contains("funk", ignoreCase = true))
            ) {
                return true
            }
            return false
        }

        fun buildCacheKey(request: LyricsRequest): String {
            if (request.sourceType == AudioSourceType.LOCAL && request.trackId.startsWith("content://")) {
                return "LOCAL|${request.trackId}"
            }
            val cleanTitle = com.xeno.mupa.core.model.TrackDisplayRules.cleanTitleForLyrics(request.title)
                .lowercase(Locale.ROOT)
                .trim()
            val cleanArtist = LrcLibLyricsProvider.cleanArtistForLyrics(request.artistName)
                .lowercase(Locale.ROOT)
                .trim()
            val durationBucket = if (request.durationMs > 0L) request.durationMs / 2_000L else 0L
            return "${request.sourceType.name}|$cleanTitle|$cleanArtist|$durationBucket"
        }

        private fun providerDisplayLabel(providerId: String): String = when (providerId) {
            "local_lrc" -> "File .lrc"
            "local_tag" -> "Tag Audio"
            MANUAL_IMPORT_ID -> "Lirik Impor"
            LyricsPlusLyricsProvider.PROVIDER_ID -> "YouLyPlus"
            SimpMusicLyricsProvider.PROVIDER_ID -> "SimpMusic"
            LrcRedBetterLyricsProvider.PROVIDER_ID -> "Apple Music · TTML"
            NetEaseLyricsProvider.PROVIDER_ID -> "NetEase"
            KugouAndJapanLyricsProvider.PROVIDER_ID -> "Kugou · JP/Asia"
            LrcLibLyricsProvider.PROVIDER_ID -> "LRCLIB"
            LyricsOvhProvider.PROVIDER_ID -> "Lyrics.ovh"
            YouTubeMusicLyricsProvider.PROVIDER_ID -> "YouTube Music"
            else -> MupaLyricsResourceStore.activeInstance?.labelForProviderId(providerId) ?: providerId
        }
    }
}
