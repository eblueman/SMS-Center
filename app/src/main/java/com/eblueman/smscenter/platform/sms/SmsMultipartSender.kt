package com.eblueman.smscenter.platform.sms

/**
 * Prepared SMS operation. Message text is excluded from toString(); never log
 * this object or its parts/destination.
 */
class PreparedMultipartSms internal constructor(
    val subscriptionId: Int,
    val destinationAddress: String,
    parts: List<String>
) {
    private val partSnapshot: List<String> = parts.toList()
    val parts: List<String> get() = partSnapshot.toList()
    val partCount: Int get() = partSnapshot.size

    override fun toString(): String =
        "PreparedMultipartSms(subscriptionId=$subscriptionId, partCount=$partCount)"
}

enum class SmsPlatformFailureReason {
    PERMISSION_OR_ROLE_REQUIRED,
    PLATFORM_UNAVAILABLE,
    INVALID_SUBSCRIPTION_OR_ARGUMENT,
    UNSUPPORTED_OPERATION
}

sealed interface SmsPreparationResult {
    data class Ready(val operation: PreparedMultipartSms) : SmsPreparationResult
    data class Rejected(val reason: Reason) : SmsPreparationResult
    data class PlatformFailure(val reason: SmsPlatformFailureReason) : SmsPreparationResult

    enum class Reason {
        INVALID_SUBSCRIPTION,
        EMPTY_DESTINATION,
        EMPTY_MESSAGE,
        NO_MESSAGE_PARTS,
        EMPTY_MESSAGE_PART
    }
}

sealed interface SmsDispatchResult {
    data object AcceptedByPlatform : SmsDispatchResult
    data class Rejected(val reason: Reason) : SmsDispatchResult
    data class PlatformFailure(val reason: SmsPlatformFailureReason) : SmsDispatchResult

    enum class Reason {
        CALLBACK_COUNT_MISMATCH,
        INVALID_CALLBACK_SET
    }
}

/**
 * Coordinates segmentation and dispatch. Segmentation is delegated to the
 * platform SmsManager; no fixed segment length or count is assumed.
 *
 * A successful dispatch return means only that the platform API accepted the
 * request. It does not mean the SMS was delivered. Expected synchronous
 * platform failures are converted to non-sensitive result categories.
 */
class SmsMultipartSender(
    private val gateway: SmsPlatformGateway
) {
    fun prepare(
        subscriptionId: Int,
        destinationAddress: String,
        messageBody: String
    ): SmsPreparationResult {
        if (subscriptionId < 0) {
            return SmsPreparationResult.Rejected(SmsPreparationResult.Reason.INVALID_SUBSCRIPTION)
        }
        if (destinationAddress.isBlank()) {
            return SmsPreparationResult.Rejected(SmsPreparationResult.Reason.EMPTY_DESTINATION)
        }
        if (messageBody.isEmpty()) {
            return SmsPreparationResult.Rejected(SmsPreparationResult.Reason.EMPTY_MESSAGE)
        }

        val parts = try {
            gateway.divideMessage(subscriptionId, messageBody)
        } catch (failure: SecurityException) {
            return SmsPreparationResult.PlatformFailure(
                SmsPlatformFailureReason.PERMISSION_OR_ROLE_REQUIRED
            )
        } catch (failure: UnsupportedOperationException) {
            return SmsPreparationResult.PlatformFailure(
                SmsPlatformFailureReason.UNSUPPORTED_OPERATION
            )
        } catch (failure: IllegalArgumentException) {
            return SmsPreparationResult.PlatformFailure(
                SmsPlatformFailureReason.INVALID_SUBSCRIPTION_OR_ARGUMENT
            )
        } catch (failure: IllegalStateException) {
            return SmsPreparationResult.PlatformFailure(
                SmsPlatformFailureReason.PLATFORM_UNAVAILABLE
            )
        }

        if (parts.isEmpty()) {
            return SmsPreparationResult.Rejected(SmsPreparationResult.Reason.NO_MESSAGE_PARTS)
        }
        if (parts.any { it.isEmpty() }) {
            return SmsPreparationResult.Rejected(SmsPreparationResult.Reason.EMPTY_MESSAGE_PART)
        }

        return SmsPreparationResult.Ready(
            PreparedMultipartSms(subscriptionId, destinationAddress, parts)
        )
    }

    fun dispatch(
        operation: PreparedMultipartSms,
        sentCallbacks: List<SmsPartSentCallbackHandle>
    ): SmsDispatchResult {
        if (sentCallbacks.size != operation.partCount) {
            return SmsDispatchResult.Rejected(SmsDispatchResult.Reason.CALLBACK_COUNT_MISMATCH)
        }
        if (sentCallbacks.toSet().size != sentCallbacks.size) {
            return SmsDispatchResult.Rejected(SmsDispatchResult.Reason.INVALID_CALLBACK_SET)
        }

        try {
            gateway.sendMultipartTextMessage(
                subscriptionId = operation.subscriptionId,
                destinationAddress = operation.destinationAddress,
                parts = operation.parts,
                sentCallbacks = sentCallbacks.toList()
            )
        } catch (failure: SecurityException) {
            return SmsDispatchResult.PlatformFailure(
                SmsPlatformFailureReason.PERMISSION_OR_ROLE_REQUIRED
            )
        } catch (failure: UnsupportedOperationException) {
            return SmsDispatchResult.PlatformFailure(
                SmsPlatformFailureReason.UNSUPPORTED_OPERATION
            )
        } catch (failure: IllegalArgumentException) {
            return SmsDispatchResult.PlatformFailure(
                SmsPlatformFailureReason.INVALID_SUBSCRIPTION_OR_ARGUMENT
            )
        } catch (failure: IllegalStateException) {
            return SmsDispatchResult.PlatformFailure(
                SmsPlatformFailureReason.PLATFORM_UNAVAILABLE
            )
        }
        return SmsDispatchResult.AcceptedByPlatform
    }
}
