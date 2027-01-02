package net.nosial.socialapp.platform

import kotlinx.coroutines.CancellationException

/**
 * Runs a best-effort cleanup or fallback block, ignoring non-cancellation failures.
 * Re-throws [CancellationException] so structured coroutine cancellation is preserved.
 */
inline fun ignoreFailure(block: () -> Any?) {
    try {
        discard(block())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        // Best-effort operation; intentionally ignored.
    }
}

@PublishedApi
internal fun discard(@Suppress("UNUSED_PARAMETER") value: Any?) = Unit
