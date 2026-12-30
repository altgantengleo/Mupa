package com.xeno.mupa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.data.offline.MobileDownloadChoice
import com.xeno.mupa.data.offline.MobileDownloadRequest

@Composable
fun MobileDownloadDialog(
    request: MobileDownloadRequest,
    onChoose: (choice: MobileDownloadChoice, remember: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    var rememberChoice by remember { mutableStateOf(false) }
    val count = request.tracks.size
    val mb = request.estimatedMb
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = if (count == 1) {
                    mupaTr("Unduh pakai data seluler?", "Download on mobile data?", "使用移动数据下载？")
                } else {
                    mupaTr(
                        "Unduh $count lagu pakai data seluler?",
                        "Download $count songs on mobile data?",
                        "使用移动数据下载 $count 首歌曲？",
                    )
                },
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = mupaTr(
                        "Perkiraan ±$mb MB dari kuotamu. Kalau menunggu Wi-Fi, unduhan mulai sendiri saat tersambung.",
                        "About $mb MB of your data. If you wait for Wi-Fi, the download starts by itself once connected.",
                        "约消耗 $mb MB 流量。若等待 Wi-Fi，连接后会自动开始下载。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = rememberChoice, role = Role.Checkbox) { rememberChoice = it },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Checkbox(checked = rememberChoice, onCheckedChange = null)
                    Text(
                        text = mupaTr("Ingat pilihan ini", "Remember this choice", "记住此选择"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MupaPrimaryButton(
                    text = mupaTr("Tunggu Wi-Fi", "Wait for Wi-Fi", "等待 Wi-Fi"),
                    onClick = { onChoose(MobileDownloadChoice.WAIT_WIFI, rememberChoice) },
                    modifier = Modifier.fillMaxWidth(),
                )
                MupaTextButton(
                    text = mupaTr("Lanjut pakai data", "Use mobile data", "使用移动数据"),
                    accent = true,
                    onClick = { onChoose(MobileDownloadChoice.USE_MOBILE, rememberChoice) },
                )
                MupaTextButton(text = mupaTr("Batal", "Cancel", "取消"), onClick = onCancel)
            }
        },
    )
}
