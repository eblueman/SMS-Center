package com.eblueman.smscenter.platform.sms

import com.eblueman.smscenter.domain.send.MultipartSendOperation
import com.eblueman.smscenter.domain.send.MultipartSendOperationRepository
import com.eblueman.smscenter.domain.send.MultipartSendStateMachine
import com.eblueman.smscenter.domain.send.RepositoryMutation
import com.eblueman.smscenter.domain.send.RepositoryRejection
import com.eblueman.smscenter.domain.send.SmsPartCallbackResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistedMultipartSmsDispatcherTest {
    @Test
    fun platformDispatchOccursOnlyAfterBothDurableCommits() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events)
        val gateway = RecordingGateway(events)
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, _, _ ->
                events += "prepare"
                TestCallbackHandle()
            },
            DispatchReadiness { true }
        )

        val result = dispatcher.dispatch(
            "operation-1",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a", "part-b"))
        )

        assertEquals(
            PersistedSmsDispatchResult.AcceptedByPlatform("operation-1"),
            result
        )
        assertEquals(listOf("insert", "prepare", "prepare", "begin", "send"), events)
        assertEquals(1, gateway.dispatchCount)
    }

    @Test
    fun failedQueueCommitNeverCallsPlatform() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events).apply {
            insertResult = RepositoryMutation.Rejected(RepositoryRejection.INVALID_OPERATION_STATUS)
        }
        val gateway = RecordingGateway(events)
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, _, _ -> TestCallbackHandle() },
            DispatchReadiness { true }
        )

        val result = dispatcher.dispatch(
            "operation-2",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a"))
        )

        assertTrue(result is PersistedSmsDispatchResult.NotDispatched)
        assertEquals(listOf("insert"), events)
        assertEquals(0, gateway.dispatchCount)
    }

    @Test
    fun failedDispatchIntentCommitNeverCallsPlatform() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events).apply {
            beginResult = RepositoryMutation.Rejected(RepositoryRejection.INVALID_OPERATION_STATUS)
        }
        val gateway = RecordingGateway(events)
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, _, _ -> TestCallbackHandle() },
            DispatchReadiness { true }
        )

        val result = dispatcher.dispatch(
            "operation-3",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a"))
        )

        assertTrue(result is PersistedSmsDispatchResult.NotDispatched)
        assertEquals(listOf("insert", "begin", "not-dispatched"), events)
        assertEquals(0, gateway.dispatchCount)
    }

    @Test
    fun callbackHandlePreparationFailureTerminalizesQueuedOperationAndDoesNotDispatch() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events)
        val gateway = RecordingGateway(events)
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, index, _ ->
                if (index == 1) error("callback factory failure")
                TestCallbackHandle { events += "cancel" }
            },
            DispatchReadiness { true }
        )

        val result = dispatcher.dispatch(
            "operation-4",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a", "part-b"))
        )

        assertEquals(
            PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.CALLBACK_PREPARATION_FAILED
            ),
            result
        )
        assertEquals(listOf("insert", "cancel", "not-dispatched"), events)
        assertEquals(0, gateway.dispatchCount)
    }


    @Test
    fun duplicateCallbackHandlesAreRejectedBeforeDispatchStateIsPersisted() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events)
        val gateway = RecordingGateway(events)
        val sharedHandle = TestCallbackHandle { events += "cancel" }
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, _, _ -> sharedHandle },
            DispatchReadiness { true }
        )

        val result = dispatcher.dispatch(
            "operation-duplicate-callback",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a", "part-b"))
        )

        assertEquals(
            PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.INVALID_CALLBACK_SET
            ),
            result
        )
        assertEquals(
            listOf("insert", "cancel", "cancel", "not-dispatched"),
            events
        )
        assertEquals(0, gateway.dispatchCount)
    }


    @Test
    fun unexpectedPlatformExceptionReturnsAmbiguousOutcomeWithoutRetry() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events)
        val gateway = RecordingGateway(events).apply {
            unexpectedFailure = NullPointerException("injected unexpected platform failure")
        }
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, _, _ -> TestCallbackHandle() },
            DispatchReadiness { true }
        )

        val result = dispatcher.dispatch(
            "operation-unknown",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a"))
        )

        assertEquals(
            PersistedSmsDispatchResult.OutcomeUnknown("operation-unknown"),
            result
        )
        assertEquals(listOf("insert", "begin", "send"), events)
        assertEquals(1, gateway.dispatchCount)
    }

    @Test
    fun startupRecoveryNotCompleteRejectsBeforePreparingCallbacksOrPersisting() {
        val events = mutableListOf<String>()
        val repository = RecordingRepository(events)
        val gateway = RecordingGateway(events)
        var callbackPreparations = 0
        val dispatcher = PersistedMultipartSmsDispatcher(
            repository,
            SmsMultipartSender(gateway),
            SmsSentCallbackHandleFactory { _, _, _ ->
                callbackPreparations++
                TestCallbackHandle()
            },
            DispatchReadiness { false }
        )

        val result = dispatcher.dispatch(
            "operation-before-recovery",
            PreparedMultipartSms(7, "not-persisted", listOf("part-a"))
        )

        assertEquals(
            PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.STARTUP_RECOVERY_NOT_COMPLETE
            ),
            result
        )
        assertEquals(0, callbackPreparations)
        assertEquals(emptyList<String>(), events)
        assertEquals(0, gateway.dispatchCount)
    }

    private class TestCallbackHandle(
        private val onCancel: () -> Unit = {}
    ) : SmsPartSentCallbackHandle {
        override fun cancel() = onCancel()
    }

    private class RecordingGateway(
        private val events: MutableList<String>
    ) : SmsPlatformGateway {
        var dispatchCount = 0
            private set
        var unexpectedFailure: RuntimeException? = null

        override fun divideMessage(subscriptionId: Int, messageBody: String): List<String> =
            listOf(messageBody)

        override fun sendMultipartTextMessage(
            subscriptionId: Int,
            destinationAddress: String,
            parts: List<String>,
            sentCallbacks: List<SmsPartSentCallbackHandle>
        ) {
            events += "send"
            dispatchCount++
            unexpectedFailure?.let { throw it }
        }
    }

    private class RecordingRepository(
        private val events: MutableList<String>
    ) : MultipartSendOperationRepository {
        var insertResult: RepositoryMutation? = null
        var beginResult: RepositoryMutation? = null
        private var operation: MultipartSendOperation? = null

        override fun insertQueued(operation: MultipartSendOperation): RepositoryMutation {
            events += "insert"
            val result = insertResult ?: RepositoryMutation.Applied(operation)
            if (result is RepositoryMutation.Applied) this.operation = result.operation
            return result
        }

        override fun markNotDispatched(operationId: String): RepositoryMutation {
            events += "not-dispatched"
            val current = operation ?: return RepositoryMutation.NotFound
            val transition = MultipartSendStateMachine.markNotDispatched(current)
            return when (transition) {
                is com.eblueman.smscenter.domain.send.SendTransition.Applied -> {
                    operation = transition.operation
                    RepositoryMutation.Applied(transition.operation)
                }
                is com.eblueman.smscenter.domain.send.SendTransition.Rejected ->
                    RepositoryMutation.Rejected(RepositoryRejection.INVALID_OPERATION_STATUS)
            }
        }

        override fun beginDispatch(operationId: String): RepositoryMutation {
            events += "begin"
            val current = operation ?: return RepositoryMutation.NotFound
            val queued = beginResult
            if (queued != null) return queued
            val dispatching = MultipartSendStateMachine.startDispatch(current)
            return when (dispatching) {
                is com.eblueman.smscenter.domain.send.SendTransition.Applied -> {
                    operation = dispatching.operation
                    RepositoryMutation.Applied(dispatching.operation)
                }
                is com.eblueman.smscenter.domain.send.SendTransition.Rejected ->
                    RepositoryMutation.Rejected(RepositoryRejection.INVALID_OPERATION_STATUS)
            }
        }

        override fun recordPartCallback(
            operationId: String,
            partIndex: Int,
            result: SmsPartCallbackResult
        ): RepositoryMutation = RepositoryMutation.NotFound

        override fun reconcileInterruptedOperations(): List<MultipartSendOperation> = emptyList()

        override fun find(operationId: String): MultipartSendOperation? = operation
    }
}
