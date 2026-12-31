package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.PlusJakartaSansFontFamily
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE

/**
 * Single source of truth untuk bahasa desain Mupa v8.3.0:
 * **iOS 26 / Apple Music Ultra-Clean** (borderless, hairline inset 0.5.dp,
 * blok tonal lembut 5–7%, kapsul kaca bening specular, Large Titles & heading editorial).
 */
object MupaAppleCleanTokens {
    val HairlineWidth: Dp = 0.5.dp
    const val HairlineAlpha: Float = 0.09f
    const val TonalSurfaceAlpha: Float = 0.065f
    const val TonalSurfaceOledAlpha: Float = 0.085f
    const val TonalSurfaceStrongAlpha: Float = 0.115f

    val ShelfArtworkSize: Dp = 158.dp
    val ShelfArtworkShape: Shape = RoundedCornerShape(14.dp)
    val RowArtworkShape: Shape = RoundedCornerShape(8.dp)
    val DetailArtworkSize: Dp = 232.dp
    val DetailArtworkShape: Shape = RoundedCornerShape(16.dp)
    val TonalCardShape: Shape = RoundedCornerShape(18.dp)
    val ActionPillShape: Shape = RoundedCornerShape(14.dp)

    val LargeTitleStyle = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.9).sp,
    )

    val SectionTitleStyle = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp,
    )

    val CategoryRowTitleStyle = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    )
}

/** Warna isi blok tonal lembut borderless (adaptif OLED). */
@Composable
fun mupaAppleTonalFill(strong: Boolean = false): Color {
    val isOled = LocalMupaAppearance.current.isOledMode
    val alpha = when {
        strong -> MupaAppleCleanTokens.TonalSurfaceStrongAlpha
        isOled -> MupaAppleCleanTokens.TonalSurfaceOledAlpha
        else -> MupaAppleCleanTokens.TonalSurfaceAlpha
    }
    return MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
}

/** Hairline divider horizontal sangat tipis `0.5.dp` dengan dukungan inset sejajar teks. */
@Composable
fun MupaHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
    endIndent: Dp = 0.dp,
    color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = MupaAppleCleanTokens.HairlineAlpha),
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(MupaAppleCleanTokens.HairlineWidth)
            .background(color),
    )
}

/** Garis pemisah vertikal editorial `0.5.dp` (mis. untuk baris statistik 1-baris Akun). */
@Composable
fun MupaVerticalHairline(
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
) {
    Box(
        modifier = modifier
            .width(MupaAppleCleanTokens.HairlineWidth)
            .height(height)
            .background(color),
    )
}

/** iOS Large Title `34.sp Bold` dengan tracking ketat dan subjudul opsional. */
@Composable
fun MupaAppleLargeTitle(
    text: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = text,
            style = MupaAppleCleanTokens.LargeTitleStyle,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Heading seksi editorial `22.sp Bold` ala Apple Music dengan chevron `>` opsional. */
@Composable
fun MupaAppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showChevron: Boolean = false,
    actionText: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val rowMod = if (onClick != null && actionText == null) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    } else {
        modifier.fillMaxWidth()
    }
    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MupaAppleCleanTokens.SectionTitleStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showChevron) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actionText != null && onClick != null) {
            MupaTextButton(text = actionText, onClick = onClick)
        }
    }
}

/**
 * Kapsul **Soft Glass** borderless iOS 26 (zero-border outline; isian satin vertikal halus
 * yang tetap terbaca di atas hero gelap maupun latar biasa).
 */
@Composable
fun MupaAppleGlassPill(
    modifier: Modifier = Modifier,
    onDarkOverlay: Boolean = false,
    accentFill: Color? = null,
    minHeight: Dp = 38.dp,
    horizontalPadding: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val onSurface = MaterialTheme.colorScheme.onSurface
    val fillTop = when {
        accentFill != null -> accentFill.copy(alpha = 0.96f)
        onDarkOverlay -> Color.White.copy(alpha = 0.22f)
        else -> onSurface.copy(alpha = 0.095f)
    }
    val fillBottom = when {
        accentFill != null -> accentFill.copy(alpha = 0.86f)
        onDarkOverlay -> Color.White.copy(alpha = 0.11f)
        else -> onSurface.copy(alpha = 0.055f)
    }

    val clickableMod = if (onClick != null) {
        Modifier
            .mupaTactilePress(interaction, pressedScale = 0.955f)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(CircleShape)
            .drawBehind {
                val r = size.height / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(fillTop, fillBottom)),
                    cornerRadius = CornerRadius(r, r),
                )
            }
            .then(clickableMod)
            .padding(horizontal = horizontalPadding, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        content = content,
    )
}

/**
 * Tombol ikon melingkar **Soft Glass** borderless iOS 26 (`Box` + `CircleShape`, bukan `IconButton` M3 agar rapi di header padat).
 */
@Composable
fun MupaGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    onDarkOverlay: Boolean = false,
    active: Boolean = false,
    tint: Color = when {
        active -> MupaPalette.LogoCharcoal
        onDarkOverlay -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    },
) {
    val interaction = remember { MutableInteractionSource() }
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val fillTop by animateColorAsState(
        targetValue = when {
            active -> primary
            onDarkOverlay -> Color.White.copy(alpha = 0.22f)
            else -> onSurface.copy(alpha = 0.095f)
        },
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "glassIconFillTop",
    )
    val fillBottom by animateColorAsState(
        targetValue = when {
            active -> primary.copy(alpha = 0.88f)
            onDarkOverlay -> Color.White.copy(alpha = 0.11f)
            else -> onSurface.copy(alpha = 0.055f)
        },
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "glassIconFillBottom",
    )

    Box(
        modifier = modifier
            .size(size)
            .mupaTactilePress(interaction, pressedScale = 0.93f)
            .clip(CircleShape)
            .drawBehind {
                val r = size.toPx() / 2f
                drawCircle(
                    brush = Brush.verticalGradient(listOf(fillTop, fillBottom)),
                    radius = r,
                )
            }
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Pil chip tonal borderless iOS 26 (untuk mood Beranda & filter 1-baris Cari). */
@Composable
fun MupaAppleTonalPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    val unselectedBg = mupaAppleTonalFill()
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else unselectedBg,
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "applePillBg_$label",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
        label = "applePillFg_$label",
    )
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .mupaTactilePress(interaction, pressedScale = 0.955f)
            .clip(CircleShape)
            .background(bg)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Checkbox,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

/** Kontainer blok tonal borderless lembut iOS 26 (tanpa outline `1.dp` kasar). */
@Composable
fun MupaAppleTonalSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MupaAppleCleanTokens.TonalCardShape,
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(mupaAppleTonalFill(strong = strong)),
        content = content,
    )
}

/**
 * Baris kategori vertikal Pure Apple Music Library:
 * Ikon aksen `24.dp` + label `18.sp Medium` + angka hitungan tabular halus + chevron `>` + inset hairline `0.5.dp`.
 */
@Composable
fun MupaAppleLibraryCategoryRow(
    icon: ImageVector,
    title: String,
    count: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    iconTint: Color = MaterialTheme.colorScheme.primary,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .mupaTactilePress(interaction, pressedScale = 0.988f)
                .clickable(
                    interactionSource = interaction,
                    indication = androidx.compose.foundation.LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = title,
                style = MupaAppleCleanTokens.CategoryRowTitleStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (count != null && count > 0) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                modifier = Modifier.size(20.dp),
            )
        }
        if (showDivider) {
            MupaHairlineDivider(startIndent = 38.dp)
        }
    }
}

/**
 * Compatibility modifier (v8.3.0): hold flash / gel-squish caustic dihapus
 * agar kartu & tombol tetap tenang tanpa kilatan putih saat ditekan atau ditahan.
 */
@Composable
fun Modifier.mupaInteractiveLiquidTouch(
    enabled: Boolean = true,
    causticColor: Color = Color.White,
): Modifier {
    @Suppress("UNUSED_EXPRESSION")
    enabled
    @Suppress("UNUSED_EXPRESSION")
    causticColor
    return this
}

/**
 * Kapsul **Soft Glass** borderless berbasis [MupaGlassSurface] (tanpa double-border putih)
 * dengan smoked-glass satin backing & tactile press bersih (`mupaTactilePress`).
 */
@Composable
fun MupaRealGlassPill(
    modifier: Modifier = Modifier,
    minHeight: Dp = 44.dp,
    horizontalPadding: Dp = 18.dp,
    interactive: Boolean = true,
    smokedTintAlpha: Float = 0.46f,
    accentGlowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val clickMod = if (onClick != null) {
        Modifier
            .then(
                if (interactive) {
                    Modifier.mupaTactilePress(interaction, pressedScale = 0.955f)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
    } else {
        Modifier
    }
    MupaGlassSurface(
        modifier = modifier
            .heightIn(min = minHeight)
            .then(clickMod),
        shape = CircleShape,
        cornerRadiusDp = minHeight / 2f,
        interactive = interactive,
        showBorder = false,
    ) {
        // Smoked-glass satin backing borderless agar teks/ikon selalu kontras di atas hero terang maupun gelap
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val topTint = if (accentGlowColor != null) {
                        accentGlowColor.copy(alpha = (smokedTintAlpha * 0.62f).coerceIn(0f, 0.85f))
                    } else {
                        Color(0xFF0C1018).copy(alpha = (smokedTintAlpha * 0.86f).coerceIn(0f, 0.85f))
                    }
                    val bottomTint = Color(0xFF07090F).copy(alpha = smokedTintAlpha.coerceIn(0f, 0.88f))
                    drawRect(brush = Brush.verticalGradient(listOf(topTint, bottomTint)))
                },
        )
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = horizontalPadding, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/**
 * Tombol ikon bundar **Soft Glass** borderless berbasis [MupaGlassSurface] (tanpa double-border putih)
 * dengan smoked-glass jewel veil & tactile press bersih (`mupaTactilePress`).
 */
@Composable
fun MupaRealGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    smokedTintAlpha: Float = 0.40f,
    accentGlowColor: Color? = null,
    tint: Color = Color.White,
) {
    val interaction = remember { MutableInteractionSource() }
    MupaGlassSurface(
        modifier = modifier
            .size(size)
            .mupaTactilePress(interaction, pressedScale = 0.955f)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        shape = CircleShape,
        cornerRadiusDp = size / 2f,
        interactive = true,
        showBorder = false,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val topTint = if (accentGlowColor != null) {
                        accentGlowColor.copy(alpha = (smokedTintAlpha * 0.68f).coerceIn(0f, 0.85f))
                    } else {
                        Color(0xFF0C1018).copy(alpha = (smokedTintAlpha * 0.84f).coerceIn(0f, 0.85f))
                    }
                    val bottomTint = Color(0xFF07090F).copy(alpha = smokedTintAlpha.coerceIn(0f, 0.88f))
                    drawRect(brush = Brush.verticalGradient(listOf(topTint, bottomTint)))
                },
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .align(Alignment.Center)
                .size(iconSize),
        )
    }
}

/**
 * Tombol aksi lebar penuh sejajar gaya Apple Music Detail (`Putar` & `Acak`).
 */
@Composable
fun MupaAppleActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filledPrimary: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val bg = if (filledPrimary) MaterialTheme.colorScheme.primary else mupaAppleTonalFill(strong = true)
    val fg = if (filledPrimary) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .height(48.dp)
            .mupaTactilePress(interaction, pressedScale = 0.965f)
            .clip(MupaAppleCleanTokens.ActionPillShape)
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Bar chip horizontal dengan **Shared Sliding Liquid Pill** (iOS 26 / M3 Expressive):
 * Satu kapsul aksen cair meluncur & memanjang halus mengikuti arah perpindahan chip aktif
 * lewat dua tepi berpegas berbeda ([MupaMotion.liquidEdgeSpring]) di draw-phase (`drawBehind`).
 */
@Composable
fun <T> MupaLiquidSlidingPillBar(
    items: List<T>,
    selectedItem: T,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    leadingIconOf: ((T) -> ImageVector?)? = null,
    scrollState: ScrollState = rememberScrollState(),
    trailingFadeDp: Dp = 0.dp,
    startSpacerDp: Dp = 0.dp,
    endSpacerDp: Dp = 0.dp,
    horizontalSpacing: Dp = 8.dp,
    initialPillX: Float = -1f,
    initialPillWidth: Float = 0f,
    isActive: Boolean = true,
    revealSelection: Boolean = false,
    onPillBoundsSettled: ((Float, Float) -> Unit)? = null,
) {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowLiquidPhysics = !appearance.isPerformanceMode && !isThermalSaver
    val primary = MaterialTheme.colorScheme.primary
    val unselectedBg = mupaAppleTonalFill()
    val unselectedFg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    val selectedFg = MupaPalette.LogoCharcoal
    val boundsMap = remember { mutableStateMapOf<T, Pair<Float, Float>>() }
    val startEdge = remember { Animatable(initialPillX) }
    val endEdge = remember { Animatable(initialPillX + initialPillWidth) }
    val targetBounds = boundsMap[selectedItem]
    // Pilihan di luar daftar, misalnya EQ yang diatur sendiri: tidak ada kapsul yang tertinggal.
    val hasSelection = selectedItem in items

    LaunchedEffect(selectedItem, targetBounds, isActive) {
        if (!isActive) return@LaunchedEffect
        val (tx, tw) = targetBounds ?: return@LaunchedEffect
        if (tw <= 0f) return@LaunchedEffect
        if (startEdge.value < 0f || endEdge.value <= startEdge.value || !allowLiquidPhysics) {
            startEdge.snapTo(tx)
            endEdge.snapTo(tx + tw)
        } else if (kotlin.math.abs(startEdge.value - tx) > 0.5f || kotlin.math.abs(endEdge.value - tx - tw) > 0.5f) {
            val movingForward = tx > startEdge.value
            coroutineScope {
                launch { startEdge.animateTo(tx, animationSpec = MupaMotion.liquidEdgeSpring(leading = !movingForward)) }
                launch { endEdge.animateTo(tx + tw, animationSpec = MupaMotion.liquidEdgeSpring(leading = movingForward)) }
            }
        }
        onPillBoundsSettled?.invoke(tx, tw)
    }

    // Pilihan di luar layar digulir masuk: langsung saat dibuka, meluncur saat pilihannya berganti.
    var revealed by remember { mutableStateOf(false) }
    val revealMargin = with(LocalDensity.current) { 40.dp.toPx() }
    LaunchedEffect(revealSelection, selectedItem, targetBounds, scrollState.maxValue, scrollState.viewportSize) {
        val (x, w) = targetBounds ?: return@LaunchedEffect
        val view = scrollState.viewportSize
        if (!revealSelection || !hasSelection || view <= 0 || scrollState.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val glide = revealed && allowLiquidPhysics
        revealed = true
        val goal = when {
            x - revealMargin < scrollState.value -> x - revealMargin
            x + w + revealMargin > scrollState.value + view -> x + w + revealMargin - view
            else -> return@LaunchedEffect
        }.toInt().coerceIn(0, scrollState.maxValue)
        if (glide) scrollState.animateScrollTo(goal) else scrollState.scrollTo(goal)
    }

    val hasLivePill = hasSelection && startEdge.value >= 0f && endEdge.value - startEdge.value > 1f
    val livePillX = if (hasLivePill) startEdge.value else targetBounds?.first ?: -1f
    val livePillW = if (hasLivePill) endEdge.value - startEdge.value else targetBounds?.second ?: 0f

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .drawBehind {
                    val h = size.height
                    if (h <= 1f) return@drawBehind
                    val baseR = h / 2f
                    // Layer 1: Gambar seluruh latar chip tonal (unselectedBg) di bawah kapsul aksen
                    // agar tidak pernah menutupi kapsul yang sedang meluncur dan tidak pernah blink saat diketuk!
                    for ((key, b) in boundsMap) {
                        val (cx, cw) = b
                        if (cw > 1f && key in items) {
                            drawRoundRect(
                                color = unselectedBg,
                                topLeft = Offset(cx, 0f),
                                size = Size(cw, h),
                                cornerRadius = CornerRadius(baseR, baseR),
                            )
                        }
                    }
                    // Layer 2: Gambar kapsul aksen cair di ATAS latar tonal chip & di BAWAH teks/ikon
                    val isLive = hasSelection && startEdge.value >= 0f && endEdge.value - startEdge.value > 1f
                    val drawX = if (isLive) startEdge.value else (targetBounds?.first ?: -1f)
                    val drawW = if (isLive) endEdge.value - startEdge.value else (targetBounds?.second ?: 0f)
                    if (drawX >= 0f && drawW > 1f) {
                        // Volume cairan tetap: makin memanjang, makin tipis (maks 12%).
                        val stretch = drawW / (targetBounds?.second ?: drawW).coerceAtLeast(1f) - 1f
                        val squashY = h * 0.5f * (stretch * 0.16f).coerceIn(0f, 0.12f)
                        val drawH = (h - squashY * 2f).coerceAtLeast(2f)
                        val r = drawH / 2f
                        drawRoundRect(
                            color = primary,
                            topLeft = Offset(drawX, squashY),
                            size = Size(drawW, drawH),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (startSpacerDp > 0.dp) Spacer(modifier = Modifier.width(startSpacerDp))
            items.forEach { item ->
                val isSelected = item == selectedItem
                val label = labelOf(item)
                val icon = leadingIconOf?.invoke(item)
                val interaction = remember(item) { MutableInteractionSource() }
                val itemBounds = boundsMap[item]
                // Sinkronkan warna teks/ikon langsung dengan overlap fisik kapsul aksen (0 dark-on-dark blink!)
                val overlapFraction = if (itemBounds != null && itemBounds.second > 1f && livePillW > 1f && livePillX >= 0f) {
                    val chipStart = itemBounds.first
                    val chipEnd = chipStart + itemBounds.second
                    val pillStart = livePillX
                    val pillEnd = pillStart + livePillW
                    val inter = (kotlin.math.min(chipEnd, pillEnd) - kotlin.math.max(chipStart, pillStart)).coerceAtLeast(0f)
                    (inter / itemBounds.second).coerceIn(0f, 1f)
                } else if (isSelected) {
                    1f
                } else {
                    0f
                }
                val fg = androidx.compose.ui.graphics.lerp(unselectedFg, selectedFg, overlapFraction)
                // Fallback background hanya pada Frame-0 pra-layout sebelum onGloballyPositioned mengisi boundsMap
                val preMeasureFallbackBg = when {
                    itemBounds != null -> Color.Transparent
                    isSelected -> primary
                    else -> unselectedBg
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .onGloballyPositioned { coords ->
                            val newX = coords.positionInParent().x
                            val newW = coords.size.width.toFloat()
                            val prev = boundsMap[item]
                            if (prev == null || kotlin.math.abs(prev.first - newX) > 1f || kotlin.math.abs(prev.second - newW) > 1f) {
                                boundsMap[item] = newX to newW
                            }
                        }
                        .mupaTactilePress(interaction, pressedScale = 0.95f)
                        .clip(CircleShape)
                        .background(preMeasureFallbackBg)
                        .semantics { selected = isSelected }
                        .clickable(
                            interactionSource = interaction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            role = Role.Checkbox,
                            onClick = { onSelect(item) },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    // Gunakan FontWeight.SemiBold konstan agar lebar chip tidak melompat saat berganti tab (anti layout-jitter!)
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
            if (endSpacerDp > 0.dp) {
                Spacer(modifier = Modifier.width(endSpacerDp))
            }
        }
    }
}

/**
 * Smart 120Hz Horizontal Shelf Micro-Parallax & Edge Breathing (100% draw-phase `graphicsLayer`, 0 rekomposisi):
 * Kartu di `LazyRow` (`Baru Diputar`, `Daily Mix`, `Playlist`) bernapas halus saat mendekati tepi layar,
 * dan otomatis nonaktif tanpa overhead saat Mode Performa / Thermal Saver aktif.
 */
@Composable
fun Modifier.mupaHorizontalShelfItemMotion(
    listState: LazyListState,
    itemKey: Any,
): Modifier {
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    if (appearance.isPerformanceMode || isThermalSaver) return this
    return this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val viewportW = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
        if (viewportW <= 1f) return@graphicsLayer
        val info = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey } ?: return@graphicsLayer
        val itemCenter = info.offset + info.size * 0.5f
        val vpCenter = layoutInfo.viewportStartOffset + viewportW * 0.5f
        val normDist = ((itemCenter - vpCenter) / (viewportW * 0.58f)).coerceIn(-1.2f, 1.2f)
        val edgeAmt = ((kotlin.math.abs(normDist) - 0.55f) / 0.65f).coerceIn(0f, 1f)
        val smoothEdge = edgeAmt * edgeAmt * (3f - 2f * edgeAmt)
        val s = 1f - smoothEdge * 0.042f
        scaleX = s
        scaleY = s
        alpha = 1f - smoothEdge * 0.14f
        translationX = -normDist * smoothEdge * 5f
    }
}
