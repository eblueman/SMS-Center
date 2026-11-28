package com.eblueman.smscenter.platform.sms.inbound

import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import androidx.test.ext.junit.runners.AndroidJUnit4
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

    private fun smsDeliverIntent(format: String) =
        Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION)
            .putExtra("format", format)
}
