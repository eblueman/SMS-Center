package com.eblueman.smscenter.domain.send

enum class MultipartSendStatus {
    DRAFT,
    QUEUED,
    DISPATCHING,
    RECONCILIATION_REQUIRED,
    NOT_DISPATCHED,
    SENT_TO_NETWORK,
    PARTIALLY_SENT,
    FAILED,
    CANCELLED
}

enum class SmsPartStatus {
    PENDING,
    SENT_TO_NETWORK,
    FAILED
}

data class SmsPartResult(
    val index: Int,
    val status: SmsPartStatus = SmsPartStatus.PENDING,
    val failureCode: Int? = null
) {
    init {
        require(index >= 0) { "Part index must be non-negative." }
        require((status == SmsPartStatus.FAILED) == (failureCode != null)) {
            "A failure code is required only for failed parts."
        }
    }
}

/**
 * Immutable snapshot of a multipart send operation.
 *
 * The constructor copies the supplied parts, and the public getter returns a
 * detached copy so callers cannot mutate the operation through a mutable List
 * implementation or a cast.
 */
class MultipartSendOperation(
    val operationId: String,
    val subscriptionId: Int,
    val status: MultipartSendStatus,
    parts: List<SmsPartResult>
) {
    private val partSnapshot: List<SmsPartResult> = parts.toList()

    val parts: List<SmsPartResult>
        get() = partSnapshot.toList()

    val partCount: Int
        get() = partSnapshot.size

    init {
        require(operationId.isNotBlank()) { "Operation ID must not be blank." }
        require(subscriptionId >= 0) { "A resolved subscription ID is required." }
        require(partSnapshot.isNotEmpty()) { "A multipart operation must contain at least one part." }
        require(partSnapshot.map { it.index } == partSnapshot.indices.toList()) {
            "Part indexes must be contiguous and zero-based."
        }
        val allPending = partSnapshot.all { it.status == SmsPartStatus.PENDING }
        val allSent = partSnapshot.all { it.status == SmsPartStatus.SENT_TO_NETWORK }
        val allFailed = partSnapshot.all { it.status == SmsPartStatus.FAILED }
        val hasPending = partSnapshot.any { it.status == SmsPartStatus.PENDING }
        val hasSent = partSnapshot.any { it.status == SmsPartStatus.SENT_TO_NETWORK }
        val hasFailed = partSnapshot.any { it.status == SmsPartStatus.FAILED }
        when (status) {
            MultipartSendStatus.DRAFT,
            MultipartSendStatus.QUEUED,
            MultipartSendStatus.NOT_DISPATCHED,
            MultipartSendStatus.CANCELLED -> require(allPending) {
                "Draft, queued, not-dispatched and cancelled operations must have only pending parts."
            }
            MultipartSendStatus.DISPATCHING -> require(hasPending) {
                "Dispatching operations must have at least one pending part."
            }
            MultipartSendStatus.RECONCILIATION_REQUIRED -> require(hasPending) {
                "Reconciliation is required only while at least one part remains unresolved."
            }
            MultipartSendStatus.SENT_TO_NETWORK -> require(allSent) {
                "Sent-to-network operations must have all parts sent."
            }
            MultipartSendStatus.PARTIALLY_SENT -> require(!hasPending && hasSent && hasFailed) {
                "Partially sent operations must contain both sent and failed parts, with none pending."
            }
            MultipartSendStatus.FAILED -> require(allFailed) {
                "Failed operations must have all parts failed."
            }
        }
    }

    internal fun copy(
        status: MultipartSendStatus = this.status,
        parts: List<SmsPartResult> = partSnapshot
    ): MultipartSendOperation = MultipartSendOperation(
        operationId = operationId,
        subscriptionId = subscriptionId,
        status = status,
        parts = parts
    )

    companion object {
        fun create(
            operationId: String,
            subscriptionId: Int,
            partCount: Int
        ): MultipartSendOperation {
            require(partCount > 0) { "Part count must be greater than zero." }
            return MultipartSendOperation(
                operationId = operationId,
                subscriptionId = subscriptionId,
                status = MultipartSendStatus.DRAFT,
                parts = List(partCount) { index -> SmsPartResult(index = index) }
            )
        }
    }
}
