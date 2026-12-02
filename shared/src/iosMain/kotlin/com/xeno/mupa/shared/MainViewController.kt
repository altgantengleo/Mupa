package com.xeno.mupa.shared

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/**
 * Standar resmi Compose Multiplatform iOS entry point (`MainViewControllerKt.MainViewController()`).
 */
fun MainViewController(): UIViewController = ComposeUIViewController {
    SharedMupaApp()
}
