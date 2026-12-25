package dev.coollauncher.edge

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

/** One stop on the edge rail. Index -1 is Home, 0 is the app you're in, 1+ go back in time. */
data class EdgeItem(val label: String, val icon: ImageBitmap?, val task: RecentTask?, val pkg: String?)

/** Compose-observable state shared between the touch strip and the panel. */
class EdgeUiState {
    var active by mutableStateOf(false)
    var anchorY by mutableFloatStateOf(0f)
    var items by mutableStateOf(listOf<EdgeItem>())
    var selected by mutableIntStateOf(0)
    /** Whether letting go of the rail went somewhere. */
    var switched by mutableStateOf(false)
    /** A finger is pulling Back: how far in px, whether letting go would fire it, where it began and where it is. */
    var backHeld by mutableStateOf(false)
    var backPull by mutableFloatStateOf(0f)
    var backArmed by mutableStateOf(false)
    var backAnchorY by mutableFloatStateOf(0f)
    var backY by mutableFloatStateOf(0f)
    /** Whether the last pull ended in Back. */
    var backFired by mutableStateOf(false)
    var backFromLeft by mutableStateOf(false)
    var railFromLeft by mutableStateOf(false)
    var usingShizuku by mutableStateOf(false)
    /** On the home screen there's no current app, so slot 0 is the most recent app and opens it. */
    var zeroLaunches by mutableStateOf(false)
    /** A short note above the rail, e.g. when Shizuku isn't connected. */
    var hint by mutableStateOf<String?>(null)
}
