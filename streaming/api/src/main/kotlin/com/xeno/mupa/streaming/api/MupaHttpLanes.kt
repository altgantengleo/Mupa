package com.xeno.mupa.streaming.api

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** Mendahulukan IPv4 tanpa menyimpan alamat, jadi tidak ada alamat basi setelah pindah jaringan atau VPN. */
object MupaIpv4PreferredDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> =
        Dns.SYSTEM.lookup(hostname).sortedBy { it !is Inet4Address }
}

/**
 * Satu-satunya tempat batas koneksi dan waktu jalur penting Mupa. Tiap jalur punya antrean sendiri: permintaan yang
 * menggantung di Beranda atau sampul tidak boleh menahan lagu yang diputar maupun unduhan.
 *
 * Koneksi menganggur dibuang paling lama 45 detik, di bawah batas 60 detik milik operator; lewat dari itu koneksinya
 * sudah mati tanpa pemberitahuan.
 */
object MupaHttpLanes {

    /** Klien dasar: Beranda, pencarian, lirik, dan semua layanan lain. */
    fun app(isFast: Boolean, maxRequests: Int, maxPerHost: Int): OkHttpClient.Builder = OkHttpClient.Builder()
        .dns(MupaIpv4PreferredDns)
        .dispatcher(queue(maxRequests, maxPerHost))
        .connectionPool(if (isFast) pool(24, 45) else pool(12, 40))
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .timeouts(connect = if (isFast) 4 else 6, transfer = 8)
        .retryOnConnectionFailure(true)

    /** Suara untuk pemutar. Coba ulang diurus pemulihan di layanan pemutar, bukan OkHttp. */
    fun player(): OkHttpClient.Builder = OkHttpClient.Builder()
        .dns(MupaIpv4PreferredDns)
        .dispatcher(queue(16, 8))
        .connectionPool(pool(10, 45))
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .timeouts(connect = 4, transfer = 8)
        .retryOnConnectionFailure(false)

    /**
     * Unduhan. HTTP/1.1 supaya tiap potongan punya sambungan sendiri. Tanpa batas total: di sinyal lemah satu potongan
     * wajar butuh lebih dari 35 detik, dan yang macet sudah dihentikan batas baca.
     */
    fun downloads(app: OkHttpClient): OkHttpClient.Builder = app.newBuilder()
        .dispatcher(queue(16, 10))
        .connectionPool(pool(10, 45))
        .protocols(listOf(Protocol.HTTP_1_1))
        .timeouts(connect = 10, transfer = 20)
        .retryOnConnectionFailure(true)

    /** Sampul. Dibatasi agar gulir cepat tidak memenuhi memori pembaca gambar. */
    fun images(app: OkHttpClient, isBoosted: Boolean): OkHttpClient.Builder = app.newBuilder()
        .dispatcher(if (isBoosted) queue(24, 10) else queue(16, 8))
        .connectionPool(pool(10, 30))
        .timeouts(connect = 4, transfer = 6, total = 9)

    /** Mencari alamat lagu yang mau diputar. */
    fun songLookup(app: OkHttpClient): OkHttpClient.Builder = app.newBuilder()
        .dispatcher(queue(64, 16))

    /** Meminta alamat suara. Batas per langkah diatur pencari lagu; angka di sini hanya pengaman untuk sinyal lambat. */
    fun songAddress(lookup: OkHttpClient): OkHttpClient.Builder = lookup.newBuilder()
        .timeouts(connect = 6, transfer = 7, total = 8)
        .retryOnConnectionFailure(false)

    /** Memastikan alamat suara benar-benar melayani byte. */
    fun songProbe(lookup: OkHttpClient): OkHttpClient.Builder = lookup.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .timeouts(connect = 6, transfer = 6, total = 7)
        .retryOnConnectionFailure(false)

    private fun queue(total: Int, perHost: Int) = Dispatcher().apply {
        maxRequests = total
        maxRequestsPerHost = perHost
    }

    private fun pool(idle: Int, seconds: Long) = ConnectionPool(idle, seconds, TimeUnit.SECONDS)

    /** Dalam detik. [total] 0 berarti tanpa batas total. */
    private fun OkHttpClient.Builder.timeouts(connect: Long, transfer: Long, total: Long = 0) =
        connectTimeout(connect, TimeUnit.SECONDS)
            .readTimeout(transfer, TimeUnit.SECONDS)
            .writeTimeout(transfer, TimeUnit.SECONDS)
            .callTimeout(total, TimeUnit.SECONDS)
}
