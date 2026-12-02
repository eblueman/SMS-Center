package com.eblueman.smscenter.data.inbound.mms

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.eblueman.smscenter.data.send.SmsCenterDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomInboundMmsOperationRepositoryTest {

    private lateinit var database: SmsCenterDatabase
    private lateinit var repository: RoomInboundMmsOperationRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(
            context,
            SmsCenterDatabase::class.java
        ).allowMainThreadQueries().build()
        var nextOperationId = 0
        repository = RoomInboundMmsOperationRepository(
            database = database,
            privateDownloadAuthority = "com.example.sms.private.mms",
            nowEpochMillis = { now },
            operationIdFactory = { "operation-${++nextOperationId}" },
            transactionIdHasher = InboundMmsTransactionIdHasher { subscriptionId, transactionId ->
                InboundMmsOperationIdentity.transactionIdDigest(
                    subscriptionId,
                    transactionId,
                    javax.crypto.spec.SecretKeySpec(
                        ByteArray(32) { it.toByte() },
                        "HmacSHA256"
                    )
                )
            }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createIsIdempotentWithinSubscriptionButScopedAcrossSubscriptions() {
        val first = repository.createReceived(3, "tx-001")
        val duplicate = repository.createReceived(3, "tx-001")
        val otherSubscription = repository.createReceived(4, "tx-001")

        assertTrue(first is InboundMmsOperationCreateResult.Created)
        assertTrue(duplicate is InboundMmsOperationCreateResult.Duplicate)
        assertTrue(otherSubscription is InboundMmsOperationCreateResult.Created)
        assertEquals(
            (first as InboundMmsOperationCreateResult.Created).operation.operationId,
            (duplicate as InboundMmsOperationCreateResult.Duplicate).existing.operationId
        )
    }

    @Test
    fun enforcesStateMachineAndDurableUriPrerequisites() {
        repository.createReceived(3, "tx-001")

        assertThrows(IllegalArgumentException::class.java) {
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.RECEIVED,
                InboundMmsOperationStatus.PERSISTED
            )
        }
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.RECEIVED,
                InboundMmsOperationStatus.VALIDATED
            )
        )
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.VALIDATED,
                InboundMmsOperationStatus.DOWNLOADING
            )
        )

        assertThrows(IllegalArgumentException::class.java) {
            repository.recordDownloadContentUri(
                "operation-1",
                "content://attacker.example/download/1"
            )
        }
        assertTrue(
            repository.recordDownloadContentUri(
                "operation-1",
                "content://com.example.sms.private.mms/download/1"
            )
        )
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.DOWNLOADING,
                InboundMmsOperationStatus.DOWNLOAD_READY
            )
        )
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.DOWNLOAD_READY,
                InboundMmsOperationStatus.PERSISTING
            )
        )

        assertThrows(IllegalArgumentException::class.java) {
            repository.recordProviderMessageUri(
                "operation-1",
                "content://mms/not-a-numeric-id"
            )
        }
        assertTrue(
            repository.recordProviderMessageUri(
                "operation-1",
                "content://mms/123"
            )
        )
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.PERSISTING,
                InboundMmsOperationStatus.PROVIDER_STAGED
            )
        )
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.PROVIDER_STAGED,
                InboundMmsOperationStatus.PERSISTED
            )
        )
        assertEquals(
            InboundMmsOperationStatus.PERSISTED.persistedValue,
            repository.find("operation-1")?.status
        )
        assertEquals(
            "content://com.example.sms.private.mms/download/1",
            repository.find("operation-1")?.downloadContentUri
        )
    }

    @Test
    fun staleWorkerCannotOverwriteNewerState() {
        repository.createReceived(3, "tx-001")
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.RECEIVED,
                InboundMmsOperationStatus.VALIDATED
            )
        )

        assertFalse(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.RECEIVED,
                InboundMmsOperationStatus.FAILED_TERMINAL
            )
        )
    }

    @Test
    fun recoveryCandidatesAreFilteredByStatusAndAge() {
        repository.createReceived(3, "tx-001")
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.RECEIVED,
                InboundMmsOperationStatus.VALIDATED
            )
        )
        assertTrue(
            repository.transition(
                "operation-1",
                InboundMmsOperationStatus.VALIDATED,
                InboundMmsOperationStatus.DOWNLOADING
            )
        )
        now = 5_000L

        val candidates = repository.findRecoveryCandidates(
            statuses = setOf(InboundMmsOperationStatus.DOWNLOADING),
            staleBeforeEpochMillis = 5_000L
        )

        assertEquals(listOf("operation-1"), candidates.map { it.operationId })
    }
}
