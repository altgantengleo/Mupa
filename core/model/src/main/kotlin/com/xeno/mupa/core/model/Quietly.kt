package com.xeno.mupa.core.model

/**
 * Jalankan [block] dan abaikan kegagalannya, untuk pekerjaan yang boleh gagal tanpa akibat (menutup, membatalkan, menghapus sisa).
 * Dipakai sebagai pengganti `runCatching` yang hasilnya tidak dibaca, supaya niat mengabaikannya tertulis jelas.
 */
inline fun quietly(block: () -> Unit) {
    try {
        block()
    } catch (_: Throwable) {
    }
}
