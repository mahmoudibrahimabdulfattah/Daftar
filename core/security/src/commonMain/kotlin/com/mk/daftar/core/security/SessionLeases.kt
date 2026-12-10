package com.mk.daftar.core.security

/**
 * Lends the open session's key lease to one short operation. The data layer implements it; nothing keeps the lease past
 * [withLease], and a lock that arrives meanwhile revokes it.
 */
interface SessionLeases {
    /** Runs [block] with the current unlocked session's lease, or returns null without running it when none is open. */
    suspend fun <T> withLease(block: suspend (KeyLease) -> T): T?
}
