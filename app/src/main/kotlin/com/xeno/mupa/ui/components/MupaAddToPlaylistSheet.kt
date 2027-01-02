package com.xeno.mupa.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.model.SameSong
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.playlists.MupaUserPlaylist

/**
 * Sheet seragam untuk menambahkan lagu ke playlist yang ada atau langsung membuat playlist baru.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaAddToPlaylistSheet(
    track: Track?,
    playlists: List<MupaUserPlaylist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String, Track) -> Unit,
    onCreatePlaylistWithTrack: (String, Track) -> Unit,
) {
    if (track == null) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isCreatingNew by remember(track.id) { mutableStateOf(false) }
    var newName by remember(track.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr("Tambahkan ke Playlist", "Add to Playlist", "添加到歌单"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${track.title} · ${track.artistName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MupaTextButton(
                    text = if (isCreatingNew) {
                        com.xeno.mupa.core.designsystem.theme.mupaTr("Tutup", "Close", "关闭")
                    } else {
                        com.xeno.mupa.core.designsystem.theme.mupaTr("+ Baru", "+ New", "+ 新建")
                    },
                    accent = true,
                    onClick = { isCreatingNew = !isCreatingNew },
                )
            }

            if (isCreatingNew || playlists.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { if (it.length <= 40) newName = it },
                        placeholder = { Text(com.xeno.mupa.core.designsystem.theme.mupaTr("Nama playlist baru...", "New playlist name...", "新歌单名称...")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    MupaPrimaryButton(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr("Simpan", "Save", "保存"),
                        enabled = newName.trim().isNotEmpty(),
                        onClick = {
                            onCreatePlaylistWithTrack(newName.trim(), track)
                            newName = ""
                            onDismiss()
                        },
                    )
                }
            }

            if (playlists.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(
                        items = playlists,
                        key = { it.id },
                    ) { pl ->
                        val alreadyIn = remember(pl.tracks, track) { pl.tracks.any { SameSong.matches(it, track) } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkMedium)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.ArtworkMedium)
                                .clickable {
                                    onSelectPlaylist(pl.id, track)
                                    onDismiss()
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MupaCollageCover(
                                artworkUrls = pl.tracks.map { it.artworkUrl },
                                size = 44.dp,
                                shape = RoundedCornerShape(8.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = com.xeno.mupa.core.designsystem.theme.mupaTr(
                                        "${pl.tracks.size} lagu",
                                        "${pl.tracks.size} songs",
                                        "${pl.tracks.size} 首歌曲",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (alreadyIn) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = if (alreadyIn) {
                                    com.xeno.mupa.core.designsystem.theme.mupaTr("Sudah ada", "Already added", "已添加")
                                } else {
                                    com.xeno.mupa.core.designsystem.theme.mupaTr("Tambahkan", "Add", "添加")
                                },
                                tint = if (alreadyIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
