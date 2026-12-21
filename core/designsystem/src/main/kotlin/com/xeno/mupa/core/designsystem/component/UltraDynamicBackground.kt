package com.xeno.mupa.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicExtractor
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renderer Ultra Dynamic native Mupa — 1 Canvas (drawWithCache), 0 blur layar penuh:
 * - Mengikuti komposisi HTML V15: bgDeep + 3 radial gradient besar (kiri-atas primary,
 *   kanan-bawah secondary, tengah-atas tertiary) + vignette lembut + grain statis 3.5% anti-banding.
 * - Crossfade warna antar lagu 600 ms (dibaca hanya di fase draw).
 * - Drift halus (periode 18 detik, mengikuti feel HTML V15 16-21 dtk) dijeda otomatis saat
 *   lifecycle < STARTED, Mode OLED, Mode Performa, atau animator_duration_scale == 0.
 */
@Composable
fun UltraDynamicBackground(
    palette: UltraDynamicPalette,
    modifier: Modifier = Modifier,
    headerOnly: Boolean = false,
    strengthMultiplier: Float = 1.0f,
    enableDrift: Boolean = true,
    isPlaying: Boolean = true,
) {
    val appearance = LocalMupaAppearance.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isAppVisible by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppVisible = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> isAppVisible = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val animatorScale = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }

    val isOled = appearance.isOledMode
    val isUdEnabled = appearance.isUltraDynamicEnabled
    val isPerformance = appearance.isPerformanceMode
    val isThermalSaver = LocalMupaThermalSaver.current
    val isHardwareAccel = LocalView.current.isHardwareAccelerated
    val useDownscaledAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        isHardwareAccel &&
        isUdEnabled &&
        !isPerformance &&
        !isThermalSaver

    // v7.2.0 OLED Vivid Player Scope:
    // - Layar utama (headerOnly = true) & saat UD OFF tetap #000000 murni AMOLED.
    // - Full Player (headerOnly = false) dengan Ultra Dynamic ON menjaga bgDeep vivid flagship agar tidak meredup.
    val applyOledBlackBase = isOled && (headerOnly || !isUdEnabled)
    val targetPalette = when {
        !isUdEnabled -> UltraDynamicPalette(
            bgDeep = if (isOled) MupaPalette.OledBackground else MupaPalette.Background,
            glow1 = if (isOled) MupaPalette.OledBackground else MupaPalette.Background,
            glow2 = if (isOled) MupaPalette.OledBackground else MupaPalette.Background,
            glow3 = if (isOled) MupaPalette.OledBackground else MupaPalette.Background,
            onAccent = MupaPalette.LogoCream,
            glowIntensity = 0f,
        )
        applyOledBlackBase -> palette.copy(bgDeep = MupaPalette.OledBackground)
        else -> palette
    }

    // v7.1.0 OKLab Crossfade warna halus 750 ms (bebas keruh abu-abu di tengah transisi sRGB)
    val crossfadeSpec = remember { MupaMotion.standardTween<Color>(750) }
    val bgDeepState = animateValueAsState(
        targetValue = targetPalette.bgDeep,
        typeConverter = UltraDynamicExtractor.OklabColorConverter,
        animationSpec = crossfadeSpec,
        label = "udBg",
    )
    val glow1State = animateValueAsState(
        targetValue = targetPalette.glow1,
        typeConverter = UltraDynamicExtractor.OklabColorConverter,
        animationSpec = crossfadeSpec,
        label = "udG1",
    )
    val glow2State = animateValueAsState(
        targetValue = targetPalette.glow2,
        typeConverter = UltraDynamicExtractor.OklabColorConverter,
        animationSpec = crossfadeSpec,
        label = "udG2",
    )
    val glow3State = animateValueAsState(
        targetValue = targetPalette.glow3,
        typeConverter = UltraDynamicExtractor.OklabColorConverter,
        animationSpec = crossfadeSpec,
        label = "udG3",
    )
    // v7.2.0 OLED Luminous Balance: Full Player dengan UD ON menjaga intensitas 1.0x penuh,
    // sedangkan header OLED tetap di 0.94x di atas #000000 murni.
    val oledStrengthFactor = if (applyOledBlackBase) 0.94f else 1.0f
    val intensityState = animateFloatAsState(
        targetValue = (targetPalette.glowIntensity * strengthMultiplier * oledStrengthFactor).coerceIn(0f, 1.25f),
        animationSpec = MupaMotion.standardTween(750),
        label = "udInt",
    )

    // v7.2.1 AGSL Mesh Aura v3 — Drift kalem 18 detik + VSync-Aligned Frame-Pacing (15 fps hemat GPU/RenderThread, 12 fps Power Save, 0 fps jeda/thermal/Vinyl)
    val shouldDrift = enableDrift && isPlaying && !headerOnly && isUdEnabled && !isPerformance && !isThermalSaver && isAppVisible && animatorScale > 0.01f
    val driftProgressState = remember { mutableFloatStateOf(0.5f) }
    val powerManager = remember(context) {
        context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
    }
    LaunchedEffect(shouldDrift) {
        if (!shouldDrift) return@LaunchedEffect
        val startMs = android.os.SystemClock.uptimeMillis()
        val initialPhase = driftProgressState.floatValue.coerceIn(0f, 1f)
        val startAngle = kotlin.math.acos((1.0 - 2.0 * initialPhase).coerceIn(-1.0, 1.0))
        while (true) {
            androidx.compose.runtime.withFrameNanos {
                val elapsedMs = android.os.SystemClock.uptimeMillis() - startMs
                val angle = startAngle + (elapsedMs.toDouble() / 18_000.0) * kotlin.math.PI
                driftProgressState.floatValue = ((1.0 - cos(angle)) * 0.5).toFloat()
            }
            val frameDelayMs = if (powerManager?.isPowerSaveMode == true) 80L else 62L
            kotlinx.coroutines.delay(frameDelayMs)
        }
    }

    val grainTile = remember { createStaticGrainTile() }
    val downscaledLayer = if (useDownscaledAgsl) rememberGraphicsLayer() else null
    val agslHolder = remember(useDownscaledAgsl) {
        if (useDownscaledAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MupaAmbientShaderApi33.createShaderHolder()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val grainBrush = ShaderBrush(ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated))

                onDrawBehind {
                    val bg = bgDeepState.value
                    val g1 = glow1State.value
                    val g2 = glow2State.value
                    val g3 = glow3State.value
                    val k = intensityState.value
                    val phase = driftProgressState.value

                    // Lapisan dasar sinkron sejak frame 0 (anti-kedip / anti-hitam)
                    if (!headerOnly) {
                        drawRect(color = bg)
                    }
                    if (!isUdEnabled || k <= 0.005f) return@onDrawBehind

                    val w = size.width
                    val h = if (headerOnly) (size.height * 0.42f).coerceAtLeast(w * 0.72f) else size.height
                    val maxDim = max(w, h)

                    // v4.9.0 / v7.3.8 Overdraw Diet: AGSL Living Ambient Shader pada 1/4 resolusi (1/16 fill rate GPU!)
                    // Kini aktif juga untuk headerOnly = true (1 draw pass alih-alih 3x drawRect radialGradient tumpang-tindih!)
                    if (useDownscaledAgsl &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                        downscaledLayer != null &&
                        agslHolder != null &&
                        w >= 16f &&
                        h >= 16f
                    ) {
                        val downW = (w * 0.25f).roundToInt().coerceAtLeast(16)
                        val downH = (h * 0.25f).roundToInt().coerceAtLeast(16)
                        val brush = MupaAmbientShaderApi33.updateAndGetBrush(
                            shaderHolder = agslHolder,
                            widthPx = downW.toFloat(),
                            heightPx = downH.toFloat(),
                            phase = phase,
                            intensity = k,
                            bgDeep = bg,
                            glow1 = g1,
                            glow2 = g2,
                            glow3 = g3,
                            headerOnly = headerOnly,
                        )
                        if (brush != null) {
                            downscaledLayer.record(size = IntSize(downW, downH)) {
                                drawRect(brush = brush)
                            }
                            scale(
                                scaleX = w / downW.toFloat(),
                                scaleY = h / downH.toFloat(),
                                pivot = Offset.Zero,
                            ) {
                                drawLayer(downscaledLayer)
                            }
                            return@onDrawBehind
                        }
                    }

                    // Mode Performa: 1 gradient statis murah, tanpa drift & tanpa grain
                    if (isPerformance) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(g1.copy(alpha = (0.34f * k).coerceIn(0f, 0.48f)), Color.Transparent),
                                center = Offset(w * 0.18f, h * 0.08f),
                                radius = maxDim * 0.92f,
                            ),
                        )
                        return@onDrawBehind
                    }

                    // Living Ambient Mesh 3.1: orbit Lissajous dual-harmonik lembut (GPU-light, 1 Canvas)
                    val angle = (phase - 0.5f) * 3.14159f
                    val dx1 = sin(angle) * w * 0.11f
                    val dy1 = cos(angle * 1.4f) * h * 0.055f
                    val dx2 = -sin(angle * 1.2f) * w * 0.095f
                    val dy2 = -cos(angle) * h * 0.06f
                    val dx3 = cos(angle * 1.6f) * w * 0.08f
                    val dy3 = sin(angle * 1.3f) * h * 0.05f
                    val breath = 0.90f + 0.12f * phase

                    if (headerOnly) {
                        // Komposisi 3 lapis puncak halaman (mengikuti .mx-aurora HTML V15 L5458)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(g1.copy(alpha = (0.44f * k * breath).coerceIn(0f, 0.56f)), Color.Transparent),
                                center = Offset(w * 0.12f + dx1, h * 0.02f + dy1),
                                radius = w * 0.88f,
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(g2.copy(alpha = (0.34f * k * breath).coerceIn(0f, 0.44f)), Color.Transparent),
                                center = Offset(w * 0.96f + dx2, h * 0.08f - dy2 * 0.5f),
                                radius = w * 0.78f,
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(g3.copy(alpha = (0.18f * k).coerceIn(0f, 0.24f)), Color.Transparent),
                                center = Offset(w * 0.48f - dx1 * 0.5f, h * 0.36f),
                                radius = w * 0.72f,
                            ),
                        )
                    } else {
                        // Komposisi penuh Player / Cinema / Hero (mengikuti HTML V15 L2327-2331)
                        // Blob 1: Primary kiri-atas (11% 0%)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    g1.copy(alpha = (0.46f * k * breath).coerceIn(0f, 0.62f)),
                                    g1.copy(alpha = (0.16f * k * breath).coerceIn(0f, 0.24f)),
                                    Color.Transparent,
                                ),
                                center = Offset(w * 0.11f + dx1, h * 0.04f + dy1),
                                radius = maxDim * 0.86f,
                            ),
                        )
                        // Blob 2: Secondary kanan-bawah (93% 96%) — menjaga karakter 2-warna (mis. biru + pasir!)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    g2.copy(alpha = (0.38f * k * breath).coerceIn(0f, 0.52f)),
                                    g2.copy(alpha = (0.12f * k * breath).coerceIn(0f, 0.20f)),
                                    Color.Transparent,
                                ),
                                center = Offset(w * 0.92f + dx2, h * 0.92f + dy2),
                                radius = maxDim * 0.78f,
                            ),
                        )
                        // Blob 3: Tertiary lift zona artwork tengah-atas (50% 34%)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    g3.copy(alpha = (0.24f * k * breath).coerceIn(0f, 0.34f)),
                                    Color.Transparent,
                                ),
                                center = Offset(w * 0.50f - dx1 * 0.45f, h * 0.34f + dy1 * 0.65f),
                                radius = maxDim * 0.62f,
                            ),
                        )
                        // Blob 4 (v3.1 Living Ambient Mesh): Specular aurora ribbon diagonal kanan-atas
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    g1.copy(alpha = (0.20f * k * breath).coerceIn(0f, 0.28f)),
                                    g2.copy(alpha = (0.09f * k).coerceIn(0f, 0.14f)),
                                    Color.Transparent,
                                ),
                                center = Offset(w * 0.84f + dx3, h * 0.22f + dy3),
                                radius = maxDim * 0.56f,
                            ),
                        )
                        // Adaptive Text Scrim (luma-aware) menjaga keterbacaan judul & kontrol bawah pada cover terang
                        val approxLuma = (0.2126f * g1.red + 0.7152f * g1.green + 0.0722f * g1.blue) * k
                        val scrimStrength = ((approxLuma - 0.14f) / 0.36f).coerceIn(0f, 1f) * 0.22f
                        if (scrimStrength > 0.01f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.48f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = scrimStrength),
                                    ),
                                ),
                            )
                        }
                        // Vignette tepi halus menjaga keterbacaan teks putih/krem (HTML V15 L2453)
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.48f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.36f),
                                ),
                                center = Offset(w * 0.5f, h * 0.40f),
                                radius = maxDim * 0.76f,
                            ),
                        )
                        // Grain statis ~3.5% anti-banding gradient gelap
                        drawRect(brush = grainBrush, alpha = 0.036f)
                    }
                }
            },
    )
}

/**
 * Tile grain monokrom 64x64 deterministik (1x alokasi di memori, mencegah banding di layar OLED/AMOLED).
 */
private fun createStaticGrainTile(): ImageBitmap {
    val size = 64
    val pixels = IntArray(size * size)
    var seed = 0x51A7F3C9
    for (i in pixels.indices) {
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 17)
        seed = seed xor (seed shl 5)
        val v = seed and 0xFF
        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565).asImageBitmap()
}

/**
 * AGSL Living Ambient Shader v3 (v6.3.0, API 33+, Any-boxed agar ART verifier Android <13 aman):
 * - 4 Gaussian color pools + 2-octave audio-reactive liquid domain warp (uBass/uMid/uBeat)
 * - Proteksi silau putih (GlareLuma) + vignette + Interleaved Gradient Noise (IGN) anti-banding 10-bit OLED.
 * - Dirender pada resolusi 1/4 (1/16 fill rate GPU!) dengan Adaptive Shader Frame-Pacing.
 */
private object MupaAmbientShaderApi33 {

    private const val AMBIENT_MESH_AGSL = """
        uniform float2 uSize;
        uniform float uPhase;
        uniform float uIntensity;
        uniform float uHeaderOnly;
        uniform float3 uBgDeep;
        uniform float3 uGlow1;
        uniform float3 uGlow2;
        uniform float3 uGlow3;

        float pool(float2 uv, float2 center, float radius) {
            float2 d = (uv - center) / max(radius, 0.05);
            return exp(-dot(d, d) * 1.35);
        }

        // Interleaved Gradient Noise (blue-noise-like anti-banding halus untuk 10-bit AMOLED)
        float ign(float2 p) {
            float3 magic = float3(0.06711056, 0.00583715, 52.9829189);
            return fract(magic.z * fract(dot(p, magic.xy)));
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uSize, float2(1.0));
            float t = (uPhase - 0.5) * 6.283185;

            // 2-octave liquid domain warp organik kalem tanpa pola berulang tajam
            float2 warp = float2(
                sin(uv.y * 3.1 + t * 0.8) * 0.045 + cos(uv.x * 2.4 - t * 0.6) * 0.025,
                cos(uv.x * 2.9 - t * 0.7) * 0.045 + sin(uv.y * 2.2 + t * 0.5) * 0.025
            );
            float2 wuv = uv + warp;

            float2 c1 = float2(0.14 + sin(t) * 0.10, 0.10 + cos(t * 1.3) * 0.06);
            float2 c2 = float2(0.88 - sin(t * 1.1) * 0.09, 0.88 - cos(t * 0.9) * 0.07);
            float2 c3 = float2(0.50 - sin(t * 0.8) * 0.07, 0.36 + cos(t * 1.2) * 0.06);
            float2 c4 = float2(0.84 + cos(t * 1.4) * 0.07, 0.24 + sin(t * 1.1) * 0.05);

            float p1 = pool(wuv, c1, 0.68);
            float p2 = pool(wuv, c2, 0.64);
            float p3 = pool(wuv, c3, 0.54);
            float p4 = pool(wuv, c4, 0.48);

            float breath = 0.92 + 0.10 * uPhase;
            float k = clamp(uIntensity * breath, 0.0, 1.25);

            // v7.1.0 UD Contrast Guard: proteksi GlareLuma + bounded mix (anti blowout aditif)
            float l1 = dot(uGlow1, float3(0.2126, 0.7152, 0.0722));
            float l2 = dot(uGlow2, float3(0.2126, 0.7152, 0.0722));
            float l3 = dot(uGlow3, float3(0.2126, 0.7152, 0.0722));
            float3 g1Safe = uGlow1 * mix(1.0, 0.62, smoothstep(0.52, 0.88, l1));
            float3 g2Safe = uGlow2 * mix(1.0, 0.64, smoothstep(0.52, 0.88, l2));
            float3 g3Safe = uGlow3 * mix(0.85, 0.58, smoothstep(0.52, 0.88, l3));

            float3 col = uBgDeep;
            col = mix(col, g1Safe, clamp(p1 * 0.52 * k, 0.0, 0.64));
            col = mix(col, g2Safe, clamp(p2 * 0.46 * k, 0.0, 0.56));
            col = mix(col, g3Safe, clamp(p3 * 0.24 * k, 0.0, 0.32));
            col = mix(col, mix(g1Safe, g2Safe, 0.45), clamp(p4 * 0.16 * k, 0.0, 0.22));

            // Adaptive Text Scrim (luma-aware): 0% di cover gelap, maks 22% di zona judul/kontrol cover terang
            float peakLuma = dot(col, float3(0.2126, 0.7152, 0.0722));
            float scrimAmt = smoothstep(0.08, 0.30, peakLuma) * smoothstep(0.50, 0.98, uv.y) * 0.22;
            col *= (1.0 - scrimAmt);

            // Vignette lembut menjaga keterbacaan lirik & kontrol bawah (lebih ringan di OLED agar aura tidak tenggelam)
            float2 vDist = (uv - float2(0.5, 0.40)) * float2(1.05, 1.18);
            float vig = smoothstep(0.45, 1.05, length(vDist));
            float bgLuma = dot(uBgDeep, float3(0.2126, 0.7152, 0.0722));
            float vigStrength = mix(0.26, 0.36, smoothstep(0.004, 0.035, bgLuma));
            col *= (1.0 - vig * vigStrength);

            // Blue-noise-like IGN dither 1.5/255 bebas color banding 10-bit OLED
            float grain = ign(fragCoord + float2(uPhase * 64.0, uPhase * 37.0));
            col += float3((grain - 0.5) * (1.5 / 255.0));

            // v7.3.8 Overdraw Diet: pada mode headerOnly, pudarkan alpha secara halus ke 0 di tepi bawah
            // agar hanya 1 drawRect 1/4-res yang menutupi zona atas layar tanpa garis potong keras.
            float outAlpha = mix(1.0, smoothstep(1.0, 0.12, uv.y), uHeaderOnly);
            float3 safeCol = clamp(col, 0.0, 1.0);
            return half4(half3(safeCol * outAlpha), half(outAlpha));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShaderHolder(): Any = RuntimeShader(AMBIENT_MESH_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun updateAndGetBrush(
        shaderHolder: Any,
        widthPx: Float,
        heightPx: Float,
        phase: Float,
        intensity: Float,
        bgDeep: Color,
        glow1: Color,
        glow2: Color,
        glow3: Color,
        headerOnly: Boolean = false,
    ): ShaderBrush? {
        val shader = shaderHolder as? RuntimeShader ?: return null
        shader.setFloatUniform("uSize", widthPx, heightPx)
        shader.setFloatUniform("uPhase", phase)
        shader.setFloatUniform("uIntensity", intensity)
        shader.setFloatUniform("uHeaderOnly", if (headerOnly) 1f else 0f)
        shader.setFloatUniform("uBgDeep", bgDeep.red, bgDeep.green, bgDeep.blue)
        shader.setFloatUniform("uGlow1", glow1.red, glow1.green, glow1.blue)
        shader.setFloatUniform("uGlow2", glow2.red, glow2.green, glow2.blue)
        shader.setFloatUniform("uGlow3", glow3.red, glow3.green, glow3.blue)
        return ShaderBrush(shader)
    }
}
