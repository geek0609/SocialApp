package net.nosial.socialapp.platform

import kotlinx.coroutines.CancellationException

/**
 * Runs a best-effort cleanup or fallback block, recording any non-cancellation failure
 * into the redacted [DiagnosticLog] instead of dropping it silently.
 * Re-throws [CancellationException] so structured coroutine cancellation is preserved.
 */
inline fun ignoreFailure(
    tag: String = "best-effort",
    category: DiagCategory = DiagCategory.Platform,
    block: () -> Any?,
) {
    try {
        discard(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        DiagnosticLog.recordFailure(category, tag, e)
    }
}

@PublishedApi
internal fun discard(@Suppress("UNUSED_PARAMETER") value: Any?) = Unit
