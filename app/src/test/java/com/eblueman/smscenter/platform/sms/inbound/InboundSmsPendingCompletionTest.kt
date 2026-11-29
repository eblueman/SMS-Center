package com.eblueman.smscenter.platform.sms.inbound

import org.junit.Assert.assertEquals
import org.junit.Test

class InboundSmsPendingCompletionTest {

    @Test
    fun completionCallbackRunsOnlyOnceAcrossRepeatedTerminalSignals() {
        val results = mutableListOf<Int>()
        val completion = InboundSmsPendingCompletion { result -> results.add(result) }

        completion.finish(1)
        completion.finish(2)
        completion.finish(3)

        assertEquals(listOf(1), results)
    }

    @Test
    fun callbackFailureDoesNotAllowASecondFinishAttempt() {
        var attempts = 0
        val completion = InboundSmsPendingCompletion {
            attempts += 1
            throw IllegalStateException("synthetic completion failure")
        }

        try {
            completion.finish(1)
        } catch (_: IllegalStateException) {
            // The guard must remain closed after the first completion attempt.
        }
        completion.finish(2)

        assertEquals(1, attempts)
    }
}
