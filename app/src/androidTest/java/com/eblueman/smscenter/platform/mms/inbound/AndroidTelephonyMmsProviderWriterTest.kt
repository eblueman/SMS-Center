package com.eblueman.smscenter.platform.mms.inbound

import android.content.ContentValues
import android.net.Uri
import android.provider.Telephony
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsAddress
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsAddressType
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsPart
import com.eblueman.smscenter.domain.inbound.mms.ValidatedInboundMms
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidTelephonyMmsProviderWriterTest {

    @Test
    fun stagesMessageWritesChildrenAndPromotesOnlyAfterAllParts() {
        val provider = RecordingMmsGateway()
        val writer = AndroidTelephonyMmsProviderWriter(provider, requireDefaultSmsEligibility = {})

        val messageUri = writer.persist(validMessage(), threadId = 55L)

        assertEquals(Uri.parse("content://mms/100"), messageUri)
        assertEquals(
            listOf("draft", "address", "address", "part", "part", "part", "promote"),
            provider.events
        )

        val draft = provider.draftValues ?: error("Draft values were not captured.")
        assertEquals(2, draft.getAsInteger(Telephony.Mms.SUBSCRIPTION_ID))
        assertEquals(55L, draft.getAsLong(Telephony.Mms.THREAD_ID))
        assertEquals(1_700_000_000L, draft.getAsLong(Telephony.Mms.DATE))
        assertEquals(0x84, draft.getAsInteger(Telephony.Mms.MESSAGE_TYPE))
        assertEquals(0, draft.getAsInteger(Telephony.Mms.READ))
        assertEquals(0, draft.getAsInteger(Telephony.Mms.SEEN))
        assertEquals(0, draft.getAsInteger(Telephony.Mms.TEXT_ONLY))
        assertEquals(106, draft.getAsInteger(Telephony.Mms.SUBJECT_CHARSET))

        assertEquals(
            listOf(137, 151),
            provider.addressValues.map { it.getAsInteger(Telephony.Mms.Addr.TYPE) }
        )
        assertTrue(
            provider.addressValues.all {
                it.getAsInteger(Telephony.Mms.Addr.CHARSET) == 106
            }
        )

        val textPart = provider.partValues[0]
        assertEquals("text/plain", textPart.getAsString(Telephony.Mms.Part.CONTENT_TYPE))
        assertEquals("hello", textPart.getAsString(Telephony.Mms.Part.TEXT))
        assertEquals(0, textPart.getAsInteger(Telephony.Mms.Part.SEQ))

        val smilPart = provider.partValues[1]
        assertEquals("application/smil", smilPart.getAsString(Telephony.Mms.Part.CONTENT_TYPE))
        assertEquals("<smil/>", smilPart.getAsString(Telephony.Mms.Part.TEXT))
        assertEquals(-1, smilPart.getAsInteger(Telephony.Mms.Part.SEQ))

        val binaryPart = provider.partValues[2]
        assertEquals("image/jpeg", binaryPart.getAsString(Telephony.Mms.Part.CONTENT_TYPE))
        assertEquals(2, binaryPart.getAsInteger(Telephony.Mms.Part.SEQ))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part.TEXT))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part._DATA))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part.CONTENT_LOCATION))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part.FILENAME))

        assertArrayEquals(byteArrayOf(1, 2, 3, 4), provider.bytesForPart(202))
        assertEquals(1, provider.promotedRows)
        assertEquals(0, provider.deletedRows)
    }

    @Test
    fun marksTwoPartTextAndSmilMessageAsTextOnly() {
        val provider = RecordingMmsGateway()
        val writer = AndroidTelephonyMmsProviderWriter(provider, requireDefaultSmsEligibility = {})

        writer.persist(validTextOnlyMessage(), threadId = 55L)

        assertEquals(1, provider.draftValues?.getAsInteger(Telephony.Mms.TEXT_ONLY))
        assertEquals(-1, provider.partValues[1].getAsInteger(Telephony.Mms.Part.SEQ))
    }

    @Test
    fun failedPartInsertCompensatesByDeletingStagedParent() {
        val provider = RecordingMmsGateway(failPartInsert = true)
        val writer = AndroidTelephonyMmsProviderWriter(provider, requireDefaultSmsEligibility = {})

        assertThrows(IllegalStateException::class.java) {
            writer.persist(validMessage(), threadId = 55L)
        }

        assertEquals(1, provider.deletedRows)
        assertEquals(0, provider.promotedRows)
        assertEquals("delete-parent", provider.events.last())
    }

    @Test
    fun rejectsUnresolvedThreadBeforeCallingProvider() {
        val provider = RecordingMmsGateway()
        val writer = AndroidTelephonyMmsProviderWriter(provider, requireDefaultSmsEligibility = {})

        assertThrows(IllegalArgumentException::class.java) {
            writer.persist(validMessage(), threadId = 0L)
        }
        assertTrue(provider.events.isEmpty())
    }

    private fun validMessage(): ValidatedInboundMms {
        val addresses = listOf(
            InboundMmsAddress.create("+14155550100", InboundMmsAddressType.FROM),
            InboundMmsAddress.create("+14155550101", InboundMmsAddressType.TO)
        )
        val parts = listOf(
            InboundMmsPart.create(
                contentType = "text/plain",
                textContent = "hello"
            ),
            InboundMmsPart.create(
                contentType = "application/smil",
                textContent = "<smil/>"
            ),
            InboundMmsPart.create(
                contentType = "image/jpg",
                payload = byteArrayOf(1, 2, 3, 4),
                contentLocation = "file:///sender-controlled/path.jpg",
                fileName = "sender-name.jpg"
            )
        )
        return ValidatedInboundMms.create(
            subscriptionId = 2,
            receivedAtEpochMillis = 1_700_000_000_000L,
            contentType = "application/vnd.wap.multipart.related",
            messageSizeBytes = 16L,
            addresses = addresses,
            parts = parts,
            transactionId = "transaction-1",
            subject = "subject"
        )
    }

    private fun validTextOnlyMessage(): ValidatedInboundMms =
        ValidatedInboundMms.create(
            subscriptionId = 2,
            receivedAtEpochMillis = 1_700_000_000_000L,
            contentType = "application/vnd.wap.multipart.related",
            messageSizeBytes = 12L,
            addresses = listOf(
                InboundMmsAddress.create("+14155550100", InboundMmsAddressType.FROM),
                InboundMmsAddress.create("+14155550101", InboundMmsAddressType.TO)
            ),
            parts = listOf(
                InboundMmsPart.create("text/plain", textContent = "hello"),
                InboundMmsPart.create("application/smil", textContent = "<smil/>")
            ),
            transactionId = "transaction-text-only"
        )
}

private class RecordingMmsGateway(
    private val failPartInsert: Boolean = false
) : TelephonyMmsProviderGateway {

    val events = mutableListOf<String>()
    val addressValues = mutableListOf<ContentValues>()
    val partValues = mutableListOf<ContentValues>()
    var draftValues: ContentValues? = null
        private set
    var promotedRows = 0
        private set
    var deletedRows = 0
        private set

    private val binaryParts = mutableMapOf<Long, ByteArray>()
    private var nextPartId = 200L

    override fun insert(uri: Uri, values: ContentValues): Uri {
        val segments = uri.pathSegments
        return when {
            segments == listOf("drafts") -> {
                events += "draft"
                draftValues = ContentValues(values)
                Uri.parse("content://mms/100")
            }
            segments.size == 2 && segments[1] == "addr" -> {
                events += "address"
                addressValues += ContentValues(values)
                Uri.parse("content://mms/100/addr/${300L + addressValues.size}")
            }
            segments.size == 2 && segments[1] == "part" -> {
                events += "part"
                if (failPartInsert) error("Injected part insert failure.")
                partValues += ContentValues(values)
                val id = nextPartId++
                Uri.parse("content://mms/part/$id")
            }
            else -> error("Unexpected insert URI: $uri")
        }
    }

    override fun update(uri: Uri, values: ContentValues): Int {
        events += "promote"
        assertEquals(Uri.parse("content://mms/100"), uri)
        assertEquals(
            Telephony.Mms.MESSAGE_BOX_INBOX,
            values.getAsInteger(Telephony.Mms.MESSAGE_BOX)
        )
        promotedRows++
        return 1
    }

    override fun delete(uri: Uri): Int {
        events += "delete-parent"
        assertEquals(Uri.parse("content://mms/100"), uri)
        deletedRows++
        return 1
    }

    override fun openOutputStream(uri: Uri): OutputStream {
        val id = uri.lastPathSegment?.toLongOrNull()
            ?: error("Missing part ID.")
        return object : ByteArrayOutputStream() {
            override fun close() {
                super.close()
                binaryParts[id] = toByteArray()
            }
        }
    }

    fun bytesForPart(id: Long): ByteArray = requireNotNull(binaryParts[id])
}
