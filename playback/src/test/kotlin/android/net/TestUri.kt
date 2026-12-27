package android.net

import android.os.Parcel
import java.net.URI

/**
 * Lightweight JVM-safe `android.net.Uri` implementation for pure JUnit tests in `:playback`
 * (avoids Robolectric overhead while exercising real Media3 `DataSpec` instances).
 */
class TestUri private constructor() : Uri() {
    private var raw: String = ""
    private var parsed: URI = URI.create("https://localhost/")

    companion object {
        fun parse(url: String): Uri {
            val instance = try {
                TestUri()
            } catch (_: Throwable) {
                val unsafeClass = Class.forName("sun.misc.Unsafe")
                val unsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
                val unsafe = unsafeField.get(null)
                val alloc = unsafeClass.getMethod("allocateInstance", Class::class.java)
                alloc.invoke(unsafe, TestUri::class.java) as TestUri
            }
            instance.raw = url
            instance.parsed = URI.create(url)
            return instance
        }
    }

    override fun isHierarchical(): Boolean = !parsed.isOpaque
    override fun isRelative(): Boolean = !parsed.isAbsolute
    override fun getScheme(): String? = parsed.scheme
    override fun getSchemeSpecificPart(): String? = parsed.schemeSpecificPart
    override fun getEncodedSchemeSpecificPart(): String? = parsed.rawSchemeSpecificPart
    override fun getAuthority(): String? = parsed.authority
    override fun getEncodedAuthority(): String? = parsed.rawAuthority
    override fun getUserInfo(): String? = parsed.userInfo
    override fun getEncodedUserInfo(): String? = parsed.rawUserInfo
    override fun getHost(): String? = parsed.host
    override fun getPort(): Int = parsed.port
    override fun getPath(): String? = parsed.path
    override fun getEncodedPath(): String? = parsed.rawPath
    override fun getQuery(): String? = parsed.query
    override fun getEncodedQuery(): String? = parsed.rawQuery
    override fun getFragment(): String? = parsed.fragment
    override fun getEncodedFragment(): String? = parsed.rawFragment
    override fun getPathSegments(): MutableList<String> =
        parsed.path.orEmpty().split('/').filter { it.isNotEmpty() }.toMutableList()
    override fun getLastPathSegment(): String? = pathSegments.lastOrNull()
    override fun getQueryParameter(key: String?): String? {
        if (key.isNullOrEmpty()) return null
        val q = parsed.rawQuery ?: return null
        for (pair in q.split('&')) {
            val idx = pair.indexOf('=')
            val k = if (idx >= 0) pair.substring(0, idx) else pair
            if (k == key) {
                return if (idx >= 0) pair.substring(idx + 1) else ""
            }
        }
        return null
    }
    override fun buildUpon(): Builder = throw UnsupportedOperationException("Not needed in unit tests")
    override fun describeContents(): Int = 0
    override fun writeToParcel(dest: Parcel, flags: Int) = Unit
    override fun toString(): String = raw
    override fun equals(other: Any?): Boolean = other is Uri && raw == other.toString()
    override fun hashCode(): Int = raw.hashCode()
}
