@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.xeno.mupa.ui.screens
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleGlassPill
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.streaming.aggregator.SearchSmartFilter

internal fun LazyListScope.searchHeader(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSelectScope: (SearchScope) -> Unit,
    onSelectSmartFilter: (SearchSmartFilter) -> Unit,
    onOpenRegionPicker: () -> Unit,
    onOpenSongRecognition: () -> Unit,
    onToggleSource: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSwitchSource: ((AudioSourceType) -> Unit)?,
    rawUiState: SearchUiState,
    liveSuggestions: List<String>,
    showLiveSuggestions: Boolean,
    onDismissSuggestions: () -> Unit,
) {
    item(key = "search_header", contentType = "search_header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MupaAppleLargeTitle(
                text = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.searchTitle,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (uiState.source == AudioSourceType.STREAMING) {
                    MupaAppleGlassPill(
                        minHeight = 36.dp,
                        horizontalPadding = 11.dp,
                        onClick = onOpenRegionPicker,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = mupaTr(id = "Wilayah pencarian", en = "Search region", zh = "搜索地区"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = uiState.searchRegion.shortBadge,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                MupaSourceSwitch(
                    activeSource = uiState.source,
                    onSwitch = { target ->
                        if (onSwitchSource != null) {
                            onSwitchSource(target)
                        } else if (target != uiState.source) {
                            onToggleSource()
                        }
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SearchInputPill(
                value = uiState.query,
                placeholder = if (uiState.source == AudioSourceType.LOCAL) {
                    com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.searchPlaceholderLocal
                } else {
                    com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.searchPlaceholderStreaming
                },
                onValueChange = onQueryChange,
                onSubmit = { onSubmitQuery(uiState.query) },
                modifier = Modifier.weight(1f),
            )
            MupaGlassIconButton(
                icon = Icons.Rounded.GraphicEq,
                contentDescription = mupaTr(id = "Kenali lagu di sekitar", en = "Identify nearby song", zh = "听歌识曲"),
                onClick = onOpenSongRecognition,
                size = 48.dp,
                iconSize = 22.dp,
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        // Strip saran kata kunci live (autocomplete instan, borderless tonal)
        AnimatedVisibility(
            visible = showLiveSuggestions,
            enter = expandVertically(
                animationSpec = MupaMotion.emphasizedTween(220),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = MupaMotion.standardTween(160)),
            exit = shrinkVertically(
                animationSpec = MupaMotion.emphasizedTween(180),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = MupaMotion.standardTween(120)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    items(
                        items = liveSuggestions,
                        key = { "live_sug_$it" },
                    ) { suggestion ->
                        val isRecent = rawUiState.recentQueries.any { it.equals(suggestion, ignoreCase = true) }
                        Row(
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(mupaAppleTonalFill())
                                .clickable { onSubmitQuery(suggestion) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (isRecent) Icons.Rounded.History else Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (isRecent) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDismissSuggestions,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = mupaTr(id = "Tutup saran pencarian", en = "Dismiss search suggestions", zh = "关闭搜索建议"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // 1 baris filter kompak: sembunyikan saat idle (query kosong), muncul halus saat mengetik/mencari
        AnimatedVisibility(
            visible = rawUiState.query.isNotBlank(),
            enter = expandVertically(
                animationSpec = MupaMotion.emphasizedTween(220),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = MupaMotion.standardTween(160)),
            exit = shrinkVertically(
                animationSpec = MupaMotion.emphasizedTween(180),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = MupaMotion.standardTween(120)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaChipRow(modifier = Modifier.weight(1f)) {
                    SearchScope.entries.forEach { scope ->
                        MupaAppleTonalPill(
                            label = scope.localizedLabel(),
                            selected = uiState.activeScope == scope,
                            onClick = { onSelectScope(scope) },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = rawUiState.source == AudioSourceType.STREAMING,
                    enter = fadeIn(animationSpec = MupaMotion.standardTween(160)),
                    exit = fadeOut(animationSpec = MupaMotion.standardTween(120)),
                ) {
                    val nextFilter = when (rawUiState.smartFilter) {
                        SearchSmartFilter.OFFICIAL_CLEAN -> SearchSmartFilter.ALL_VERSIONS
                        SearchSmartFilter.ALL_VERSIONS -> SearchSmartFilter.REMIX_LIVE
                        SearchSmartFilter.REMIX_LIVE -> SearchSmartFilter.OFFICIAL_CLEAN
                    }
                    val isNonDefaultFilter = rawUiState.smartFilter != SearchSmartFilter.OFFICIAL_CLEAN
                    MupaAppleGlassPill(
                        minHeight = 36.dp,
                        horizontalPadding = 11.dp,
                        accentFill = if (isNonDefaultFilter) MaterialTheme.colorScheme.primary else null,
                        onClick = { onSelectSmartFilter(nextFilter) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = mupaTr(
                                id = "Ganti mode saringan pencarian",
                                en = "Cycle search filter mode",
                                zh = "切换搜索筛选模式",
                            ),
                            tint = if (isNonDefaultFilter) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = rawUiState.smartFilter.compactLabel(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isNonDefaultFilter) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun SearchRegion.localizedDisplayName(): String = when (this) {
    SearchRegion.INDONESIA -> mupaTr(id = "Indonesia", en = "Indonesia", zh = "印度尼西亚")
    SearchRegion.GLOBAL -> mupaTr(id = "Global", en = "Global", zh = "全球")
    SearchRegion.CHINA -> mupaTr(id = "China", en = "China", zh = "中国")
    SearchRegion.JAPAN -> mupaTr(id = "Jepang", en = "Japan", zh = "日本")
    SearchRegion.KOREA -> mupaTr(id = "Korea", en = "Korea", zh = "韩国")
    SearchRegion.UNITED_STATES -> mupaTr(id = "Amerika Serikat", en = "United States", zh = "美国")
    SearchRegion.UNITED_KINGDOM -> mupaTr(id = "Inggris", en = "United Kingdom", zh = "英国")
    SearchRegion.MALAYSIA -> mupaTr(id = "Malaysia", en = "Malaysia", zh = "马来西亚")
    SearchRegion.INDIA -> mupaTr(id = "India", en = "India", zh = "印度")
}

@Composable
internal fun SearchScope.localizedLabel(): String = when (this) {
    SearchScope.ALL -> mupaTr(id = "Semua", en = "All", zh = "全部")
    SearchScope.SONGS -> mupaTr(id = "Lagu", en = "Songs", zh = "歌曲")
    SearchScope.ALBUMS -> mupaTr(id = "Album", en = "Albums", zh = "专辑")
    SearchScope.PLAYLISTS -> mupaTr(id = "Playlist", en = "Playlists", zh = "歌单")
    SearchScope.ARTISTS -> mupaTr(id = "Artis", en = "Artists", zh = "艺人")
}

@Composable
internal fun SearchSmartFilter.localizedLabel(): String = when (this) {
    SearchSmartFilter.OFFICIAL_CLEAN -> mupaTr(id = "Cerdas · Resmi", en = "Smart · Official", zh = "智能 · 官方")
    SearchSmartFilter.ALL_VERSIONS -> mupaTr(id = "Semua Versi", en = "All Versions", zh = "全部版本")
    SearchSmartFilter.REMIX_LIVE -> mupaTr(id = "Remix & Live", en = "Remix & Live", zh = "Remix 与现场")
}

@Composable
internal fun SearchSmartFilter.compactLabel(): String = when (this) {
    SearchSmartFilter.OFFICIAL_CLEAN -> mupaTr(id = "Resmi", en = "Official", zh = "官方")
    SearchSmartFilter.ALL_VERSIONS -> mupaTr(id = "Semua Versi", en = "All Versions", zh = "全部版本")
    SearchSmartFilter.REMIX_LIVE -> mupaTr(id = "Remix & Live", en = "Remix & Live", zh = "Remix/现场")
}

@Composable
internal fun SearchInputPill(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        modifier = modifier,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        decorationBox = { inner ->
            val pillFill = mupaAppleTonalFill(strong = true)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = pillFill,
                            cornerRadius = CornerRadius(r, r),
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.03f),
                                ),
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 0.6.dp.toPx()),
                        )
                    }
                    .padding(start = 16.dp, end = if (value.isNotEmpty()) 4.dp else 16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = mupaTr(id = "Hapus kata kunci", en = "Clear query", zh = "清除关键词"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}
