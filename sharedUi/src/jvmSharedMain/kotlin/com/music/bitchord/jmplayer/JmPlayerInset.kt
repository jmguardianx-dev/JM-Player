package com.music.bitchord.jmplayer

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Extra room the player leaves at its foot: the tab bar's height when the
 * player is drawn as the Playing tab, nothing in the player sheet.
 */
val LocalJmPlayerBottomInset = staticCompositionLocalOf<Dp> { 0.dp }
