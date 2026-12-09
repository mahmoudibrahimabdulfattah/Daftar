package com.mk.daftar.core.domain.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A one-shot, memory-only request from Settings: after the vault locks, open the restore screen. Nothing is persisted,
 * so a restart or a backed-out lock leaves nothing pending.
 */
class PendingRestoreRequest {
    private val pending = MutableStateFlow(false)

    val requested: StateFlow<Boolean> get() = pending

    fun request() {
        pending.value = true
    }

    /** True exactly once per [request]. */
    fun consume(): Boolean = pending.compareAndSet(expect = true, update = false)

    fun clear() {
        pending.value = false
    }
}
