package com.eblueman.smscenter.platform.sms.inbound

import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidInboundSmsPduDecoderTest {

    private val decoder = AndroidInboundSmsPduDecoder()

    @Test
    fun rejectsUnexpectedActionBeforeReadingExtras() {
        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(Intent("untrusted.action"))
        }
    }

    @Test
    fun rejectsMissingPduArray() {
        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(smsDeliverIntent(SmsMessage.FORMAT_3GPP))
        }
    }

    @Test
    fun rejectsEmptyPduArray() {
        val intent = smsDeliverIntent(SmsMessage.FORMAT_3GPP)
            .putExtra("pdus", emptyArray<ByteArray>() as java.io.Serializable)

        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(intent)
        }
    }

    @Test
    fun rejectsOversizedPduBeforeCallingPlatformDecoder() {
        val intent = smsDeliverIntent(SmsMessage.FORMAT_3GPP)
            .putExtra(
                "pdus",
                arrayOf(ByteArray(MAX_INBOUND_PDU_BYTES + 1)) as java.io.Serializable
            )

        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(intent)
        }
    }

    @Test
    fun rejectsUnsupportedFormat() {
        val intent = smsDeliverIntent("unknown")
            .putExtra("pdus", arrayOf(byteArrayOf(1)) as java.io.Serializable)

        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(intent)
        }
    }

    @Test
    fun malformedThreeGppPduIsRejectedByPlatformDecoder() {
        val intent = smsDeliverIntent(SmsMessage.FORMAT_3GPP)
            .putExtra("pdus", arrayOf(byteArrayOf(0x00)) as java.io.Serializable)

        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(intent)
        }
    }

    @Test
    fun malformedThreeGpp2PduIsRejectedByPlatformDecoder() {
        val intent = smsDeliverIntent(SmsMessage.FORMAT_3GPP2)
            .putExtra("pdus", arrayOf(byteArrayOf(0x00)) as java.io.Serializable)

        assertThrows(IllegalArgumentException::class.java) {
            decoder.decode(intent)
        }
    }

    @Test
    fun decodesKnownValidThreeGppDeliverPduThroughTelephonyIntentApi() {
        // Fixture from Android CTS SmsMessageTest.java (AOSP):
        // https://android.googlesource.com/platform/cts/+/3c3d33a/tests/tests/telephony/src/android/telephony/cts/SmsMessageTest.java
        val pdu = hexToBytes(
            "07916164260220F0040B914151245584F600006060605130308A04D4F29C0E"
        )
        val intent = smsDeliverIntent(SmsMessage.FORMAT_3GPP)
            .putExtra("pdus", arrayOf(pdu) as java.io.Serializable)
            .putExtra("subscription", 17L)

        val command = decoder.decode(intent)

        assertEquals("+14154255486", command.originatingAddress)
        assertEquals("Test", command.body)
        assertEquals(17, command.subscriptionId)
        assertEquals(1, command.segmentCount)
    }

    @Test
    fun readsOptionalLongSubscriptionExtraFromSmsDeliver() {
        val intent = Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION)
            .putExtra("subscription", 17L)

        assertEquals(17, extractInboundSubscriptionId(intent))
    }

    @Test
    fun missingOrInvalidSubscriptionRemainsUnknown() {
        assertNull(extractInboundSubscriptionId(Intent()))
        assertNull(
            extractInboundSubscriptionId(
                Intent().putExtra("subscription", -1L)
            )
        )
        assertNull(
            extractInboundSubscriptionId(
                Intent().putExtra("subscription", Int.MAX_VALUE.toLong() + 1L)
            )
        )
    }

    private fun smsDeliverIntent(format: String) =
        Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION)
            .putExtra("format", format)

    private fun hexToBytes(value: String): ByteArray {
        require(value.length % 2 == 0)
        return ByteArray(value.length / 2) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}
