package com.xeno.mupa.ui.kita

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.kita.MixKita
import com.xeno.mupa.data.kita.QrCode

internal val MineColor = Color(0xFFFF7A5F)
internal val TheirsColor = Color(0xFF5CCFE6)

/** Yang bisa dilakukan dari Mix Kita. */
internal class MixKitaActions(
    val onBack: () -> Unit,
    val onScan: () -> Unit,
    val onPickImage: () -> Unit,
    val onShareCode: (String) -> Unit,
    val onCode: (String) -> Unit,
    val onNoCamera: () -> Unit,
    val onShow: (MixKita) -> Unit,
    val onRemove: (MixKita) -> Unit,
    val onPlay: (List<Track>, Int) -> Unit,
    val onSave: (String, List<Track>) -> Unit,
    val onPlayNext: (Track) -> Unit,
    val onAddToQueue: (Track) -> Unit,
)

/** Selama Mix Kita terbuka, pembaca layar tidak membaca Beranda di belakangnya. */
@Composable
internal fun BehindMixKita(isOpen: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().then(if (isOpen) Modifier.clearAndSetSemantics {} else Modifier)) { content() }
}

/** Halaman di atas Beranda. Harus selalu dipasang, supaya urutan tombol kembali tetap di bawah pemutar. */
@Composable
internal fun MixKitaPage(
    state: MixKitaUiState,
    playingTrackId: String?,
    contentPadding: PaddingValues,
    isPlayerOpen: () -> Boolean,
    actions: MixKitaActions,
    modifier: Modifier = Modifier,
) {
    val back by rememberUpdatedState(actions.onBack)
    BackHandler(enabled = state.isOpen && !isPlayerOpen()) { back() }
    AnimatedVisibility(visible = state.isOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(160)), modifier = modifier) {
        val base = MaterialTheme.colorScheme.background
        Box(
            Modifier
                .fillMaxSize()
                .background(base)
                // Sentuhan di tempat kosong tidak boleh sampai ke Beranda.
                .pointerInput(Unit) {},
        ) {
            when (state.step) {
                KitaStep.CODE -> CodeStep(state, contentPadding, actions)
                KitaStep.SCAN -> ScanStep(state, contentPadding, actions)
                KitaStep.MIX -> state.mix?.let { MixKitaStage(it, state.isNew, playingTrackId, contentPadding, actions) }
            }
            if (state.step != KitaStep.MIX) {
                MupaGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr("Kembali", "Back", "返回"),
                    onClick = actions.onBack,
                    onDarkOverlay = state.step == KitaStep.SCAN,
                    modifier = Modifier.padding(start = MupaSpacing.ScreenHorizontal, top = contentPadding.calculateTopPadding() + 8.dp),
                )
            }
        }
    }
}

/** Dua cahaya dari sudut atas: satu warna untuk tiap orang. */
internal fun Modifier.kitaGlow(strength: () -> Float) = drawBehind {
    val radius = size.width * 1.1f
    val alpha = strength()
    drawRect(Brush.radialGradient(listOf(MineColor.copy(alpha = .34f), Color.Transparent), Offset(size.width * .12f, 0f), radius), alpha = alpha)
    drawRect(Brush.radialGradient(listOf(TheirsColor.copy(alpha = .26f), Color.Transparent), Offset(size.width * .92f, 0f), radius), alpha = alpha)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodeStep(state: MixKitaUiState, contentPadding: PaddingValues, actions: MixKitaActions) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .kitaGlow { .6f }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MupaSpacing.ScreenHorizontal)
            .padding(top = contentPadding.calculateTopPadding() + 58.dp, bottom = contentPadding.calculateBottomPadding() + 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Mix Kita",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = mupaTr(
                    "Pindai kode temanmu, dan minta dia memindai kodemu. Kalian mendapat mix yang sama.",
                    "Scan your friend's code and let them scan yours. You both get the same mix.",
                    "扫描朋友的二维码，也让对方扫描你的。你们会得到同一份混音。",
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp),
            )
        }
        Box(
            Modifier.widthIn(max = 288.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(Color.White).padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val code = state.code
            when {
                code != null -> {
                    val image = remember(code) { QrCode.draw(code).asImageBitmap() }
                    Image(
                        bitmap = image,
                        contentDescription = mupaTr("Kode Mix Kita milikmu", "Your Mix Kita code", "你的 Mix Kita 二维码"),
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize().testTag("mix_kita_code"),
                    )
                }
                state.isCodeReady -> Text(
                    mupaTr("Putar minimal 5 lagu dulu, lalu kodemu muncul di sini.", "Play at least 5 songs first, then your code appears here.", "先播放至少 5 首歌曲，二维码就会显示在这里。"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF1B1B1F),
                    textAlign = TextAlign.Center,
                )
                else -> CircularProgressIndicator(color = Color(0xFF1B1B1F))
            }
        }
        Text(
            text = mupaTr(
                "Kodenya berisi nama profil, genre, dan lagu serta artis teratasmu. Riwayat lengkap dan akunmu tidak ikut.",
                "The code holds your profile name, genres, and top songs and artists. Your full history and accounts are not included.",
                "二维码包含你的昵称、曲风以及最常听的歌曲和艺人，不包含完整记录和账号。",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        state.problem?.let { problem ->
            Text(
                text = problemText(problem),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (state.isMixing) {
            Preparing()
        } else {
            MupaAppleActionButton(
                text = mupaTr("Pindai kode teman", "Scan a friend's code", "扫描朋友的二维码"),
                icon = Icons.Rounded.QrCodeScanner,
                filledPrimary = true,
                onClick = actions.onScan,
                modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth(),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MupaAppleTonalPill(
                label = mupaTr("Pilih gambar kode", "Choose a code picture", "选择二维码图片"),
                leadingIcon = Icons.Rounded.Image,
                selected = false,
                onClick = actions.onPickImage,
            )
            state.code?.let { code ->
                MupaAppleTonalPill(
                    label = mupaTr("Kirim kodeku", "Send my code", "发送我的二维码"),
                    leadingIcon = Icons.Rounded.Share,
                    selected = false,
                    onClick = { actions.onShareCode(code) },
                )
            }
        }
        if (state.saved.isNotEmpty()) {
            Text(
                mupaTr("Mix sebelumnya", "Earlier mixes", "之前的混音"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.saved.forEach { mix ->
                    MupaAppleTonalPill(label = "${mix.friend} · ${mix.percent}%", selected = false, onClick = { actions.onShow(mix) })
                }
            }
        }
    }
}

@Composable
private fun Preparing() {
    Text(
        mupaTr("Mencari lagu kalian", "Finding your songs", "正在查找你们的歌曲"),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    CircularProgressIndicator()
}

@Composable
private fun problemText(problem: KitaProblem): String = when (problem) {
    KitaProblem.NOT_A_CODE -> mupaTr("Itu bukan kode Mix Kita. Pastikan seluruh kode terlihat.", "That is not a Mix Kita code. Make sure the whole code is visible.", "这不是 Mix Kita 二维码，请确保二维码完整可见。")
    KitaProblem.OWN_CODE -> mupaTr("Itu kodemu sendiri. Pindai kode di HP temanmu.", "That is your own code. Scan the one on your friend's phone.", "这是你自己的二维码，请扫描朋友手机上的。")
    KitaProblem.NO_HISTORY -> mupaTr("Putar minimal 5 lagu dulu supaya seleramu terbaca.", "Play at least 5 songs first so Mupa knows your taste.", "请先播放至少 5 首歌曲，让 Mupa 了解你的口味。")
    KitaProblem.NOT_FOUND -> mupaTr("Lagu temanmu belum ketemu. Cek internet, lalu pindai lagi.", "Your friend's songs were not found. Check your connection and scan again.", "没有找到朋友的歌曲，请检查网络后重新扫描。")
    KitaProblem.NO_CAMERA -> mupaTr("Kamera tidak bisa dipakai. Izinkan di pengaturan HP, atau pilih gambar kodenya.", "The camera is not available. Allow it in phone settings, or choose a picture of the code.", "无法使用相机。请在手机设置中允许，或选择二维码图片。")
}

@Composable
private fun ScanStep(state: MixKitaUiState, contentPadding: PaddingValues, actions: MixKitaActions) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (state.isMixing) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text(
                    mupaTr("Mencari lagu kalian", "Finding your songs", "正在查找你们的歌曲"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                CircularProgressIndicator(color = Color.White)
            }
            return@Box
        }
        QrScanner(onCode = actions.onCode, onError = actions.onNoCamera, modifier = Modifier.fillMaxSize())
        ScanFrame(Modifier.fillMaxSize())
        Text(
            text = mupaTr("Arahkan ke kode di HP temanmu", "Point at the code on your friend's phone", "对准朋友手机上的二维码"),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 28.dp)
                .background(Color.Black.copy(alpha = .6f), RoundedCornerShape(50))
                .padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

/** Meredupkan luar bingkai bidik. */
@Composable
private fun ScanFrame(modifier: Modifier) {
    Box(
        modifier.drawBehind {
            val side = minOf(size.width, size.height) * .76f
            val left = (size.width - side) / 2
            val top = (size.height - side) / 2
            val hole = Path().apply {
                addRoundRect(RoundRect(left, top, left + side, top + side, CornerRadius(28.dp.toPx())))
            }
            clipPath(hole, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = .56f)) }
            drawPath(hole, Color.White, style = Stroke(3.dp.toPx()))
        },
    )
}
