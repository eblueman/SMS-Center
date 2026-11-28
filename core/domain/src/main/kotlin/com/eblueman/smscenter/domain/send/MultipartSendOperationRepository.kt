package com.eblueman.smscenter.domain.send

/**
 * Durable boundary for multipart SMS operation state.
 *
 * Implementations must make each mutation atomic and durable before returning
 * [RepositoryMutation.Applied]. Calls may perform blocking storage I/O and
 * must therefore be made from an I/O executor, never the Android main thread.
 *
 * The repository stores operation metadata and per-part outcomes only. Message
 * bodies, destination addresses, contact data and OTP values are outside this
 * contract and must not be added to diagnostic metadata.
 */
interface MultipartSendOperationRepository {

    /**
     * Inserts a complete QUEUED snapshot. The operation and all of its PENDING
     * parts must become durable in one transaction. A duplicate operation ID
     * must not overwrite an existing operation.
     */
    fun insertQueued(operation: MultipartSendOperation): RepositoryMutation

    /**
     * Atomically changes QUEUED to DISPATCHING and durably commits that change.
     * The caller may invoke SmsManager only after receiving Applied. If this
     * method fails or returns any other result, dispatch must not occur.
     */
    fun beginDispatch(operationId: String): RepositoryMutation

    /**
     * Terminalizes one QUEUED operation known not to have crossed the SmsManager boundary.
     * This is used when callback preparation or durable dispatch transition fails.
     */
    fun markNotDispatched(operationId: String): RepositoryMutation

    /**
     * Atomically records one Android sent-result callback and updates the
     * aggregate operation state. A repeated identical callback is a no-op;
     * a conflicting callback for an already-resolved part is rejected.
     */
    fun recordPartCallback(
        operationId: String,
        partIndex: Int,
        result: SmsPartCallbackResult
    ): RepositoryMutation

    /**
     * Startup-only recovery, executed before the application enables new SMS
     * dispatches. QUEUED operations are terminalized as NOT_DISPATCHED because
     * the platform boundary is only reachable after a durable DISPATCHING
     * commit. DISPATCHING operations become RECONCILIATION_REQUIRED because
     * process death cannot establish whether SmsManager was invoked.
     *
     * This method never resends an operation. Callers must serialize startup
     * recovery before accepting new dispatch requests.
     */
    fun reconcileInterruptedOperations(): List<MultipartSendOperation>

    /** Returns the latest durable snapshot, or null when no operation exists. */
    fun find(operationId: String): MultipartSendOperation?
}

/** A callback outcome reported by Android's per-part sent PendingIntent. */
sealed interface SmsPartCallbackResult {
    data object SentToNetwork : SmsPartCallbackResult
    data class Failed(val failureCode: Int) : SmsPartCallbackResult
}

/**
 * Result of an atomic repository mutation.
 *
 * [Applied] means the returned snapshot is committed durably. [Duplicate]
 * means an identical callback was already committed and no write was needed.
 * [Rejected] means no state change was committed.
 */
sealed interface RepositoryMutation {
    data class Applied(val operation: MultipartSendOperation) : RepositoryMutation
    data class Duplicate(val operation: MultipartSendOperation) : RepositoryMutation
    data class AlreadyExists(val operationId: String) : RepositoryMutation
    data object NotFound : RepositoryMutation
    data class Rejected(val reason: RepositoryRejection) : RepositoryMutation
}

enum class RepositoryRejection {
    INVALID_OPERATION_STATUS,
    INVALID_PART_INDEX,
    PART_ALREADY_RESOLVED_WITH_DIFFERENT_RESULT
}
