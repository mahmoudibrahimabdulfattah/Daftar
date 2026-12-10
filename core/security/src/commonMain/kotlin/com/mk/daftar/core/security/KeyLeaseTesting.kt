package com.mk.daftar.core.security

/**
 * A lease over a throwaway key, for tests of code that only passes the lease on to the security layer. Real leases are
 * created by the session engine and never by feature or cloud code.
 */
fun keyLeaseForTests(generation: Long = 1, proof: UnlockProof = UnlockProof.Pin): KeyLease =
    KeyLease(SecretBytes.copyOf(ByteArray(KEY_BYTES) { 1 }), generation, proof)

private const val KEY_BYTES = 32
