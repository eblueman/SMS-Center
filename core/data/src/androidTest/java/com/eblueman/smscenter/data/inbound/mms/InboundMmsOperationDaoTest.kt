package com.eblueman.smscenter.data.inbound.mms

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.eblueman.smscenter.data.send.SmsCenterDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class InboundMmsOperationDaoTest {

    private lateinit var database: SmsCenterDatabase
    private lateinit var dao: InboundMmsOperationDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(
            context,
            SmsCenterDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.inboundMmsOperationDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertsAndFindsOperationByOpaqueIdAndSubscriptionScopedDigest() {
        val operation = operation()

        dao.insert(operation)

        assertEquals(operation, dao.findById(operation.operationId))
        assertEquals(
            operation,
            dao.findByIdempotencyKey(
                operation.subscriptionId,
                operation.transactionIdDigest
            )
        )
        assertNull(dao.findByIdempotencyKey(8, operation.transactionIdDigest))
    }

    @Test
    fun uniqueSubscriptionAndTransactionDigestRejectsDuplicateOperation() {
        dao.insert(operation(operationId = "op-1", transactionId = "same-transaction"))

        assertThrows(SQLiteConstraintException::class.java) {
            dao.insert(operation(operationId = "op-2", transactionId = "same-transaction"))
        }
    }

    @Test
    fun compareAndSetTransitionRejectsStaleWorkerAndAdvancesValidWorker() {
        dao.insert(operation())

        assertEquals(
            0,
            dao.transition(
                operationId = "op-1",
                expectedStatus = InboundMmsOperationStatus.DOWNLOADING.persistedValue,
                nextStatus = InboundMmsOperationStatus.DOWNLOAD_READY.persistedValue,
                updatedAtEpochMillis = 2_000L,
                failureCode = null,
                attemptIncrement = 0
            )
        )
        assertEquals(
            1,
            dao.transition(
                operationId = "op-1",
                expectedStatus = InboundMmsOperationStatus.RECEIVED.persistedValue,
                nextStatus = InboundMmsOperationStatus.VALIDATED.persistedValue,
                updatedAtEpochMillis = 2_000L,
                failureCode = null,
                attemptIncrement = 0
            )
        )
        assertEquals(
            InboundMmsOperationStatus.VALIDATED.persistedValue,
            dao.findById("op-1")?.status
        )
    }

    @Test
    fun recoveryQueryReturnsOnlyStaleOperationsInRequestedStates() {
        dao.insert(operation(operationId = "stale", status = InboundMmsOperationStatus.DOWNLOADING))
        dao.insert(
            operation(
                operationId = "fresh",
                status = InboundMmsOperationStatus.DOWNLOADING,
                updatedAt = 9_000L
            )
        )
        dao.insert(operation(operationId = "complete", status = InboundMmsOperationStatus.PERSISTED))

        val candidates = dao.findRecoveryCandidates(
            statuses = listOf(InboundMmsOperationStatus.DOWNLOADING.persistedValue),
            staleBeforeEpochMillis = 5_000L
        )

        assertEquals(listOf("stale"), candidates.map { it.operationId })
    }

    @Test
    fun recordsDownloadAndProviderMessageUrisWithoutDroppingCleanupReference() {
        dao.insert(operation(status = InboundMmsOperationStatus.DOWNLOADING))

        assertEquals(
            1,
            dao.recordDownloadContentUri(
                operationId = "op-1",
                expectedStatus = InboundMmsOperationStatus.DOWNLOADING.persistedValue,
                contentUri = "content://com.example.private.mms/download/1",
                updatedAtEpochMillis = 2_000L
            )
        )
        assertEquals(
            1,
            dao.transition(
                operationId = "op-1",
                expectedStatus = InboundMmsOperationStatus.DOWNLOADING.persistedValue,
                nextStatus = InboundMmsOperationStatus.DOWNLOAD_READY.persistedValue,
                updatedAtEpochMillis = 2_500L,
                failureCode = null,
                attemptIncrement = 0
            )
        )
        assertEquals(
            1,
            dao.transition(
                operationId = "op-1",
                expectedStatus = InboundMmsOperationStatus.DOWNLOAD_READY.persistedValue,
                nextStatus = InboundMmsOperationStatus.PERSISTING.persistedValue,
                updatedAtEpochMillis = 2_750L,
                failureCode = null,
                attemptIncrement = 0
            )
        )
        assertEquals(
            1,
            dao.recordProviderMessageUri(
                operationId = "op-1",
                allowedStatuses = listOf(InboundMmsOperationStatus.PERSISTING.persistedValue),
                messageUri = "content://mms/123",
                updatedAtEpochMillis = 3_000L
            )
        )
        val persisted = dao.findById("op-1")
        assertEquals("content://mms/123", persisted?.providerMessageUri)
        assertEquals(
            "content://com.example.private.mms/download/1",
            persisted?.downloadContentUri
        )
    }

    private fun operation(
        operationId: String = "op-1",
        transactionId: String = operationId,
        status: InboundMmsOperationStatus = InboundMmsOperationStatus.RECEIVED,
        updatedAt: Long = 1_000L
    ) = InboundMmsOperationEntity(
        operationId = operationId,
        subscriptionId = 3,
        transactionIdDigest =
            InboundMmsOperationIdentity.transactionIdDigest(
                3,
                transactionId,
                SecretKeySpec(ByteArray(32) { it.toByte() }, "HmacSHA256")
            ),
        status = status.persistedValue,
        downloadContentUri = null,
        providerMessageUri = null,
        failureCode = null,
        attemptCount = 0,
        createdAtEpochMillis = 1_000L,
        updatedAtEpochMillis = updatedAt
    )
}
