package com.xeno.mupa

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.window.Dialog
import com.xeno.mupa.core.designsystem.component.rememberMupaSheetState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Sejak versi 1.12, Compose membunyikan klik sistem di setiap ketukan. Mupa memakai getaran, jadi temanya mematikannya. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ClickSoundTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun taps_makeNoSystemSound_onPagesDialogsAndSheets() {
        val views = mutableMapOf<String, View>()
        composeRule.activity.setTheme(R.style.Theme_Mupa)
        composeRule.setContent {
            views["halaman"] = LocalView.current
            Dialog(onDismissRequest = {}) { views["dialog"] = LocalView.current }
            ModalBottomSheet(onDismissRequest = {}, sheetState = rememberMupaSheetState()) { views["lembar"] = LocalView.current }
        }
        composeRule.waitForIdle()
        assertEquals(
            mapOf("halaman" to false, "dialog" to false, "lembar" to false),
            views.mapValues { it.value.isSoundEffectsEnabled },
        )
    }
}
