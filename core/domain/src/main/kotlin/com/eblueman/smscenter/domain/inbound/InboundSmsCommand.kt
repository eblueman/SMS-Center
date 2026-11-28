package com.eblueman.smscenter.domain.inbound

/**
 * A decoded inbound SMS segment as delivered by Android Telephony APIs.
 * Address and body are sensitive: keep in memory only until authorized
 * provider persistence completes. Never log or serialize into diagnostics.
 */
data class InboundSmsSegment(
    val originatingAddress: String,
    val body: String,
    val timestampMillis: Long,
    val subscriptionId: Int?
)

/**
 * Immutable, reassembled SMS command, separate from the outbound aggregate.
 * This is a transient command, not a second message database.
 */
class InboundSmsCommand private constructor(
    val originatingAddress: String,
    val body: String,
    val receivedAtEpochMillis: Long,
    val subscriptionId: Int?,
    val segmentCount: Int
) {
    init {
        require(originatingAddress.isNotBlank()) { "Originating address must not be blank." }
        require(body.isNotEmpty()) { "Inbound SMS body must not be empty." }
        require(receivedAtEpochMillis >= 0L) { "Receive timestamp must not be negative." }
        require(subscriptionId == null || subscriptionId >= 0) {
            "Subscription ID, when present, must be non-negative."
        }
        require(segmentCount in 1..MAX_SEGMENTS) { "Invalid inbound segment count." }
    }

    companion object {
        const val MAX_SEGMENTS = 255

        /**
         * Reassembles the ordered list supplied by
         * Telephony.Sms.Intents.getMessagesFromIntent.
         * Mixed-origin or mixed-subscription input is rejected. An absent
         * subscription remains unknown; no default SIM is inferred.
         */
        fun fromSegments(segments: List<InboundSmsSegment>): InboundSmsCommand {
            require(segments.isNotEmpty()) { "At least one SMS segment is required." }
            require(segments.size <= MAX_SEGMENTS) { "Inbound SMS exceeds the segment limit." }

            val first = segments.first()
            require(first.originatingAddress.isNotBlank()) {
                "Originating address must not be blank."
            }
            require(first.timestampMillis >= 0L) {
                "Receive timestamp must not be negative."
            }
            require(first.subscriptionId == null || first.subscriptionId >= 0) {
                "Subscription ID, when present, must be non-negative."
            }

            segments.forEach { segment ->
                require(segment.originatingAddress.isNotBlank()) {
                    "Originating address must not be blank."
                }
                require(segment.timestampMillis >= 0L) {
                    "Receive timestamp must not be negative."
                }
                require(segment.subscriptionId == null || segment.subscriptionId >= 0) {
                    "Subscription ID, when present, must be non-negative."
                }
                require(segment.originatingAddress == first.originatingAddress) {
                    "All segments must have the same originating address."
                }
                require(segment.subscriptionId == first.subscriptionId) {
                    "All segments must have the same subscription identity."
                }
            }

            val combinedBody = buildString {
                segments.forEach { append(it.body) }
            }
            require(combinedBody.isNotEmpty()) { "Inbound SMS body must not be empty." }

            return InboundSmsCommand(
                originatingAddress = first.originatingAddress,
                body = combinedBody,
                receivedAtEpochMillis = segments.minOf { it.timestampMillis },
                subscriptionId = first.subscriptionId,
                segmentCount = segments.size
            )
        }
    }
}
