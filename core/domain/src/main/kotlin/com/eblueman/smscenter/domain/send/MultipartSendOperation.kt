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
