package net.nosial.socialapp.ui.common

/** Keeps the values used last, up to [budget] bytes in all as [sizeOf] counts them. */
internal class MediaCache<V : Any>(private val budget: Long, private val sizeOf: (V) -> Long) {
    // Oldest use first
    private val kept = LinkedHashMap<String, V>()
    private var held = 0L

    val heldBytes: Long
        get() = held

    val entryCount: Int
        get() = kept.size

    operator fun get(key: String): V? = kept.remove(key)?.also { kept[key] = it }

    operator fun set(key: String, value: V) {
        kept.remove(key)?.let { held -= sizeOf(it) }
        val size = sizeOf(value).coerceAtLeast(0L)
        if (size > budget) return
        while (held + size > budget && kept.isNotEmpty()) {
            val oldest = kept.keys.first()
            held -= sizeOf(kept.getValue(oldest))
            kept.remove(oldest)
        }
        kept[key] = value
        held += size
    }
}
