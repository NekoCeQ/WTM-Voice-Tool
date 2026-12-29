package com.wtmt.voicechanger.fmod

import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Shared fixed-size worker pool used by the FSB5 repack and transplant pipelines.
 *
 * Workers pull item indices from a shared atomic counter, stop as soon as a sibling fails or
 * [isCancelled] turns true, and the pool is always shut down before returning. The first
 * failure (or cancellation) is returned to the caller, which decides whether and when to
 * rethrow it so the existing error/cancellation precedence stays unchanged.
 */
internal object FmodParallelExecutor {

    /**
     * Runs up to [workerCount] workers over `0 until totalItems` and returns the first
     * recorded failure, or null when every item was processed normally.
     *
     * @param cancelMessage cancellation exception message recorded when [isCancelled] turns true.
     * @param recordCancellation when true, cancellation is recorded as a task failure and
     *   returned to the caller; when false, workers simply stop and the caller performs its
     *   own cancellation check after this function returns.
     * @param worker receives a `nextIndex` supplier returning the next item index, or -1 when
     *   the item range is exhausted, a sibling failed, or the task was cancelled.
     */
    fun runInterleaved(
        totalItems: Int,
        workerCount: Int,
        isCancelled: () -> Boolean,
        cancelMessage: String = "操作已终止",
        recordCancellation: Boolean = true,
        worker: (nextIndex: () -> Int) -> Unit
    ): Throwable? {
        require(workerCount >= 1) { "workerCount 必须大于 0" }
        val nextIdx = AtomicInteger(0)
        val firstError = AtomicReference<Throwable?>(null)
        val pool = Executors.newFixedThreadPool(workerCount)
        try {
            val futures = List(workerCount) {
                pool.submit {
                    try {
                        worker {
                            when {
                                firstError.get() != null -> -1
                                isCancelled() -> {
                                    if (recordCancellation) {
                                        firstError.compareAndSet(null, CancellationException(cancelMessage))
                                    }
                                    -1
                                }
                                else -> {
                                    val idx = nextIdx.getAndIncrement()
                                    if (idx >= totalItems) -1 else idx
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        firstError.compareAndSet(null, t)
                        Unit
                    }
                }
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
        return firstError.get()
    }
}
