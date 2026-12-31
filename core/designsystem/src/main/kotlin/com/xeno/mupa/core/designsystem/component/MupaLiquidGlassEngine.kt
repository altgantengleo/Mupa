package com.xeno.mupa.core.designsystem.component

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import java.lang.ref.WeakReference
import java.util.Collections
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import androidx.compose.ui.util.fastFirstOrNull
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * State sibling backdrop untuk Mupa Optical Liquid Glass Engine (v4.9.0):
 * - Menyimpan satu [GraphicsLayer] hasil tangkapan konten latar di luar elemen kaca (sibling-only -> 0 render-feedback loop!).
 * - Otomatis dimatikan (`isActive = false`) ketika Full Player terbuka penuh, mode SOLID, atau Thermal Saver aktif.
 */
@Stable
class MupaBackdropState(
    val layer: GraphicsLayer,
) {
    var sourceOffsetInRoot by mutableStateOf(Offset.Zero)
    var isCaptureActive by mutableStateOf(false)
    var hasCapturedFrame by mutableStateOf(false)
    /** Versi frame hasil tangkapan backdrop — memicu invalidasi draw-only pada sibling KovaGlass tiap kali konten latar berubah (fix blur hilang pas first reload!). */
    var captureVersion by mutableIntStateOf(0)
    /** Guard anti-siklus RenderNode: true selama [layer.record] aktif agar subtree tidak pernah self-capture. */
    @Volatile
    var isRecording: Boolean = false
}

/**
 * Weak registry for active Crystal/Liquid Glass [GraphicsLayer] & [MupaBackdropState] instances so
 * backgrounding can release held Skia RenderEffect & Shader references cleanly on the Main Thread.
 */
object MupaGlassLayerRegistry {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val states = Collections.synchronizedList(mutableListOf<WeakReference<MupaBackdropState>>())
    private val layers = Collections.synchronizedList(mutableListOf<WeakReference<GraphicsLayer>>())

    fun register(state: MupaBackdropState) {
        synchronized(states) {
            states.removeAll { it.get() == null || it.get() === state }
            states.add(WeakReference(state))
        }
    }

    fun unregister(state: MupaBackdropState) {
        synchronized(states) {
            states.removeAll { it.get() == null || it.get() === state }
        }
    }

    fun register(layer: GraphicsLayer) {
        synchronized(layers) {
            layers.removeAll { it.get() == null || it.get() === layer }
            layers.add(WeakReference(layer))
        }
    }

    fun unregister(layer: GraphicsLayer) {
        synchronized(layers) {
            layers.removeAll { it.get() == null || it.get() === layer }
        }
    }

    fun discardAll() {
        val action = {
            val stateSnap = synchronized(states) {
                states.removeAll { it.get() == null }
                states.mapNotNull { it.get() }
            }
            stateSnap.forEach { st ->
                runCatching {
                    st.hasCapturedFrame = false
                    st.layer.renderEffect = null
                }
            }
            val layerSnap = synchronized(layers) {
                layers.removeAll { it.get() == null }
                layers.mapNotNull { it.get() }
            }
            layerSnap.forEach { gl ->
                runCatching {
                    gl.renderEffect = null
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }
}

@Composable
fun rememberMupaBackdropState(): MupaBackdropState {
    val layer = rememberGraphicsLayer()
    val state = remember(layer) { MupaBackdropState(layer) }
    DisposableEffect(state) {
        MupaGlassLayerRegistry.register(state)
        onDispose { MupaGlassLayerRegistry.unregister(state) }
    }
    return state
}

/**
 * Merekam konten latar ke [MupaBackdropState] hanya saat Liquid Glass aktif (0 overhead saat off / Full Player penuh).
 */
fun Modifier.mupaBackdropSource(
    state: MupaBackdropState,
    active: Boolean,
    syncTick: Int = 0,
): Modifier {
    state.isCaptureActive = active
    return this
    .onGloballyPositioned { coords ->
        state.sourceOffsetInRoot = coords.positionInRoot()
    }
    .drawWithContent {
        // Baca syncTick di fase draw agar perubahan pulse pasca reload/resume memaksa re-record GraphicsLayer!
        if (syncTick == Int.MIN_VALUE) {
            drawContent()
            return@drawWithContent
        }
        if (!active || size.width < 2f || size.height < 2f) {
            drawContent()
            return@drawWithContent
        }
        val w = size.width.roundToInt().coerceAtLeast(1)
        val h = size.height.roundToInt().coerceAtLeast(1)
        state.isRecording = true
        try {
            state.layer.record(size = IntSize(w, h)) {
                this@drawWithContent.drawContent()
            }
        } finally {
            state.isRecording = false
        }
        if (!state.hasCapturedFrame) {
            state.hasCapturedFrame = true
        }
        // Beri tahu sibling KovaGlass (Bottom Nav, Mini-Player, Progressive Top Blur) untuk redraw tanpa loop
        Snapshot.withoutReadObservation {
            state.captureVersion = (state.captureVersion + 1) and 0x7FFFFFFF
        }
        drawLayer(state.layer)
    }
}

/**
 * Mengisolasi subtree animasi ke RenderNode/layer terbatas agar animasi kecil tidak me-redraw seluruh layar.
 */
fun Modifier.mupaDamageBoundary(): Modifier = this.graphicsLayer {
    clip = true
}

/**
 * Interaksi sentuh observe-only (PointerEventPass.Initial) untuk Mupa Optical Liquid Glass:
 * - Tidak pernah mengonsumsi tap/klik tombol anak.
 * - Menggerakkan [pressProgress] memakai kurva critically-damped [MupaMotion] (0 overshoot).
 * - Posisi jari [touchPosition] langsung dikirim ke uniform AGSL `uTouchPos` pada fase draw (0 rekomposisi!).
 */
@Stable
class MupaGlassInteraction(
    private val scope: CoroutineScope,
) {
    private val pressAnim = Animatable(0f)
    private val specularBiasAnim = Animatable(0f)

    val pressProgress: Float get() = pressAnim.value
    val specularBias: Float get() = specularBiasAnim.value
    var touchPosition by mutableStateOf(Offset.Unspecified)
        private set

    suspend fun observeTouch(pointerScope: PointerInputScope) {
        pointerScope.awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touchPosition = down.position
            var lastX = down.position.x
            scope.launch {
                pressAnim.animateTo(1f, MupaMotion.emphasizedTween(150))
            }
            val pointerId = down.id
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.fastFirstOrNull { it.id == pointerId } ?: break
                val dx = change.position.x - lastX
                lastX = change.position.x
                touchPosition = change.position
                if (kotlin.math.abs(dx) > 0.5f) {
                    val targetBias = (specularBiasAnim.value * 0.72f + (dx * 0.018f)).coerceIn(-1f, 1f)
                    scope.launch { specularBiasAnim.snapTo(targetBias) }
                }
                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                    break
                }
            }
            scope.launch {
                pressAnim.animateTo(0f, MupaMotion.standardTween(220))
            }
            scope.launch {
                specularBiasAnim.animateTo(0f, MupaMotion.standardTween(320))
            }
        }
    }
}

@Composable
fun rememberMupaGlassInteraction(): MupaGlassInteraction {
    val scope = rememberCoroutineScope()
    return remember(scope) { MupaGlassInteraction(scope) }
}

/**
 * Kalkulasi luminance adaptif bebas stall (0 ms GPU->CPU readPixels):
 * menggabungkan kecerahan latar tema + palet Ultra Dynamic aktif + status OLED.
 */
object MupaGlassLuminance {
    fun estimateAdaptiveLuminance(
        baseColor: Color,
        udPalette: UltraDynamicPalette,
        useUltraDynamic: Boolean,
        isOled: Boolean,
    ): Float {
        val baseLum = if (isOled) 0.02f else baseColor.luminance()
        if (!useUltraDynamic || udPalette.glowIntensity <= 0.05f) {
            return baseLum.coerceIn(0.05f, 0.85f)
        }
        val glowLum = (udPalette.glow1.luminance() * 0.55f + udPalette.glow2.luminance() * 0.30f + udPalette.bgDeep.luminance() * 0.15f)
        val blended = baseLum * 0.35f + glowLum * (0.65f * udPalette.glowIntensity.coerceIn(0.2f, 1f))
        return blended.coerceIn(0.08f, 0.88f)
    }
}

/**
 * Isolasi AGSL RuntimeShader API 33+ di balik helper ber-kotak Any agar ART verifier Android 8-12 aman 100%.
 *
 * Fitur optik Mupa Optical Liquid Glass Shader (melampaui SimpMusic kyant0:backdrop & Auralys):
 * 1. Superellipse SDF Bezel Refraction (`sdRoundRect`) dengan clamp < 0.42*minDim -> 0 medial-axis dark seam!
 * 2. Real Prismatic RGB Chromatic Dispersion pada tepian cembung kaca (meningkat halus saat disentuh).
 * 3. Schlick Fresnel Specular Rim + Dual-Light Directional Caustics (key light 45° + pantulan aksen sampul).
 * 4. Interactive Touch Lens (`uTouchPos`, `uPress`) langsung di GPU shader (0 rekomposisi).
 * 5. Anti-washout adaptive luminance veil + micro-dither 1/255 bebas color banding OLED.
 */
internal object MupaOpticalGlassShaderApi33 {

    private const val OPTICAL_LIQUID_GLASS_AGSL = """
        uniform shader uBackdrop;
        uniform float2 uSize;
        uniform float2 uBleed;
        uniform float uCornerRadius;
        uniform float uBezelWidth;
        uniform float uRefractStrength;
        uniform float uDispersion;
        uniform float uDepthEffect;
        uniform float uLuminance;
        uniform float3 uAccentRgb;
        uniform float2 uTouchPos;
        uniform float uPress;
        uniform float uIsOled;
        uniform float uSpecularBias;

        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - (b - float2(r));
            return length(max(q, 0.0)) - r + min(max(q.x, q.y), 0.0);
        }

        // Gradien SDF analitik 1-shot (lebih tajam di sudut & 4x lebih hemat daripada finite-difference)
        float2 gradSdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - (b - float2(r));
            if (q.x >= 0.0 || q.y >= 0.0) {
                float2 m = max(q, 0.0);
                float len = max(length(m), 0.0001);
                return sign(p) * (m / len);
            } else {
                float gx = step(q.y, q.x);
                return sign(p) * float2(gx, 1.0 - gx);
            }
        }

        // Kurva lensa halus C2 (tanpa puncak tajam di tepi agar bilah lebar seperti nav bawah tetap lurus & presisi)
        float smoothLensCurve(float x) {
            float xc = clamp(x, 0.0, 1.0);
            return xc * xc * (0.65 + 0.35 * xc);
        }

        float2 clampUv(float2 p, float2 sz, float2 bleed) {
            return clamp(p, float2(1.0), max(sz + bleed * 2.0 - float2(1.0), float2(1.0)));
        }

        // Interleaved Gradient Noise (blue-noise-like anti-banding halus untuk 10-bit OLED / FP16 GPU)
        float ign(float2 p) {
            float3 magic = float3(0.06711056, 0.00583715, 52.9829189);
            return fract(magic.z * fract(dot(p, magic.xy)));
        }

        half4 main(float2 fragCoord) {
            float2 localCoord = fragCoord - uBleed;
            float2 halfSize = uSize * 0.5;
            float r = min(uCornerRadius, min(halfSize.x, halfSize.y));
            float2 p = localCoord - halfSize;

            float d = sdRoundRect(p, halfSize, r);
            float distFromEdge = max(-d, 0.0);
            float safeBezel = clamp(uBezelWidth, 4.0, min(uSize.x, uSize.y) * 0.44);

            // Lensa sentuh interaktif mengikuti jari langsung di GPU
            float touchFalloff = 0.0;
            float2 touchRefract = float2(0.0);
            if (uPress > 0.001 && uTouchPos.x >= 0.0) {
                float2 toTouch = localCoord - uTouchPos;
                float touchRad = max(min(uSize.x, uSize.y) * 0.95, 24.0);
                touchFalloff = exp(-dot(toTouch, toTouch) / (touchRad * touchRad));
                float2 touchDir = toTouch / max(length(toTouch), 1.0);
                touchRefract = -touchDir * (touchFalloff * uPress * 2.4);
            }

            // Fast-path interior: di luar zona bezel & tanpa sentuhan, cukup 1-tap lookup + vibrancy + veil
            half3 col;
            float rimCurve = 0.0;
            float nz = 1.0;
            float2 dir = float2(0.0, -1.0);

            if (distFromEdge >= safeBezel && touchFalloff < 0.002) {
                col = uBackdrop.eval(clampUv(fragCoord, uSize, uBleed)).rgb;
            } else {
                float gradRadius = min(r * 1.15, min(halfSize.x, halfSize.y));
                float2 baseGrad = gradSdRoundRect(p, halfSize, gradRadius);
                float2 radial = p / max(length(p), 0.0001);
                float2 combinedGrad = baseGrad + radial * (uDepthEffect * 0.25);
                dir = combinedGrad / max(length(combinedGrad), 0.0001);

                float edgeFactor = clamp(1.0 - distFromEdge / safeBezel, 0.0, 1.0);
                rimCurve = smoothLensCurve(edgeFactor);
                nz = sqrt(clamp(1.0 - rimCurve * 0.72, 0.12, 1.0));

                float refractPx = uRefractStrength * (1.0 + uPress * 0.30);
                float2 refractOffset = -dir * (rimCurve * refractPx) + touchRefract;
                float2 sampleBase = fragCoord + refractOffset;

                // 7-Band Spectral Prismatic Dispersion halus pada tepi refraksi aktif
                float quadMod = 0.45 + 0.55 * abs((p.x * p.y) / max(halfSize.x * halfSize.y, 1.0));
                float disp = uDispersion * rimCurve * quadMod * (1.0 + uPress * 0.65);
                if (disp > 0.14) {
                    float2 dVec = dir * disp;
                    half3 cR = uBackdrop.eval(clampUv(sampleBase - dVec, uSize, uBleed)).rgb;
                    half3 cO = uBackdrop.eval(clampUv(sampleBase - dVec * 0.667, uSize, uBleed)).rgb;
                    half3 cY = uBackdrop.eval(clampUv(sampleBase - dVec * 0.333, uSize, uBleed)).rgb;
                    half3 cG = uBackdrop.eval(clampUv(sampleBase, uSize, uBleed)).rgb;
                    half3 cC = uBackdrop.eval(clampUv(sampleBase + dVec * 0.333, uSize, uBleed)).rgb;
                    half3 cB = uBackdrop.eval(clampUv(sampleBase + dVec * 0.667, uSize, uBleed)).rgb;
                    half3 cP = uBackdrop.eval(clampUv(sampleBase + dVec, uSize, uBleed)).rgb;

                    col = half3(
                        cR.r * half(0.286) + cO.r * half(0.286) + cY.r * half(0.286) + cP.r * half(0.142),
                        cO.g * half(0.143) + cY.g * half(0.286) + cG.g * half(0.286) + cC.g * half(0.285),
                        cC.b * half(0.333) + cB.b * half(0.333) + cP.b * half(0.334)
                    );
                } else {
                    col = uBackdrop.eval(clampUv(sampleBase, uSize, uBleed)).rgb;
                }
            }

            // Vibrancy optik kaca (+18% saturasi agar warna sampul di balik kaca tetap hidup)
            half luma = dot(col, half3(0.2126, 0.7152, 0.0722));
            col = mix(half3(luma), col, half(1.18));

            // Anti-washout adaptive darkening veil (jernih di gelap/OLED, tidak silau di sampul terang)
            float lumFactor = clamp((uLuminance - 0.15) / 0.65, 0.0, 1.0);
            float minVeil = mix(0.14, 0.15, uIsOled);
            float maxVeil = 0.42;
            float veilAlpha = mix(minVeil, maxVeil, lumFactor);
            half3 obsidianTint = half3(0.035, 0.045, 0.070);
            col = mix(col, obsidianTint, half(veilAlpha));

            // Schlick Fresnel Rim + Velocity-Reactive Specular Caustic (v8.1.1: safe pow > 0 & ascending smoothstep)
            float fresnel = pow(max(clamp(1.0 - nz, 0.0, 1.0), 0.0001), 2.10);
            float bias = clamp(uSpecularBias, -1.0, 1.0);
            float2 keyDir = normalize(float2(-0.68 + bias * 0.42, -0.73));
            float2 bounceDir = normalize(float2(0.68 - bias * 0.42, 0.73));
            float keyLight = pow(max(clamp(abs(dot(dir, keyDir)), 0.0, 1.0), 0.0001), 1.6);
            float bounceLight = pow(max(clamp(abs(dot(dir, bounceDir)), 0.0, 1.0), 0.0001), 1.8);
            float rimLine = 1.0 - smoothstep(0.0, 1.5, distFromEdge);

            half3 specular = half3(1.0) * half(fresnel * (0.22 + 0.28 * keyLight) + rimLine * (0.14 + 0.24 * keyLight));
            half3 causticAccent = half3(uAccentRgb) * half(fresnel * 0.26 * bounceLight + rimLine * 0.16 * bounceLight);
            half3 touchGlow = (half3(0.85, 0.93, 1.0) * half(0.65) + half3(uAccentRgb) * half(0.35)) * half(touchFalloff * uPress * 0.24);

            // Kedalaman ketebalan optik halus tepat di dalam bibir atas
            float innerDepth = (1.0 - smoothstep(0.0, max(safeBezel * 0.36, 0.001), distFromEdge)) * smoothstep(0.0, 1.8, distFromEdge);
            col *= half(1.0 - innerDepth * 0.10);

            half3 finalRgb = col + specular + causticAccent + touchGlow;

            // Blue-noise-like IGN dither 1.5/255 bebas pola FP16 & anti-banding OLED
            finalRgb += half3((ign(fragCoord) - 0.5) * (1.5 / 255.0));

            return half4(clamp(finalRgb, half3(0.0), half3(1.0)), 1.0);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShaderHolder(): Any = RuntimeShader(OPTICAL_LIQUID_GLASS_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildChainedEffect(
        shaderHolder: Any,
        widthPx: Float,
        heightPx: Float,
        bleedPx: Float = 0f,
        cornerRadiusPx: Float,
        blurRadiusPx: Float,
        bezelWidthPx: Float,
        refractStrengthPx: Float,
        dispersionPx: Float,
        depthEffect: Float = 0.0f,
        luminance: Float,
        accentColor: Color,
        touchPos: Offset,
        pressProgress: Float,
        isOled: Boolean,
        specularBias: Float = 0f,
    ): RenderEffect? {
        val shader = shaderHolder as? RuntimeShader ?: return null
        if (widthPx < 2f || heightPx < 2f) return null

        shader.setFloatUniform("uSize", widthPx, heightPx)
        shader.setFloatUniform("uBleed", bleedPx.coerceAtLeast(0f), bleedPx.coerceAtLeast(0f))
        shader.setFloatUniform("uCornerRadius", cornerRadiusPx.coerceAtLeast(0f))
        shader.setFloatUniform("uBezelWidth", bezelWidthPx.coerceAtLeast(4f))
        shader.setFloatUniform("uRefractStrength", refractStrengthPx.coerceAtLeast(0f))
        shader.setFloatUniform("uDispersion", dispersionPx.coerceAtLeast(0f))
        shader.setFloatUniform("uDepthEffect", depthEffect.coerceIn(0f, 1f))
        shader.setFloatUniform("uLuminance", luminance.coerceIn(0f, 1f))
        shader.setFloatUniform("uAccentRgb", accentColor.red, accentColor.green, accentColor.blue)
        if (touchPos == Offset.Unspecified) {
            shader.setFloatUniform("uTouchPos", -1f, -1f)
        } else {
            shader.setFloatUniform("uTouchPos", touchPos.x, touchPos.y)
        }
        shader.setFloatUniform("uPress", pressProgress.coerceIn(0f, 1f))
        shader.setFloatUniform("uIsOled", if (isOled) 1f else 0f)
        shader.setFloatUniform("uSpecularBias", specularBias.coerceIn(-1f, 1f))

        val lensEffect = RenderEffect.createRuntimeShaderEffect(shader, "uBackdrop")
        val blurEffect = MupaBlurEffectCache.getBlurEffect(blurRadiusPx)
        return if (blurEffect != null) {
            RenderEffect.createChainEffect(lensEffect, blurEffect)
        } else {
            lensEffect
        }
    }
}

/**
 * Modifier draw-phase untuk Mupa Optical Liquid Glass (API 33+):
 * - Menyalin irisan sibling [MupaBackdropState.layer] seukuran permukaan ini saja (sangat hemat GPU!).
 * - Menerapkan rantai Blur (terkuantisasi via [MupaBlurEffectCache]) -> AGSL Optical Lens Shader.
 * - Menggerakkan skala tekan super halus (critically-damped) tanpa mengonsumsi klik anak.
 */
fun Modifier.mupaOpticalLiquidGlass(
    backdropState: MupaBackdropState,
    cornerRadiusPxProvider: () -> Float,
    blurRadiusPx: Float,
    bezelWidthPx: Float,
    refractStrengthPx: Float,
    dispersionPx: Float,
    luminanceProvider: () -> Float,
    accentColorProvider: () -> Color,
    isOled: Boolean,
    interaction: MupaGlassInteraction?,
    pressedScale: Float = 1.0f,
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !LocalView.current.isHardwareAccelerated) {
        return@composed this
    }

    val surfaceLayer = rememberGraphicsLayer()
    DisposableEffect(surfaceLayer) {
        MupaGlassLayerRegistry.register(surfaceLayer)
        onDispose { MupaGlassLayerRegistry.unregister(surfaceLayer) }
    }
    val shaderHolder = remember { MupaOpticalGlassShaderApi33.createShaderHolder() }
    var surfaceOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    this
        .onGloballyPositioned { coords ->
            surfaceOffsetInRoot = coords.positionInRoot()
        }
        .then(
            if (interaction != null) {
                Modifier
                    .pointerInput(interaction) { interaction.observeTouch(this) }
                    .graphicsLayer {
                        val p = interaction.pressProgress
                        if (p > 0.001f && pressedScale != 1f) {
                            val s = 1f + (pressedScale - 1f) * p
                            scaleX = s
                            scaleY = s
                        }
                    }
            } else {
                Modifier
            },
        )
        .drawBehind {
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@drawBehind
            if (!backdropState.isCaptureActive) return@drawBehind
            val frameVersion = backdropState.captureVersion
            if (frameVersion < 0) return@drawBehind
            if (!backdropState.hasCapturedFrame || backdropState.isRecording) {
                drawRect(Color(0xFF0C1018).copy(alpha = if (isOled) 0.72f else 0.64f))
                return@drawBehind
            }
            val w = size.width
            val h = size.height
            if (w < 2f || h < 2f) return@drawBehind

            val dx = backdropState.sourceOffsetInRoot.x - surfaceOffsetInRoot.x
            val dy = backdropState.sourceOffsetInRoot.y - surfaceOffsetInRoot.y

            // v7.1.0 Creamy Glass: downsample 0.5x + bleed margin 16px penuh (8px half-res)
            // menghilangkan edge-bleed streak TileMode.CLAMP & memangkas fill-rate blur ~75%.
            val ds = 0.5f
            val bleedFullPx = 16f
            val bleedScaledPx = bleedFullPx * ds
            val scaledW = (w * ds).coerceAtLeast(2f)
            val scaledH = (h * ds).coerceAtLeast(2f)
            val recW = ((w + bleedFullPx * 2f) * ds).roundToInt().coerceAtLeast(2)
            val recH = ((h + bleedFullPx * 2f) * ds).roundToInt().coerceAtLeast(2)

            surfaceLayer.record(size = IntSize(recW, recH)) {
                scale(scaleX = ds, scaleY = ds, pivot = Offset.Zero) {
                    translate(left = dx + bleedFullPx, top = dy + bleedFullPx) {
                        drawLayer(backdropState.layer)
                    }
                }
            }

            val rawTouch = interaction?.touchPosition ?: Offset.Unspecified
            val scaledTouch = if (rawTouch == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                Offset(rawTouch.x * ds, rawTouch.y * ds)
            }
            val compBlurPx = MupaBlurEffectCache.compensatedDownsampledRadiusPx(blurRadiusPx, downscale = ds)

            val effect = MupaOpticalGlassShaderApi33.buildChainedEffect(
                shaderHolder = shaderHolder,
                widthPx = scaledW,
                heightPx = scaledH,
                bleedPx = bleedScaledPx,
                cornerRadiusPx = (cornerRadiusPxProvider() * ds).coerceAtMost(min(scaledW, scaledH) * 0.5f),
                blurRadiusPx = compBlurPx,
                bezelWidthPx = (bezelWidthPx * ds).coerceAtLeast(4f),
                refractStrengthPx = refractStrengthPx * ds,
                dispersionPx = dispersionPx * ds,
                luminance = luminanceProvider(),
                accentColor = accentColorProvider(),
                touchPos = scaledTouch,
                pressProgress = interaction?.pressProgress ?: 0f,
                isOled = isOled,
                specularBias = interaction?.specularBias ?: 0f,
            )
            surfaceLayer.renderEffect = effect?.asComposeRenderEffect()
            clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                translate(left = -bleedFullPx, top = -bleedFullPx) {
                    scale(scaleX = 1f / ds, scaleY = 1f / ds, pivot = Offset.Zero) {
                        drawLayer(surfaceLayer)
                    }
                }
            }
        }
}

/**
 * Parameter optik terukur untuk Crystal Glass Fine-Tuner (`frost`, `tint`, `glareProtection` dalam `0f..1f`).
 * Nilai default `0.50f` cocok 1:1 dengan kalibrasi standar Crystal Glass v2.1 (0 regresi visual).
 */
object MupaCrystalGlassTuningMath {
    const val DEFAULT_FROST: Float = 0.50f
    const val DEFAULT_TINT: Float = 0.50f
    const val DEFAULT_GLARE_PROTECTION: Float = 0.50f

    fun sanitize(value: Float, defaultValue: Float = 0.50f): Float =
        if (value.isFinite()) value.coerceIn(0f, 1f) else defaultValue

    /** Radius blur frost dalam dp: 0% -> 8 dp, 50% (default v2.1) -> 18 dp, 100% -> 28 dp. */
    fun blurRadiusDp(frostIntensity: Float): Float {
        val f = sanitize(frostIntensity, DEFAULT_FROST)
        return 8f + f * 20f
    }

    /** Opasitas veil dasar sebelum kompresi silau per-piksel (50% = identik v2.1: 0.34 + 0.22 * lumFactor). */
    fun baseVeilAlpha(
        tintIntensity: Float,
        adaptiveLuminance: Float,
    ): Float {
        val t = sanitize(tintIntensity, DEFAULT_TINT)
        val lumFactor = ((sanitize(adaptiveLuminance, 0.25f) - 0.15f) / 0.65f).coerceIn(0f, 1f)
        return (0.14f + t * 0.40f + lumFactor * (0.16f + t * 0.12f)).coerceIn(0.14f, 0.78f)
    }

    /** Opasitas efektif untuk fallback API < 33 & pratinjau Pengaturan (menggabungkan tint + glare protection). */
    fun fallbackVeilAlpha(
        tintIntensity: Float,
        glareProtection: Float,
        adaptiveLuminance: Float,
    ): Float {
        val base = baseVeilAlpha(tintIntensity, adaptiveLuminance)
        val g = sanitize(glareProtection, DEFAULT_GLARE_PROTECTION)
        val lum = sanitize(adaptiveLuminance, 0.25f)
        val glareBoost = ((lum - 0.30f) / 0.55f).coerceIn(0f, 1f) * (0.28f * g)
        return (base + glareBoost).coerceIn(0.16f, 0.86f)
    }

    /** Pengali satin sheen & tepian frost: 0% -> 0.65x, 50% -> 1.0x, 100% -> 1.35x. */
    fun sheenMultiplier(frostIntensity: Float): Float {
        val f = sanitize(frostIntensity, DEFAULT_FROST)
        return 0.65f + f * 0.70f
    }

    /**
     * Cermin deterministik Pure Kotlin dari transfer luminansi AGSL `CRYSTAL_FROSTED_AGSL`
     * untuk pengujian unit WCAG & batas ekstrem tanpa membutuhkan GPU.
     */
    fun simulateGlareProtectedLuma(
        backdropLuma: Float,
        tintLuma: Float,
        baseVeil: Float,
        glareProtection: Float,
        isOled: Boolean = false,
    ): Float {
        val luma = sanitize(backdropLuma, 0f)
        val tint = sanitize(tintLuma, 0.02f)
        val bv = baseVeil.coerceIn(0.14f, 0.78f)
        val g = sanitize(glareProtection, DEFAULT_GLARE_PROTECTION)

        val glareStart = 0.50f + (0.14f - 0.50f) * g
        val tGlare = ((luma - glareStart) / (0.88f - glareStart)).coerceIn(0f, 1f)
        val glare = tGlare * tGlare * (3f - 2f * tGlare)

        val glareStrength = g * 1.84f
        val compressedLuma = luma / (1f + glare * glareStrength)

        val tGate = (g / 0.35f).coerceIn(0f, 1f)
        val gate = tGate * tGate * (3f - 2f * tGate)
        val targetWhenProtected = maxOf(bv + 0.68f * g, 0.66f + (g - 0.5f) * 0.32f)
        val glareVeilTarget = bv + (targetWhenProtected - bv) * gate
        val veil = (bv + (glareVeilTarget - bv) * glare).coerceIn(0.14f, 0.86f)

        val frostedLuma = compressedLuma * (1f - veil) + tint * veil
        val darkLift = (if (isOled) 0.015f else 0.035f) * (1f - glare)
        return (frostedLuma + darkLift).coerceIn(0f, 1f)
    }
}

/**
 * v8.1.0 Crystal Glass v2.1 — AGSL Creamy Frosted Glare-Protection Shader (API 33+):
 * - Kompresi silau putih real-time per-piksel (`smoothstep` knee) -> 0 delay saat area putih terang lewat di belakang kaca!
 * - Mendukung Crystal Glass Fine-Tuner (`uBaseVeil`, `uGlareProtection`, dan radius blur frost dinamis).
 * - Vibrancy optik halus (+14% saturasi) menjaga warna cover tetap hidup di area gelap/OLED.
 * - Interleaved Gradient Noise (IGN) 1.8/255 anti-banding OLED.
 */
internal object MupaCrystalGlassShaderApi33 {

    private const val CRYSTAL_FROSTED_AGSL = """
        uniform shader uBackdrop;
        uniform float3 uTintRgb;
        uniform float uBaseVeil;
        uniform float uGlareProtection;
        uniform float uIsOled;

        float ign(float2 p) {
            float3 magic = float3(0.06711056, 0.00583715, 52.9829189);
            return fract(magic.z * fract(dot(p, magic.xy)));
        }

        half4 main(float2 fragCoord) {
            half3 col = uBackdrop.eval(fragCoord).rgb;

            // Vibrancy halus agar kaca buram di atas cover gelap tidak tampak kusam/abu
            float luma = dot(float3(col), float3(0.2126, 0.7152, 0.0722));
            col = half3(mix(float3(luma), float3(col), 1.14));

            // Instant per-pixel highlight knee (anti-silau putih langsung di frame GPU yang sama, 0 delay!)
            float g = clamp(uGlareProtection, 0.0, 1.0);
            float glareStart = mix(0.50, 0.14, g);
            float glare = smoothstep(glareStart, 0.88, luma);
            float glareStrength = g * 1.84;
            float compressedLuma = luma / (1.0 + glare * glareStrength);
            float3 glareSafe = float3(col) * (compressedLuma / max(luma, 0.001));

            // Veil satin adaptif: bening di area gelap/OLED, lebih creamy-matte tepat di piksel putih terang
            float glareGate = smoothstep(0.0, 0.35, g);
            float targetWhenProtected = max(uBaseVeil + 0.68 * g, 0.66 + (g - 0.5) * 0.32);
            float glareVeilTarget = mix(uBaseVeil, targetWhenProtected, glareGate);
            float veil = clamp(mix(uBaseVeil, glareVeilTarget, glare), 0.14, 0.86);
            float3 frosted = mix(glareSafe, uTintRgb, veil);

            // Sedikit angkat micro-sheen gelap supaya kontras teks tetap tajam >= 4.5:1
            float darkLift = mix(0.035, 0.015, uIsOled) * (1.0 - glare);
            frosted += float3(darkLift);

            // IGN dither 1.8/255 bebas color banding 10-bit OLED
            frosted += float3((ign(fragCoord) - 0.5) * (1.8 / 255.0));
            return half4(half3(clamp(frosted, 0.0, 1.0)), 1.0);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShaderHolder(): Any = RuntimeShader(CRYSTAL_FROSTED_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildChainedEffect(
        shaderHolder: Any,
        blurRadiusPx: Float,
        tintColor: Color,
        baseVeilAlpha: Float,
        glareProtection: Float = MupaCrystalGlassTuningMath.DEFAULT_GLARE_PROTECTION,
        isOled: Boolean,
    ): RenderEffect? {
        val shader = shaderHolder as? RuntimeShader ?: return null
        shader.setFloatUniform("uTintRgb", tintColor.red, tintColor.green, tintColor.blue)
        shader.setFloatUniform("uBaseVeil", baseVeilAlpha.coerceIn(0.14f, 0.78f))
        shader.setFloatUniform("uGlareProtection", MupaCrystalGlassTuningMath.sanitize(glareProtection))
        shader.setFloatUniform("uIsOled", if (isOled) 1f else 0f)

        val frostEffect = RenderEffect.createRuntimeShaderEffect(shader, "uBackdrop")
        val blurEffect = MupaBlurEffectCache.getBlurEffect(blurRadiusPx)
        return if (blurEffect != null) {
            RenderEffect.createChainEffect(frostEffect, blurEffect)
        } else {
            frostEffect
        }
    }
}

/**
 * v8.1.0 Crystal Glass v2.1 — zero-dependency frosted glass berbasis single [MupaBackdropState]:
 * - Menggantikan `dev.chrisbanes.haze` di Android sehingga `:core:designsystem` 100% tanpa dependensi UI pihak ketiga.
 * - Downsample 0.5x + bleed margin adaptif (`>= 24px`) -> bebas tarikan tepi CLAMP & ~75% lebih hemat fill-rate GPU.
 * - API 33+: chaining blur -> [MupaCrystalGlassShaderApi33] (kompresi silau putih instan 0-delay + IGN dither).
 * - API 31–32: blur terkuantisasi murni via [MupaBlurEffectCache].
 */
fun Modifier.mupaCrystalFrostedGlass(
    backdropState: MupaBackdropState,
    blurRadiusPx: Float,
    tintColor: Color = Color(0xFF0A0C12),
    baseVeilAlpha: Float = 0.34f,
    glareProtection: Float = MupaCrystalGlassTuningMath.DEFAULT_GLARE_PROTECTION,
    isOled: Boolean = false,
    interaction: MupaGlassInteraction? = null,
    pressedScale: Float = 1.0f,
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !LocalView.current.isHardwareAccelerated) {
        return@composed this
    }

    val surfaceLayer = rememberGraphicsLayer()
    DisposableEffect(surfaceLayer) {
        MupaGlassLayerRegistry.register(surfaceLayer)
        onDispose { MupaGlassLayerRegistry.unregister(surfaceLayer) }
    }
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val shaderHolder = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MupaCrystalGlassShaderApi33.createShaderHolder()
        } else {
            null
        }
    }
    var surfaceOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    val effectCache = remember {
        object {
            var lastCacheGen: Int = Int.MIN_VALUE
            var lastBlurDeciPx: Int = Int.MIN_VALUE
            var lastTintArgb: Long = Long.MIN_VALUE
            var lastVeilCent: Int = Int.MIN_VALUE
            var lastGlareCent: Int = Int.MIN_VALUE
            var lastIsOled: Boolean = false
            var cached: androidx.compose.ui.graphics.RenderEffect? = null
        }
    }

    this
        .onGloballyPositioned { coords ->
            surfaceOffsetInRoot = coords.positionInRoot()
        }
        .then(
            if (interaction != null) {
                Modifier
                    .pointerInput(interaction) { interaction.observeTouch(this) }
                    .graphicsLayer {
                        val p = interaction.pressProgress
                        if (p > 0.001f && pressedScale != 1f) {
                            val s = 1f + (pressedScale - 1f) * p
                            scaleX = s
                            scaleY = s
                        }
                    }
            } else {
                Modifier
            },
        )
        .drawBehind {
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@drawBehind
            if (!backdropState.isCaptureActive) return@drawBehind
            val frameVersion = backdropState.captureVersion
            if (frameVersion < 0) return@drawBehind
            if (!backdropState.hasCapturedFrame || backdropState.isRecording) {
                drawRect(Color(0xFF0C1018).copy(alpha = if (isOled) 0.72f else 0.64f))
                return@drawBehind
            }
            val w = size.width
            val h = size.height
            if (w < 2f || h < 2f) return@drawBehind

            val dx = backdropState.sourceOffsetInRoot.x - surfaceOffsetInRoot.x
            val dy = backdropState.sourceOffsetInRoot.y - surfaceOffsetInRoot.y

            val ds = 0.5f
            val bleedFullPx = (blurRadiusPx * 0.45f).coerceIn(24f, 44f)
            val recW = ((w + bleedFullPx * 2f) * ds).roundToInt().coerceAtLeast(2)
            val recH = ((h + bleedFullPx * 2f) * ds).roundToInt().coerceAtLeast(2)

            surfaceLayer.record(size = IntSize(recW, recH)) {
                scale(scaleX = ds, scaleY = ds, pivot = Offset.Zero) {
                    translate(left = dx + bleedFullPx, top = dy + bleedFullPx) {
                        drawLayer(backdropState.layer)
                    }
                }
            }

            val compBlurPx = MupaBlurEffectCache.compensatedDownsampledRadiusPx(blurRadiusPx, downscale = ds)
            val sanitizedGlare = MupaCrystalGlassTuningMath.sanitize(glareProtection)
            val cacheGen = MupaBlurEffectCache.clearGeneration
            val blurDeciPx = (compBlurPx * 10f).roundToInt()
            val tintArgb = tintColor.value.toLong()
            val veilCent = (baseVeilAlpha * 100f).roundToInt()
            val glareCent = (sanitizedGlare * 100f).roundToInt()
            val cacheHit = effectCache.cached != null &&
                effectCache.lastCacheGen == cacheGen &&
                effectCache.lastBlurDeciPx == blurDeciPx &&
                effectCache.lastTintArgb == tintArgb &&
                effectCache.lastVeilCent == veilCent &&
                effectCache.lastGlareCent == glareCent &&
                effectCache.lastIsOled == isOled
            if (!cacheHit) {
                effectCache.lastCacheGen = cacheGen
                effectCache.lastBlurDeciPx = blurDeciPx
                effectCache.lastTintArgb = tintArgb
                effectCache.lastVeilCent = veilCent
                effectCache.lastGlareCent = glareCent
                effectCache.lastIsOled = isOled
                effectCache.cached = if (useAgsl &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    shaderHolder != null
                ) {
                    MupaCrystalGlassShaderApi33.buildChainedEffect(
                        shaderHolder = shaderHolder,
                        blurRadiusPx = compBlurPx,
                        tintColor = tintColor,
                        baseVeilAlpha = baseVeilAlpha,
                        glareProtection = sanitizedGlare,
                        isOled = isOled,
                    )?.asComposeRenderEffect()
                } else {
                    MupaBlurEffectCache.getBlurEffect(compBlurPx)?.asComposeRenderEffect()
                }
            }
            surfaceLayer.renderEffect = effectCache.cached

            clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                translate(left = -bleedFullPx, top = -bleedFullPx) {
                    scale(scaleX = 1f / ds, scaleY = 1f / ds, pivot = Offset.Zero) {
                        drawLayer(surfaceLayer)
                    }
                }
            }
        }
}

/**
 * Port 1:1 Mochy Separable 25-Tap Variable-Radius Gaussian Progressive Blur (API 33+):
 * - 2 pass separable Gaussian (Horizontal -12..+12 -> Vertical -12..+12 = setara 625-tap Gaussian murni!)
 *   dengan radius menyusut kontinu `r = maxRadius * (1 - y/h)^2` hingga `0px` di tepi bawah.
 * - Pre-blur ringan (`preSigma = 0.15 * sigma`) mencegah aliasing tap, lalu `BlendMode.DST_IN` fade mask
 *   di 33% paling bawah agar menyatu 100% mulus tanpa garis potong, tanpa bintik, dan tanpa geser posisi.
 * - Dirender pada 1 `GraphicsLayer` resolusi 1/2 (`layer.pivotOffset = Offset.Zero`, `scaleX/Y = k`)
 *   dengan cache `RenderEffect` (0 alokasi saat scroll, < 0.25 ms/frame).
 *
 * Diadaptasi dari Mochy Music (GPL-3.0), (C) realidkroo dan kontributor Mochy Music:
 * https://github.com/realidkroo/mochy-music (lihat NOTICE).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object MupaMochyProgressiveBlurApi33 {

    private const val VARIABLE_BLUR_AGSL = """
        uniform shader content;
        uniform float2 dir;
        uniform float2 size;
        uniform float2 full;
        uniform float maxRadius;
        uniform float preSigma;

        half4 main(float2 p) {
            float along = 1.0 - clamp(p.y / max(full.y, 1.0), 0.0, 1.0);
            float r = maxRadius * along * along;
            float sigma = 0.57735 * r + 0.5;
            float rest = sigma * sigma - preSigma * preSigma;
            if (r < 0.5 || rest < 0.25) { return content.eval(p); }
            float stepPx = sqrt(rest) * 0.25;
            float4 sum = float4(0.0);
            float total = 0.0;
            for (int i = -12; i <= 12; i++) {
                float2 q = p + dir * (float(i) * stepPx);
                float inside = step(0.0, q.x) * step(q.x, size.x) * step(0.0, q.y) * step(q.y, size.y);
                float w = exp(-0.03125 * float(i * i)) * inside;
                sum += float4(content.eval(q)) * w;
                total += w;
            }
            return half4(sum / max(total, 0.0001));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShaderHolder(): Any = RuntimeShader(VARIABLE_BLUR_AGSL)

    fun buildEffect(
        shaderHolder: Any,
        layerW: Int,
        layerH: Int,
        fullW: Float,
        fullH: Float,
        maxRadiusPx: Float,
        downscale: Float,
    ): RenderEffect {
        val scaledMaxR = (maxRadiusPx / downscale).coerceAtLeast(1f)
        val strongestSigma = 0.57735f * scaledMaxR + 0.5f
        val preSigma = (strongestSigma * 0.15f).takeIf { it >= 0.6f } ?: 0f

        val shader = shaderHolder as RuntimeShader
        shader.setFloatUniform("size", layerW.toFloat(), layerH.toFloat())
        shader.setFloatUniform("full", fullW / downscale, fullH / downscale)
        shader.setFloatUniform("maxRadius", scaledMaxR)
        shader.setFloatUniform("preSigma", preSigma)

        shader.setFloatUniform("dir", 1f, 0f)
        val acrossPass = RenderEffect.createRuntimeShaderEffect(shader, "content")

        shader.setFloatUniform("dir", 0f, 1f)
        val downPass = RenderEffect.createRuntimeShaderEffect(shader, "content")

        val firstPass = if (preSigma > 0f) {
            val preRadius = ((preSigma - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
            val pre = RenderEffect.createBlurEffect(preRadius, preRadius, Shader.TileMode.CLAMP)
            RenderEffect.createChainEffect(acrossPass, pre)
        } else {
            acrossPass
        }

        val blurred = RenderEffect.createChainEffect(downPass, firstPass)
        val maskGradient = LinearGradient(
            0f,
            0f,
            0f,
            (fullH / downscale).coerceAtLeast(2f),
            intArrayOf(
                android.graphics.Color.BLACK,
                android.graphics.Color.BLACK,
                android.graphics.Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP,
        )
        return RenderEffect.createBlendModeEffect(
            blurred,
            RenderEffect.createShaderEffect(maskGradient),
            BlendMode.DST_IN,
        )
    }
}

/**
 * Modifier draw-phase untuk Mochy-Grade Separable Variable-Radius Progressive Top Blur (API 33+):
 * - Memakai 1 `GraphicsLayer` pada resolusi 1/2 dengan `pivotOffset = Offset.Zero` & `scaleX/Y = 2f`
 *   persis seperti `ProgressiveBlurBands` Mochy -> posisi piksel 1:1 terkunci, 0 pergeseran, 0 ghosting.
 */
fun Modifier.mupaProgressiveTopBlur(
    backdropState: MupaBackdropState,
    blurRadiusPx: Float,
    tintColor: Color,
    tintAlpha: Float = 0.45f,
): Modifier = composed {
    @Suppress("UNUSED_EXPRESSION")
    listOf(tintColor, tintAlpha)

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !LocalView.current.isHardwareAccelerated) {
        return@composed this
    }

    val layer = rememberGraphicsLayer()
    DisposableEffect(layer) {
        MupaGlassLayerRegistry.register(layer)
        onDispose { MupaGlassLayerRegistry.unregister(layer) }
    }
    val shaderHolder = remember { MupaMochyProgressiveBlurApi33.createShaderHolder() }
    var surfaceOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    val effectCache = remember {
        object {
            var effect: RenderEffect? = null
            var lastLayerW: Int = -1
            var lastLayerH: Int = -1
            var lastRadiusBucket: Int = -1
        }
    }

    this
        .onGloballyPositioned { coords ->
            surfaceOffsetInRoot = coords.positionInRoot()
        }
        .drawBehind {
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@drawBehind
            if (!backdropState.isCaptureActive || !backdropState.hasCapturedFrame || backdropState.isRecording) return@drawBehind
            val frameVersion = backdropState.captureVersion
            if (frameVersion < 0) return@drawBehind
            val w = size.width
            val h = size.height
            if (w < 4f || h < 4f) return@drawBehind

            val k = 2f
            val layerW = ceil(w / k).toInt().coerceAtLeast(2)
            val layerH = ceil(h / k).toInt().coerceAtLeast(2)
            val dx = backdropState.sourceOffsetInRoot.x - surfaceOffsetInRoot.x
            val dy = backdropState.sourceOffsetInRoot.y - surfaceOffsetInRoot.y

            val rBucket = (blurRadiusPx / 4f).roundToInt().coerceAtLeast(2) * 4
            if (effectCache.lastLayerW != layerW || effectCache.lastLayerH != layerH || effectCache.lastRadiusBucket != rBucket) {
                effectCache.lastLayerW = layerW
                effectCache.lastLayerH = layerH
                effectCache.lastRadiusBucket = rBucket
                effectCache.effect = MupaMochyProgressiveBlurApi33.buildEffect(
                    shaderHolder = shaderHolder,
                    layerW = layerW,
                    layerH = layerH,
                    fullW = w,
                    fullH = h,
                    maxRadiusPx = rBucket.toFloat(),
                    downscale = k,
                )
            }

            layer.record(size = IntSize(layerW, layerH)) {
                scale(scaleX = 1f / k, scaleY = 1f / k, pivot = Offset.Zero) {
                    translate(left = dx, top = dy) {
                        drawLayer(backdropState.layer)
                    }
                }
            }
            layer.renderEffect = effectCache.effect?.asComposeRenderEffect()
            layer.clip = true
            layer.pivotOffset = Offset.Zero
            layer.scaleX = k
            layer.scaleY = k
            layer.topLeft = IntOffset.Zero
            drawLayer(layer)
        }
}
