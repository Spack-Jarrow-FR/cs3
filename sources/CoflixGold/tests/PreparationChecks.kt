package com.coflixgold

import kotlinx.coroutines.*

fun main() = runBlocking {
    var closes = 0
    val success = awaitCoflixPreparation<String>(1000) { ready, _ -> ready("session"); { closes++ } }
    check(success == "session" && closes == 0)
    val failure = awaitCoflixPreparation<String>(1000) { ready, _ -> ready(null); { closes++ } }
    check(failure == null && closes == 1)
    closes = 0
    val timeout = awaitCoflixPreparation<String>(30) { _, _ -> { closes++ } }
    check(timeout == null && closes == 1)
    closes = 0
    var cancelled = false
    try {
        awaitCoflixPreparation<String>(1000) { _, cancel -> cancel(); { closes++ } }
    } catch (_: CancellationException) { cancelled = true }
    check(cancelled && closes == 1)
    closes = 0
    val started = CompletableDeferred<Unit>()
    val job = launch {
        awaitCoflixPreparation<String>(1000) { _, _ -> started.complete(Unit); { closes++ } }
    }
    started.await()
    job.cancelAndJoin()
    check(closes == 1)
    println("OK : préparation automatique, succès conservé, échec, délai, annulation utilisateur et annulation du chargement.")
}
