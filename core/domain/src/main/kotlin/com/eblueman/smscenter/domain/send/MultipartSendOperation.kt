package com.eblueman.smscenter.domain.send

enum class MultipartSendStatus {
    DRAFT,
    QUEUED,
    DISPATCHING,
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

data class MultipartSendOperation(
    val operationId: String,
    val subscriptionId: Int,
    val status: MultipartSendStatus,
    val parts: List<SmsPartResult>
) {
    init {
        require(operationId.isNotBlank()) { "Operation ID must not be blank." }
        require(subscriptionId >= 0) { "A resolved subscription ID is required." }
        require(parts.isNotEmpty()) { "A multipart operation must contain at least one part." }
        require(parts.map { it.index } == parts.indices.toList()) {
            "Part indexes must be contiguous and zero-based."
        }
        val allPending = parts.all { it.status == SmsPartStatus.PENDING }
        val allSent = parts.all { it.status == SmsPartStatus.SENT_TO_NETWORK }
        val allFailed = parts.all { it.status == SmsPartStatus.FAILED }
        val hasPending = parts.any { it.status == SmsPartStatus.PENDING }
        val hasSent = parts.any { it.status == SmsPartStatus.SENT_TO_NETWORK }
        val hasFailed = parts.any { it.status == SmsPartStatus.FAILED }
        when (status) {
            MultipartSendStatus.DRAFT,
            MultipartSendStatus.QUEUED,
            MultipartSendStatus.CANCELLED -> require(allPending) {
                "Draft, queued and cancelled operations must have only pending parts."
            }
            MultipartSendStatus.DISPATCHING -> require(hasPending) {
                "Dispatching operations must have at least one pending part."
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

    val partCount: Int
        get() = parts.size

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
