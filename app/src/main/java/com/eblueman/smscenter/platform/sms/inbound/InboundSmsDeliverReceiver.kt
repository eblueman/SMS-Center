package com.eblueman.smscenter.platform.sms.inbound

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

interface InboundSmsReceiverHost {
    val inboundSmsExecutor: Executor
    val inboundSmsPipeline: InboundSmsIngestionPipeline
}

/** A one-shot completion guard shared by all receiver terminal paths. */
internal class InboundSmsPendingCompletion(
    private val complete: (Int) -> Unit
) {
    private val completed = AtomicBoolean(false)

    fun finish(resultCode: Int) {
        if (completed.compareAndSet(false, true)) {
            complete(resultCode)
        }
    }
}

/**
 * Deliberately not registered in the production Manifest yet. Eligibility wiring
 * is coordinated with the complete SMS/MMS Default SMS handler bundle.
 */
class InboundSmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val pending = goAsync()
        val completion = InboundSmsPendingCompletion { resultCode ->
            try {
                pending.setResultCode(resultCode)
            } finally {
                pending.finish()
            }
        }

        val host = context.applicationContext as? InboundSmsReceiverHost
        if (host == null) {
            completion.finish(Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR)
            return
        }

        val work = Runnable {
            var resultCode = Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR
            try {
                resultCode = when (host.inboundSmsPipeline.ingest(intent)) {
                    InboundSmsPersistenceResult.INSERTED ->
                        Telephony.Sms.Intents.RESULT_SMS_HANDLED
                    InboundSmsPersistenceResult.DUPLICATE ->
                        Telephony.Sms.Intents.RESULT_SMS_DUPLICATED
                }
            } catch (_: SecurityException) {
                // RESULT_SMS_DATABASE_ERROR is documented for SMS_REJECTED_ACTION;
                // this SMS_DELIVER receiver reports a generic processing failure.
                resultCode = Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR
            } catch (_: RuntimeException) {
                resultCode = Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR
            } finally {
                completion.finish(resultCode)
            }
        }

        try {
            host.inboundSmsExecutor.execute(work)
        } catch (_: RuntimeException) {
            completion.finish(Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR)
        }
    }
}
