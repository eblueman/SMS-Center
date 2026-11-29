package com.eblueman.smscenter.platform.sms.inbound

import android.content.Intent
import com.eblueman.smscenter.domain.inbound.InboundSmsCommand

/** Platform boundary for converting the system SMS_DELIVER intent to a domain command. */
fun interface InboundSmsDecoder {
    fun decode(intent: Intent): InboundSmsCommand
}
