package com.eblueman.smscenter.platform.sms

import com.eblueman.smscenter.domain.send.MultipartSendOperation
import com.eblueman.smscenter.domain.send.MultipartSendStateMachine
import com.eblueman.smscenter.domain.send.RepositoryMutation
import com.eblueman.smscenter.domain.send.SendTransition
import com.eblueman.smscenter.domain.send.MultipartSendOperationRepository

fun interface DispatchReadiness {
    /** True only after startup recovery has completed successfully. */
    fun isReady(): Boolean
}

fun interface SmsSentCallbackHandleFactory {
    fun create(operationId: String, partIndex: Int, subscriptionId: Int): SmsPartSentCallbackHandle
}

sealed interface PersistedSmsDispatchResult {
    data class AcceptedByPlatform(val operationId: String) : PersistedSmsDispatchResult
    data class NotDispatched(val reason: Reason) : PersistedSmsDispatchResult
    data class PlatformOutcome(val result: SmsDispatchResult) : PersistedSmsDispatchResult
    data class OutcomeUnknown(val operationId: String) : PersistedSmsDispatchResult

    enum class Reason {
        INVALID_OPERATION_ID,
        CALLBACK_PREPARATION_FAILED,
        INVALID_CALLBACK_SET,
        INVALID_PREPARED_OPERATION,
        QUEUE_PERSISTENCE_FAILED,
        DISPATCH_STATE_PERSISTENCE_FAILED,
        INVALID_DOMAIN_TRANSITION,
        STARTUP_RECOVERY_NOT_COMPLETE
    }
}

/**
 * Enforces durable ordering around the non-transactional Android SMS boundary:
 * QUEUED is committed before callback handles are reserved; callback preparation
 * must succeed before DISPATCHING is committed; only then may SmsMultipartSender
 * invoke the platform gateway. Unsent handles are canceled on every pre-platform
 * failure path.
 *
 * A platform exception/result after DISPATCHING is intentionally not retried.
 * Startup recovery will conservatively mark unresolved parts for reconciliation.
 */
class PersistedMultipartSmsDispatcher(
    private val repository: MultipartSendOperationRepository,
    private val sender: SmsMultipartSender,
    private val callbackFactory: SmsSentCallbackHandleFactory,
    private val readiness: DispatchReadiness
) {
    fun dispatch(
        operationId: String,
        prepared: PreparedMultipartSms
    ): PersistedSmsDispatchResult {
        // Never block waiting for startup I/O: reject until recovery has completed.
        if (!readiness.isReady()) {
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.STARTUP_RECOVERY_NOT_COMPLETE
            )
        }

        if (!SmsSentCallbackContract.isValidOperationId(operationId)) {
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.INVALID_OPERATION_ID
            )
        }

        if (prepared.subscriptionId < 0 || prepared.partCount <= 0) {
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.INVALID_PREPARED_OPERATION
            )
        }

        val queued = when (
            val transition = MultipartSendStateMachine.queue(
                MultipartSendOperation.create(
                    operationId = operationId,
                    subscriptionId = prepared.subscriptionId,
                    partCount = prepared.partCount
                )
            )
        ) {
            is SendTransition.Applied -> transition.operation
            is SendTransition.Rejected -> return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.INVALID_DOMAIN_TRANSITION
            )
        }

        val inserted = try {
            repository.insertQueued(queued)
        } catch (_: RuntimeException) {
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.QUEUE_PERSISTENCE_FAILED
            )
        }
        if (inserted !is RepositoryMutation.Applied) {
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.QUEUE_PERSISTENCE_FAILED
            )
        }

        val callbacks = mutableListOf<SmsPartSentCallbackHandle>()
        try {
            repeat(prepared.partCount) { index ->
                callbacks += callbackFactory.create(operationId, index, prepared.subscriptionId)
            }
        } catch (_: RuntimeException) {
            cancelUnsentCallbacks(callbacks)
            markQueuedNotDispatched(operationId)
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.CALLBACK_PREPARATION_FAILED
            )
        }
        if (callbacks.size != prepared.partCount || callbacks.toSet().size != callbacks.size) {
            cancelUnsentCallbacks(callbacks)
            markQueuedNotDispatched(operationId)
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.INVALID_CALLBACK_SET
            )
        }

        val dispatching = try {
            repository.beginDispatch(operationId)
        } catch (_: RuntimeException) {
            cancelUnsentCallbacks(callbacks)
            markQueuedNotDispatched(operationId)
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.DISPATCH_STATE_PERSISTENCE_FAILED
            )
        }
        if (dispatching !is RepositoryMutation.Applied) {
            cancelUnsentCallbacks(callbacks)
            markQueuedNotDispatched(operationId)
            return PersistedSmsDispatchResult.NotDispatched(
                PersistedSmsDispatchResult.Reason.DISPATCH_STATE_PERSISTENCE_FAILED
            )
        }

        val result = try {
            sender.dispatch(prepared, callbacks)
        } catch (_: RuntimeException) {
            // DISPATCHING is durable; an unexpected platform exception is ambiguous.
            // Never retry automatically because the framework may have accepted the request.
            return PersistedSmsDispatchResult.OutcomeUnknown(operationId)
        }
        return if (result == SmsDispatchResult.AcceptedByPlatform) {
            PersistedSmsDispatchResult.AcceptedByPlatform(operationId)
        } else {
            PersistedSmsDispatchResult.PlatformOutcome(result)
        }
    }

    private fun cancelUnsentCallbacks(callbacks: List<SmsPartSentCallbackHandle>) {
        callbacks.forEach { callback ->
            try {
                callback.cancel()
            } catch (_: RuntimeException) {
                // Startup recovery retries exact-identity cleanup for queued operations.
            }
        }
    }

    private fun markQueuedNotDispatched(operationId: String) {
        try {
            repository.markNotDispatched(operationId)
        } catch (_: RuntimeException) {
            // A remaining QUEUED row is terminalized during startup recovery.
        }
    }
}

/** Android implementation of the opaque per-part callback-handle factory. */
class AndroidSmsSentCallbackHandleFactory(
    context: android.content.Context
) : SmsSentCallbackHandleFactory {
    private val pendingIntentFactory = AndroidSmsSentPendingIntentFactory(context)

    override fun create(
        operationId: String,
        partIndex: Int,
        subscriptionId: Int
    ): SmsPartSentCallbackHandle =
        AndroidPendingIntentCallbackHandle(
            pendingIntentFactory.create(operationId, partIndex, subscriptionId)
        )

    fun cancelIfPresent(operationId: String, partIndex: Int, subscriptionId: Int) {
        pendingIntentFactory.cancelIfPresent(operationId, partIndex, subscriptionId)
    }
}
