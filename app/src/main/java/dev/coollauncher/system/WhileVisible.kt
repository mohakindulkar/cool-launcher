package dev.coollauncher.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope

/**
 * Runs [block] only while the screen is at least [state], and starts it again on return.
 *
 * A plain LaunchedEffect isn't enough for timers: when the launcher goes to the background its
 * recomposition stops, but a `while (true) { delay(...) }` keeps waking the CPU behind whatever
 * app or game is in front.
 */
@Composable
fun WhileVisible(key: Any?, state: Lifecycle.State = Lifecycle.State.STARTED, block: suspend CoroutineScope.() -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, key, state) { owner.lifecycle.repeatOnLifecycle(state, block) }
}
