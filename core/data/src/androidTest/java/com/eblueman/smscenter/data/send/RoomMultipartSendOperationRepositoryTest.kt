package com.eblueman.smscenter.data.send

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.eblueman.smscenter.domain.send.MultipartSendOperation
import com.eblueman.smscenter.domain.send.MultipartSendStateMachine
import com.eblueman.smscenter.domain.send.MultipartSendStatus
import com.eblueman.smscenter.domain.send.RepositoryMutation
import com.eblueman.smscenter.domain.send.RepositoryRejection
import com.eblueman.smscenter.domain.send.SmsPartCallbackResult
import com.eblueman.smscenter.domain.send.SmsPartStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMultipartSendOperationRepositoryTest {
    private lateinit var context: Context
    private lateinit var database: SmsCenterDatabase
    private lateinit var repository: RoomMultipartSendOperationRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            SmsCenterDatabase::class.java
        ).allowMainThreadQueries().build()
        repository = RoomMultipartSendOperationRepository(database) { 100L }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun queuedOperationAndAllPartsAreInsertedTogether() {
        val queued = queuedOperation("insert-all")
        assertTrue(repository.insertQueued(queued) is RepositoryMutation.Applied)

        val restored = requireNotNull(repository.find("insert-all"))
        assertEquals(MultipartSendStatus.QUEUED, restored.status)
        assertEquals(listOf(0, 1, 2), restored.parts.map { it.index })
        assertTrue(restored.parts.all { it.status == SmsPartStatus.PENDING })
    }

    @Test
    fun duplicateOperationIdDoesNotOverwriteExistingSnapshot() {
        val first = queuedOperation("duplicate-id", subscriptionId = 2)
        val second = queuedOperation("duplicate-id", subscriptionId = 9)

        assertTrue(repository.insertQueued(first) is RepositoryMutation.Applied)
        assertEquals(
            RepositoryMutation.AlreadyExists("duplicate-id"),
            repository.insertQueued(second)
        )
        assertEquals(2, repository.find("duplicate-id")?.subscriptionId)
    }

    @Test
    fun callbacksAreAtomicIdempotentAndSupportOutOfOrderParts() {
        repository.insertQueued(queuedOperation("callbacks"))
        repository.beginDispatch("callbacks")

        assertTrue(
            repository.recordPartCallback(
                "callbacks", 2, SmsPartCallbackResult.SentToNetwork
            ) is RepositoryMutation.Applied
        )
        assertTrue(
            repository.recordPartCallback(
                "callbacks", 0, SmsPartCallbackResult.Failed(7)
            ) is RepositoryMutation.Applied
        )
        assertTrue(
            repository.recordPartCallback(
                "callbacks", 2, SmsPartCallbackResult.SentToNetwork
            ) is RepositoryMutation.Duplicate
        )
        assertEquals(
            RepositoryMutation.Rejected(
                RepositoryRejection.PART_ALREADY_RESOLVED_WITH_DIFFERENT_RESULT
            ),
            repository.recordPartCallback(
                "callbacks", 2, SmsPartCallbackResult.Failed(8)
            )
        )

        val after = requireNotNull(repository.find("callbacks"))
        assertEquals(MultipartSendStatus.DISPATCHING, after.status)
        assertEquals(SmsPartStatus.FAILED, after.parts[0].status)
        assertEquals(SmsPartStatus.SENT_TO_NETWORK, after.parts[2].status)
    }

    @Test
    fun allResolvedCallbacksProducePartiallySentTerminalState() {
        repository.insertQueued(queuedOperation("partial"))
        repository.beginDispatch("partial")
        repository.recordPartCallback("partial", 1, SmsPartCallbackResult.SentToNetwork)
        repository.recordPartCallback("partial", 0, SmsPartCallbackResult.Failed(5))
        repository.recordPartCallback("partial", 2, SmsPartCallbackResult.SentToNetwork)

        assertEquals(
            MultipartSendStatus.PARTIALLY_SENT,
            repository.find("partial")?.status
        )
    }

    @Test
    fun explicitQueuedFailureIsTerminalAndCannotBeginDispatch() {
        repository.insertQueued(queuedOperation("explicit-not-dispatched"))

        assertTrue(
            repository.markNotDispatched("explicit-not-dispatched") is RepositoryMutation.Applied
        )
        assertEquals(
            MultipartSendStatus.NOT_DISPATCHED,
            repository.find("explicit-not-dispatched")?.status
        )
        assertTrue(
            repository.beginDispatch("explicit-not-dispatched") is RepositoryMutation.Rejected
        )
    }

    @Test
    fun startupRecoveryReturnsPreviouslyNotDispatchedOperationsForCallbackCleanup() {
        repository.insertQueued(queuedOperation("cleanup-retry"))
        repository.markNotDispatched("cleanup-retry")

        val recovered = repository.reconcileInterruptedOperations()

        assertEquals(1, recovered.size)
        assertEquals("cleanup-retry", recovered.single().operationId)
        assertEquals(MultipartSendStatus.NOT_DISPATCHED, recovered.single().status)
    }

    @Test
    fun startupRecoveryTerminalizesQueuedAndReconcilesDispatchingWithoutResend() {
        val name = "sms-center-recovery-test.db"
        context.deleteDatabase(name)
        database.close()

        database = Room.databaseBuilder(
            context,
            SmsCenterDatabase::class.java,
            name
        ).build()
        repository = RoomMultipartSendOperationRepository(database) { 200L }
        repository.insertQueued(queuedOperation("recover-queued"))
        repository.insertQueued(queuedOperation("recover-dispatching"))
        repository.beginDispatch("recover-dispatching")
        database.close()

        database = Room.databaseBuilder(
            context,
            SmsCenterDatabase::class.java,
            name
        ).build()
        repository = RoomMultipartSendOperationRepository(database) { 300L }

        val recovered = repository.reconcileInterruptedOperations()
        assertEquals(2, recovered.size)
        assertEquals(
            MultipartSendStatus.NOT_DISPATCHED,
            repository.find("recover-queued")?.status
        )
        assertEquals(
            MultipartSendStatus.RECONCILIATION_REQUIRED,
            repository.find("recover-dispatching")?.status
        )
        assertTrue(
            repository.beginDispatch("recover-queued") is RepositoryMutation.Rejected
        )
        assertTrue(
            repository.beginDispatch("recover-dispatching") is RepositoryMutation.Rejected
        )
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun callbackCanResolveAnInterruptedOperationWithoutReopeningDispatch() {
        repository.insertQueued(queuedOperation("late-callback"))
        repository.beginDispatch("late-callback")
        repository.reconcileInterruptedOperations()

        val result = repository.recordPartCallback(
            "late-callback", 0, SmsPartCallbackResult.SentToNetwork
        )

        assertTrue(result is RepositoryMutation.Applied)
        assertEquals(
            MultipartSendStatus.RECONCILIATION_REQUIRED,
            repository.find("late-callback")?.status
        )
    }


    @Test
    fun queuedInsertRollsBackOperationWhenPartInsertFails() {
        database.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER abort_part_insert
            BEFORE INSERT ON multipart_send_parts
            BEGIN
                SELECT RAISE(ABORT, 'injected part insert failure');
            END
            """.trimIndent()
        )

        var thrown = false
        try {
            repository.insertQueued(queuedOperation("rollback-insert"))
        } catch (_: RuntimeException) {
            thrown = true
        }

        assertTrue(thrown)
        assertNull(repository.find("rollback-insert"))
    }

    @Test
    fun callbackRollsBackPartWhenAggregateUpdateFails() {
        repository.insertQueued(queuedOperation("rollback-callback"))
        repository.beginDispatch("rollback-callback")
        database.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER abort_operation_update
            BEFORE UPDATE ON multipart_send_operations
            BEGIN
                SELECT RAISE(ABORT, 'injected aggregate update failure');
            END
            """.trimIndent()
        )

        var thrown = false
        try {
            repository.recordPartCallback(
                "rollback-callback",
                0,
                SmsPartCallbackResult.SentToNetwork
            )
        } catch (_: RuntimeException) {
            thrown = true
        }

        assertTrue(thrown)
        val restored = requireNotNull(repository.find("rollback-callback"))
        assertEquals(MultipartSendStatus.DISPATCHING, restored.status)
        assertEquals(SmsPartStatus.PENDING, restored.parts[0].status)
    }

    private fun queuedOperation(
        operationId: String,
        subscriptionId: Int = 3
    ): MultipartSendOperation {
        val draft = MultipartSendOperation.create(operationId, subscriptionId, 3)
        return (MultipartSendStateMachine.queue(draft) as com.eblueman.smscenter.domain.send.SendTransition.Applied)
            .operation
    }
}
