package com.eblueman.smscenter.data.inbound.mms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class InboundMmsOperationIdentityTest {

    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "HmacSHA256")

    @Test
    fun digestIsStableAndScopedToSubscription() {
        val first = InboundMmsOperationIdentity.transactionIdDigest(3, "tx-001", key)
        val second = InboundMmsOperationIdentity.transactionIdDigest(3, "tx-001", key)
        val otherSubscription =
            InboundMmsOperationIdentity.transactionIdDigest(4, "tx-001", key)
        val otherKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "HmacSHA256")
        val otherKeyDigest =
            InboundMmsOperationIdentity.transactionIdDigest(3, "tx-001", otherKey)

        assertEquals(64, first.length)
        assertEquals(first, second)
        assertNotEquals(first, otherSubscription)
        assertNotEquals(first, otherKeyDigest)
    }

    @Test
    fun digestDoesNotExposeRawTransactionId() {
        val transactionId = "carrier-private-token-42"
        val digest = InboundMmsOperationIdentity.transactionIdDigest(1, transactionId, key)

        assertFalse(digest.contains(transactionId))
        assertTrue(digest.matches(Regex("^[0-9a-f]{64}$")))
    }

    @Test
    fun rejectsMissingOrOversizedTransactionId() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "", key)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "   ", key)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "x".repeat(129), key)
        }
    }

    @Test
    fun rejectsInvalidSubscriptionAndControlCharacters() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(-1, "tx", key)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationIdentity.transactionIdDigest(1, "tx\ninvalid", key)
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
    fun entityRejectsUnknownPersistedState() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            InboundMmsOperationEntity(
                operationId = "op",
                subscriptionId = 1,
                transactionIdDigest = "a".repeat(64),
                status = "unknown",
                downloadContentUri = null,
                providerMessageUri = null,
                failureCode = null,
                attemptCount = 0,
                createdAtEpochMillis = 1L,
                updatedAtEpochMillis = 1L
            )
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
