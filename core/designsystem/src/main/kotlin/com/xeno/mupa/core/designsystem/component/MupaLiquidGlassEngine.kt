package com.xeno.mupa.core.designsystem.component

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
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
import androidx.compose.ui.unit.IntSize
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
}

@Composable
fun rememberMupaBackdropState(): MupaBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MupaBackdropState(layer) }
}

/**
 * Merekam konten latar ke [MupaBackdropState] hanya saat Liquid Glass aktif (0 overhead saat off / Full Player penuh).
 */
fun Modifier.mupaBackdropSource(
    state: MupaBackdropState,
    active: Boolean,
): Modifier = this
    .onGloballyPositioned { coords ->
        state.sourceOffsetInRoot = coords.positionInRoot()
    }
    .drawWithContent {
        state.isCaptureActive = active
        if (!active || size.width < 2f || size.height < 2f) {
            drawContent()
            return@drawWithContent
        }
        val w = size.width.roundToInt().coerceAtLeast(1)
        val h = size.height.roundToInt().coerceAtLeast(1)
        state.layer.record(size = IntSize(w, h)) {
            this@drawWithContent.drawContent()
        }
        state.hasCapturedFrame = true
        drawLayer(state.layer)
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

    val pressProgress: Float get() = pressAnim.value
    var touchPosition by mutableStateOf(Offset.Unspecified)
        private set

    suspend fun observeTouch(pointerScope: PointerInputScope) {
        pointerScope.awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touchPosition = down.position
            scope.launch {
                pressAnim.animateTo(1f, MupaMotion.emphasizedTween(150))
            }
            val pointerId = down.id
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.fastFirstOrNull { it.id == pointerId } ?: break
                touchPosition = change.position
                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                    break
                }
            }
            scope.launch {
                pressAnim.animateTo(0f, MupaMotion.standardTween(220))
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
        uniform float uCornerRadius;
        uniform float uBezelWidth;
        uniform float uRefractStrength;
        uniform float uDispersion;
        uniform float uLuminance;
        uniform float3 uAccentRgb;
        uniform float2 uTouchPos;
        uniform float uPress;
        uniform float uIsOled;

        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        float2 clampUv(float2 p, float2 sz) {
            return clamp(p, float2(1.0), max(sz - float2(1.0), float2(1.0)));
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uSize * 0.5;
            float r = min(uCornerRadius, min(halfSize.x, halfSize.y));
            float2 p = fragCoord - halfSize;

            float d = sdRoundRect(p, halfSize, r);
            float distFromEdge = max(-d, 0.0);

            // Gradien SDF halus menunjuk ke tepi luar
            float2 grad = float2(
                sdRoundRect(p + float2(1.0, 0.0), halfSize, r) - sdRoundRect(p - float2(1.0, 0.0), halfSize, r),
                sdRoundRect(p + float2(0.0, 1.0), halfSize, r) - sdRoundRect(p - float2(0.0, 1.0), halfSize, r)
            );
            float2 dir = grad / max(length(grad), 0.0001);

            // Profil kelengkungan lensa C1: 0 di tengah, melengkung halus di bibir (0 garis medial!)
            float safeBezel = clamp(uBezelWidth, 4.0, min(uSize.x, uSize.y) * 0.42);
            float t = clamp(distFromEdge / safeBezel, 0.0, 1.0);
            float rimCurve = (1.0 - t) * (1.0 - t);
            float nz = sqrt(clamp(1.0 - rimCurve * 0.74, 0.10, 1.0));

            // Pembiasan Snell di bibir kaca
            float refractPx = uRefractStrength * (1.0 + uPress * 0.35);
            float2 refractOffset = -dir * rimCurve * refractPx;

            // Lensa sentuh interaktif mengikuti jari langsung di GPU
            float touchFalloff = 0.0;
            if (uPress > 0.001 && uTouchPos.x >= 0.0) {
                float2 toTouch = fragCoord - uTouchPos;
                float touchRad = max(min(uSize.x, uSize.y) * 0.95, 42.0);
                touchFalloff = exp(-dot(toTouch, toTouch) / (touchRad * touchRad));
                float2 touchDir = toTouch / max(length(toTouch), 1.0);
                refractOffset -= touchDir * (touchFalloff * uPress * 4.5);
            }

            // Dispersi kromatik prismatik RGB pada tepi lengkung
            float disp = uDispersion * rimCurve * (1.0 + uPress * 0.85);
            float2 sampleBase = fragCoord + refractOffset;
            half4 sampleR = uBackdrop.eval(clampUv(sampleBase - dir * disp, uSize));
            half4 sampleG = uBackdrop.eval(clampUv(sampleBase, uSize));
            half4 sampleB = uBackdrop.eval(clampUv(sampleBase + dir * disp, uSize));
            half3 col = half3(sampleR.r, sampleG.g, sampleB.b);

            // Vibrancy optik kaca (+18% saturasi agar warna sampul di balik kaca tetap hidup)
            half luma = dot(col, half3(0.2126, 0.7152, 0.0722));
            col = mix(half3(luma), col, half(1.18));

            // Anti-washout adaptive darkening veil (tetap jernih di gelap, tidak silau di sampul terang)
            float lumFactor = clamp((uLuminance - 0.15) / 0.65, 0.0, 1.0);
            float minVeil = mix(0.14, 0.20, uIsOled);
            float maxVeil = mix(0.42, 0.46, uIsOled);
            float veilAlpha = mix(minVeil, maxVeil, lumFactor);
            half3 obsidianTint = half3(0.035, 0.045, 0.070);
            col = mix(col, obsidianTint, half(veilAlpha));

            // Schlick Fresnel Rim + dual directional specular caustic
            float fresnel = pow(clamp(1.0 - nz, 0.0, 1.0), 2.15);
            float keyLight = clamp(dot(dir, float2(-0.68, -0.73)) * 0.5 + 0.5, 0.0, 1.0);
            float bounceLight = clamp(dot(dir, float2(0.68, 0.73)) * 0.5 + 0.5, 0.0, 1.0);
            float rimLine = smoothstep(2.4, 0.0, distFromEdge);

            half3 specular = half3(1.0) * half(fresnel * (0.20 + 0.26 * keyLight) + rimLine * (0.14 + 0.22 * keyLight));
            half3 causticAccent = half3(uAccentRgb) * half(fresnel * 0.24 * bounceLight + rimLine * 0.16 * bounceLight);
            half3 touchGlow = (half3(0.85, 0.93, 1.0) * half(0.65) + half3(uAccentRgb) * half(0.35)) * half(touchFalloff * uPress * 0.22);

            // Kedalaman ketebalan optik halus tepat di dalam bibir atas
            float innerDepth = smoothstep(safeBezel * 0.36, 0.0, distFromEdge) * smoothstep(0.0, 3.0, distFromEdge);
            col *= half(1.0 - innerDepth * 0.11);

            half3 finalRgb = col + specular + causticAccent + touchGlow;

            // Micro-dither 1/255 anti-banding OLED
            float grain = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453);
            finalRgb += half3((grain - 0.5) / 255.0);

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
        cornerRadiusPx: Float,
        blurRadiusPx: Float,
        bezelWidthPx: Float,
        refractStrengthPx: Float,
        dispersionPx: Float,
        luminance: Float,
        accentColor: Color,
        touchPos: Offset,
        pressProgress: Float,
        isOled: Boolean,
    ): RenderEffect? {
        val shader = shaderHolder as? RuntimeShader ?: return null
        if (widthPx < 2f || heightPx < 2f) return null

        shader.setFloatUniform("uSize", widthPx, heightPx)
        shader.setFloatUniform("uCornerRadius", cornerRadiusPx.coerceAtLeast(0f))
        shader.setFloatUniform("uBezelWidth", bezelWidthPx.coerceAtLeast(4f))
        shader.setFloatUniform("uRefractStrength", refractStrengthPx.coerceAtLeast(0f))
        shader.setFloatUniform("uDispersion", dispersionPx.coerceAtLeast(0f))
        shader.setFloatUniform("uLuminance", luminance.coerceIn(0f, 1f))
        shader.setFloatUniform("uAccentRgb", accentColor.red, accentColor.green, accentColor.blue)
        if (touchPos == Offset.Unspecified) {
            shader.setFloatUniform("uTouchPos", -1f, -1f)
        } else {
            shader.setFloatUniform("uTouchPos", touchPos.x, touchPos.y)
        }
        shader.setFloatUniform("uPress", pressProgress.coerceIn(0f, 1f))
        shader.setFloatUniform("uIsOled", if (isOled) 1f else 0f)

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
            if (!backdropState.isCaptureActive || !backdropState.hasCapturedFrame) return@drawBehind
            val w = size.width
            val h = size.height
            if (w < 2f || h < 2f) return@drawBehind

            val dx = backdropState.sourceOffsetInRoot.x - surfaceOffsetInRoot.x
            val dy = backdropState.sourceOffsetInRoot.y - surfaceOffsetInRoot.y
            val intSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))

            surfaceLayer.record(size = intSize) {
                translate(left = dx, top = dy) {
                    drawLayer(backdropState.layer)
                }
            }

            val effect = MupaOpticalGlassShaderApi33.buildChainedEffect(
                shaderHolder = shaderHolder,
                widthPx = w,
                heightPx = h,
                cornerRadiusPx = cornerRadiusPxProvider().coerceAtMost(min(w, h) * 0.5f),
                blurRadiusPx = blurRadiusPx,
                bezelWidthPx = bezelWidthPx,
                refractStrengthPx = refractStrengthPx,
                dispersionPx = dispersionPx,
                luminance = luminanceProvider(),
                accentColor = accentColorProvider(),
                touchPos = interaction?.touchPosition ?: Offset.Unspecified,
                pressProgress = interaction?.pressProgress ?: 0f,
                isOled = isOled,
            )
            surfaceLayer.renderEffect = effect?.asComposeRenderEffect()
            drawLayer(surfaceLayer)
        }
}

/**
 * AGSL True Variable-Radius Progressive Top Blur (v5.6.2, API 33+):
 * - 1-pass 12-tap Vogel-disk variable-radius blur: radius menyusut halus dari `uMaxRadius` di tepi atas
 *   hingga `0px` di tepi bawah (`pow(1 - t, 1.8)`) -> 0 double-vision ghosting & 0 garis potong keras!
 * - Dipadu dark-glass veil lembut (`pow(1 - t, 1.55)`) + micro-dither OLED (< 0,2 ms/frame).
 */
internal object MupaProgressiveTopBlurShaderApi33 {

    private const val PROGRESSIVE_TOP_BLUR_AGSL = """
        uniform shader uBackdrop;
        uniform float2 uSize;
        uniform float uMaxRadius;
        uniform float3 uTintRgb;
        uniform float uTintAlpha;

        float2 clampUv(float2 p, float2 sz) {
            return clamp(p, float2(0.5), max(sz - float2(0.5), float2(0.5)));
        }

        half4 main(float2 fragCoord) {
            float t = clamp(fragCoord.y / max(uSize.y, 1.0), 0.0, 1.0);
            float inv = 1.0 - t;
            // Radius benar-benar menyusut ke 0px di bawah -> menyatu mulus tanpa efek bayangan ganda!
            float radius = uMaxRadius * pow(inv, 1.85);

            half3 accum = uBackdrop.eval(clampUv(fragCoord, uSize)).rgb;
            if (radius > 0.35) {
                // 12-tap Vogel spiral disk (bebas pola kotak / banding)
                float goldenAngle = 2.39996323;
                float weightSum = 1.0;
                for (int i = 1; i <= 12; i++) {
                    float fi = float(i);
                    float r = sqrt(fi / 12.0) * radius;
                    float theta = fi * goldenAngle;
                    float2 off = float2(cos(theta), sin(theta)) * r;
                    float w = 1.0 - (fi / 16.0);
                    accum += uBackdrop.eval(clampUv(fragCoord + off, uSize)).rgb * half(w);
                    weightSum += w;
                }
                accum /= half(weightSum);
            }

            float veil = uTintAlpha * pow(inv, 1.45);
            half3 col = mix(accum, half3(uTintRgb), half(veil));
            float grain = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453);
            col += half3((grain - 0.5) / 255.0);

            // Alpha 1.0 di atas, meluruh mulus hanya di 15% paling bawah saat radius sudah ~0px
            float edgeAlpha = smoothstep(1.0, 0.85, t);
            half a = half(edgeAlpha);
            return half4(clamp(col, half3(0.0), half3(1.0)) * a, a);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShaderHolder(): Any = RuntimeShader(PROGRESSIVE_TOP_BLUR_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildEffect(
        shaderHolder: Any,
        widthPx: Float,
        heightPx: Float,
        maxRadiusPx: Float,
        tintColor: Color,
        tintAlpha: Float,
    ): RenderEffect? {
        val shader = shaderHolder as? RuntimeShader ?: return null
        if (widthPx < 2f || heightPx < 2f) return null
        shader.setFloatUniform("uSize", widthPx, heightPx)
        shader.setFloatUniform("uMaxRadius", maxRadiusPx.coerceIn(0f, 36f))
        shader.setFloatUniform("uTintRgb", tintColor.red, tintColor.green, tintColor.blue)
        shader.setFloatUniform("uTintAlpha", tintAlpha.coerceIn(0f, 0.88f))
        return RenderEffect.createRuntimeShaderEffect(shader, "uBackdrop")
    }
}

/**
 * Modifier draw-phase untuk True Variable-Radius Progressive Top Blur (API 33+, sibling [MupaBackdropState]):
 * - Radius blur meluruh nyata dari atas ke 0px di bawah -> mulus ala Mochy/iOS tanpa ghosting.
 * - Tidak pernah memanggil capture ulang backdrop (0 extra capture, 0 feedback loop).
 */
fun Modifier.mupaProgressiveTopBlur(
    backdropState: MupaBackdropState,
    blurRadiusPx: Float,
    tintColor: Color,
    tintAlpha: Float = 0.56f,
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !LocalView.current.isHardwareAccelerated) {
        return@composed this
    }

    val surfaceLayer = rememberGraphicsLayer()
    val shaderHolder = remember { MupaProgressiveTopBlurShaderApi33.createShaderHolder() }
    var surfaceOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    this
        .onGloballyPositioned { coords ->
            surfaceOffsetInRoot = coords.positionInRoot()
        }
        .drawBehind {
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@drawBehind
            if (!backdropState.isCaptureActive || !backdropState.hasCapturedFrame) return@drawBehind
            val w = size.width
            val h = size.height
            if (w < 2f || h < 2f) return@drawBehind

            val intW = w.roundToInt().coerceAtLeast(1)
            val intH = h.roundToInt().coerceAtLeast(1)
            val dx = backdropState.sourceOffsetInRoot.x - surfaceOffsetInRoot.x
            val dy = backdropState.sourceOffsetInRoot.y - surfaceOffsetInRoot.y

            surfaceLayer.record(size = IntSize(intW, intH)) {
                translate(left = dx, top = dy) {
                    drawLayer(backdropState.layer)
                }
            }

            val effect = MupaProgressiveTopBlurShaderApi33.buildEffect(
                shaderHolder = shaderHolder,
                widthPx = w,
                heightPx = h,
                maxRadiusPx = blurRadiusPx,
                tintColor = tintColor,
                tintAlpha = tintAlpha,
            )
            surfaceLayer.renderEffect = effect?.asComposeRenderEffect()
            drawLayer(surfaceLayer)
        }
}
