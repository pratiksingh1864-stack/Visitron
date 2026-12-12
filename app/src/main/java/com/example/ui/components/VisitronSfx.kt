package com.example.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.UiSfxType

val LocalVisitronSfx = staticCompositionLocalOf<(UiSfxType) -> Unit> { {} }
