package io.github.nanunic9379.rideplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Takes a one-shot [value] at once ([take] clears it) and then handles it.
 * [handle] may wait: it does not run in the effect keyed on [value], which the clearing would cancel.
 * A new value cancels the one still handled; leaving the screen cancels it too.
 */
@Composable
fun <T : Any> TakenEffect(value: T?, take: () -> Unit, handle: suspend (T) -> Unit) {
    val scope = rememberCoroutineScope()
    val running = remember { object { var job: Job? = null } }
    LaunchedEffect(value) {
        val taken = value ?: return@LaunchedEffect
        take()
        running.job?.cancel()
        running.job = scope.launch { handle(taken) }
    }
}
