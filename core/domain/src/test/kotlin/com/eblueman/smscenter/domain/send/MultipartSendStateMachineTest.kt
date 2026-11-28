package com.eblueman.smscenter.domain.send

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultipartSendStateMachineTest {
    @Test
    fun createRequiresResolvedSubscriptionAndPositivePartCount() {
        val operation = MultipartSendOperation.create("op-1", subscriptionId = 3, partCount = 3)
        assertEquals(MultipartSendStatus.DRAFT, operation.status)
        assertEquals(3, operation.partCount)
        assertEquals(listOf(0, 1, 2), operation.parts.map { it.index })
    }

    @Test
    fun constructorTakesDefensiveSnapshotOfMutableParts() {
        val suppliedParts = mutableListOf(SmsPartResult(0), SmsPartResult(1))
        val operation = MultipartSendOperation(
            operationId = "op-snapshot",
            subscriptionId = 1,
            status = MultipartSendStatus.DRAFT,
            parts = suppliedParts
        )

        suppliedParts.clear()

        assertEquals(2, operation.partCount)
        assertEquals(listOf(0, 1), operation.parts.map { it.index })
    }

    @Test
    fun exposedPartsCannotMutateInternalSnapshot() {
        val operation = operation()
        @Suppress("UNCHECKED_CAST")
        val exposed = operation.parts as MutableList<SmsPartResult>

        exposed.clear()

        assertEquals(2, operation.partCount)
        assertEquals(listOf(0, 1), operation.parts.map { it.index })
    }

    @Test
    fun queueAndDispatchFollowAllowedOrder() {
        val queued = applied(MultipartSendStateMachine.queue(operation()))
        val dispatching = applied(MultipartSendStateMachine.startDispatch(queued))
        assertEquals(MultipartSendStatus.QUEUED, queued.status)
        assertEquals(MultipartSendStatus.DISPATCHING, dispatching.status)
    }

    @Test
    fun abandonedQueuedOperationIsTerminalAndCannotDispatch() {
        val queued = applied(MultipartSendStateMachine.queue(operation()))
        val abandoned = applied(MultipartSendStateMachine.markNotDispatched(queued))

        assertEquals(MultipartSendStatus.NOT_DISPATCHED, abandoned.status)
        assertTrue(abandoned.parts.all { it.status == SmsPartStatus.PENDING })
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.startDispatch(abandoned)
        )
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.recordPartSent(abandoned, 0)
        )
    }

    @Test
    fun onlyQueuedOperationsCanBeMarkedNotDispatched() {
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.markNotDispatched(dispatchingOperation())
        )
    }

    @Test
    fun allPartsSentMeansSentToNetworkNotDelivered() {
        val dispatching = dispatchingOperation()
        val afterFirst = applied(MultipartSendStateMachine.recordPartSent(dispatching, 0))
        val complete = applied(MultipartSendStateMachine.recordPartSent(afterFirst, 1))
        assertEquals(MultipartSendStatus.DISPATCHING, afterFirst.status)
        assertEquals(MultipartSendStatus.SENT_TO_NETWORK, complete.status)
        assertTrue(complete.parts.all { it.status == SmsPartStatus.SENT_TO_NETWORK })
    }

    @Test
    fun mixedPartResultsBecomePartiallySentOnlyAfterAllPartsResolve() {
        val dispatching = dispatchingOperation()
        val afterFailure = applied(MultipartSendStateMachine.recordPartFailure(dispatching, 0, 7))
        val complete = applied(MultipartSendStateMachine.recordPartSent(afterFailure, 1))
        assertEquals(MultipartSendStatus.DISPATCHING, afterFailure.status)
        assertEquals(MultipartSendStatus.PARTIALLY_SENT, complete.status)
        assertEquals(SmsPartStatus.FAILED, complete.parts[0].status)
        assertEquals(7, complete.parts[0].failureCode)
    }

    @Test
    fun allPartsFailedBecomesFailed() {
        val dispatching = dispatchingOperation()
        val afterFirst = applied(MultipartSendStateMachine.recordPartFailure(dispatching, 0, 1))
        val complete = applied(MultipartSendStateMachine.recordPartFailure(afterFirst, 1, 2))
        assertEquals(MultipartSendStatus.FAILED, complete.status)
    }

    @Test
    fun duplicatePartCallbackIsRejected() {
        val dispatching = dispatchingOperation()
        val once = applied(MultipartSendStateMachine.recordPartSent(dispatching, 0))
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.PART_ALREADY_RESOLVED),
            MultipartSendStateMachine.recordPartSent(once, 0)
        )
    }

    @Test
    fun invalidPartIndexIsRejected() {
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_PART_INDEX),
            MultipartSendStateMachine.recordPartSent(dispatchingOperation(), 2)
        )
    }

    @Test
    fun queuedOperationCanBeCancelledButDispatchingCannot() {
        val queued = applied(MultipartSendStateMachine.queue(operation()))
        val cancelled = applied(MultipartSendStateMachine.cancel(queued))
        assertEquals(MultipartSendStatus.CANCELLED, cancelled.status)
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.cancel(dispatchingOperation())
        )
    }

    @Test
    fun terminalOperationCannotAcceptFurtherCallbacks() {
        val dispatching = dispatchingOperation()
        val sent = applied(MultipartSendStateMachine.recordPartSent(dispatching, 0))
        val complete = applied(MultipartSendStateMachine.recordPartSent(sent, 1))
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.recordPartSent(complete, 0)
        )
    }

    @Test
    fun inconsistentTerminalStateCannotBeConstructed() {
        val parts = listOf(
            SmsPartResult(index = 0, status = SmsPartStatus.SENT_TO_NETWORK),
            SmsPartResult(index = 1, status = SmsPartStatus.PENDING)
        )
        try {
            MultipartSendOperation(
                operationId = "op-invalid",
                subscriptionId = 1,
                status = MultipartSendStatus.SENT_TO_NETWORK,
                parts = parts
            )
            throw AssertionError("Expected invalid operation state to be rejected.")
        } catch (_: IllegalArgumentException) {
            // Expected: terminal aggregate state must agree with every part.
        }
    }

    private fun operation() = MultipartSendOperation.create("op-test", subscriptionId = 1, partCount = 2)

    private fun dispatchingOperation(): MultipartSendOperation {
        val queued = applied(MultipartSendStateMachine.queue(operation()))
        return applied(MultipartSendStateMachine.startDispatch(queued))
    }

    private fun applied(transition: SendTransition): MultipartSendOperation {
        assertTrue("Expected applied transition but got $transition", transition is SendTransition.Applied)
        return (transition as SendTransition.Applied).operation
    }
}
