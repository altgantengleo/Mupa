package com.xeno.mupa.ui.kita

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.kita.QrCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Menghubungkan halaman Mix Kita dengan izin kamera, pemilih gambar, dan menu bagikan. */
@Composable
internal fun MixKitaHost(
    viewModel: MixKitaViewModel,
    state: MixKitaUiState,
    playingTrackId: String?,
    contentPadding: PaddingValues,
    scrollToTopSignal: Int,
    isPlayerOpen: () -> Boolean,
    onPlay: (List<Track>, Int) -> Unit,
    onSave: (String, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.scan() else viewModel.noCamera()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { viewModel.use(readQrFrom(context, uri)) }
    }
    // Ketuk Beranda di bilah bawah = kembali ke Beranda.
    var handled by remember { mutableIntStateOf(scrollToTopSignal) }
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal != handled) {
            handled = scrollToTopSignal
            viewModel.close()
        }
    }
    val actions = remember(viewModel, onPlay, onSave, onPlayNext, onAddToQueue) {
        MixKitaActions(
            onBack = viewModel::back,
            onScan = {
                when {
                    !context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) -> viewModel.noCamera()
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> viewModel.scan()
                    else -> camera.launch(Manifest.permission.CAMERA)
                }
            },
            onPickImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onShareCode = { code -> scope.launch { shareCode(context, code) } },
            onCode = viewModel::use,
            onNoCamera = viewModel::noCamera,
            onShow = viewModel::show,
            onRemove = viewModel::remove,
            onPlay = onPlay,
            onSave = onSave,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
        )
    }
    MixKitaPage(state, playingTrackId, contentPadding, isPlayerOpen, actions)
}

/** Kode sebagai gambar, untuk teman yang tidak ada di dekatmu. */
private suspend fun shareCode(context: Context, code: String) {
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val picture = codePicture(code)
            File(File(context.cacheDir, "mix_kita").apply { mkdirs() }, "kode-mix-kita.png").also { file ->
                file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }.getOrNull()
    } ?: return
    quietly {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                mupaText("Kode Mix Kita-ku. Di Mupa: Mix Kita, lalu Pilih gambar kode.", "My Mix Kita code. In Mupa: Mix Kita, then Choose a code picture.", "我的 Mix Kita 二维码。在 Mupa 中打开 Mix Kita，然后选择二维码图片。"),
            )
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, mupaText("Kirim kodeku", "Send my code", "发送我的二维码")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Kotak besar dengan tepi putih, supaya tetap terbaca setelah dikompres aplikasi chat. */
internal fun codePicture(code: String): Bitmap {
    val qr = QrCode.draw(code)
    val cell = 14
    val edge = 5 * cell
    val side = qr.width * cell + 2 * edge
    val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    out.eraseColor(Color.WHITE)
    Canvas(out).drawBitmap(qr, null, Rect(edge, edge, side - edge, side - edge), Paint().apply { isFilterBitmap = false })
    return out
}
