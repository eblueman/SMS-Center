package com.eblueman.smscenter.domain.inbound.mms

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Test

class ValidatedInboundMmsTest {

    @Test
    fun requiresExplicitNonNegativeSubscription() {
        assertThrows(IllegalArgumentException::class.java) {
            validMessage(subscriptionId = -1)
        }
    }

    @Test
    fun requiresExactlyOneSenderAddress() {
        val addresses = listOf(
            InboundMmsAddress.create("+15550000001", InboundMmsAddressType.TO)
        )
        assertThrows(IllegalArgumentException::class.java) {
            ValidatedInboundMms.create(
                subscriptionId = 3,
                receivedAtEpochMillis = 1L,
                contentType = "application/vnd.wap.multipart.related",
                messageSizeBytes = 1L,
                addresses = addresses,
                parts = listOf(part())
            )
        }
    }

    @Test
    fun rejectsExcessivePartCount() {
        val parts = (1..(ValidatedInboundMms.MAX_PARTS + 1)).map { part() }
        assertThrows(IllegalArgumentException::class.java) {
            validMessage(parts = parts)
        }
    }

    @Test
    fun rejectsFileNameContainingPathSeparators() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundMmsPart.create(
                contentType = "image/jpeg",
                payload = byteArrayOf(1),
                fileName = "../private.jpg"
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            InboundMmsPart.create(
                contentType = "image/jpeg",
                payload = byteArrayOf(1),
                fileName = "folder\\\\private.jpg"
            )
        }
    }

    @Test
    fun rejectsCombinedPartPayloadAboveEightMiB() {
        val chunk = ByteArray(4 * 1024 * 1024)
        val parts = listOf(
            InboundMmsPart.create("application/octet-stream", chunk),
            InboundMmsPart.create("application/octet-stream", chunk),
            InboundMmsPart.create("application/octet-stream", byteArrayOf(1))
        )
        assertThrows(IllegalArgumentException::class.java) {
            validMessage(
                parts = parts,
                messageSizeBytes = ValidatedInboundMms.MAX_MESSAGE_SIZE_BYTES
            )
        }
    }

    @Test
    fun transactionIdLimitCountsUtf8Bytes() {
        val transactionId = "é".repeat(65)
        assertThrows(IllegalArgumentException::class.java) {
            ValidatedInboundMms.create(
                subscriptionId = 3,
                receivedAtEpochMillis = 1L,
                contentType = "application/vnd.wap.multipart.related",
                messageSizeBytes = 1L,
                addresses = listOf(
                    InboundMmsAddress.create("+15550000001", InboundMmsAddressType.FROM)
                ),
                parts = listOf(part()),
                transactionId = transactionId
            )
        }
    }

    @Test
    fun validatesCharsetRangeAndPreservesDisposition() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundMmsPart.create(
                contentType = "text/plain",
                charset = 65_536,
                textContent = "x"
            )
        }
        val part = InboundMmsPart.create(
            contentType = "text/plain",
            charset = 106,
            contentDisposition = "inline",
            textContent = "A"
        )
        assertEquals(106, part.charset)
        assertEquals("inline", part.contentDisposition)
    }

    @Test
    fun normalizesMimeTypesBeforeApplyingStorageRules() {
        val part = InboundMmsPart.create(
            contentType = "TEXT/PLAIN",
            textContent = "hello"
        )
        assertEquals("text/plain", part.contentType)

        val message = ValidatedInboundMms.create(
            subscriptionId = 3,
            receivedAtEpochMillis = 1L,
            contentType = "APPLICATION/VND.WAP.MULTIPART.RELATED",
            messageSizeBytes = part.sizeBytes.toLong(),
            addresses = listOf(
                InboundMmsAddress.create("+15550000001", InboundMmsAddressType.FROM)
            ),
            parts = listOf(part)
        )
        assertEquals("application/vnd.wap.multipart.related", message.contentType)
    }

    @Test
    fun inlineTextAndSmilAreNotExposedAsBinaryStreams() {
        val text = InboundMmsPart.create(
            contentType = "text/plain",
            textContent = "hello"
        )
        assertEquals(5, text.sizeBytes)
        assertEquals("hello", text.textContent)
        assertThrows(IllegalArgumentException::class.java) {
            InboundMmsPart.create(
                contentType = "application/smil",
                payload = byteArrayOf(1)
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            text.openStream()
        }
    }

    @Test
    fun partPayloadIsDefensivelyCopiedAndStreamCanBeReopened() {
        val source = byteArrayOf(1, 2, 3)
        val part = part(payload = source)
        source[0] = 99

        assertArrayEquals(byteArrayOf(1, 2, 3), part.openStream().use { it.readBytes() })
        assertArrayEquals(byteArrayOf(1, 2, 3), part.openStream().use { it.readBytes() })
    }

    @Test
    fun validatedCollectionsCannotBeMutatedThroughACast() {
        val message = validMessage()
        try {
            (message.parts as MutableList<InboundMmsPart>).clear()
            fail("Expected unmodifiable parts list.")
        } catch (_: UnsupportedOperationException) {
            // Expected: provider input remains stable after validation.
        }
        assertEquals(1, message.parts.size)
    }

    @Test
    fun snapshotsCallerOwnedCollections() {
        val addresses = mutableListOf(
            InboundMmsAddress.create("+15550000001", InboundMmsAddressType.FROM)
        )
        val parts = mutableListOf(part())
        val message = ValidatedInboundMms.create(
            subscriptionId = 3,
            receivedAtEpochMillis = 1L,
            contentType = "application/vnd.wap.multipart.related",
            messageSizeBytes = 3L,
            addresses = addresses,
            parts = parts
        )

        addresses.clear()
        parts.clear()

        assertEquals(1, message.addresses.size)
        assertEquals(1, message.parts.size)
    }

    @Test
    fun rejectsInvalidMimeTypeAndControlCharacters() {
        assertThrows(IllegalArgumentException::class.java) {
            InboundMmsPart.create("image/jpeg\ntext/plain", byteArrayOf(1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            InboundMmsAddress.create("sender\nBcc: attacker", InboundMmsAddressType.FROM)
        }
    }

    private fun validMessage(
        subscriptionId: Int = 3,
        parts: List<InboundMmsPart> = listOf(part()),
        messageSizeBytes: Long = parts.sumOf { it.sizeBytes.toLong() }
    ): ValidatedInboundMms = ValidatedInboundMms.create(
        subscriptionId = subscriptionId,
        receivedAtEpochMillis = 1_700_000_000_000L,
        contentType = "application/vnd.wap.multipart.related",
        messageSizeBytes = messageSizeBytes,
        addresses = listOf(
            InboundMmsAddress.create("+15550000001", InboundMmsAddressType.FROM),
            InboundMmsAddress.create("+15550000002", InboundMmsAddressType.TO)
        ),
        parts = parts,
        transactionId = "tx-123",
        subject = "Test MMS"
    )

    private fun part(payload: ByteArray = byteArrayOf(1, 2, 3)): InboundMmsPart =
        InboundMmsPart.create(
            contentType = "application/octet-stream",
            payload = payload,
            contentId = "part-1",
            fileName = "message.txt"
        )
}
