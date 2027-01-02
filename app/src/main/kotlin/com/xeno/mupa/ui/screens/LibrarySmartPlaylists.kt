package com.xeno.mupa.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.component.mupaFullBleed
import com.xeno.mupa.core.designsystem.component.rememberMupaSheetState
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.data.genre.localizedLabel
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.SMART_FORGOTTEN_ID
import com.xeno.mupa.data.playlists.SMART_MOST_PLAYED_ID
import com.xeno.mupa.data.playlists.SMART_NEW_FAVORITES_ID
import com.xeno.mupa.data.playlists.SMART_NOT_DOWNLOADED_ID
import com.xeno.mupa.data.playlists.SmartField
import com.xeno.mupa.data.playlists.SmartPlaylist
import com.xeno.mupa.data.playlists.SmartRule
import com.xeno.mupa.ui.collection.fliesToPage
import kotlinx.coroutines.delay

/** Null untuk playlist buatan pengguna, yang sudah punya nama sendiri. */
internal fun readySmartName(id: String): String? = when (id) {
    SMART_MOST_PLAYED_ID -> mupaText("Sering Diputar 30 Hari", "Most Played, 30 Days", "近 30 天常听")
    SMART_FORGOTTEN_ID -> mupaText("Lama Tak Didengar", "Not Heard in a While", "久未重温")
    SMART_NEW_FAVORITES_ID -> mupaText("Baru Difavoritkan", "Recent Favorites", "最近收藏")
    SMART_NOT_DOWNLOADED_ID -> mupaText("Belum Diunduh", "Not Downloaded", "尚未下载")
    else -> null
}

/** Cara satu playlist pintar memilih lagunya, untuk ditampilkan di bawah judul. */
internal fun smartSummary(id: String, custom: List<SmartPlaylist>): String = when (id) {
    SMART_MOST_PLAYED_ID -> mupaText("Paling sering kamu putar sebulan ini", "What you played most this month", "本月你最常播放的歌曲")
    SMART_FORGOTTEN_ID -> mupaText("Pernah kamu suka, sebulan lebih tidak terdengar", "Songs you liked but haven't heard for a month", "曾经喜欢、一个多月没听的歌曲")
    SMART_NEW_FAVORITES_ID -> mupaText("Favoritmu, yang terbaru di atas", "Your favorites, newest first", "你的收藏，最新在前")
    SMART_NOT_DOWNLOADED_ID -> mupaText("Favorit dan lagu yang sering kamu putar", "Favorites and songs you play often", "收藏和常听的歌曲")
    else -> custom.firstOrNull { it.id == id }?.rules.orEmpty().joinToString(" · ") { it.label() }
}

internal fun SmartRule.label(): String = when (field) {
    SmartField.GENRE -> MusicScene.entries.firstOrNull { it.name == text }?.localizedLabel.orEmpty()
    SmartField.ARTIST -> text.trim()
    SmartField.PLAYS -> mupaText("Diputar $number× atau lebih", "Played $number+ times", "播放 $number 次以上")
    SmartField.LAST_PLAYED ->
        if (not) mupaText("Lebih dari $number hari lalu", "Over $number days ago", "$number 天以前")
        else mupaText("Dalam $number hari terakhir", "Within $number days", "最近 $number 天内")
    SmartField.DOWNLOADED ->
        if (not) mupaText("Belum diunduh", "Not downloaded", "未下载") else mupaText("Sudah diunduh", "Downloaded", "已下载")
}

private fun SmartField.label(): String = when (this) {
    SmartField.GENRE -> mupaText("Genre", "Genre", "曲风")
    SmartField.ARTIST -> mupaText("Artis", "Artist", "歌手")
    SmartField.PLAYS -> mupaText("Jumlah putar", "Play count", "播放次数")
    SmartField.LAST_PLAYED -> mupaText("Terakhir diputar", "Last played", "上次播放")
    SmartField.DOWNLOADED -> mupaText("Unduhan", "Downloads", "下载")
}

/** Pilihan siap pakai untuk satu jenis syarat. Artis diketik sendiri, jadi daftarnya kosong. */
private fun SmartField.options(): List<SmartRule> = when (this) {
    SmartField.GENRE -> MusicScene.entries.filter { it != MusicScene.UNKNOWN }.sortedBy { it.localizedLabel }.map { SmartRule(this, text = it.name) }
    SmartField.ARTIST -> emptyList()
    SmartField.PLAYS -> listOf(3, 5, 10, 20).map { SmartRule(this, number = it) }
    SmartField.LAST_PLAYED -> listOf(7, 30).map { SmartRule(this, number = it) } + listOf(30, 90).map { SmartRule(this, number = it, not = true) }
    SmartField.DOWNLOADED -> listOf(SmartRule(this), SmartRule(this, not = true))
}

private fun SmartField.firstRule(): SmartRule = options().firstOrNull() ?: SmartRule(this)

internal fun LazyListScope.librarySmartPlaylistItems(
    playlists: List<MupaUserPlaylist>,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
) {
    item(key = "lib_smart_header") {
        MupaAppleSectionHeader(
            title = mupaTr("Playlist Pintar", "Smart Playlists", "智能歌单"),
            subtitle = if (playlists.isEmpty()) {
                mupaTr("Terisi sendiri setelah kamu memutar beberapa lagu", "Fills itself once you've played a few songs", "播放几首歌后会自动生成")
            } else {
                null
            },
            actionText = mupaTr("Buat", "New", "新建"),
            onClick = onCreate,
        )
    }
    if (playlists.isNotEmpty()) {
        item(key = "lib_smart_row") {
            LazyRow(
                modifier = Modifier.padding(bottom = 8.dp).mupaFullBleed(),
                contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    Column(
                        modifier = Modifier
                            .width(136.dp)
                            // Sudut bawahnya kecil supaya tidak memotong huruf pertama keterangannya.
                            .clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 4.dp))
                            .clickable(role = Role.Button) { onOpen(playlist.id) }
                            .padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        MupaCollageCover(
                            artworkUrls = playlist.tracks.take(8).map { it.artworkUrl },
                            size = 136.dp,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.padding(bottom = 4.dp).fliesToPage(playlist.id, 16.dp),
                        )
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mupaTr("${playlist.tracks.size} lagu", "${playlist.tracks.size} songs", "${playlist.tracks.size} 首"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmartPlaylistSheet(
    editing: SmartPlaylist?,
    onCount: suspend (List<SmartRule>) -> Int,
    onSave: (id: String?, name: String, rules: List<SmartRule>) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberMupaSheetState(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        SmartPlaylistEditor(editing, onCount, onSave, onDelete, onDismiss)
    }
}

@Composable
internal fun SmartPlaylistEditor(
    editing: SmartPlaylist?,
    onCount: suspend (List<SmartRule>) -> Int,
    onSave: (id: String?, name: String, rules: List<SmartRule>) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var rules by remember { mutableStateOf(editing?.rules ?: listOf(SmartField.GENRE.firstRule())) }
    val isComplete = rules.all { it.isComplete }
    var count by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(rules) {
        count = null
        if (isComplete) {
            delay(200L)
            count = onCount(rules)
        }
    }
    // Tanpa nama, syaratnya sendiri yang menjadi nama.
    val suggested = rules.joinToString(" · ") { it.label() }.take(MAX_NAME)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (editing == null) mupaTr("Playlist Pintar Baru", "New Smart Playlist", "新建智能歌单") else mupaTr("Ubah Playlist Pintar", "Edit Smart Playlist", "编辑智能歌单"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        MupaTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = suggested.ifBlank { mupaTr("Nama playlist", "Playlist name", "歌单名称") },
            maxLength = MAX_NAME,
        )
        rules.forEachIndexed { index, rule ->
            SmartRuleCard(
                rule = rule,
                taken = rules.mapTo(HashSet()) { it.field },
                onChange = { changed -> rules = rules.toMutableList().also { it[index] = changed } },
                onRemove = if (rules.size > 1) ({ rules = rules.filterIndexed { i, _ -> i != index } }) else null,
            )
        }
        if (rules.size < SmartPlaylist.MAX_RULES) {
            MupaAppleTonalPill(
                label = mupaTr("Tambah syarat", "Add a rule", "添加条件"),
                leadingIcon = Icons.Rounded.Add,
                selected = false,
                onClick = {
                    val next = SmartField.entries.first { field -> rules.none { it.field == field } }
                    rules = rules + next.firstRule()
                },
            )
        }
        Text(
            text = when (val n = count) {
                null -> if (isComplete) mupaTr("Menghitung lagu", "Counting songs", "正在统计") else mupaTr("Lengkapi syaratnya dulu", "Complete the rules first", "请先填写条件")
                0 -> mupaTr("Belum ada lagu yang cocok. Playlist akan terisi sendiri nanti.", "No matches yet. It will fill itself later.", "暂无匹配歌曲，之后会自动填充。")
                else -> mupaTr("$n lagu cocok sekarang", "$n songs match now", "目前匹配 $n 首歌曲")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (editing != null) {
                MupaTextButton(
                    text = mupaTr("Hapus", "Delete", "删除"),
                    onClick = {
                        onDelete(editing.id)
                        onDismiss()
                    },
                )
            }
            Box(Modifier.weight(1f))
            MupaPrimaryButton(
                text = mupaTr("Simpan", "Save", "保存"),
                enabled = isComplete,
                onClick = {
                    onSave(editing?.id, name.ifBlank { suggested }, rules)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun SmartRuleCard(rule: SmartRule, taken: Set<SmartField>, onChange: (SmartRule) -> Unit, onRemove: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                // Satu jenis syarat cukup sekali: dua genre sekaligus tidak akan pernah cocok.
                items(SmartField.entries.filter { it == rule.field || it !in taken }, key = { it.name }) { field ->
                    MupaAppleTonalPill(
                        label = field.label(),
                        selected = field == rule.field,
                        onClick = { if (field != rule.field) onChange(field.firstRule()) },
                    )
                }
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = mupaTr("Hapus syarat", "Remove rule", "移除条件"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (rule.field == SmartField.ARTIST) {
            MupaTextField(
                value = rule.text,
                onValueChange = { onChange(rule.copy(text = it)) },
                placeholder = mupaTr("Nama artis", "Artist name", "歌手名称"),
                modifier = Modifier.padding(horizontal = 14.dp),
                maxLength = MAX_NAME,
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                items(rule.field.options()) { option ->
                    MupaAppleTonalPill(label = option.label(), selected = option == rule, onClick = { onChange(option) })
                }
            }
        }
    }
}

private const val MAX_NAME = 40
