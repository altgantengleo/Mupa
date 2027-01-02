package com.xeno.mupa.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaActionSheet
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaLiquidSlidingPillBar
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSegments
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.MupaSheetRow
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.rememberTextStateFor
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.data.offline.OfflineArtistGrouping

private val ROW_HEIGHT = 40.dp

/** Kepala Pustaka: judul, tambah, dan sumber di baris pertama; cari dan saringan di baris kedua. */
@Composable
internal fun LibraryHeader(
    uiState: LibraryUiState,
    hasContent: Boolean,
    chips: List<LibraryFilterChip>,
    selectedChip: LibraryFilterChip,
    chipScroll: ScrollState,
    isSearching: Boolean,
    query: String,
    endEdge: Dp,
    onSearchingChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onAdd: () -> Unit,
    onSwitchSource: (AudioSourceType) -> Unit,
    onSelectChip: (LibraryFilterChip) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MupaAppleLargeTitle(LocalMupaStrings.current.libraryTitle, Modifier.weight(1f).semantics { heading() })
            MupaGlassIconButton(Icons.Rounded.Add, mupaTr("Buat playlist baru", "Create new playlist", "创建新歌单"), onClick = onAdd, size = 42.dp, iconSize = 21.dp)
            MupaSourceSwitch(activeSource = uiState.activeSource, onSwitch = onSwitchSource)
        }
        if (hasContent) {
            SearchOverFilters(isSearching, query, onSearchingChange, onQueryChange) {
                FilterChips(uiState, chips, selectedChip, chipScroll, endEdge, onSelectChip)
            }
        }
    }
}

/** Tombol cari yang melebar menutupi saringan. Seluruh geraknya di tahap menggambar; tidak ada tata letak yang dihitung ulang. */
@Composable
private fun SearchOverFilters(isOpen: Boolean, query: String, onOpenChange: (Boolean) -> Unit, onQueryChange: (String) -> Unit, filters: @Composable () -> Unit) {
    val amount = animateFloatAsState(if (isOpen) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = 300f), label = "librarySearch")
    val isFieldShown by remember { derivedStateOf { amount.value > 0.01f } }
    Box(Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
        Box(
            Modifier
                .fillMaxHeight()
                .padding(start = ROW_HEIGHT + 8.dp)
                .graphicsLayer { alpha = (1f - amount.value * 1.7f).coerceIn(0f, 1f) }
                .then(if (isOpen) Modifier.clearAndSetSemantics {} else Modifier),
            contentAlignment = Alignment.CenterStart,
        ) { filters() }
        Row(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    clip = true
                    shape = GrowingPill(amount.value.coerceIn(0f, 1f))
                }
                .background(mupaAppleTonalFill(strong = true))
                // Saringan di bawahnya tidak ikut tersentuh.
                .pointerInput(Unit) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = mupaTr("Cari di pustaka", "Search library", "搜索曲库")
            Box(
                Modifier
                    .size(ROW_HEIGHT)
                    .then(if (isOpen) Modifier else Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = { onOpenChange(true) })),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = label.takeIf { !isOpen }, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
            }
            if (isOpen || isFieldShown) {
                SearchField(query, onQueryChange, Modifier.weight(1f))
                IconButton(onClick = { onOpenChange(false) }, modifier = Modifier.size(ROW_HEIGHT)) {
                    Icon(Icons.Rounded.Close, mupaTr("Tutup pencarian", "Close search", "关闭搜索"), Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier) {
    val state = rememberTextStateFor(query, onQueryChange)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        state = state,
        modifier = modifier.focusRequester(focus).testTag("library_search_field"),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { keyboard?.hide() },
        decorator = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (state.text.isEmpty()) {
                    Text(
                        LocalMupaStrings.current.libraryInlineSearchPlaceholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

/** Kapsul yang tumbuh dari tombol bulat di kiri sampai selebar barisnya. */
private class GrowingPill(private val amount: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = size.height + (size.width - size.height) * amount
        return Outline.Rounded(RoundRect(Rect(0f, 0f, width, size.height), CornerRadius(size.height / 2)))
    }
}

@Composable
private fun FilterChips(
    uiState: LibraryUiState,
    chips: List<LibraryFilterChip>,
    selected: LibraryFilterChip,
    scroll: ScrollState,
    endEdge: Dp,
    onSelect: (LibraryFilterChip) -> Unit,
) {
    val folders = uiState.connectedFolders.size +
        if (uiState.localTracksByFolder[OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY]?.isNotEmpty() == true) 1 else 0
    MupaLiquidSlidingPillBar(
        items = chips,
        selectedItem = selected,
        labelOf = { chip ->
            val name = chip.localizedLabel()
            when {
                chip == LibraryFilterChip.DOWNLOADS && uiState.activeDownloads.isNotEmpty() -> "$name · ↓${uiState.activeDownloads.size}"
                chip == LibraryFilterChip.DOWNLOADS && uiState.offlineTracks.isNotEmpty() -> "$name (${uiState.offlineTracks.size})"
                chip == LibraryFilterChip.FOLDERS && folders > 0 -> "$name ($folders)"
                else -> name
            }
        },
        onSelect = onSelect,
        scrollState = scroll,
        endSpacerDp = endEdge,
        revealSelection = true,
        // Deretannya lewat sampai tepi layar, bukan berhenti di jarak tepi halaman.
        modifier = Modifier.layout { measurable, constraints ->
            val edge = endEdge.roundToPx()
            val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + edge, maxWidth = constraints.maxWidth + edge))
            layout(constraints.maxWidth, placeable.height) { placeable.place(0, 0) }
        }.graphicsLayer { compositingStrategy = if (scroll.value > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
            drawContent()
            // Yang sudah lewat di kiri melebur sebelum sampai ke tombol cari.
            val fade = minOf(scroll.value.toFloat(), 22.dp.toPx())
            if (fade > 0f) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, endX = fade), size = Size(fade, size.height), blendMode = BlendMode.DstIn)
        },
    )
}

/** Judul bagian teratas sebuah tab, dengan tombol urutkan. Titik aksen berarti daftarnya sedang disaring. */
@Composable
internal fun LibrarySortHead(title: String, isFiltered: Boolean, onSort: () -> Unit, onOpen: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
                .heightIn(min = 44.dp)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MupaAppleCleanTokens.SectionTitleStyle, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onOpen != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
            }
        }
        LibrarySortButton(isFiltered, onSort)
    }
}

@Composable
internal fun LibrarySortButton(isFiltered: Boolean, onClick: () -> Unit) {
    MupaGlassIconButton(Icons.Rounded.Tune, mupaTr("Urutkan dan tampilan", "Sort and view", "排序与视图"), onClick = onClick, active = isFiltered)
}

/** [isGrid] atau [favoritesOnly] kosong berarti pilihan itu tidak berpengaruh di tempat lembar ini dibuka, jadi tidak ditawarkan. */
@Composable
internal fun LibrarySortSheet(
    sort: LibrarySort,
    isGrid: Boolean?,
    favoritesOnly: Boolean?,
    onSort: (LibrarySort) -> Unit,
    onToggleGrid: () -> Unit,
    onFavoritesOnly: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    MupaActionSheet(mupaTr("Urutkan & tampilan", "Sort & view", "排序与视图"), onDismiss) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MupaSegments(
                options = LibrarySort.entries.map { if (it == LibrarySort.MOST_PLAYED) mupaTr("Tersering", "Top", "最常听") else it.localizedLabel() },
                selectedIndex = sort.ordinal,
                onSelect = { onSort(LibrarySort.entries[it]) },
            )
            if (isGrid != null) {
                MupaSegments(
                    options = listOf(mupaTr("Daftar", "List", "列表"), mupaTr("Petak", "Grid", "网格")),
                    selectedIndex = if (isGrid) 1 else 0,
                    onSelect = { if ((it == 1) != isGrid) onToggleGrid() },
                )
            }
            if (favoritesOnly != null) {
                MupaSettingRow(mupaTr("Hanya favorit", "Favorites only", "仅看收藏"), null, favoritesOnly, onFavoritesOnly)
            }
        }
    }
}

@Composable
internal fun NewPlaylistSheet(
    showsSpotify: Boolean,
    onCreate: (String) -> Unit,
    onCreateSmart: () -> Unit,
    onImportSpotify: () -> Unit,
    onImportLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    MupaActionSheet(mupaTr("Playlist Baru", "New Playlist", "新建歌单"), onDismiss) { close ->
        var name by rememberSaveable { mutableStateOf("") }
        val create = { if (name.isNotBlank()) close { onCreate(name.trim()) } }
        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MupaTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = mupaTr("Nama playlist", "Playlist name", "歌单名称"),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onSubmit = create,
            )
            MupaPrimaryButton(mupaTr("Buat", "Create", "创建"), create, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
        }
        MupaSheetRow(
            Icons.Rounded.AutoAwesome,
            mupaTr("Playlist Pintar", "Smart Playlist", "智能歌单"),
            { close(onCreateSmart) },
            detail = mupaTr("Terisi sendiri dari syarat pilihanmu", "Fills itself from rules you pick", "按你设定的条件自动填充"),
        )
        if (showsSpotify) {
            MupaSheetRow(
                Icons.Rounded.CloudSync,
                mupaTr("Impor dari Spotify", "Import from Spotify", "从 Spotify 导入"),
                { close(onImportSpotify) },
                detail = mupaTr("Playlist dan lagu yang disukai", "Playlists and liked songs", "歌单和喜欢的歌曲"),
                iconColor = Color(0xFF34D399),
            )
        }
        MupaSheetRow(
            Icons.Rounded.Link,
            mupaTr("Impor dari tautan", "Import from a link", "从链接导入"),
            { close(onImportLink) },
            detail = "Spotify, Apple Music, Deezer, YouTube Music, SoundCloud",
        )
    }
}

/**
 * Tepi atas daftar melebur di bawah kepala Pustaka. Hanya pita tipis di atas yang digambar lewat lapisan terpisah, bukan
 * seluruh daftar, dan di posisi paling atas tidak ada yang dipudarkan.
 */
internal fun Modifier.meltsAtTop(list: LazyListState, height: Dp = 26.dp): Modifier = drawWithContent {
    val band = height.toPx()
    val amount = if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / band).coerceIn(0f, 1f)
    if (amount == 0f) {
        drawContent()
        return@drawWithContent
    }
    clipRect(top = band) { this@drawWithContent.drawContent() }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, band), Paint())
        clipRect(bottom = band) { this@drawWithContent.drawContent() }
        drawRect(
            Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - amount), 1f to Color.Black, endY = band),
            size = Size(size.width, band),
            blendMode = BlendMode.DstIn,
        )
        canvas.restore()
    }
}
