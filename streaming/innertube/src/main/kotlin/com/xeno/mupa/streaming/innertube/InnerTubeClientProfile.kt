package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.model.MupaSearchRegionConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Konfigurasi klien InnerTube (guest mode — tanpa login/cookie).
 * Ditempatkan terpusat agar mudah diperbarui mengikuti docs/STREAMING.md bila YouTube mengubah versi klien.
 */
data class InnerTubeClientProfile(
    val id: String,
    val clientName: String,
    val clientNameHeaderId: String,
    val clientVersion: String,
    val apiOrigin: String,
    val userAgent: String,
    val osName: String? = null,
    val osVersion: String? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val androidSdkVersion: Int? = null,
    val clientScreen: String? = null,
    val apiFormatVersion: String? = null,
    val ownVisitorId: Boolean = false,
    val platform: String = "MOBILE",
    val isNativeApp: Boolean = true,
) {
    fun buildContextJson(
        hl: String = MupaSearchRegionConfig.activeRegion.hl,
        gl: String = MupaSearchRegionConfig.activeRegion.gl,
        visitorData: String? = null,
    ): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", clientName)
            put("clientVersion", clientVersion)
            put("hl", hl)
            put("gl", gl)
            put("platform", platform)
            osName?.let { put("osName", it) }
            osVersion?.let { put("osVersion", it) }
            deviceMake?.let { put("deviceMake", it) }
            deviceModel?.let { put("deviceModel", it) }
            androidSdkVersion?.let { put("androidSdkVersion", it) }
            clientScreen?.let {
                put("clientScreen", it)
                put("utcOffsetMinutes", 0)
            }
            if (!visitorData.isNullOrBlank()) {
                put("visitorData", visitorData)
            }
        }
    }

    fun buildStreamHeaders(): Map<String, String> = buildMap {
        val hl = MupaSearchRegionConfig.activeRegion.hl
        val acceptLang = if (hl.startsWith("en", ignoreCase = true)) {
            "en-US,en;q=0.9"
        } else {
            "$hl,en-US;q=0.8,en;q=0.7"
        }
        put("User-Agent", userAgent)
        put("Accept", "*/*")
        put("Accept-Language", acceptLang)
        if (!isNativeApp) {
            put("Origin", apiOrigin)
            put("Referer", "$apiOrigin/")
        }
    }
}

object InnerTubeProfiles {
    const val YTM_ORIGIN = "https://music.youtube.com"
    const val YT_ORIGIN = "https://www.youtube.com"

    val WEB_REMIX = InnerTubeClientProfile(
        id = "web_remix",
        clientName = "WEB_REMIX",
        clientNameHeaderId = "67",
        clientVersion = "1.20260707.12.00",
        apiOrigin = YTM_ORIGIN,
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
        platform = "DESKTOP",
        isNativeApp = false,
    )

    val VISIONOS = InnerTubeClientProfile(
        id = "visionos",
        clientName = "VISIONOS",
        clientNameHeaderId = "101",
        clientVersion = "1.04",
        apiOrigin = YT_ORIGIN,
        userAgent = "com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; US)",
        osName = "visionOS",
        osVersion = "26.6.0.23O770",
        deviceMake = "Apple",
        deviceModel = "RealityDevice17,1",
        clientScreen = "WATCH",
        apiFormatVersion = "2",
        ownVisitorId = true,
        platform = "MOBILE",
        isNativeApp = true,
    )

    val ANDROID_VR_1_43 = InnerTubeClientProfile(
        id = "android_vr_143",
        clientName = "ANDROID_VR",
        clientNameHeaderId = "28",
        clientVersion = "1.43.32",
        apiOrigin = YT_ORIGIN,
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)",
        osName = "Android",
        osVersion = "12",
        deviceMake = "Oculus",
        deviceModel = "Quest 3",
        androidSdkVersion = 32,
        ownVisitorId = true,
        platform = "MOBILE",
        isNativeApp = true,
    )

    val ANDROID_VR = InnerTubeClientProfile(
        id = "android_vr",
        clientName = "ANDROID_VR",
        clientNameHeaderId = "28",
        clientVersion = "1.61.48",
        apiOrigin = YT_ORIGIN,
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Oculus Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
        osName = "Android",
        osVersion = "12",
        deviceMake = "Oculus",
        deviceModel = "Quest 3",
        androidSdkVersion = 32,
        ownVisitorId = true,
        platform = "MOBILE",
        isNativeApp = true,
    )

    val IPADOS = InnerTubeClientProfile(
        id = "ipados",
        clientName = "IOS",
        clientNameHeaderId = "5",
        clientVersion = "21.03.3",
        apiOrigin = YT_ORIGIN,
        userAgent = "com.google.ios.youtube/21.03.3 (iPad7,6; U; CPU iPadOS 17_7_10 like Mac OS X; en-US)",
        osName = "iPadOS",
        osVersion = "17.7.10.21H450",
        deviceMake = "Apple",
        deviceModel = "iPad7,6",
        ownVisitorId = true,
        platform = "MOBILE",
        isNativeApp = true,
    )

    val IOS = InnerTubeClientProfile(
        id = "ios",
        clientName = "IOS",
        clientNameHeaderId = "5",
        clientVersion = "21.03.1",
        apiOrigin = YT_ORIGIN,
        userAgent = "com.google.ios.youtube/21.03.1 (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)",
        osName = "iOS",
        osVersion = "18.2.22C152",
        ownVisitorId = true,
        platform = "MOBILE",
        isNativeApp = true,
    )

    // VISIONOS -> IPADOS -> IOS teratas: terbukti 200 OK + 206 bebas LOGIN_REQUIRED di lagu internasional/CJK;
    // ANDROID_VR diturunkan ke fallback karena YouTube kini sering mengembalikan LOGIN_REQUIRED di klien VR.
    val STREAM_WALK_ORDER: List<InnerTubeClientProfile> = listOf(VISIONOS, IPADOS, IOS, ANDROID_VR_1_43, ANDROID_VR, WEB_REMIX)
}
