package com.eblueman.smscenter.platform.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsMultipartSenderTest {
    private class Callback(private val id: Int) : SmsPartSentCallbackHandle {
        override fun cancel() = Unit
        override fun equals(other: Any?): Boolean = other is Callback && other.id == id
        override fun hashCode(): Int = id
    }

    private class FakeGateway(
        private val dividedParts: List<String>,
        private val divideFailure: RuntimeException? = null,
        private val dispatchFailure: RuntimeException? = null
    ) : SmsPlatformGateway {
        var dispatchedSubscription: Int? = null
        var dispatchedDestination: String? = null
        var dispatchedParts: List<String>? = null
        var dispatchedCallbacks: List<SmsPartSentCallbackHandle>? = null

        override fun divideMessage(subscriptionId: Int, messageBody: String): List<String> {
            divideFailure?.let { throw it }
            return dividedParts
        }

        override fun sendMultipartTextMessage(
            subscriptionId: Int,
            destinationAddress: String,
            parts: List<String>,
            sentCallbacks: List<SmsPartSentCallbackHandle>
        ) {
            dispatchFailure?.let { throw it }
            dispatchedSubscription = subscriptionId
            dispatchedDestination = destinationAddress
            dispatchedParts = parts
            dispatchedCallbacks = sentCallbacks
        }
    }

    @Test
    fun prepareUsesPlatformSegmentationAndPreservesSubscription() {
        val gateway = FakeGateway(listOf("part-1", "part-2", "part-3"))
        val result = SmsMultipartSender(gateway).prepare(42, "+491234", "long message")

        assertTrue(result is SmsPreparationResult.Ready)
        val operation = (result as SmsPreparationResult.Ready).operation
        assertEquals(42, operation.subscriptionId)
        assertEquals(3, operation.partCount)
        assertEquals(listOf("part-1", "part-2", "part-3"), operation.parts)
    }

    @Test
    fun prepareRejectsInvalidInputsBeforePlatformCall() {
        val gateway = FakeGateway(listOf("one"))
        val sender = SmsMultipartSender(gateway)

        assertEquals(
            SmsPreparationResult.Reason.INVALID_SUBSCRIPTION,
            (sender.prepare(-1, "+491234", "text") as SmsPreparationResult.Rejected).reason
        )
        assertEquals(
            SmsPreparationResult.Reason.EMPTY_DESTINATION,
            (sender.prepare(1, " ", "text") as SmsPreparationResult.Rejected).reason
        )
        assertEquals(
            SmsPreparationResult.Reason.EMPTY_MESSAGE,
            (sender.prepare(1, "+491234", "") as SmsPreparationResult.Rejected).reason
        )
    }

    @Test
    fun prepareRejectsEmptyOrMalformedPlatformSegments() {
        val noParts = SmsMultipartSender(FakeGateway(emptyList()))
            .prepare(1, "+491234", "text") as SmsPreparationResult.Rejected
        val emptyPart = SmsMultipartSender(FakeGateway(listOf("one", "")))
            .prepare(1, "+491234", "text") as SmsPreparationResult.Rejected

        assertEquals(SmsPreparationResult.Reason.NO_MESSAGE_PARTS, noParts.reason)
        assertEquals(SmsPreparationResult.Reason.EMPTY_MESSAGE_PART, emptyPart.reason)
    }

    @Test
    fun dispatchRequiresOneDistinctCallbackPerPartAndUsesSelectedSubscription() {
        val gateway = FakeGateway(listOf("one", "two"))
        val sender = SmsMultipartSender(gateway)
        val operation = (sender.prepare(7, "+491234", "text") as SmsPreparationResult.Ready).operation

        assertEquals(
            SmsDispatchResult.Reason.CALLBACK_COUNT_MISMATCH,
            (sender.dispatch(operation, listOf(Callback(1))) as SmsDispatchResult.Rejected).reason
        )
        assertEquals(
            SmsDispatchResult.Reason.INVALID_CALLBACK_SET,
            (sender.dispatch(operation, listOf(Callback(1), Callback(1))) as SmsDispatchResult.Rejected).reason
        )

        val callbacks = listOf(Callback(1), Callback(2))
        assertEquals(SmsDispatchResult.AcceptedByPlatform, sender.dispatch(operation, callbacks))
        assertEquals(7, gateway.dispatchedSubscription)
        assertEquals("+491234", gateway.dispatchedDestination)
        assertEquals(listOf("one", "two"), gateway.dispatchedParts)
        assertEquals(callbacks, gateway.dispatchedCallbacks)
    }

    @Test
    fun preparedPartsGetterReturnsDetachedSnapshot() {
        val operation = (
            SmsMultipartSender(FakeGateway(listOf("one", "two")))
                .prepare(5, "+491234", "body") as SmsPreparationResult.Ready
            ).operation

        @Suppress("UNCHECKED_CAST")
        val exposed = operation.parts as MutableList<String>
        exposed[0] = "tampered"

        assertEquals(listOf("one", "two"), operation.parts)
    }

    @Test
    fun preparedOperationStringDoesNotExposeDestinationOrMessageParts() {
        val operation = (
            SmsMultipartSender(FakeGateway(listOf("secret-body")))
                .prepare(5, "+49123456789", "secret-body") as SmsPreparationResult.Ready
            ).operation

        val rendered = operation.toString()
        assertFalse(rendered.contains("secret-body"))
        assertFalse(rendered.contains("+49123456789"))
    }

    @Test
    fun prepareMapsExpectedPlatformFailuresWithoutExposingExceptionText() {
        val result = SmsMultipartSender(
            FakeGateway(emptyList(), divideFailure = SecurityException("private detail"))
        ).prepare(1, "+491234", "body")

        assertEquals(
            SmsPlatformFailureReason.PERMISSION_OR_ROLE_REQUIRED,
            (result as SmsPreparationResult.PlatformFailure).reason
        )
        assertFalse(result.toString().contains("private detail"))
    }

    @Test
    fun dispatchMapsSynchronousPlatformFailuresWithoutClaimingAcceptance() {
        val operation = (
            SmsMultipartSender(FakeGateway(listOf("one")))
                .prepare(1, "+491234", "body") as SmsPreparationResult.Ready
            ).operation
        val result = SmsMultipartSender(
            FakeGateway(
                listOf("one"),
                dispatchFailure = UnsupportedOperationException("private detail")
            )
        ).dispatch(operation, listOf(Callback(1)))

        assertEquals(
            SmsPlatformFailureReason.UNSUPPORTED_OPERATION,
            (result as SmsDispatchResult.PlatformFailure).reason
        )
        assertFalse(result.toString().contains("private detail"))
    }

    @Test
    fun dispatchMapsInvalidArgumentsAndUnavailablePlatform() {
        val operation = (
            SmsMultipartSender(FakeGateway(listOf("one")))
                .prepare(1, "+491234", "body") as SmsPreparationResult.Ready
            ).operation

        val invalid = SmsMultipartSender(
            FakeGateway(listOf("one"), dispatchFailure = IllegalArgumentException("secret"))
        ).dispatch(operation, listOf(Callback(1)))
        val unavailable = SmsMultipartSender(
            FakeGateway(listOf("one"), dispatchFailure = IllegalStateException("secret"))
        ).dispatch(operation, listOf(Callback(1)))

        assertEquals(
            SmsPlatformFailureReason.INVALID_SUBSCRIPTION_OR_ARGUMENT,
            (invalid as SmsDispatchResult.PlatformFailure).reason
        )
        assertEquals(
            SmsPlatformFailureReason.PLATFORM_UNAVAILABLE,
            (unavailable as SmsDispatchResult.PlatformFailure).reason
        )
    }
}
