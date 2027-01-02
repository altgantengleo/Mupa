package com.xeno.mupa.ui.screens
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.mupaTr
import java.io.File

@Composable
internal fun EditProfileDialog(
    onUpdateProfileIdentity: (String, Int) -> Unit,
    avatarFile: File?,
    initials: String,
    context: Context,
    draftName: String,
    draftAccent: Int,
    onDismiss: () -> Unit,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onNameChange: (String) -> Unit,
    onAccentChange: (Int) -> Unit,
) {
    val draftPair = ProfileAccentPairs[draftAccent.coerceIn(0, ProfileAccentPairs.lastIndex)]
    AlertDialog(
        onDismissRequest = { onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(mupaTr(id = "Ubah Profil Lokal", en = "Edit Local Profile", zh = "编辑本地资料"), color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Pratinjau Avatar + tombol Pilih Foto / Hapus Foto
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(draftPair.first, draftPair.second)))
                            .clickable(onClick = onPickAvatar),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatarFile != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(avatarFile)
                                    .size(256)
                                    .crossfade(160)
                                    .build(),
                                contentDescription = mupaTr(id = "Foto profil", en = "Profile photo", zh = "头像"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MupaPalette.LogoCharcoal,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MupaSecondaryButton(
                            text = if (avatarFile != null) {
                                mupaTr(id = "Ganti Foto", en = "Change Photo", zh = "更换照片")
                            } else {
                                mupaTr(id = "Pilih Foto", en = "Choose Photo", zh = "选择照片")
                            },
                            icon = Icons.Rounded.AddAPhoto,
                            onClick = onPickAvatar,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (avatarFile != null) {
                            MupaTextButton(
                                text = mupaTr(id = "Hapus Foto", en = "Remove Photo", zh = "移除头像"),
                                onClick = onRemoveAvatar,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = mupaTr(id = "Nama tampilan", en = "Display name", zh = "显示名称"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MupaTextField(
                        value = draftName,
                        onValueChange = onNameChange,
                        placeholder = mupaTr(id = "Namamu", en = "Your name", zh = "你的名字"),
                        maxLength = 28,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = mupaTr(id = "Warna aksen profil", en = "Profile accent color", zh = "资料强调色"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProfileAccentPairs.forEachIndexed { idx, pair ->
                            val selected = draftAccent == idx
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                                    .clickable { onAccentChange(idx) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MupaPalette.LogoCharcoal,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            MupaPrimaryButton(
                text = mupaTr(id = "Simpan", en = "Save", zh = "保存"),
                onClick = {
                    onUpdateProfileIdentity(draftName, draftAccent)
                    onDismiss()
                },
            )
        },
        dismissButton = {
            MupaTextButton(text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"), onClick = { onDismiss() })
        },
    )
}

@Composable
internal fun RemoveAvatarDialog(
    onClearProfileAvatar: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isOled = com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance.current.isOledMode
    val cardBg = if (isOled) Color(0xFF0E1118) else Color(0xFF151924)
    val dangerColor = Color(0xFFE5484D)
    val cancelInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val deleteInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { onDismiss() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(cardBg)
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(dangerColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = dangerColor,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = mupaTr(
                    id = "Yakin hapus foto?",
                    en = "Remove profile photo?",
                    zh = "确定移除头像？",
                ),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Text(
                text = mupaTr(
                    id = "Foto profil akan dihapus dan kembali menggunakan monogram inisialmu.",
                    en = "Your profile photo will be removed and reverted to your initial monogram.",
                    zh = "当前头像将被移除并恢复为你的字母徽标。",
                ),
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .mupaTactilePress(cancelInteraction, pressedScale = 0.96f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(mupaAppleTonalFill(strong = true))
                        .clickable(
                            interactionSource = cancelInteraction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onClick = { onDismiss() },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .mupaTactilePress(deleteInteraction, pressedScale = 0.96f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(dangerColor)
                        .clickable(
                            interactionSource = deleteInteraction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onClick = {
                                onDismiss()
                                onClearProfileAvatar()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mupaTr(id = "Hapus", en = "Remove", zh = "移除"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            }
        }
    }
}

internal val ProfileAccentPairs = listOf(
    MupaPalette.CoralPrimary to MupaPalette.WarmAmber,
    Color(0xFF7B5BF2) to Color(0xFFB478FF),
    Color(0xFF1F9D8E) to Color(0xFF5CD4B6),
    Color(0xFFD94C7A) to Color(0xFFFF8BA7),
    Color(0xFF3E7BFA) to Color(0xFF7AB8FF),
)
