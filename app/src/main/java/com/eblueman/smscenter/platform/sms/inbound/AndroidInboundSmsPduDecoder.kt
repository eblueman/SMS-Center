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
        require(
            pdus.all {
                it is ByteArray && it.isNotEmpty() && it.size <= MAX_INBOUND_PDU_BYTES
            }
        ) {
            "Malformed or oversized inbound SMS PDU entry."
        }

        val subscriptionId = extractInboundSubscriptionId(intent)
        val segments = try {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            require(messages != null && messages.isNotEmpty() && messages.size == pdus.size) {
                "Android returned an incomplete inbound SMS."
            }
            messages.map { message ->
                InboundSmsSegment(
                    originatingAddress = message.originatingAddress.orEmpty(),
                    body = message.messageBody.orEmpty(),
                    timestampMillis = message.timestampMillis,
                    subscriptionId = subscriptionId
                )
            }
        } catch (failure: IllegalArgumentException) {
            throw failure
        } catch (_: RuntimeException) {
            throw IllegalArgumentException("Android could not decode the inbound SMS.")
        }

        return InboundSmsCommand.fromSegments(segments)
    }

    private companion object {
        const val EXTRA_FORMAT = "format"
        const val EXTRA_PDUS = "pdus"
    }
}

/**
 * Generous bound above the standardized SMS user-data payload plus envelope
 * overhead. It prevents untrusted/malformed Intent extras from causing
 * unbounded per-segment allocations before the platform decoder is called.
 */
internal const val MAX_INBOUND_PDU_BYTES = 512

/**
 * SMS_DELIVER specifies an optional Long extra named "subscription".
 * Do not substitute the unrelated default-subscription-change extra or infer
 * a default SIM when the broadcast does not carry a valid subscription ID.
 */
internal fun extractInboundSubscriptionId(intent: Intent): Int? {
    val rawSubscriptionId = intent.getLongExtra(
        EXTRA_SUBSCRIPTION_ID,
        SubscriptionManager.INVALID_SUBSCRIPTION_ID.toLong()
    )
    return rawSubscriptionId
        .takeIf { it >= 0L && it <= Int.MAX_VALUE.toLong() }
        ?.toInt()
}

private const val EXTRA_SUBSCRIPTION_ID = "subscription"
