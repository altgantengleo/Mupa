package com.xeno.mupa.di

import android.content.Context
import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.room.Room
import com.xeno.mupa.R
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.performance.SmartCachedIpv4Dns
import com.xeno.mupa.data.local.db.LocalFolderDao
import com.xeno.mupa.data.local.db.LocalTrackDao
import com.xeno.mupa.data.local.db.LyricsCacheDao
import com.xeno.mupa.data.local.db.MupaDatabase
import com.xeno.mupa.data.local.db.RoomVerifiedStreamIdPersistence
import com.xeno.mupa.data.local.db.UserPlaylistDao
import com.xeno.mupa.data.local.db.VerifiedStreamIdDao
import com.xeno.mupa.data.lyrics.LrcLibLyricsProvider
import com.xeno.mupa.data.preferences.DataStorePreferencesRepository
import com.xeno.mupa.data.streaming.StreamingArtistRepository
import com.xeno.mupa.data.streaming.StreamingMusicSource
import com.xeno.mupa.engine.local.ScopedStorageAudioScanner
import com.xeno.mupa.playback.MupaAudioCache
import com.xeno.mupa.playback.MupaMixDspProcessor
import com.xeno.mupa.playback.PlaybackServiceConfig
import com.xeno.mupa.playback.QueuePersistenceStore
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.playback.fx.MupaHrtfSphere
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.aggregator.providers.AudiusCatalogProvider
import com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider
import com.xeno.mupa.streaming.aggregator.providers.ItunesCatalogProvider
import com.xeno.mupa.streaming.aggregator.providers.SpotifyCatalogProvider
import com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider
import com.xeno.mupa.streaming.aggregator.providers.PipedInvidiousStreamProvider
import com.xeno.mupa.streaming.api.StreamingLyricsProvider
import com.xeno.mupa.streaming.api.StreamingRadioProvider
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import com.xeno.mupa.streaming.jiosaavn.JioSaavnProvider
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.net.Inet4Address
import java.net.InetAddress
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

private val Context.mupaPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mupa_preferences",
)

@Module
@InstallIn(SingletonComponent::class)
object AppInfrastructureModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.mupaPreferencesDataStore

    @Provides
    @Singleton
    fun provideMupaDatabase(
        @ApplicationContext context: Context,
    ): MupaDatabase = Room.databaseBuilder(
        context,
        MupaDatabase::class.java,
        "mupa_local.db",
    ).addMigrations(MupaDatabase.MIGRATION_1_2).build()

    @Provides
    fun provideLocalTrackDao(db: MupaDatabase): LocalTrackDao = db.localTrackDao()

    @Provides
    fun provideLocalFolderDao(db: MupaDatabase): LocalFolderDao = db.localFolderDao()

    @Provides
    fun provideUserPlaylistDao(db: MupaDatabase): UserPlaylistDao = db.userPlaylistDao()

    @Provides
    fun provideLyricsCacheDao(db: MupaDatabase): LyricsCacheDao = db.lyricsCacheDao()

    @Provides
    fun provideVerifiedStreamIdDao(db: MupaDatabase): VerifiedStreamIdDao = db.verifiedStreamIdDao()

    @Provides
    @Singleton
    fun provideRoomVerifiedStreamIdPersistence(
        dao: VerifiedStreamIdDao,
    ): RoomVerifiedStreamIdPersistence = RoomVerifiedStreamIdPersistence(dao)

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val flagship = MupaHyperEngineConfig.isEnabled
        val dispatcher = Dispatcher().apply {
            maxRequests = MupaHyperEngineConfig.okHttpMaxRequests
            maxRequestsPerHost = MupaHyperEngineConfig.okHttpMaxPerHost
        }
        return OkHttpClient.Builder()
            .dns(SmartCachedIpv4Dns())
            .socketFactory(com.xeno.mupa.performance.MupaDualNetworkEngine.createSocketFactory())
            .addInterceptor(com.xeno.mupa.performance.MupaDualNetworkEngine.createFailoverInterceptor())
            .dispatcher(dispatcher)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(if (flagship) 4 else 6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            // v2.7 NetFix: keepAlive 45s (di bawah ambang NAT ISP 60s) -> 0 zombie HTTP/2 stall & 0 ping baterai!
            .retryOnConnectionFailure(true)
            .connectionPool(
                if (flagship) ConnectionPool(24, 45, TimeUnit.SECONDS)
                else ConnectionPool(12, 40, TimeUnit.SECONDS),
            )
            .build()
    }

    @Provides
    @Singleton
    fun provideInnerTubeProvider(client: OkHttpClient): InnerTubeProvider =
        InnerTubeProvider(client)

    @Provides
    @Singleton
    fun provideDeezerCatalogProvider(client: OkHttpClient): DeezerCatalogProvider =
        DeezerCatalogProvider(client)

    @Provides
    @Singleton
    fun provideItunesCatalogProvider(client: OkHttpClient): ItunesCatalogProvider =
        ItunesCatalogProvider(client)

    @Provides
    @Singleton
    fun provideAudiusCatalogProvider(client: OkHttpClient): AudiusCatalogProvider =
        AudiusCatalogProvider(client)

    @Provides
    @Singleton
    fun provideSpotifyCatalogProvider(client: OkHttpClient): SpotifyCatalogProvider =
        SpotifyCatalogProvider(client)

    @Provides
    @Singleton
    fun provideMultiProviderCatalogAggregator(
        deezer: DeezerCatalogProvider,
        itunes: ItunesCatalogProvider,
        innerTube: InnerTubeProvider,
        audius: AudiusCatalogProvider,
        okHttpClient: OkHttpClient,
    ): MultiProviderCatalogAggregator = MultiProviderCatalogAggregator(
        providers = listOf(deezer, itunes, innerTube, audius),
        maxConcurrentRequests = MupaHyperEngineConfig.searchConcurrency,
        suggestHttpClient = okHttpClient,
    )

    @Provides
    @Singleton
    fun provideStreamingRadioProvider(innerTubeProvider: InnerTubeProvider): StreamingRadioProvider =
        innerTubeProvider

    @Provides
    @Singleton
    fun provideJioSaavnProvider(client: OkHttpClient): JioSaavnProvider =
        JioSaavnProvider(client)

    @Provides
    @Singleton
    fun provideMonochromeLosslessProvider(client: OkHttpClient): MonochromeLosslessProvider =
        MonochromeLosslessProvider(client).also { MonochromeLosslessProvider.activeInstance = it }

    @Provides
    @Singleton
    fun providePipedInvidiousStreamProvider(client: OkHttpClient): PipedInvidiousStreamProvider =
        PipedInvidiousStreamProvider(client)

    @Provides
    @Singleton
    fun provideProviderRegistry(
        monochromeLosslessProvider: MonochromeLosslessProvider,
        innerTubeProvider: InnerTubeProvider,
        pipedInvidiousStreamProvider: PipedInvidiousStreamProvider,
        jioSaavnProvider: JioSaavnProvider,
    ): ProviderRegistry = ProviderRegistry(
        providers = listOf(
            monochromeLosslessProvider,
            innerTubeProvider,
            pipedInvidiousStreamProvider,
            jioSaavnProvider,
        ),
        hedgeDelayMs = MupaHyperEngineConfig.providerHedgeDelayMs,
    )

    @Provides
    @Singleton
    fun providePlaybackServiceConfig(): PlaybackServiceConfig = PlaybackServiceConfig(
        notificationSmallIconRes = R.drawable.ic_notification,
        favoriteOffIconRes = R.drawable.ic_notif_favorite_border,
        favoriteOnIconRes = R.drawable.ic_notif_favorite_filled,
        shuffleOffIconRes = R.drawable.ic_notif_shuffle_off,
        shuffleOnIconRes = R.drawable.ic_notif_shuffle_on,
        audioCacheMaxBytes = MupaHyperEngineConfig.audioDiskCacheBytes,
    )

    @Provides
    @Singleton
    fun provideAudioCache(
        @ApplicationContext context: Context,
        config: PlaybackServiceConfig,
    ): MupaAudioCache = MupaAudioCache(context, config.audioCacheMaxBytes)

    @Provides
    @Singleton
    fun provideScopedStorageAudioScanner(
        @ApplicationContext context: Context,
    ): ScopedStorageAudioScanner = ScopedStorageAudioScanner(context)

    @Provides
    @Singleton
    fun provideQueuePersistenceStore(
        @ApplicationContext context: Context,
    ): QueuePersistenceStore = QueuePersistenceStore(File(context.filesDir, "mupa_queue.json"))

    @Provides
    @Singleton
    fun provideFiveBandEqualizerProcessor(): FiveBandEqualizerProcessor =
        FiveBandEqualizerProcessor()

    @Provides
    @Singleton
    @OptIn(UnstableApi::class)
    fun provideAudioFxChainProcessor(
        @ApplicationContext context: Context,
    ): MupaAudioFxChainProcessor = MupaAudioFxChainProcessor().apply {
        setHrtfSphereLoader {
            context.assets.open("hrtf/mupa_hrtf_128.mhrir").use { stream ->
                MupaHrtfSphere.fromStream(stream)
            }
        }
    }

    @Provides
    @Singleton
    fun provideLrcLibLyricsProvider(client: OkHttpClient): LrcLibLyricsProvider =
        LrcLibLyricsProvider(client)

    @Provides
    @Singleton
    fun provideLyricsProvider(lrcLib: LrcLibLyricsProvider): StreamingLyricsProvider = lrcLib

    @Provides
    @Singleton
    @OptIn(UnstableApi::class)
    fun provideCustomAudioProcessors(
        equalizerProcessor: FiveBandEqualizerProcessor,
        audioFxChainProcessor: MupaAudioFxChainProcessor,
    ): List<@JvmSuppressWildcards AudioProcessor> = listOf(
        equalizerProcessor,
        audioFxChainProcessor,
        MupaMixDspProcessor(),
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {
    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(
        impl: DataStorePreferencesRepository,
    ): PreferencesRepository

    @Binds
    @Singleton
    abstract fun bindArtistRepository(
        impl: StreamingArtistRepository,
    ): ArtistRepository

    @Binds
    @Singleton
    abstract fun bindMusicSource(
        impl: StreamingMusicSource,
    ): MusicSource
}
