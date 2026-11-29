package com.eblueman.smscenter.platform.mms.inbound

import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import android.test.mock.MockContentProvider
import android.test.mock.MockContentResolver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsAddress
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsAddressType
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsPart
import com.eblueman.smscenter.domain.inbound.mms.ValidatedInboundMms
import java.io.File
import java.io.FileNotFoundException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidTelephonyMmsProviderWriterTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun stagesMessageWritesChildrenAndPromotesOnlyAfterAllParts() {
        val provider = RecordingMmsProvider(context)
        val resolver = resolverWith(provider)
        val writer = AndroidTelephonyMmsProviderWriter(
            context = context,
            resolver = resolver,
            smsRoleEligibilityCheck = {}
        )

        val messageUri = writer.persist(validMessage(), threadId = 55L)

        assertEquals(Uri.parse("content://mms/100"), messageUri)
        assertEquals(
            listOf("draft", "address", "address", "part", "part", "promote"),
            provider.events
        )

        val draft = provider.draftValues ?: error("Draft values were not captured.")
        assertEquals(2, draft.getAsInteger(Telephony.Mms.SUBSCRIPTION_ID))
        assertEquals(55L, draft.getAsLong(Telephony.Mms.THREAD_ID))
        assertEquals(1_700_000L, draft.getAsLong(Telephony.Mms.DATE))
        assertEquals(0x84, draft.getAsInteger(Telephony.Mms.MESSAGE_TYPE))
        assertEquals(0, draft.getAsInteger(Telephony.Mms.READ))
        assertEquals(0, draft.getAsInteger(Telephony.Mms.SEEN))

        assertEquals(
            listOf(137, 151),
            provider.addressValues.map { it.getAsInteger(Telephony.Mms.Addr.TYPE) }
        )

        val textPart = provider.partValues[0]
        assertEquals("text/plain", textPart.getAsString(Telephony.Mms.Part.CONTENT_TYPE))
        assertEquals("hello", textPart.getAsString(Telephony.Mms.Part.TEXT))

        val binaryPart = provider.partValues[1]
        assertEquals("image/jpeg", binaryPart.getAsString(Telephony.Mms.Part.CONTENT_TYPE))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part.TEXT))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part._DATA))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part.CONTENT_LOCATION))
        assertFalse(binaryPart.containsKey(Telephony.Mms.Part.FILENAME))

        assertArrayEquals(byteArrayOf(1, 2, 3, 4), provider.bytesForPart(201))
        assertEquals(1, provider.promotedRows)
        assertEquals(0, provider.deletedRows)
    }

    @Test
    fun failedPartInsertCompensatesByDeletingStagedParent() {
        val provider = RecordingMmsProvider(context, failPartInsert = true)
        val writer = AndroidTelephonyMmsProviderWriter(
            context = context,
            resolver = resolverWith(provider),
            smsRoleEligibilityCheck = {}
        )

        assertThrows(IllegalStateException::class.java) {
            writer.persist(validMessage(), threadId = 55L)
        }

        assertEquals(1, provider.deletedRows)
        assertEquals(0, provider.promotedRows)
        assertEquals("delete-parent", provider.events.last())
    }

    @Test
    fun rejectsUnresolvedThreadBeforeCallingProvider() {
        val provider = RecordingMmsProvider(context)
        val writer = AndroidTelephonyMmsProviderWriter(
            context = context,
            resolver = resolverWith(provider),
            smsRoleEligibilityCheck = {}
        )

        assertThrows(IllegalArgumentException::class.java) {
            writer.persist(validMessage(), threadId = 0L)
        }
        assertTrue(provider.events.isEmpty())
    }

    private fun resolverWith(provider: RecordingMmsProvider): MockContentResolver =
        MockContentResolver(context).apply {
            provider.attachInfo(context, ProviderInfo())
            addProvider("mms", provider)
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
                contentType = "image/jpeg",
                payload = byteArrayOf(1, 2, 3, 4),
                contentLocation = "file:///sender-controlled/path.jpg",
                fileName = "sender-name.jpg"
            )
        )
        return ValidatedInboundMms.create(
            subscriptionId = 2,
            receivedAtEpochMillis = 1_700_000_000_000L,
            contentType = "application/vnd.wap.multipart.related",
            messageSizeBytes = 12L,
            addresses = addresses,
            parts = parts,
            transactionId = "transaction-1",
            subject = "subject"
        )
    }
}

private class RecordingMmsProvider(
    context: Context,
    private val failPartInsert: Boolean = false
) : MockContentProvider(context) {

    val events = mutableListOf<String>()
    val addressValues = mutableListOf<ContentValues>()
    val partValues = mutableListOf<ContentValues>()
    var draftValues: ContentValues? = null
        private set
    var promotedRows = 0
        private set
    var deletedRows = 0
        private set

    private val partFiles = mutableMapOf<Long, File>()
    private var nextAddressId = 300L
    private var nextPartId = 200L

    override fun onCreate(): Boolean = true

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val segments = uri.pathSegments
        return when {
            segments == listOf("drafts") -> {
                events += "draft"
                draftValues = ContentValues(requireNotNull(values))
                Uri.parse("content://mms/100")
            }
            segments.size == 2 && segments[1] == "addr" -> {
                events += "address"
                addressValues += ContentValues(requireNotNull(values))
                Uri.parse("content://mms/100/addr/${nextAddressId++}")
            }
            segments.size == 2 && segments[1] == "part" -> {
                events += "part"
                if (failPartInsert) error("Injected part insert failure.")
                partValues += ContentValues(requireNotNull(values))
                val id = nextPartId++
                partFiles[id] = File.createTempFile("mms-part-$id", ".bin", context.cacheDir)
                Uri.parse("content://mms/part/$id")
            }
            else -> error("Unexpected insert URI: $uri")
        }
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        events += "promote"
        assertEquals(Uri.parse("content://mms/100"), uri)
        assertEquals(
            Telephony.Mms.MESSAGE_BOX_INBOX,
            values?.getAsInteger(Telephony.Mms.MESSAGE_BOX)
        )
        promotedRows++
        return 1
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        events += "delete-parent"
        assertEquals(Uri.parse("content://mms/100"), uri)
        deletedRows++
        return 1
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment?.toLongOrNull()
            ?: throw FileNotFoundException("Missing part ID.")
        val file = partFiles[id] ?: throw FileNotFoundException("Unknown part ID.")
        return ParcelFileDescriptor.open(
            file,
            ParcelFileDescriptor.MODE_READ_WRITE
        )
    }

    fun bytesForPart(id: Long): ByteArray = requireNotNull(partFiles[id]).readBytes()

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
}
