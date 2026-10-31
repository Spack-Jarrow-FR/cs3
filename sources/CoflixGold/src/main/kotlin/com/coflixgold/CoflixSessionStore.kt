package com.coflixgold

/** Bounded sessions: preparing the next episode must not destroy the playing episode. */
class CoflixSessionStore<T : Any>(
    private val capacity: Int,
    private val idleMillis: Long,
    private val clock: () -> Long,
    private val close: (T) -> Unit
) {
    private data class Entry<T>(val value: T, var used: Long)
    private val entries = linkedMapOf<String, Entry<T>>()

    @Synchronized fun put(id: String, value: T) {
        require(id !in entries)
        if (entries.size >= capacity) {
            val candidate = entries.entries.filter { clock() - it.value.used >= idleMillis }
                .minByOrNull { it.value.used }
                ?: throw IllegalStateException("Toutes les sessions vidéo sont encore utilisées")
            remove(candidate.key)
        }
        entries[id] = Entry(value, clock())
    }
    @Synchronized fun get(id: String): T? = entries[id]?.let {
        it.used = clock()
        it.value
    }
    @Synchronized fun find(predicate: (T) -> Boolean): T? = entries.values.lastOrNull { predicate(it.value) }?.let {
        it.used = clock()
        it.value
    }
    @Synchronized fun snapshot(): List<Pair<String, T>> = entries.map { it.key to it.value.value }
    @Synchronized fun remove(id: String) { entries.remove(id)?.let { close(it.value) } }
    @Synchronized fun removeIfIdle(id: String): Boolean {
        val entry = entries[id] ?: return true
        if (clock() - entry.used < idleMillis) return false
        remove(id)
        return true
    }
    @Synchronized fun clear() {
        val values = entries.values.map { it.value }
        entries.clear()
        values.forEach(close)
    }
}
