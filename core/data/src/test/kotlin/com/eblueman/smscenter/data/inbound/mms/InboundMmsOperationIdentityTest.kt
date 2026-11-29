package com.eblueman.smscenter.data.inbound.mms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InboundMmsOperationIdentityTest {

    @Test
    fun digestIsStableAndScopedToSubscription() {
        val first = InboundMmsOperationIdentity.transactionIdDigest(3, "tx-001")
        val second = InboundMmsOperationIdentity.transactionIdDigest(3, "tx-001")
        val otherSubscription =
            InboundMmsOperationIdentity.transactionIdDigest(4, "tx-001")

        assertEquals(64, first.length)
        assertEquals(first, second)
        assertNotEquals(first, otherSubscription)
    }

    @Test
    fun digestDoesNotExposeRawTransactionId() {
        val transactionId = "carrier-private-token-42"
        val digest = InboundMmsOperationIdentity.transactionIdDigest(1, transactionId)

        assertFalse(digest.contains(transactionId))
        assertTrue(digest.matches(Regex("^[0-9a-f]{64}$")))
    }

    @Test
    fun rejectsMissingOrOversizedTransactionId() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "")
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "x".repeat(129))
        }
    }

    @Test
    fun rejectsInvalidSubscriptionAndControlCharacters() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(-1, "tx")
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "tx\ninvalid")
        }
    }

    @Test
    fun persistedStatusRoundTripsAndUnknownValuesAreRejected() {
        InboundMmsOperationStatus.entries.forEach { status ->
            assertEquals(
                status,
                InboundMmsOperationStatus.fromPersistedValue(status.persistedValue)
            )
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationStatus.fromPersistedValue("unknown")
        }
    }

    @Test
    fun stateMachineAllowsOnlyDeclaredTransitions() {
        assertTrue(
            InboundMmsOperationStatus.RECEIVED.canTransitionTo(
                InboundMmsOperationStatus.VALIDATED
            )
        )
        assertFalse(
            InboundMmsOperationStatus.RECEIVED.canTransitionTo(
                InboundMmsOperationStatus.PERSISTED
            )
        )
        assertFalse(
            InboundMmsOperationStatus.PERSISTED.canTransitionTo(
                InboundMmsOperationStatus.DOWNLOADING
            )
        )
    }
}
