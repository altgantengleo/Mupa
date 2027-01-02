package com.xeno.mupa.core.designsystem.component

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable

/** Lembar bawah Mupa terbuka penuh atau tertutup, tanpa posisi setengah. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberMupaSheetState(): SheetState = rememberBottomSheetState(SheetValue.Hidden, OPEN_OR_CLOSED)

@OptIn(ExperimentalMaterial3Api::class)
private val OPEN_OR_CLOSED = setOf(SheetValue.Hidden, SheetValue.Expanded)
