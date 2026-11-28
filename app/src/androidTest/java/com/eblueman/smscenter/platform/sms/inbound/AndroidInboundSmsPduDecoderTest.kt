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
}
