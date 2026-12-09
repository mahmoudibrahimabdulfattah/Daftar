package com.mk.daftar.core.domain.session

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingRestoreRequestTest {
    @Test
    fun consumeIsOneShot() {
        val request = PendingRestoreRequest()
        assertFalse(request.consume())
        request.request()
        assertTrue(request.requested.value)
        assertTrue(request.consume())
        assertFalse(request.consume())
    }

    @Test
    fun clearDropsTheRequest() {
        val request = PendingRestoreRequest()
        request.request()
        request.clear()
        assertFalse(request.consume())
    }
}
