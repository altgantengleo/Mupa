package com.xeno.mupa.ui.screens.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Menggambar seluruh himpunan cangkang gelombang bola suara 3D untuk satu pass kedalaman:
 * - [drawFrontHalf] = false -> hanya segmen belakang (z < 0), melewati DI BELAKANG kepala dummy.
 * - [drawFrontHalf] = true  -> hanya segmen depan (z >= 0), melintas DI DEPAN kepala dummy.
 */
internal fun DrawScope.drawSoundSphereShellLayer(
    scratch: DummyHead3DScratch,
    drawFrontHalf: Boolean,
    cx: Float,
    cy: Float,
    unitScale: Float,
    camTilt: Float,
    timeSec: Float,
    beatPulse: Float,
    rippleAmp: Float,
    animOn: Float,
    activeStereo: Float,
    animHrtf: Float,
    monoAmt: Float,
    elevRad: Float,
    accent: Color,
    elevTint: Color,
    ink: Color,
    sphereIntensity: Float,
) {
    // 1. Cincin ekuator akustik utama (stabil, tempat orbit speaker & batas tengah bola)
    scratch.projectSphereRing(
        radius = 2.04f,
        yOffset = 0f,
        tiltZ = 0f,
        spinY = timeSec * 0.16f * animOn,
        camTilt = camTilt,
        rippleAmp = rippleAmp * 0.45f,
        rippleFreq = 4f,
        ripplePhase = timeSec * 3.0f,
        cx = cx,
        cy = cy,
        scale = unitScale,
    )
    drawDepthFilteredRing(
        scratch = scratch,
        drawFrontHalf = drawFrontHalf,
        radius = 2.04f,
        color = if (activeStereo > 0.05f) elevTint else ink,
        baseAlpha = (0.28f + 0.24f * animOn + 0.10f * beatPulse) * sphereIntensity,
        strokeWidth = if (drawFrontHalf) 1.25.dp.toPx() else 0.85.dp.toPx(),
        glowWidth = if (drawFrontHalf) 3.4.dp.toPx() else 0f,
    )

    // 2. Cincin kubah elevasi 3D (bergeser naik/turun di permukaan bola sesuai hrtfElevationDeg)
    if (animHrtf > 0.05f && animOn > 0.05f) {
        val domeR = (2.02f * cos(elevRad)).coerceAtLeast(0.68f)
        val domeY = -2.02f * sin(elevRad)
        scratch.projectSphereRing(
            radius = domeR,
            yOffset = domeY,
            tiltZ = 0f,
            spinY = -timeSec * 0.22f,
            camTilt = camTilt,
            rippleAmp = rippleAmp * 0.65f,
            rippleFreq = 5f,
            ripplePhase = timeSec * 3.8f,
            cx = cx,
            cy = cy,
            scale = unitScale,
        )
        drawDepthFilteredRing(
            scratch = scratch,
            drawFrontHalf = drawFrontHalf,
            radius = domeR,
            color = elevTint,
            baseAlpha = (0.24f + 0.28f * abs(sin(elevRad)) + 0.12f * beatPulse) * animHrtf * animOn,
            strokeWidth = if (drawFrontHalf) 1.20.dp.toPx() else 0.80.dp.toPx(),
            glowWidth = if (drawFrontHalf) 3.0.dp.toPx() else 0f,
        )
    }

    // 3. Dua cincin meridian miring 3D (Left Cyan +54° & Right Rose -54°) membentuk bola suara penuh
    val meridianAlpha = (0.14f + 0.34f * activeStereo + 0.12f * beatPulse * activeStereo) * sphereIntensity
    val leftTilt = 0.94f + 0.10f * animHrtf
    scratch.projectSphereRing(
        radius = 1.98f,
        yOffset = 0f,
        tiltZ = leftTilt,
        spinY = timeSec * 0.24f * animOn + 0.35f,
        camTilt = camTilt,
        rippleAmp = rippleAmp * 0.72f,
        rippleFreq = 6f,
        ripplePhase = timeSec * 4.4f,
        cx = cx,
        cy = cy,
        scale = unitScale,
    )
    drawDepthFilteredRing(
        scratch = scratch,
        drawFrontHalf = drawFrontHalf,
        radius = 1.98f,
        color = LeftChannelColor,
        baseAlpha = meridianAlpha,
        strokeWidth = if (drawFrontHalf) 1.25.dp.toPx() else 0.80.dp.toPx(),
        glowWidth = if (drawFrontHalf) 3.6.dp.toPx() else 0f,
    )

    scratch.projectSphereRing(
        radius = 1.98f,
        yOffset = 0f,
        tiltZ = -leftTilt,
        spinY = -timeSec * 0.20f * animOn - 0.35f,
        camTilt = camTilt,
        rippleAmp = rippleAmp * 0.72f,
        rippleFreq = 6f,
        ripplePhase = -timeSec * 4.2f + 1.4f,
        cx = cx,
        cy = cy,
        scale = unitScale,
    )
    drawDepthFilteredRing(
        scratch = scratch,
        drawFrontHalf = drawFrontHalf,
        radius = 1.98f,
        color = RightChannelColor,
        baseAlpha = meridianAlpha,
        strokeWidth = if (drawFrontHalf) 1.25.dp.toPx() else 0.80.dp.toPx(),
        glowWidth = if (drawFrontHalf) 3.6.dp.toPx() else 0f,
    )

    // 4. Tiga pulsa cangkang gelombang suara bulat konsentris yang mengalir mengelilingi dummy head
    if (animOn > 0.03f) {
        val waveCount = 3
        for (k in 0 until waveCount) {
            val rawP = (timeSec * 0.42f + k.toFloat() / waveCount) % 1f
            val p = if (rawP < 0f) rawP + 1f else rawP
            // Mengembang halus dari dekat kepala (1.26) menuju kulit luar bola suara (2.16)
            val rWave = 1.26f + p * 0.90f
            val env = sin(p * PI.toFloat()).coerceAtLeast(0f).pow(0.78f) * animOn
            if (env < 0.03f) continue

            val waveColor = when {
                monoAmt > 0.5f -> accent
                k == 0 -> LeftChannelColor
                k == 1 -> RightChannelColor
                else -> accent
            }
            val tiltZ = when {
                monoAmt > 0.5f -> 0f
                k == 0 -> 0.42f * animHrtf
                k == 1 -> -0.42f * animHrtf
                else -> 0.14f * animHrtf
            }
            val spinDir = if (k % 2 == 0) 1f else -1f
            scratch.projectSphereRing(
                radius = rWave,
                yOffset = -0.10f * sin(elevRad) * animHrtf * p,
                tiltZ = tiltZ,
                spinY = timeSec * 0.30f * spinDir + k * 1.1f,
                camTilt = camTilt,
                rippleAmp = (0.018f + 0.050f * beatPulse) * env,
                rippleFreq = 6f,
                ripplePhase = timeSec * 5.2f * spinDir + k * 2.1f,
                cx = cx,
                cy = cy,
                scale = unitScale,
            )
            drawDepthFilteredRing(
                scratch = scratch,
                drawFrontHalf = drawFrontHalf,
                radius = rWave,
                color = waveColor,
                baseAlpha = env * (0.58f + 0.24f * beatPulse),
                strokeWidth = if (drawFrontHalf) (1.35f + 0.45f * beatPulse).dp.toPx() else 0.85.dp.toPx(),
                glowWidth = if (drawFrontHalf) (4.2f + 1.4f * beatPulse).dp.toPx() else 0f,
            )
        }
    }
}

/**
 * Menggambar satu cincin 3D yang sudah diproyeksikan ke [DummyHead3DScratch.ringSx]/[ringSy]/[ringRz],
 * dipisah ketat ke sisi belakang (z < 0) atau depan (z >= 0) tanpa alokasi Path baru.
 */
private fun DrawScope.drawDepthFilteredRing(
    scratch: DummyHead3DScratch,
    drawFrontHalf: Boolean,
    radius: Float,
    color: Color,
    baseAlpha: Float,
    strokeWidth: Float,
    glowWidth: Float,
) {
    val alpha = (if (drawFrontHalf) baseAlpha else baseAlpha * 0.36f).coerceIn(0f, 0.94f)
    if (alpha < 0.015f) return

    val path = scratch.wavePath
    val crestPath = scratch.waveCrestPath
    path.reset()
    crestPath.reset()

    var penDown = false
    var crestDown = false
    var hasMain = false
    var hasCrest = false
    val crestThreshold = radius * 0.48f

    for (i in 0 until DummyHead3DScratch.RING_SEGS) {
        val z0 = scratch.ringRz[i]
        val z1 = scratch.ringRz[i + 1]
        val midZ = (z0 + z1) * 0.5f
        val matchesPass = if (drawFrontHalf) midZ >= 0f else midZ < 0f

        if (matchesPass) {
            val x0 = scratch.ringSx[i]
            val y0 = scratch.ringSy[i]
            val x1 = scratch.ringSx[i + 1]
            val y1 = scratch.ringSy[i + 1]
            if (!penDown) {
                path.moveTo(x0, y0)
                penDown = true
            }
            path.lineTo(x1, y1)
            hasMain = true

            if (drawFrontHalf && midZ >= crestThreshold) {
                if (!crestDown) {
                    crestPath.moveTo(x0, y0)
                    crestDown = true
                }
                crestPath.lineTo(x1, y1)
                hasCrest = true
            } else {
                crestDown = false
            }
        } else {
            penDown = false
            crestDown = false
        }
    }

    if (!hasMain) return

    if (drawFrontHalf && glowWidth > 0f) {
        drawPath(
            path = path,
            color = color.copy(alpha = (alpha * 0.24f).coerceAtMost(0.32f)),
            style = Stroke(width = glowWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawPath(
        path = path,
        color = color.copy(alpha = alpha),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    if (drawFrontHalf && hasCrest) {
        drawPath(
            path = crestPath,
            color = Color.White.copy(alpha = (alpha * 0.42f).coerceAtMost(0.48f)),
            style = Stroke(width = strokeWidth * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

internal fun DrawScope.draw3DDummyNeckAndShoulders(
    scratch: DummyHead3DScratch,
    unitScale: Float,
    ink: Color,
    accent: Color,
    activeStereo: Float,
    pulse: Float,
) {
    val lightX = scratch.headCenterSx - unitScale * 0.42f
    val lightY = scratch.bustTopY + unitScale * 0.14f
    val bustGradR = (unitScale * 1.45f).coerceAtLeast(1f)

    // 1. Volume solid leher & bahu studio (matte anodized graphite)
    drawPath(
        path = scratch.bustSilhouettePath,
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF343D4F),
                0.48f to Color(0xFF1E2431),
                0.85f to Color(0xFF121620),
                1.0f to Color(0xFF0A0D13),
            ),
            center = Offset(lightX, lightY),
            radius = bustGradR,
        ),
    )

    // 2. Kontur lintang 3D tipis pada leher & bahu (back-face culled)
    val latRings = DummyHead3DScratch.BUST_LAT_RINGS
    val meshPath = scratch.meshPath
    val slices = DummyHead3DScratch.BUST_SLICES
    for (ringIdx in latRings.indices) {
        val r = latRings[ringIdx]
        val base = r * slices
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        for (s in 0 until slices) {
            val i0 = base + s
            val i1 = base + ((s + 1) % slices)
            val avgNz = (scratch.bustRnz[i0] + scratch.bustRnz[i1]) * 0.5f
            if (avgNz > 0.04f) {
                if (!penDown) {
                    meshPath.moveTo(scratch.bustSx[i0], scratch.bustSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.bustSx[i1], scratch.bustSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            val isPedestal = r == DummyHead3DScratch.BUST_RINGS - 1
            drawPath(
                path = meshPath,
                color = if (isPedestal) {
                    accent.copy(alpha = 0.24f + 0.12f * activeStereo)
                } else {
                    ink.copy(alpha = 0.14f + 0.05f * pulse * activeStereo)
                },
                style = Stroke(width = if (isPedestal) 1.05.dp.toPx() else 0.72.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }

    // 3. Garis bujur 3D halus di bahu (6 meridian) agar rotasi bahu terbaca jelas
    for (s in 0 until slices step 4) {
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        for (r in 0 until DummyHead3DScratch.BUST_RINGS - 1) {
            val i0 = r * slices + s
            val i1 = (r + 1) * slices + s
            val avgNz = (scratch.bustRnz[i0] + scratch.bustRnz[i1]) * 0.5f
            if (avgNz > 0.10f) {
                if (!penDown) {
                    meshPath.moveTo(scratch.bustSx[i0], scratch.bustSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.bustSx[i1], scratch.bustSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            drawPath(
                path = meshPath,
                color = ink.copy(alpha = 0.10f),
                style = Stroke(width = 0.68.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }

    // 4. Rim highlight halus di tepi bahu
    val y0 = scratch.bustTopY
    val y1 = max(scratch.bustBotY, y0 + 1f)
    drawPath(
        path = scratch.bustSilhouettePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                ink.copy(alpha = 0.18f),
                ink.copy(alpha = 0.34f + 0.08f * activeStereo),
                ink.copy(alpha = 0.12f),
            ),
            startY = y0,
            endY = y1,
        ),
        style = Stroke(width = 1.0.dp.toPx(), join = StrokeJoin.Round),
    )
}

internal fun DrawScope.draw3DDummyHeadShell(
    scratch: DummyHead3DScratch,
    unitScale: Float,
    ink: Color,
    accent: Color,
    activeStereo: Float,
    elevNorm: Float,
    pulse: Float,
) {
    // 1. Volume solid kepala dummy ber-shading 3D key-light kiri-atas (Neumann KU-100 matte slate)
    val keyX = scratch.headCenterSx - unitScale * 0.32f
    val keyY = scratch.headCenterSy - unitScale * (0.34f + elevNorm * 0.20f)
    val headGradR = (unitScale * 1.48f).coerceAtLeast(1f)
    val crownBright = (0.30f + 0.12f * elevNorm.coerceAtLeast(0f) + 0.06f * pulse).coerceIn(0.22f, 0.46f)

    drawPath(
        path = scratch.headSilhouettePath,
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = crownBright),
                0.30f to Color(0xFF3E485C),
                0.68f to Color(0xFF1F2634),
                1.0f to Color(0xFF0E121A),
            ),
            center = Offset(keyX, keyY),
            radius = headGradR,
        ),
    )

    // Pendaran binaural lembut di pelipis kiri & kanan saat stereo/HRTF aktif
    if (activeStereo > 0.05f) {
        val spillR = (unitScale * 0.64f).coerceAtLeast(1f)
        val spillAlpha = (0.14f + 0.08f * pulse) * activeStereo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LeftChannelColor.copy(alpha = spillAlpha), Color.Transparent),
                center = Offset(scratch.earLMicX, scratch.earLMicY),
                radius = spillR,
            ),
            radius = spillR,
            center = Offset(scratch.earLMicX, scratch.earLMicY),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RightChannelColor.copy(alpha = spillAlpha), Color.Transparent),
                center = Offset(scratch.earRMicX, scratch.earRMicY),
                radius = spillR,
            ),
            radius = spillR,
            center = Offset(scratch.earRMicX, scratch.earRMicY),
        )
    }

    // 2. Garis lintang (latitude) 3D tipis pada permukaan kepala — back-face culled berdasarkan normal Z
    val meshPath = scratch.meshPath
    val slices = DummyHead3DScratch.HEAD_SLICES
    val latRows = DummyHead3DScratch.HEAD_LAT_ROWS
    for (idx in latRows.indices) {
        val r = latRows[idx]
        val base = r * slices
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        for (s in 0 until slices) {
            val i0 = base + s
            val i1 = base + ((s + 1) % slices)
            val avgNz = (scratch.headRnz[i0] + scratch.headRnz[i1]) * 0.5f
            if (avgNz > 0.06f) {
                if (!penDown) {
                    meshPath.moveTo(scratch.headSx[i0], scratch.headSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.headSx[i1], scratch.headSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            val isEyeLine = r == 7 || r == 9
            drawPath(
                path = meshPath,
                color = ink.copy(alpha = if (isEyeLine) 0.19f else 0.12f),
                style = Stroke(width = if (isEyeLine) 0.80.dp.toPx() else 0.65.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }

    // 3. Garis bujur (longitude / meridian) 3D pada permukaan kepala — menampilkan rotasi 360° dramatis
    for (s in 0 until slices step 2) {
        meshPath.reset()
        var penDown = false
        var hasSeg = false
        val isFaceCenterline = s == 0
        val minNz = if (isFaceCenterline) -0.08f else 0.08f
        for (r in 1 until DummyHead3DScratch.HEAD_RINGS - 1) {
            val i0 = r * slices + s
            val i1 = (r + 1) * slices + s
            val avgNz = (scratch.headRnz[i0] + scratch.headRnz[i1]) * 0.5f
            if (avgNz > minNz) {
                if (!penDown) {
                    meshPath.moveTo(scratch.headSx[i0], scratch.headSy[i0])
                    penDown = true
                }
                meshPath.lineTo(scratch.headSx[i1], scratch.headSy[i1])
                hasSeg = true
            } else {
                penDown = false
            }
        }
        if (hasSeg) {
            drawPath(
                path = meshPath,
                color = if (isFaceCenterline) {
                    ink.copy(alpha = 0.28f + 0.08f * pulse)
                } else {
                    ink.copy(alpha = 0.12f)
                },
                style = Stroke(
                    width = if (isFaceCenterline) 0.95.dp.toPx() else 0.65.dp.toPx(),
                    cap = StrokeCap.Round,
                ),
            )
        }
    }

    // 4. Landmark wajah minimalis: garis alis/cekungan mata 3D (hanya terlihat saat menghadap depan)
    val browPath = scratch.browPath
    browPath.reset()
    var browDown = false
    var hasBrow = false
    for (i in 0 until DummyHead3DScratch.BROW_PTS) {
        if (scratch.browRnz[i] > 0.12f) {
            if (!browDown) {
                browPath.moveTo(scratch.browSx[i], scratch.browSy[i])
                browDown = true
            } else {
                browPath.lineTo(scratch.browSx[i], scratch.browSy[i])
            }
            hasBrow = true
        } else {
            browDown = false
        }
    }
    if (hasBrow) {
        drawPath(
            path = browPath,
            color = ink.copy(alpha = 0.30f + 0.08f * activeStereo),
            style = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    // 5. Landmark hidung 3D (batang + ujung hidung menonjol ke +Z agar arah hadap 100% terbaca)
    val nosePath = scratch.nosePath
    nosePath.reset()
    var noseDown = false
    var hasNose = false
    for (i in 0 until DummyHead3DScratch.NOSE_PTS) {
        if (scratch.noseRnz[i] > -0.18f) {
            if (!noseDown) {
                nosePath.moveTo(scratch.noseSx[i], scratch.noseSy[i])
                noseDown = true
            } else {
                nosePath.lineTo(scratch.noseSx[i], scratch.noseSy[i])
            }
            hasNose = true
        } else {
            noseDown = false
        }
    }
    if (hasNose) {
        drawPath(
            path = nosePath,
            color = ink.copy(alpha = 0.56f + 0.14f * pulse),
            style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Highlight tipis di ujung hidung
        val tipIdx = 5
        if (scratch.noseRnz[tipIdx] > -0.10f) {
            drawCircle(
                color = ink.copy(alpha = 0.42f),
                radius = 1.6.dp.toPx(),
                center = Offset(scratch.noseSx[tipIdx], scratch.noseSy[tipIdx]),
            )
        }
    }

    // 6. Specular rim tepi kontur kepala 3D (terang di dahi/mahkota, lembut di dagu)
    val y0 = scratch.headTopY
    val y1 = max(scratch.headBotY, y0 + 1f)
    drawPath(
        path = scratch.headSilhouettePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                ink.copy(alpha = 0.62f + 0.14f * pulse),
                accent.copy(alpha = 0.24f + 0.18f * activeStereo),
                ink.copy(alpha = 0.18f),
            ),
            startY = y0,
            endY = y1,
        ),
        style = Stroke(width = 1.25.dp.toPx(), join = StrokeJoin.Round),
    )
}

internal fun DrawScope.draw3DPinnaEar(
    scratch: DummyHead3DScratch,
    isLeft: Boolean,
    color: Color,
    ink: Color,
    activeStereo: Float,
    pulse: Float,
) {
    val sx = if (isLeft) scratch.earLSx else scratch.earRSx
    val sy = if (isLeft) scratch.earLSy else scratch.earRSy
    val inSx = if (isLeft) scratch.inEarLSx else scratch.inEarRSx
    val inSy = if (isLeft) scratch.inEarLSy else scratch.inEarRSy
    val micX = if (isLeft) scratch.earLMicX else scratch.earRMicX
    val micY = if (isLeft) scratch.earLMicY else scratch.earRMicY
    val micZ = if (isLeft) scratch.earLMicZ else scratch.earRMicZ
    val persp = if (isLeft) scratch.earLPersp else scratch.earRPersp

    val isFrontSide = micZ >= 0f
    val depthAlpha = if (isFrontSide) 1.0f else 0.58f

    val earPath = scratch.earPath
    earPath.reset()
    earPath.moveTo(sx[0], sy[0])
    for (i in 1 until DummyHead3DScratch.EAR_PTS) {
        earPath.lineTo(sx[i], sy[i])
    }
    earPath.close()

    // Isi pinna telinga ber-shading gelap + kilau kanal binaural
    drawPath(
        path = earPath,
        color = Color(0xFF1F2634).copy(alpha = depthAlpha),
    )
    if (activeStereo > 0.05f) {
        drawPath(
            path = earPath,
            color = color.copy(alpha = (0.16f + 0.14f * pulse) * activeStereo * depthAlpha),
        )
    }
    drawPath(
        path = earPath,
        color = ink.copy(alpha = (0.44f + 0.16f * activeStereo) * depthAlpha),
        style = Stroke(width = (1.10f * persp).coerceIn(0.8f, 1.4f).dp.toPx(), join = StrokeJoin.Round),
    )

    // Lekukan antihelix dalam (hanya saat telinga menghadap cukup jelas ke kamera)
    if (micZ > -0.25f) {
        val innerPath = scratch.innerEarPath
        innerPath.reset()
        innerPath.moveTo(inSx[0], inSy[0])
        for (i in 1 until DummyHead3DScratch.INNER_EAR_PTS) {
            innerPath.lineTo(inSx[i], inSy[i])
        }
        drawPath(
            path = innerPath,
            color = ink.copy(alpha = 0.28f * depthAlpha),
            style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    // Titik mikrofon binaural di dalam concha telinga yang berdenyut mengikuti beatPulse
    val micCenter = Offset(micX, micY)
    val glowR = (((6.2f + 2.6f * pulse) * persp).dp.toPx()).coerceAtLeast(1f)
    if (activeStereo > 0.05f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = (0.50f + 0.25f * pulse) * activeStereo * depthAlpha),
                    Color.Transparent,
                ),
                center = micCenter,
                radius = glowR,
            ),
            radius = glowR,
            center = micCenter,
        )
    }
    val micDotR = ((2.1f + 0.65f * pulse * activeStereo) * persp).dp.toPx()
    drawCircle(
        color = if (activeStereo > 0.05f) color.copy(alpha = 0.92f * depthAlpha) else ink.copy(alpha = 0.50f * depthAlpha),
        radius = micDotR,
        center = micCenter,
    )
    if (isFrontSide && activeStereo > 0.1f) {
        drawCircle(
            color = ink.copy(alpha = 0.80f),
            radius = micDotR * 0.42f,
            center = micCenter,
        )
    }
}

internal fun DrawScope.draw3DStudioSpeaker(
    pos: Offset,
    target: Offset,
    color: Color,
    alpha: Float,
    pulse: Float,
    persp: Float,
) {
    val scale = persp.coerceIn(0.74f, 1.24f)
    val angleDeg = (atan2(target.y - pos.y, target.x - pos.x) * 180.0 / PI).toFloat() - 90f
    val glowR = ((15.dp.toPx() + 4.dp.toPx() * pulse) * scale).coerceAtLeast(1f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = (0.28f + 0.18f * pulse) * alpha), Color.Transparent),
            center = pos,
            radius = glowR,
        ),
        radius = glowR,
        center = pos,
    )
    rotate(degrees = angleDeg, pivot = pos) {
        val bw = 12.dp.toPx() * scale
        val bh = 15.dp.toPx() * scale
        drawRoundRect(
            color = Color(0xFF1A1F2B).copy(alpha = alpha),
            topLeft = Offset(pos.x - bw * 0.5f, pos.y - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(3.6.dp.toPx() * scale),
        )
        drawRoundRect(
            color = color.copy(alpha = (0.78f + 0.22f * pulse) * alpha),
            topLeft = Offset(pos.x - bw * 0.5f, pos.y - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(3.6.dp.toPx() * scale),
            style = Stroke(width = 1.2.dp.toPx() * scale),
        )
        // Driver baffle menghadap kepala (+Y setelah rotasi)
        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset(pos.x - bw * 0.30f, pos.y + bh * 0.34f),
            end = Offset(pos.x + bw * 0.30f, pos.y + bh * 0.34f),
            strokeWidth = 2.0.dp.toPx() * scale,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.72f + 0.24f * pulse) * alpha),
            radius = 1.8.dp.toPx() * scale,
            center = Offset(pos.x, pos.y - bh * 0.08f),
        )
    }
}

internal fun DrawScope.drawFlowDots(
    from: Offset,
    to: Offset,
    color: Color,
    t: Float,
    weight: Float,
) {
    drawLine(color.copy(alpha = color.alpha * 0.22f), from, to, (1.0f * weight).dp.toPx())
    for (k in 0..2) {
        val p = ((t * 0.85f + k / 3f) % 1f).let { if (it < 0f) it + 1f else it }
        val px = from.x + (to.x - from.x) * p
        val py = from.y + (to.y - from.y) * p
        drawCircle(color, (1.8f * weight).dp.toPx(), Offset(px, py))
    }
}
