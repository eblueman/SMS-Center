package com.eblueman.smscenter.domain.send

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultipartSendReconciliationTest {
    @Test
    fun dispatchingOperationCanEnterReconciliationRequired() {
        val unknown = applied(MultipartSendStateMachine.requireReconciliation(dispatchingOperation()))

        assertEquals(MultipartSendStatus.RECONCILIATION_REQUIRED, unknown.status)
        assertTrue(unknown.parts.all { it.status == SmsPartStatus.PENDING })
    }

    @Test
    fun lateCallbackResolvesPartButKeepsRemainingOperationAmbiguous() {
        val unknown = applied(MultipartSendStateMachine.requireReconciliation(dispatchingOperation()))
        val updated = applied(MultipartSendStateMachine.recordPartSent(unknown, 0))

        assertEquals(MultipartSendStatus.RECONCILIATION_REQUIRED, updated.status)
        assertEquals(SmsPartStatus.SENT_TO_NETWORK, updated.parts[0].status)
        assertEquals(SmsPartStatus.PENDING, updated.parts[1].status)
    }

    @Test
    fun allLateSuccessCallbacksResolveToSentToNetwork() {
        val unknown = applied(MultipartSendStateMachine.requireReconciliation(dispatchingOperation()))
        val first = applied(MultipartSendStateMachine.recordPartSent(unknown, 0))
        val complete = applied(MultipartSendStateMachine.recordPartSent(first, 1))

        assertEquals(MultipartSendStatus.SENT_TO_NETWORK, complete.status)
        assertTrue(complete.parts.all { it.status == SmsPartStatus.SENT_TO_NETWORK })
    }

    @Test
    fun lateMixedCallbacksResolveToPartiallySent() {
        val unknown = applied(MultipartSendStateMachine.requireReconciliation(dispatchingOperation()))
        val first = applied(MultipartSendStateMachine.recordPartFailure(unknown, 0, 7))
        val complete = applied(MultipartSendStateMachine.recordPartSent(first, 1))

        assertEquals(MultipartSendStatus.PARTIALLY_SENT, complete.status)
        assertEquals(SmsPartStatus.FAILED, complete.parts[0].status)
        assertEquals(SmsPartStatus.SENT_TO_NETWORK, complete.parts[1].status)
    }

    @Test
    fun duplicateLateCallbackIsRejected() {
        val unknown = applied(MultipartSendStateMachine.requireReconciliation(dispatchingOperation()))
        val once = applied(MultipartSendStateMachine.recordPartSent(unknown, 0))

        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.PART_ALREADY_RESOLVED),
            MultipartSendStateMachine.recordPartSent(once, 0)
        )
    }

    @Test
    fun reconciliationCannotBeStartedForQueuedOrTerminalOperation() {
        val queued = applied(MultipartSendStateMachine.queue(operation()))
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.requireReconciliation(queued)
        )
        val sent = applied(MultipartSendStateMachine.recordPartSent(
            applied(MultipartSendStateMachine.recordPartSent(dispatchingOperation(), 0)), 1
        ))
        assertEquals(
            SendTransition.Rejected(SendTransitionRejection.INVALID_STATUS),
            MultipartSendStateMachine.requireReconciliation(sent)
        )
    }

    private fun operation() =
        MultipartSendOperation.create("op-reconcile", subscriptionId = 1, partCount = 2)

    private fun dispatchingOperation(): MultipartSendOperation {
        val queued = applied(MultipartSendStateMachine.queue(operation()))
        return applied(MultipartSendStateMachine.startDispatch(queued))
    }

    private fun applied(transition: SendTransition): MultipartSendOperation {
        assertTrue("Expected applied transition but got $transition", transition is SendTransition.Applied)
        return (transition as SendTransition.Applied).operation
    }
}
