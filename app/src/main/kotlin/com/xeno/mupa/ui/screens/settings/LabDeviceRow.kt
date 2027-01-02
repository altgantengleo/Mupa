package com.xeno.mupa.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.rememberMupaSheetState
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.ui.player.SavedAudioProfileOption
import kotlinx.coroutines.launch

/**
 * Perangkat yang sedang dipakai mendengar. Tiap perangkat punya setelan Audio Lab sendiri; satu ketukan membuka pilihan
 * menyalin dari perangkat lain atau kembali ke awal.
 */
@Composable
internal fun LabDeviceRow(
    name: String,
    kind: String,
    isSaved: Boolean,
    others: List<SavedAudioProfileOption>,
    onCopyFrom: (String) -> Unit,
    onReset: () -> Unit,
) {
    val strings = LocalMupaStrings.current
    val accent = MaterialTheme.colorScheme.primary
    var isOpen by remember { mutableStateOf(false) }
    val hasChoices = isSaved || others.isNotEmpty()

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .clickable(enabled = hasChoices, role = Role.Button) { isOpen = true }
            .testTag("audio_lab_device")
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoundIcon(
            icon = when (kind) {
                "bluetooth" -> Icons.Rounded.BluetoothAudio
                "usb" -> Icons.Rounded.Usb
                "wired" -> Icons.Rounded.Headphones
                else -> Icons.Rounded.Speaker
            },
            fill = if (isSaved) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            tint = if (isSaved) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (isSaved) strings.deviceSavedProfile else strings.deviceDefaultProfile,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (hasChoices) {
            Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp).size(22.dp))
        }
    }

    if (isOpen) {
        DeviceSheet(name, isSaved, others, onCopyFrom, onReset, onDismiss = { isOpen = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceSheet(
    name: String,
    isSaved: Boolean,
    others: List<SavedAudioProfileOption>,
    onCopyFrom: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberMupaSheetState()
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) {
        then()
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(bottom = 10.dp))
            others.forEach { other ->
                val from = audioDeviceName(other.label)
                SheetChoice(
                    icon = Icons.Rounded.ContentCopy,
                    title = mupaTr(id = "Salin dari $from", en = "Copy from $from", zh = "从 $from 复制"),
                    detail = profileSummary(other),
                    onClick = { close { onCopyFrom(other.key) } },
                )
            }
            if (isSaved) {
                SheetChoice(
                    icon = Icons.Rounded.RestartAlt,
                    title = mupaTr(id = "Kembalikan ke awal", en = "Back to default", zh = "恢复默认"),
                    detail = mupaTr(id = "Hapus profil khusus perangkat ini", en = "Remove this device's own profile", zh = "删除此设备的专属配置"),
                    onClick = { close(onReset) },
                    modifier = Modifier.testTag("audio_lab_device_reset"),
                )
            }
        }
    }
}

@Composable
private fun SheetChoice(icon: ImageVector, title: String, detail: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RoundIcon(icon, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), MaterialTheme.colorScheme.onSurface)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, fill: Color, tint: Color) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}
