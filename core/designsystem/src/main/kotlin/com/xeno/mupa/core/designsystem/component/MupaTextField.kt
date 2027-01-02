package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.mupaTr

/** Kolom teks Mupa: berisi warna, sudut 18 dp, tanpa garis. Tombol hapusnya muncul begitu ada isinya. */
@Composable
fun MupaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isSingleLine: Boolean = true,
    maxLength: Int = Int.MAX_VALUE,
    shape: Shape = RoundedCornerShape(18.dp),
    minHeight: Dp = 54.dp,
    isEnabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onSubmit: (() -> Unit)? = null,
) {
    val state = rememberTextStateFor(value, onValueChange)
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth().alpha(if (isEnabled) 1f else 0.55f),
        enabled = isEnabled,
        inputTransformation = if (maxLength < Int.MAX_VALUE) InputTransformation.maxLength(maxLength) else null,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onSubmit?.let { submit -> { _ -> submit() } },
        lineLimits = if (isSingleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorator = { inner ->
            Row(
                Modifier
                    .clip(shape)
                    .background(mupaAppleTonalFill(strong = true))
                    .heightIn(min = minHeight)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
                if (isEnabled && state.text.isNotEmpty()) {
                    IconButton(onClick = { state.clearText() }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Close, mupaTr("Hapus teks", "Clear text", "清除文字"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                    }
                }
            }
        },
    )
}

@Composable
fun MupaSearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val keyboard = LocalSoftwareKeyboardController.current
    MupaTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = placeholder,
        modifier = modifier,
        icon = Icons.Rounded.Search,
        shape = CircleShape,
        minHeight = 46.dp,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onSubmit = { keyboard?.hide() },
    )
}

/**
 * Kolom teks yang isinya disimpan di tempat lain, misalnya di ViewModel. Yang diketik langsung tampil dan baru dikirim keluar;
 * kalau nilainya kembali terlambat, ketikan yang lebih baru tidak tertimpa. Nilai yang bukan dari ketikan tetap dipakai.
 */
@Composable
fun rememberTextStateFor(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    val sent = remember { ArrayDeque<String>() }
    val current by rememberUpdatedState(value)
    val send by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        val echo = sent.indexOf(value)
        when {
            echo >= 0 -> repeat(echo + 1) { sent.removeFirst() }
            else -> {
                sent.clear()
                if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value)
            }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != current || sent.isNotEmpty()) {
                sent.addLast(text)
                send(text)
            }
        }
    }
    return state
}
