package com.fanzhh.screenport.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Bridges the active session and MainActivity, which needs it for
 * Picture-in-Picture and for deciding when leaving the app should float the
 * remote screen.
 */
object SessionWindowState {
    var active by mutableStateOf(false)
    var inPip by mutableStateOf(false)
    var autoPip by mutableStateOf(true)
    var aspectRatio by mutableFloatStateOf(1.6f)
    var windowFocusCount by mutableIntStateOf(0)
}
