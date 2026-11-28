package com.eblueman.smscenter.platform.sms.inbound

import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import com.eblueman.smscenter.domain.inbound.InboundSmsCommand
import com.eblueman.smscenter.domain.inbound.InboundSmsSegment

/**
 * Android boundary for SMS_DELIVER. PDU interpretation is delegated exclusively
 * to the public Telephony API; raw PDUs never leave this method or enter logs.
 */
class AndroidInboundSmsPduDecoder : InboundSmsDecoder {

    override fun decode(intent: Intent): InboundSmsCommand {
        require(intent.action == Telephony.Sms.Intents.SMS_DELIVER_ACTION) {
            "Unexpected inbound SMS action."
        }

        val format = intent.getStringExtra(EXTRA_FORMAT)
        require(format == SmsMessage.FORMAT_3GPP || format == SmsMessage.FORMAT_3GPP2) {
            "Unsupported or missing inbound SMS format."
        }

        val pdus = intent.extras?.get(EXTRA_PDUS) as? Array<*>
            ?: throw IllegalArgumentException("Missing or malformed inbound SMS PDUs.")
        require(pdus.isNotEmpty() && pdus.size <= InboundSmsCommand.MAX_SEGMENTS) {
            "Invalid inbound SMS PDU count."
        }
        require(pdus.all { it is ByteArray && it.isNotEmpty() }) {
            "Malformed inbound SMS PDU entry."
        }

        val messages = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (_: RuntimeException) {
            throw IllegalArgumentException("Android could not decode the inbound SMS.")
        }

        require(messages != null && messages.isNotEmpty() && messages.size == pdus.size) {
            "Android returned an incomplete inbound SMS."
        }

        val subscriptionId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        ).takeIf { it >= 0 }

        val segments = messages.map { message ->
            InboundSmsSegment(
                originatingAddress = message.originatingAddress.orEmpty(),
                body = message.messageBody.orEmpty(),
                timestampMillis = message.timestampMillis,
                subscriptionId = subscriptionId
            )
        }

        return InboundSmsCommand.fromSegments(segments)
    }

    private companion object {
        const val EXTRA_FORMAT = "format"
        const val EXTRA_PDUS = "pdus"
    }
}
