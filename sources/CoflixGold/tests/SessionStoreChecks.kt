package com.coflixgold

fun main() {
    var now = 0L
    val closed = mutableListOf<String>()
    val store = CoflixSessionStore<String>(2, 100L, { now }, { closed.add(it) })
    store.put("playing", "episode10")
    now = 30
    store.put("preload", "episode11")
    check(closed.isEmpty())
    check(store.get("playing") == "episode10") // old extractor id still resolves
    now = 110
    store.get("playing")
    check(!store.removeIfIdle("playing"))
    check(runCatching { store.put("third", "episode12") }.isFailure)
    check(closed.isEmpty()) // capacity must not cut off a recent/active session
    now = 140
    store.put("third", "episode12") // only the idle preload is eligible
    check(closed == listOf("episode11"))
    check(store.get("playing") == "episode10")
    store.remove("third") // cancelling a separate preparation leaves playback intact
    check(store.get("playing") == "episode10")
    check(store.find { it == "episode10" } == "episode10")
    now = 250
    check(store.removeIfIdle("playing"))
    check(store.get("playing") == null)
    store.put("new", "film")
    check(store.removeIfIdle("preload")) // old expiry cannot close the new session
    check(store.get("new") == "film")
    store.clear()
    check(closed == listOf("episode11", "episode12", "episode10", "film"))
    check(store.snapshot().isEmpty())
    println("OK : lecture conservée pendant préchargement, anciens identifiants, capacité bornée, annulation isolée, expiration et fermeture.")
}
