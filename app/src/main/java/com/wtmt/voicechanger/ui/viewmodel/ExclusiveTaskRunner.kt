package com.wtmt.voicechanger.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

internal class ExclusiveTaskToken(
    val cancelFlag: AtomicBoolean = AtomicBoolean(false)
) {
    @Volatile var job: Job? = null
    @Volatile var cancellable: Boolean = false
    @Volatile var released: Boolean = false
}

internal class ExclusiveTaskRunner(
    private val scope: CoroutineScope,
    private val busyTask: MutableStateFlow<BusyTask?>,
    private val onRejected: () -> Unit,
    private val onCancelStarted: () -> Unit
) {
    private val lock = Any()

    @Volatile
    private var activeToken: ExclusiveTaskToken? = null

    fun tryAcquire(notifyOnReject: Boolean = true): ExclusiveTaskToken? {
        val token = synchronized(lock) {
            if (activeToken != null || busyTask.value != null) {
                null
            } else {
                ExclusiveTaskToken().also { activeToken = it }
            }
        }
        if (token == null && notifyOnReject) {
            onRejected()
        }
        return token
    }

    fun release(token: ExclusiveTaskToken) {
        synchronized(lock) {
            if (activeToken !== token) return
            activeToken = null
            token.released = true
            busyTask.value = null
        }
    }

    fun setBusy(token: ExclusiveTaskToken, task: BusyTask) {
        synchronized(lock) {
            if (activeToken === token && !token.released && !token.cancelFlag.get()) {
                busyTask.value = task
            }
        }
    }

    fun clearBusy(token: ExclusiveTaskToken) {
        synchronized(lock) {
            if (activeToken === token && !token.released) {
                busyTask.value = null
            }
        }
    }

    fun run(
        cancellable: Boolean = false,
        block: suspend (ExclusiveTaskToken) -> Unit
    ): Boolean {
        val token = tryAcquire() ?: return false
        token.cancellable = cancellable
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block(token)
            } finally {
                release(token)
            }
        }
        token.job = job
        job.start()
        return true
    }

    fun cancelCurrent() {
        val token = activeToken ?: return
        synchronized(lock) {
            if (!token.cancellable) return
            token.cancellable = false
            token.cancelFlag.set(true)
            if (activeToken === token) {
                busyTask.value = busyTask.value?.copy(
                    message = "正在等待后台任务安全收尾...",
                    cancellable = false
                )
            }
        }
        token.job?.cancel()
        // If a blocking native/IO call ignores cancellation, keep the lock held until its finally
        // releases it so concurrent operations can never corrupt files or native buffers.
        scope.launch {
            delay(2500L)
            synchronized(lock) {
                if (activeToken === token && !token.released) {
                    busyTask.value = busyTask.value?.copy(
                        message = "后台原生/读写操作仍在安全收尾，请稍候，完成后自动解锁...",
                        cancellable = false
                    )
                }
            }
        }
        onCancelStarted()
    }
}
