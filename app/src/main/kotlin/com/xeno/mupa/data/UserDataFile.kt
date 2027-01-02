package com.xeno.mupa.data

import android.util.Log
import com.xeno.mupa.core.model.quietly
import java.io.File

private const val TAG = "MupaData"

/** Berkas yang tidak terbaca disalin ke samping dulu; tanpa ini penyimpanan berikutnya menimpanya dan isinya hilang. */
internal fun readOrKeepBroken(file: File, read: () -> Unit) {
    if (!file.exists()) return
    runCatching(read).onFailure { err ->
        Log.w(TAG, "${file.name} tidak terbaca", err)
        quietly { file.copyTo(File(file.parentFile, "${file.name}.rusak"), overwrite = true) }
    }
}

/**
 * Mengganti isi berkas secara utuh. Isi baru dipastikan sampai ke penyimpanan sebelum yang lama diganti, jadi HP yang
 * mati mendadak tidak meninggalkan berkas kosong. Melempar galat bila gagal; isi lama tetap ada.
 */
internal fun writeWhole(file: File, text: String) {
    val tmp = File(file.parentFile, "${file.name}.tmp")
    tmp.outputStream().use {
        it.write(text.toByteArray())
        it.fd.sync()
    }
    if (!tmp.renameTo(file)) {
        file.writeText(text)
        tmp.delete()
    }
}

/** Seperti [writeWhole], tetapi kegagalan hanya dicatat. */
internal fun trySaveWhole(file: File, text: () -> String) {
    runCatching { writeWhole(file, text()) }.onFailure { Log.w(TAG, "${file.name} gagal disimpan", it) }
}
