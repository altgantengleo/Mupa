package com.xeno.mupa.data.artwork

import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.NetworkFetcher
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.Options
import okhttp3.Call

/**
 * Mengunduh sampul. Saat lagu berganti, sampul yang sama diminta mini player, full player, palet warna, dan widget
 * hampir bersamaan: yang pertama mengunduh, sisanya menunggu lalu membaca hasilnya dari penyimpanan.
 */
@OptIn(ExperimentalCoilApi::class)
fun coverFetcher(client: () -> Call.Factory): NetworkFetcher.Factory = OkHttpNetworkFetcherFactory(
    callFactory = client,
    cacheStrategy = { KeepOnlyCovers },
    concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
)

/** Bawaan Coil juga menyimpan jawaban 404, tanpa batas waktu: gangguan sesaat akan menghilangkan sampul itu selamanya. */
@OptIn(ExperimentalCoilApi::class)
private object KeepOnlyCovers : CacheStrategy by CacheStrategy.DEFAULT {
    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult =
        if (networkResponse.code >= 400) {
            CacheStrategy.WriteResult.DISABLED
        } else {
            CacheStrategy.DEFAULT.write(cacheResponse, networkRequest, networkResponse, options)
        }
}
