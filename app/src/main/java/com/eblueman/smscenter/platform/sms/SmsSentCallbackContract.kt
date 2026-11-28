package com.eblueman.smscenter.platform.sms

/**
 * Non-sensitive result of one Android sent callback.
 *
 * SENT_TO_NETWORK means the platform reported successful submission; it is
 * not a delivery receipt.
 */
data class SmsSentCallbackEvent(
    val operationId: String,
    val partIndex: Int,
    val subscriptionId: Int,
    val result: Result,
    val failureCode: Int?
) {
    enum class Result { SENT_TO_NETWORK, FAILED }

    init {
        require(SmsSentCallbackContract.isValidOperationId(operationId))
        require(partIndex >= 0)
        require(subscriptionId >= 0)
        require((result == Result.FAILED) == (failureCode != null))
    }
}

/** Stable, non-sensitive metadata contract shared by factory and receiver. */
object SmsSentCallbackContract {
    const val ACTION_PART_SENT = "com.eblueman.smscenter.action.SMS_PART_SENT"
    const val EXTRA_SCHEMA_VERSION = "schema_version"
    const val EXTRA_OPERATION_ID = "operation_id"
    const val EXTRA_PART_INDEX = "part_index"
    const val EXTRA_SUBSCRIPTION_ID = "subscription_id"
    const val SCHEMA_VERSION = 1
    const val MAX_OPERATION_ID_LENGTH = 64

    fun isValidOperationId(value: String): Boolean =
        value.length in 1..MAX_OPERATION_ID_LENGTH &&
            value.all { it.isLetterOrDigit() || it == '-' || it == '_' }
}
