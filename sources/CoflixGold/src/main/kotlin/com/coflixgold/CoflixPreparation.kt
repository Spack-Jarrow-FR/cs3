package com.coflixgold

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps successful browser sessions alive and closes unfinished preparations on every exit path. */
suspend fun <T : Any> awaitCoflixPreparation(
    timeoutMillis: Long,
    start: (ready: (T?) -> Unit, cancelled: () -> Unit) -> (() -> Unit)
): T? {
    val result = CompletableDeferred<T?>()
    val stop = start({ result.complete(it) }, {
        result.cancel(CancellationException("Préparation annulée par l’utilisateur"))
    })
    var ready = false
    try {
        return withTimeoutOrNull(timeoutMillis) { result.await() }.also { ready = it != null }
    } finally {
        if (!ready) stop()
    }
}
