package com.xeno.mupa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class MupaTextFieldTest {
    @get:Rule val rule = createComposeRule()

    private var value by mutableStateOf("")
    private val typed = mutableListOf<String>()
    private var submits = 0
    private val field get() = rule.onNode(hasSetTextAction())

    private fun show(keeps: Boolean = true) = rule.setContent {
        MupaTheme {
            MupaTextField(
                value = value,
                onValueChange = {
                    typed += it
                    if (keeps) value = it
                },
                placeholder = "Nama playlist",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onSubmit = { submits++ },
            )
        }
    }

    @Test
    fun `mengetik, menghapus, dan mengirim`() {
        show()
        rule.onNodeWithText("Nama playlist").assertExists()
        rule.onNodeWithContentDescription("Hapus teks").assertDoesNotExist()
        field.performTextInput("Jalan")
        rule.waitForIdle()
        assertEquals("Jalan", value)
        field.performImeAction()
        assertEquals(1, submits)
        rule.onNodeWithContentDescription("Hapus teks").performClick()
        rule.waitForIdle()
        assertEquals("", value)
        rule.onNodeWithText("Nama playlist").assertExists()
    }

    /** Nilai yang disimpan di ViewModel bisa kembali terlambat; ketikan yang lebih baru tidak boleh tertimpa. */
    @Test
    fun `gema yang terlambat tidak menghapus ketikan`() {
        show(keeps = false)
        field.performTextInput("a")
        rule.waitForIdle()
        field.performTextInput("b")
        rule.waitForIdle()
        value = "a"
        rule.waitForIdle()
        field.assertTextContains("ab")
        value = "ab"
        rule.waitForIdle()
        field.assertTextContains("ab")
        value = ""
        rule.waitForIdle()
        rule.onNodeWithText("Nama playlist").assertExists()
        assertEquals(listOf("a", "ab"), typed)
    }

    /** Misalnya kolom yang dikosongkan sesudah dikirim, dua kali berturut-turut dengan isi yang sama. */
    @Test
    fun `pengosongan dari luar selalu berlaku`() {
        show(keeps = false)
        repeat(2) {
            field.performTextInput("a")
            rule.waitForIdle()
            field.performTextInput("b")
            rule.waitForIdle()
            value = "ab"
            rule.waitForIdle()
            value = ""
            rule.waitForIdle()
            rule.onNodeWithText("Nama playlist").assertExists()
        }
    }

    @Test
    fun `nilai dari luar langsung tampil`() {
        show()
        value = "Dari tautan"
        rule.waitForIdle()
        field.assertTextContains("Dari tautan")
        assertEquals(emptyList<String>(), typed)
        field.performTextInput("!")
        rule.waitForIdle()
        assertEquals("Dari tautan!", value)
    }
}
