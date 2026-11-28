package com.eblueman.smscenter.platform.sms

/**
 * Opaque callback token created by the platform layer for exactly one SMS part.
 * The token must identify a unique, explicit sent-result callback.
 */
interface SmsPartSentCallbackHandle {
    /** Cancels an unsent callback reservation; never call after SmsManager may have accepted it. */
    fun cancel()
}

/**
 * Platform boundary for SMS-only multipart dispatch.
 * Implementations must not fall back to MMS or silently change subscriptions.
 */
interface SmsPlatformGateway {
    fun divideMessage(subscriptionId: Int, messageBody: String): List<String>

    fun sendMultipartTextMessage(
        subscriptionId: Int,
        destinationAddress: String,
        parts: List<String>,
        sentCallbacks: List<SmsPartSentCallbackHandle>
    )
}
