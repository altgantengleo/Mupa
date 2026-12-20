package com.xeno.mupa.ui.player

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr

enum class MupaAudioOutputKind {
    SPEAKER,
    BLUETOOTH,
    WIRED,
    USB,
}

@Immutable
data class MupaAudioOutputDevice(
    val id: Int,
    val name: String,
    val kind: MupaAudioOutputKind,
    val isActive: Boolean,
)

@Immutable
data class MupaAudioOutputSnapshot(
    val activeDevice: MupaAudioOutputDevice,
    val devices: List<MupaAudioOutputDevice>,
    val hasBluetoothPermission: Boolean,
) {
    val isExternalConnected: Boolean
        get() = activeDevice.kind != MupaAudioOutputKind.SPEAKER

    val compactLabel: String
        get() = when (activeDevice.kind) {
            MupaAudioOutputKind.SPEAKER -> mupaText(id = "Output", en = "Output", zh = "输出")
            MupaAudioOutputKind.BLUETOOTH -> activeDevice.name
                .takeIf { it.isNotBlank() && !it.equals("Bluetooth", ignoreCase = true) }
                ?.take(10)
                ?: "Bluetooth"
            MupaAudioOutputKind.WIRED -> mupaText(id = "Headset", en = "Headset", zh = "耳机")
            MupaAudioOutputKind.USB -> "USB Audio"
        }

    val icon: ImageVector
        get() = outputKindIcon(activeDevice.kind)
}

fun outputKindIcon(kind: MupaAudioOutputKind): ImageVector = when (kind) {
    MupaAudioOutputKind.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    MupaAudioOutputKind.WIRED -> Icons.Rounded.Headphones
    MupaAudioOutputKind.USB -> Icons.Rounded.Usb
    MupaAudioOutputKind.SPEAKER -> Icons.Rounded.Speaker
}

private fun hasBtConnectPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT,
    ) == PackageManager.PERMISSION_GRANTED
}

private fun queryConnectedBluetoothName(context: Context): String? {
    if (!hasBtConnectPermission(context)) return null
    return runCatching {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return@runCatching null
        val a2dp = bm.getConnectedDevices(BluetoothProfile.A2DP)
        a2dp.firstOrNull()?.name?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

private fun inspectAudioOutputs(context: Context): MupaAudioOutputSnapshot {
    val hasBtPerm = hasBtConnectPermission(context)
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val rawOutputs = runCatching {
        am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
    }.getOrDefault(emptyArray())

    val btNameFallback = queryConnectedBluetoothName(context)
    val btDevices = mutableListOf<MupaAudioOutputDevice>()
    val wiredDevices = mutableListOf<MupaAudioOutputDevice>()
    val usbDevices = mutableListOf<MupaAudioOutputDevice>()

    for (dev in rawOutputs) {
        val rawName = runCatching { dev.productName?.toString()?.trim() }.getOrNull().orEmpty()
        when (dev.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            -> {
                val label = rawName.ifBlank {
                    btNameFallback ?: mupaText(id = "Audio Bluetooth", en = "Bluetooth Audio", zh = "蓝牙音频")
                }
                if (btDevices.none { it.name.equals(label, ignoreCase = true) }) {
                    btDevices += MupaAudioOutputDevice(dev.id, label, MupaAudioOutputKind.BLUETOOTH, false)
                }
            }
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            -> {
                val label = rawName.ifBlank {
                    mupaText(id = "Headset Kabel", en = "Wired Headset", zh = "有线耳机")
                }
                if (wiredDevices.none { it.name.equals(label, ignoreCase = true) }) {
                    wiredDevices += MupaAudioOutputDevice(dev.id, label, MupaAudioOutputKind.WIRED, false)
                }
            }
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            -> {
                val label = rawName.ifBlank { "USB Audio DAC" }
                if (usbDevices.none { it.name.equals(label, ignoreCase = true) }) {
                    usbDevices += MupaAudioOutputDevice(dev.id, label, MupaAudioOutputKind.USB, false)
                }
            }
        }
    }

    // Prioritas output musik Android: Bluetooth A2DP -> USB Audio -> Wired Headset -> Speaker Ponsel
    val activeKind = when {
        btDevices.isNotEmpty() -> MupaAudioOutputKind.BLUETOOTH
        usbDevices.isNotEmpty() -> MupaAudioOutputKind.USB
        wiredDevices.isNotEmpty() -> MupaAudioOutputKind.WIRED
        else -> MupaAudioOutputKind.SPEAKER
    }

    val list = buildList {
        btDevices.forEachIndexed { idx, d -> add(d.copy(isActive = activeKind == MupaAudioOutputKind.BLUETOOTH && idx == 0)) }
        usbDevices.forEachIndexed { idx, d -> add(d.copy(isActive = activeKind == MupaAudioOutputKind.USB && idx == 0)) }
        wiredDevices.forEachIndexed { idx, d -> add(d.copy(isActive = activeKind == MupaAudioOutputKind.WIRED && idx == 0)) }
        add(
            MupaAudioOutputDevice(
                id = -1,
                name = mupaText(id = "Speaker Ponsel", en = "Phone Speaker", zh = "手机扬声器"),
                kind = MupaAudioOutputKind.SPEAKER,
                isActive = activeKind == MupaAudioOutputKind.SPEAKER,
            ),
        )
    }

    val active = list.firstOrNull { it.isActive } ?: list.last()
    return MupaAudioOutputSnapshot(
        activeDevice = active,
        devices = list,
        hasBluetoothPermission = hasBtPerm,
    )
}

/**
 * Event-driven Audio Output observer (0% polling, 0% baterai tambahan).
 * Otomatis update saat TWS Bluetooth, Headset Kabel, atau USB DAC tersambung/terputus.
 */
@Composable
fun rememberMupaAudioOutputState(): Pair<MupaAudioOutputSnapshot, () -> Unit> {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(inspectAudioOutputs(context)) }
    val refresh = remember(context) { { snapshot = inspectAudioOutputs(context) } }

    DisposableEffect(context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                snapshot = inspectAudioOutputs(context)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                snapshot = inspectAudioOutputs(context)
            }
        }
        runCatching { am?.registerAudioDeviceCallback(callback, null) }
        onDispose {
            runCatching { am?.unregisterAudioDeviceCallback(callback) }
        }
    }

    return snapshot to refresh
}

/**
 * Membuka System Media Output Switcher bawaan Android/HyperOS dalam 1 ketukan (gaya Spotify/Apple Music):
 * - Android 14+ (API 34+, termasuk HyperOS 2 / Xiaomi 15T): API resmi `MediaRouter2.showSystemOutputSwitcher()`.
 * - Android 11–13 (API 30–33): broadcast resmi SystemUI `LAUNCH_MEDIA_OUTPUT_DIALOG` (bukan startActivity).
 * Mengembalikan `true` jika dialog sistem berhasil muncul; `false` jika perlu fallback sheet Mupa.
 */
fun openSystemAudioOutputSwitcher(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val shown = runCatching {
            MediaRouter2.getInstance(context).showSystemOutputSwitcher()
        }.getOrDefault(false)
        if (shown) return true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val sent = runCatching {
            val intent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
                setPackage("com.android.systemui")
                putExtra("package_name", context.packageName)
            }
            context.sendBroadcast(intent)
            true
        }.getOrDefault(false)
        if (sent && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    }
    return false
}

fun openBluetoothSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
private fun localizedOutputDeviceName(name: String): String = when (name) {
    "Speaker Ponsel" -> mupaTr(id = "Speaker Ponsel", en = "Phone Speaker", zh = "手机扬声器")
    "Headset Kabel" -> mupaTr(id = "Headset Kabel", en = "Wired Headset", zh = "有线耳机")
    "Audio Bluetooth" -> mupaTr(id = "Audio Bluetooth", en = "Bluetooth Audio", zh = "蓝牙音频")
    else -> name
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaAudioOutputSheet(
    snapshot: MupaAudioOutputSnapshot,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val am = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember(am) { (am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
    var volumeFraction by remember(am) {
        val cur = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        mutableFloatStateOf(cur.toFloat() / maxVol.toFloat())
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        onRefresh()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header Minimalis
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = mupaTr(id = "Output Audio", en = "Audio Output", zh = "音频输出"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val activeName = localizedOutputDeviceName(snapshot.activeDevice.name)
                    Text(
                        text = mupaTr(
                            id = "Aktif: $activeName",
                            en = "Active: $activeName",
                            zh = "当前：$activeName",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (snapshot.isExternalConnected) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !snapshot.hasBluetoothPermission) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                            .clickable { btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = mupaTr(
                                id = "Izin Bluetooth",
                                en = "Bluetooth Permission",
                                zh = "蓝牙权限",
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Daftar Perangkat Output Terdeteksi
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshot.devices.forEach { dev ->
                    val activeColor = if (dev.kind == MupaAudioOutputKind.BLUETOOTH) Color(0xFF34D399) else MaterialTheme.colorScheme.primary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (dev.isActive) activeColor.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            )
                            .border(
                                width = 1.dp,
                                color = if (dev.isActive) activeColor.copy(alpha = 0.40f)
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable {
                                if (dev.kind == MupaAudioOutputKind.BLUETOOTH && !snapshot.hasBluetoothPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    openSystemAudioOutputSwitcher(context)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (dev.isActive) activeColor.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (dev.kind == MupaAudioOutputKind.SPEAKER) Icons.Rounded.Smartphone else outputKindIcon(dev.kind),
                                contentDescription = null,
                                tint = if (dev.isActive) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = localizedOutputDeviceName(dev.name),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when (dev.kind) {
                                    MupaAudioOutputKind.BLUETOOTH -> mupaTr(
                                        id = "Bluetooth Audio",
                                        en = "Bluetooth Audio",
                                        zh = "蓝牙音频",
                                    )
                                    MupaAudioOutputKind.WIRED -> mupaTr(
                                        id = "Jack 3.5mm",
                                        en = "3.5mm Jack",
                                        zh = "3.5mm 接口",
                                    )
                                    MupaAudioOutputKind.USB -> mupaTr(
                                        id = "USB-C DAC / Audio",
                                        en = "USB-C DAC / Audio",
                                        zh = "USB-C DAC / 音频",
                                    )
                                    MupaAudioOutputKind.SPEAKER -> mupaTr(
                                        id = "Ponsel ini",
                                        en = "This phone",
                                        zh = "本机扬声器",
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (dev.isActive) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = mupaTr(id = "Aktif", en = "Active", zh = "当前"),
                                tint = activeColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Slider Volume Media Minimalis
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = mupaTr(id = "Volume Media", en = "Media Volume", zh = "媒体音量"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Slider(
                    value = volumeFraction,
                    onValueChange = { next ->
                        volumeFraction = next.coerceIn(0f, 1f)
                        val targetIdx = (volumeFraction * maxVol).toInt().coerceIn(0, maxVol)
                        runCatching { am?.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0) }
                    },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                    ),
                )
                Text(
                    text = "${(volumeFraction * 100).toInt()}%",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 2 Tombol Aksi Ringkas: Ganti Output & Pengaturan Bluetooth
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(Color(0xFFF3F3F5))
                        .clickable { openSystemAudioOutputSwitcher(context) }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color(0xFF111318), modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = mupaTr(id = "Ganti Output", en = "Switch Output", zh = "切换输出"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111318),
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.size(5.dp))
                    Text(
                        text = mupaTr(id = "Bluetooth", en = "Bluetooth", zh = "蓝牙"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
