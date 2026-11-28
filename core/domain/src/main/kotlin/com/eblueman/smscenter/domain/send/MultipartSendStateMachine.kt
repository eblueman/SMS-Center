package com.eblueman.smscenter.domain.send

enum class SendTransitionRejection {
    INVALID_STATUS,
    INVALID_PART_INDEX,
    PART_ALREADY_RESOLVED
}

sealed interface SendTransition {
    data class Applied(val operation: MultipartSendOperation) : SendTransition
    data class Rejected(val reason: SendTransitionRejection) : SendTransition
}

object MultipartSendStateMachine {
    fun queue(operation: MultipartSendOperation): SendTransition =
        if (operation.status == MultipartSendStatus.DRAFT) {
            applied(operation.copy(status = MultipartSendStatus.QUEUED))
        } else {
            rejected(SendTransitionRejection.INVALID_STATUS)
        }

    fun startDispatch(operation: MultipartSendOperation): SendTransition =
        if (operation.status == MultipartSendStatus.QUEUED) {
            applied(operation.copy(status = MultipartSendStatus.DISPATCHING))
        } else {
            rejected(SendTransitionRejection.INVALID_STATUS)
        }

    /**
     * A QUEUED operation is known not to have crossed the SmsManager boundary:
     * the dispatcher is forbidden to call the platform until DISPATCHING has
     * been durably committed. This transition is terminal and never authorizes
     * a retry or a later dispatch.
     */
    fun markNotDispatched(operation: MultipartSendOperation): SendTransition =
        if (operation.status == MultipartSendStatus.QUEUED) {
            applied(operation.copy(status = MultipartSendStatus.NOT_DISPATCHED))
        } else {
            rejected(SendTransitionRejection.INVALID_STATUS)
        }

    /**
     * Marks a dispatch whose external outcome can no longer be established
     * from local state. This transition never authorizes another dispatch.
     */
    fun requireReconciliation(operation: MultipartSendOperation): SendTransition =
        if (operation.status == MultipartSendStatus.DISPATCHING) {
            applied(operation.copy(status = MultipartSendStatus.RECONCILIATION_REQUIRED))
        } else {
            rejected(SendTransitionRejection.INVALID_STATUS)
        }

    fun recordPartSent(
        operation: MultipartSendOperation,
        partIndex: Int
    ): SendTransition = recordPartResult(
        operation = operation,
        partIndex = partIndex,
        status = SmsPartStatus.SENT_TO_NETWORK,
        failureCode = null
    )

    fun recordPartFailure(
        operation: MultipartSendOperation,
        partIndex: Int,
        failureCode: Int
    ): SendTransition = recordPartResult(
        operation = operation,
        partIndex = partIndex,
        status = SmsPartStatus.FAILED,
        failureCode = failureCode
    )

    fun cancel(operation: MultipartSendOperation): SendTransition =
        if (
            operation.status == MultipartSendStatus.DRAFT ||
            operation.status == MultipartSendStatus.QUEUED
        ) {
            applied(operation.copy(status = MultipartSendStatus.CANCELLED))
        } else {
            rejected(SendTransitionRejection.INVALID_STATUS)
        }

    private fun recordPartResult(
        operation: MultipartSendOperation,
        partIndex: Int,
        status: SmsPartStatus,
        failureCode: Int?
    ): SendTransition {
        if (
            operation.status != MultipartSendStatus.DISPATCHING &&
            operation.status != MultipartSendStatus.RECONCILIATION_REQUIRED
        ) {
            return rejected(SendTransitionRejection.INVALID_STATUS)
        }
        if (partIndex !in operation.parts.indices) {
            return rejected(SendTransitionRejection.INVALID_PART_INDEX)
        }
        if (operation.parts[partIndex].status != SmsPartStatus.PENDING) {
            return rejected(SendTransitionRejection.PART_ALREADY_RESOLVED)
        }

        val updatedParts = operation.parts.toMutableList().apply {
            this[partIndex] = SmsPartResult(
                index = partIndex,
                status = status,
                failureCode = failureCode
            )
        }
        val allResolved = updatedParts.none { it.status == SmsPartStatus.PENDING }
        val anySent = updatedParts.any { it.status == SmsPartStatus.SENT_TO_NETWORK }
        val anyFailed = updatedParts.any { it.status == SmsPartStatus.FAILED }

        val nextStatus = if (!allResolved) {
            if (operation.status == MultipartSendStatus.RECONCILIATION_REQUIRED) {
                MultipartSendStatus.RECONCILIATION_REQUIRED
            } else {
                MultipartSendStatus.DISPATCHING
            }
        } else {
            when {
                anySent && anyFailed -> MultipartSendStatus.PARTIALLY_SENT
                anySent -> MultipartSendStatus.SENT_TO_NETWORK
                else -> MultipartSendStatus.FAILED
            }
        }

        return applied(operation.copy(status = nextStatus, parts = updatedParts.toList()))
    }

    private fun applied(operation: MultipartSendOperation) = SendTransition.Applied(operation)
    private fun rejected(reason: SendTransitionRejection) = SendTransition.Rejected(reason)
}
