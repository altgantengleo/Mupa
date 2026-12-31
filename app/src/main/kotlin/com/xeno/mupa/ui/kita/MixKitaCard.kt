package com.xeno.mupa.ui.kita

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.theme.mupaTr

/** Kartu terakhir di rak Daily Mix: dua lingkaran yang saling menutupi. */
@Composable
internal fun MixKitaCard(onClick: () -> Unit) {
    Box(
        Modifier
            .width(168.dp)
            .height(206.dp)
            .clip(MupaAppleCleanTokens.ShelfArtworkShape)
            .background(Color(0xFF17161B))
            .drawBehind {
                val radius = size.width * .27f
                drawCircle(MineColor, radius, Offset(size.width * .37f, size.height * .33f))
                drawCircle(TheirsColor, radius, Offset(size.width * .63f, size.height * .33f), blendMode = BlendMode.Screen)
            }
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("mix_kita_card"),
    ) {
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Mix Kita", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
            Text(
                mupaTr("Gabungkan seleramu dengan teman", "Combine your taste with a friend", "与朋友融合口味"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = .8f),
            )
        }
    }
}
