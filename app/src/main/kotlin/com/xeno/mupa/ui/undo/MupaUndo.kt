package com.xeno.mupa.ui.undo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.theme.mupaTr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Tawaran membatalkan penghapusan terakhir. Yang baru menggantikan yang lama. */
object MupaUndo {
    const val SHOWN_MS = 5_000L

    class Offer internal constructor(val message: String, internal val undo: () -> Unit)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var expiry: Job? = null
    private val _offer = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = _offer.asStateFlow()

    @Synchronized
    fun offer(message: String, undo: () -> Unit) {
        val fresh = Offer(message, undo)
        expiry?.cancel()
        _offer.value = fresh
        expiry = scope.launch {
            delay(SHOWN_MS)
            _offer.compareAndSet(fresh, null)
        }
    }

    /** Hanya ketukan pertama yang berlaku. */
    fun undo(shown: Offer) {
        if (_offer.compareAndSet(shown, null)) shown.undo()
    }
}

/** Ditaruh di akar aplikasi, tepat di atas mini player dan bilah bawah. */
@Composable
internal fun MupaUndoHost(modifier: Modifier = Modifier) {
    val current by MupaUndo.offer.collectAsStateWithLifecycle()
    AnimatedContent(
        targetState = current,
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 148.dp),
        transitionSpec = {
            (
                slideInVertically(spring(0.74f, Spring.StiffnessMediumLow)) { it / 2 } +
                    scaleIn(spring(0.74f, Spring.StiffnessMediumLow), initialScale = 0.9f) + fadeIn()
                ) togetherWith (slideOutVertically { it / 3 } + scaleOut(targetScale = 0.94f) + fadeOut()) using SizeTransform(clip = false)
        },
        contentAlignment = Alignment.Center,
        label = "undo",
    ) { offer ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (offer != null) UndoPill(offer.message) { MupaUndo.undo(offer) }
        }
    }
}

@Composable
internal fun UndoPill(message: String, onUndo: () -> Unit) {
    NotePill(message) {
        Box(
            modifier = Modifier
                .clip(NotePillShape)
                .clickable(role = Role.Button, onClick = onUndo)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = mupaTr("Urungkan", "Undo", "撤销"),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.surface,
            )
        }
    }
}

private val NotePillShape = RoundedCornerShape(26.dp)

/** Pesan singkat yang melayang di atas isi, tanpa menggesernya. */
@Composable
internal fun NotePill(message: String, modifier: Modifier = Modifier, maxLines: Int = 1, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier
            .widthIn(max = 440.dp)
            .clip(NotePillShape)
            .background(MaterialTheme.colorScheme.onSurface)
            .heightIn(min = 48.dp)
            .padding(start = 18.dp, end = if (action == null) 18.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (action == null) 0.92f else 0.72f),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = if (maxLines > 1) 10.dp else 0.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        action?.invoke()
    }
}
