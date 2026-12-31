package com.xeno.mupa.data.car

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.xeno.mupa.BuildConfig
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.UUID

/**
 * Sampul untuk Android Auto, yang hanya mau membuka alamat `content://`.
 * Alamatnya acak dan hanya berlaku untuk sampul yang sudah dibagikan lewat [share], jadi aplikasi lain
 * tidak bisa meminta berkas atau situs pilihannya sendiri.
 */
class MupaCarArtworkProvider : ContentProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun okHttpClient(): OkHttpClient
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "image/*"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val context = context ?: throw FileNotFoundException()
        val source = sourceOf(uri)
        if (mode != "r" || source == null) throw FileNotFoundException()
        // Alamat berkas biasa, sebelum dibaca sebagai alamat web.
        if (File(source).isAbsolute) return readOnly(File(source))
        val parsed = Uri.parse(source)
        return when (parsed.scheme?.lowercase()) {
            "http", "https" -> readOnly(downloaded(context, source))
            "content" -> context.contentResolver.openFileDescriptor(parsed, "r")
            "file" -> readOnly(File(parsed.path ?: throw FileNotFoundException()))
            else -> throw FileNotFoundException()
        }
    }

    private fun readOnly(file: File) = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

    private fun downloaded(context: Context, url: String): File {
        val dir = File(context.cacheDir, "car_artwork").apply { mkdirs() }
        val name = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val file = File(dir, name)
        if (file.length() > 0L) return file
        val client = EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).okHttpClient()
        val partial = File.createTempFile(name, ".part", dir)
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null || body.contentLength() > MAX_BYTES) throw FileNotFoundException()
                partial.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            if (!partial.renameTo(file)) throw FileNotFoundException()
        } catch (error: java.io.IOException) {
            throw FileNotFoundException(error.message)
        } finally {
            partial.delete()
        }
        dir.listFiles()?.takeIf { it.size > MAX_FILES }?.sortedBy { it.lastModified() }?.take(MAX_FILES / 4)?.forEach { it.delete() }
        return file
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val MAX_BYTES = 8L * 1024 * 1024
        private const val MAX_FILES = 400
        private const val MAX_SHARED = 4_000
        private const val AUTHORITY = BuildConfig.APPLICATION_ID + ".carartwork"

        private val lock = Any()
        private val keyBySource = LinkedHashMap<String, String>()
        private val sourceByKey = HashMap<String, String>()

        fun share(source: String?): Uri? {
            if (source.isNullOrBlank()) return null
            val key = synchronized(lock) {
                keyBySource[source] ?: UUID.randomUUID().toString().also { fresh ->
                    if (keyBySource.size >= MAX_SHARED) {
                        val oldest = keyBySource.entries.first()
                        keyBySource.remove(oldest.key)
                        sourceByKey.remove(oldest.value)
                    }
                    keyBySource[source] = fresh
                    sourceByKey[fresh] = source
                }
            }
            return Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(key).build()
        }

        internal fun sourceOf(uri: Uri): String? = synchronized(lock) { sourceByKey[uri.lastPathSegment] }
    }
}
