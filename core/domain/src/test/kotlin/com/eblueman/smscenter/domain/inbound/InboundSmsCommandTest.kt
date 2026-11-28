package com.eblueman.smscenter.domain.inbound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class InboundSmsCommandTest {

    @Test
    fun singleSegmentIsConvertedWithoutInventingSubscription() {
        val command = InboundSmsCommand.fromSegments(
            listOf(segment(body = "Hello", subscriptionId = null))
        )

        assertEquals("+12025550123", command.originatingAddress)
        assertEquals("Hello", command.body)
        assertEquals(1_700_000_000_000, command.receivedAtEpochMillis)
        assertNull(command.subscriptionId)
        assertEquals(1, command.segmentCount)
    }

    @Test
    fun multipartSegmentsAreConcatenatedInPlatformSuppliedOrder() {
        val command = InboundSmsCommand.fromSegments(
            listOf(
                segment(body = "First ", timestamp = 300L, subscriptionId = 7),
                segment(body = "second", timestamp = 301L, subscriptionId = 7),
                segment(body = " part", timestamp = 299L, subscriptionId = 7)
            )
        )

        assertEquals("First second part", command.body)
        assertEquals(299L, command.receivedAtEpochMillis)
        assertEquals(3, command.segmentCount)
        assertEquals(7, command.subscriptionId)
    }

    @Test
    fun emptySegmentListIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(emptyList())
        }
    }

    @Test
    fun mixedOriginatingAddressesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(
                listOf(
                    segment(body = "A", sender = "+12025550123"),
                    segment(body = "B", sender = "+12025550999")
                )
            )
        }
    }

    @Test
    fun mixedSubscriptionIdentitiesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(
                listOf(
                    segment(body = "A", subscriptionId = 1),
                    segment(body = "B", subscriptionId = 2)
                )
            )
        }
    }

    @Test
    fun unknownSubscriptionRemainsUnknownAcrossSegments() {
        val command = InboundSmsCommand.fromSegments(
            listOf(segment(body = "A"), segment(body = "B"))
        )

        assertNull(command.subscriptionId)
        assertEquals("AB", command.body)
    }

    @Test
    fun negativeSubscriptionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(listOf(segment(body = "A", subscriptionId = -1)))
        }
    }

    @Test
    fun negativeTimestampIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(listOf(segment(body = "A", timestamp = -1L)))
        }
    }

    @Test
    fun blankOriginatingAddressIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(listOf(segment(body = "A", sender = " ")))
        }
    }

    @Test
    fun emptyReassembledBodyIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(listOf(segment(body = "")))
        }
    }

    @Test
    fun moreThanPlatformSegmentLimitIsRejected() {
        val segments = List(InboundSmsCommand.MAX_SEGMENTS + 1) { index ->
            segment(body = index.toString())
        }

        assertThrows(IllegalArgumentException::class.java) {
            InboundSmsCommand.fromSegments(segments)
        }
    }

    private fun segment(
        body: String,
        sender: String = "+12025550123",
        timestamp: Long = 1_700_000_000_000,
        subscriptionId: Int? = null
    ) = InboundSmsSegment(
        originatingAddress = sender,
        body = body,
        timestampMillis = timestamp,
        subscriptionId = subscriptionId
    )
}
