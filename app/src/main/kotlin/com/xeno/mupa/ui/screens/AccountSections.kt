package com.xeno.mupa.ui.screens
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaAppleSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaBrandMark
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaVerticalHairline
import com.xeno.mupa.core.designsystem.component.MupaWeeklyBarChart
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaPress3D
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.pulse.MupaAdminBridge
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.headlineOf
import com.xeno.mupa.data.stats.replayYears
import java.io.File
import java.util.Locale

internal fun LazyListScope.accountHeader(
    onOpenSettings: () -> Unit,
    onEditProfile: () -> Unit,
) {
    item(key = "acc_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MupaAppleLargeTitle(
                text = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.accountTitle,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MupaGlassIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = mupaTr(id = "Ubah profil", en = "Edit profile", zh = "编辑资料"),
                    onClick = onEditProfile,
                    size = 40.dp,
                    iconSize = 18.dp,
                )
                MupaGlassIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = mupaTr(id = "Buka Pengaturan", en = "Open Settings", zh = "打开设置"),
                    onClick = onOpenSettings,
                    size = 40.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.testTag("account_settings_gear"),
                )
            }
        }
    }
}

internal fun LazyListScope.accountProfileCard(
    preferences: UserPreferences,
    listeningStats: ListeningStatsSnapshot,
    accentPair: Pair<Color, Color>,
    avatarFile: File?,
    initials: String,
    sinceLabel: String,
    context: Context,
    onEditProfile: () -> Unit,
) {
    item(key = "acc_profile_card") {
        val haloBrush = remember(accentPair) {
            Brush.sweepGradient(
                listOf(
                    accentPair.first.copy(alpha = 0.85f),
                    accentPair.second.copy(alpha = 0.72f),
                    accentPair.first.copy(alpha = 0.35f),
                    accentPair.first.copy(alpha = 0.85f),
                ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onEditProfile)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .drawBehind {
                        drawCircle(
                            brush = haloBrush,
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accentPair.first, accentPair.second))),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarFile != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(avatarFile)
                            .size(256)
                            .crossfade(160)
                            .build(),
                        contentDescription = mupaTr(
                            id = "Foto profil ${preferences.profileDisplayName}",
                            en = "Profile photo of ${preferences.profileDisplayName}",
                            zh = "${preferences.profileDisplayName}的头像",
                        ),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MupaPalette.LogoCharcoal,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = preferences.profileDisplayName,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val storageChip = if (preferences.activeSource == AudioSourceType.LOCAL) {
                    mupaTr(id = "Ponsel", en = "Device", zh = "本机")
                } else {
                    mupaTr(id = "Awan", en = "Cloud", zh = "云端")
                }
                Text(
                    text = "$sinceLabel · $storageChip",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (listeningStats.totalPlays > 0) {
                    val personaKind = remember(listeningStats.peakHour, listeningStats.longestStreakDays, listeningStats.totalPlays, listeningStats.topArtists) {
                        val topArtistPlays = listeningStats.topArtists.firstOrNull()?.playCount ?: 0
                        val loyalty = topArtistPlays.toFloat() / listeningStats.historyPlays.coerceAtLeast(1).toFloat()
                        when {
                            listeningStats.peakHour >= 22 || listeningStats.peakHour <= 3 -> 0
                            listeningStats.peakHour in 5..10 -> 1
                            loyalty >= 0.35f -> 2
                            listeningStats.longestStreakDays >= 7 -> 3
                            else -> 4
                        }
                    }
                    val personaLabel = when (personaKind) {
                        0 -> mupaTr(id = "Burung Hantu Malam", en = "Night Owl", zh = "夜猫子")
                        1 -> mupaTr(id = "Pencinta Melodi Pagi", en = "Morning Listener", zh = "晨间听众")
                        2 -> mupaTr(id = "Loyalis Artis", en = "Artist Loyalist", zh = "忠实乐迷")
                        3 -> mupaTr(id = "Penjaga Ritme", en = "Rhythm Keeper", zh = "节奏守护者")
                        else -> mupaTr(id = "Kurator Bebas", en = "Free Curator", zh = "自由策展人")
                    }
                    val peakTime = remember(listeningStats.peakHour) {
                        String.format(Locale.US, "%02d:00", listeningStats.peakHour)
                    }
                    Text(
                        text = mupaTr(
                            id = "$personaLabel · Puncak $peakTime",
                            en = "$personaLabel · Peak $peakTime",
                            zh = "$personaLabel · 高峰 $peakTime",
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = accentPair.first.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.accountStats(
    favoriteTracksCount: Int,
    followedArtists: List<Artist>,
    listeningStats: ListeningStatsSnapshot,
    playedStatLabel: String,
    onOpenStat: (AccountStatSheetType) -> Unit,
) {
    item(key = "acc_stats") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MupaHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialStatColumn(
                    value = "${listeningStats.totalPlays}",
                    label = playedStatLabel,
                    onClick = { onOpenStat(AccountStatSheetType.RECENTLY_PLAYED) },
                    modifier = Modifier.weight(1f),
                )
                MupaVerticalHairline(height = 34.dp)
                EditorialStatColumn(
                    value = "$favoriteTracksCount",
                    label = mupaTr(id = "Favorit", en = "Favorites", zh = "收藏"),
                    onClick = { onOpenStat(AccountStatSheetType.FAVORITES) },
                    modifier = Modifier.weight(1f),
                )
                MupaVerticalHairline(height = 34.dp)
                EditorialStatColumn(
                    value = "${followedArtists.size}",
                    label = mupaTr(id = "Artis Diikuti", en = "Following", zh = "已关注"),
                    onClick = { onOpenStat(AccountStatSheetType.FOLLOWED_ARTISTS) },
                    modifier = Modifier.weight(1f),
                )
            }
            MupaHairlineDivider()
        }
    }
}

internal fun LazyListScope.accountReplayBanner(
    listeningStats: ListeningStatsSnapshot,
    onOpenReplay: (Int) -> Unit,
) {
    item(key = "acc_mupa_wrapped_banner") {
        val replayYears = remember(listeningStats) { listeningStats.replayYears() }
        val year = replayYears.first()
        val headline = remember(listeningStats, year) { listeningStats.headlineOf(year) }
        val primary = MaterialTheme.colorScheme.primary
        val secondary = MaterialTheme.colorScheme.secondary
        val wrappedShape = RoundedCornerShape(22.dp)
        Box(modifier = Modifier.fillMaxWidth().mupaPress3D(maxTiltDeg = 4.5f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(wrappedShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.24f),
                                secondary.copy(alpha = 0.16f),
                                mupaAppleTonalFill(strong = true),
                            ),
                        ),
                    )
                    .drawBehind {
                        val r = 22.dp.toPx()
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.20f),
                                    Color.White.copy(alpha = 0.02f),
                                ),
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 0.6.dp.toPx()),
                        )
                    }
                    .clickable { onOpenReplay(year) }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = mupaTr(
                            id = "KILAS BALIK · $year",
                            en = "REPLAY · $year",
                            zh = "年度回顾 · $year",
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = primary,
                    )
                    Text(
                        text = mupaTr(
                            id = "Kilas Balik Musikmu",
                            en = "Your Music Replay",
                            zh = "你的音乐回顾",
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (headline.plays > 0) {
                            val topName = headline.topArtist
                            if (topName != null) {
                                mupaTr(
                                    id = "${headline.minutes} menit · $topName",
                                    en = "${headline.minutes} min · $topName",
                                    zh = "${headline.minutes} 分钟 · $topName",
                                )
                            } else {
                                mupaTr(
                                    id = "${headline.minutes} menit · ${headline.plays} putar",
                                    en = "${headline.minutes} min · ${headline.plays} plays",
                                    zh = "${headline.minutes} 分钟 · ${headline.plays} 次播放",
                                )
                            }
                        } else {
                            mupaTr(
                                id = "Riwayat lokal, top lagu, ritme jam & gelarmu",
                                en = "Local history, top tracks, hourly rhythm & your title",
                                zh = "本地记录、热门歌曲、听歌节律与称号",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = mupaTr(id = "Buka Kilas Balik", en = "Open Replay", zh = "打开年度回顾"),
                        tint = MupaPalette.LogoCharcoal,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        if (replayYears.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                replayYears.drop(1).forEach { old ->
                    MupaAppleTonalPill(
                        label = mupaTr(id = "Kilas Balik $old", en = "Replay $old", zh = "$old 年度回顾"),
                        selected = false,
                        onClick = { onOpenReplay(old) },
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.accountAdminShortcut(
    context: Context,
    onHidden: () -> Unit,
) {
    item(key = "acc_mupa_admin_shortcut") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF34D399).copy(alpha = 0.10f))
                .clickable { MupaAdminBridge.openPonAdmin(context) }
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF34D399).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "PonAdmin",
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "PonAdmin",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = mupaTr(
                        id = "Lihat online, profil & kirim notifikasi",
                        en = "View online status, profiles & send notifications",
                        zh = "查看在线状态、资料并发送通知",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = {
                    MupaAdminBridge.hideShortcutInMupa(context)
                    onHidden()
                },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = mupaTr(id = "Sembunyikan pintasan", en = "Hide shortcut", zh = "隐藏快捷入口"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

internal fun LazyListScope.accountWeeklyChart(
    listeningStats: ListeningStatsSnapshot,
) {
    item(key = "acc_weekly_chart") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MupaAppleSectionHeader(
                    title = mupaTr(id = "Minggu Ini", en = "This Week", zh = "本周"),
                    subtitle = if (listeningStats.weeklyMinutes > 0) {
                        mupaTr(
                            id = "${listeningStats.weeklyMinutes} menit mendengarkan · ${listeningStats.weeklyPlays} putar",
                            en = "${listeningStats.weeklyMinutes} min listened · ${listeningStats.weeklyPlays} plays",
                            zh = "收听 ${listeningStats.weeklyMinutes} 分钟 · ${listeningStats.weeklyPlays} 次播放",
                        )
                    } else {
                        mupaTr(
                            id = "Mulai putar lagu untuk melihat grafik mendengarkanmu",
                            en = "Play songs to see your listening chart",
                            zh = "开始播放歌曲即可查看收听曲线",
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                if (listeningStats.streakDays > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = mupaTr(
                                id = "${listeningStats.streakDays} hr",
                                en = "${listeningStats.streakDays}d",
                                zh = "${listeningStats.streakDays}天",
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (listeningStats.dailyMinutesLast7Days.isNotEmpty()) {
                val todayIdx = listeningStats.dailyMinutesLast7Days.indexOfFirst { it.isToday }
                    .takeIf { it >= 0 } ?: (listeningStats.dailyMinutesLast7Days.lastIndex)
                MupaAppleTonalSurface(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        MupaWeeklyBarChart(
                            dayLabels = listeningStats.dailyMinutesLast7Days.map { it.dayLabel },
                            dayMinutes = listeningStats.dailyMinutesLast7Days.map { it.minutes },
                            todayIndex = todayIdx,
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.accountTopTracks(
    listeningStats: ListeningStatsSnapshot,
    onPlayTrack: (List<Track>, Int) -> Unit,
) {
    item(key = "acc_top_tracks") {
        val topList = listeningStats.topTracks.take(3)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MupaAppleSectionHeader(
                title = mupaTr(id = "Sering Kamu Putar", en = "Most Played", zh = "最常播放"),
                subtitle = mupaTr(id = "Berdasarkan riwayat di perangkat ini", en = "Based on history on this device", zh = "基于本机播放记录"),
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                val tracksOnly = topList.map { it.track }
                topList.forEachIndexed { idx, stat ->
                    MupaRankedTrackRow(
                        rank = idx + 1,
                        title = stat.track.title,
                        subtitle = stat.track.artistName,
                        artworkUrl = stat.track.artworkUrl,
                        trailingMeta = "${stat.playCount}×",
                        onClick = { onPlayTrack(tracksOnly, idx) },
                    )
                    if (idx < topList.lastIndex) {
                        MupaHairlineDivider(startIndent = 64.dp)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.accountFavoriteArtists(
    favoriteArtists: List<Artist>,
    onEditFavoriteArtists: () -> Unit,
    onOpenArtist: (Artist) -> Unit,
) {
    item(key = "acc_artists") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MupaAppleSectionHeader(
                title = mupaTr(id = "Artis Disukai", en = "Favorite Artists", zh = "喜爱的歌手"),
                subtitle = mupaTr(
                    id = "Pilihan utama (maks. 8) · Memengaruhi racikan Beranda & radio",
                    en = "Top picks (max 8) · Shapes Home mix & radio",
                    zh = "精选最多 8 位 · 影响首页推荐与电台",
                ),
                actionText = mupaTr(id = "Atur", en = "Edit", zh = "管理"),
                onClick = onEditFavoriteArtists,
            )
            if (favoriteArtists.isEmpty()) {
                Text(
                    text = mupaTr(
                        id = "Belum ada artis disukai terpilih.",
                        en = "No favorite artists selected yet.",
                        zh = "尚未选择喜爱的歌手。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = favoriteArtists,
                        key = { "acc_fav_art_${it.id}" },
                    ) { artist ->
                        Column(
                            modifier = Modifier
                                .width(78.dp)
                                .clip(MupaRadii.ArtworkSmall)
                                .clickable { onOpenArtist(artist) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = artist.artworkUrl,
                                contentDescription = artist.name,
                                size = 68.dp,
                                shape = CircleShape,
                                iconSize = 24.dp,
                            )
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.accountFollowedArtists(
    followedArtists: List<Artist>,
    onOpenArtist: (Artist) -> Unit,
) {
    item(key = "acc_followed_artists") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MupaAppleSectionHeader(
                title = mupaTr(id = "Artis Diikuti", en = "Followed Artists", zh = "关注的歌手"),
                subtitle = if (followedArtists.isEmpty()) {
                    mupaTr(
                        id = "Ketuk Ikuti di halaman Artis · Tanpa batas jumlah",
                        en = "Tap Follow on any artist page · Unlimited",
                        zh = "在歌手页点击关注 · 无数量限制",
                    )
                } else {
                    mupaTr(
                        id = "${followedArtists.size} artis diikuti · Tanpa batas jumlah",
                        en = "${followedArtists.size} artists followed · Unlimited",
                        zh = "已关注 ${followedArtists.size} 位歌手 · 无数量限制",
                    )
                },
            )
            if (followedArtists.isEmpty()) {
                Text(
                    text = mupaTr(
                        id = "Belum ada artis yang kamu ikuti. Buka halaman artis di Pencarian lalu ketuk Ikuti.",
                        en = "You're not following any artists yet. Open an artist in Search and tap Follow.",
                        zh = "尚未关注任何歌手。在搜索中打开歌手页并点击关注。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = followedArtists,
                        key = { "acc_fol_art_${it.id}" },
                    ) { artist ->
                        Column(
                            modifier = Modifier
                                .width(78.dp)
                                .clip(MupaRadii.ArtworkSmall)
                                .clickable { onOpenArtist(artist) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = artist.artworkUrl,
                                contentDescription = artist.name,
                                size = 68.dp,
                                shape = CircleShape,
                                iconSize = 24.dp,
                            )
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.accountShortcuts(
    onOpenSettings: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAttribution: () -> Unit,
) {
    item(key = "acc_quick_shortcuts") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaAppleTonalPill(
                    label = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"),
                    selected = false,
                    leadingIcon = Icons.Rounded.Equalizer,
                    onClick = onOpenEqualizer,
                )
                MupaAppleTonalPill(
                    label = mupaTr(id = "Atribusi & Lisensi", en = "Attribution & Licenses", zh = "致谢与许可"),
                    selected = false,
                    leadingIcon = Icons.Rounded.Gavel,
                    onClick = onOpenAttribution,
                )
            }

            MupaAppleTonalSurface(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_settings_row")
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = mupaTr(id = "Pengaturan Lengkap", en = "All Settings", zh = "全部设置"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = mupaTr(
                                id = "Tampilan, Splash Screen, crossfade, pustaka & cadangan",
                                en = "Appearance, Splash Screen, crossfade, library & backup",
                                zh = "外观、启动页、淡入淡出、音乐库与备份",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                MupaBrandMark(glyphSize = 16.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun EditorialStatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .mupaTactilePress(interaction, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                letterSpacing = (-0.5).sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
