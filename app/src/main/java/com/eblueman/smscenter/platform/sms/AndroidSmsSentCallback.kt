package com.eblueman.smscenter.platform.sms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

/** App-level seam for durable callback processing on an application-owned I/O executor. */
interface SmsSentCallbackConsumer {
    val callbackExecutor: Executor
    fun onSmsPartSent(event: SmsSentCallbackEvent)
}

/**
 * Creates an explicit, immutable, one-shot PendingIntent with identity tied to
 * both operationId and partIndex. Extras alone are deliberately not identity.
 */
class AndroidSmsSentPendingIntentFactory(
    private val context: Context
) {
    fun create(
        operationId: String,
        partIndex: Int,
        subscriptionId: Int
    ): PendingIntent {
        val callbackIntent = callbackIntent(operationId, partIndex, subscriptionId)
        return PendingIntent.getBroadcast(context, partIndex, callbackIntent, pendingIntentFlags())
    }

    /**
     * Exposes the exact flags through an internal seam so minSdk instrumentation
     * can verify the immutable contract even on platform versions without
     * PendingIntent.isImmutable().
     */
    internal fun pendingIntentFlags(): Int =
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT

    /**
     * Cancels only an already-existing callback reservation with the exact same
     * PendingIntent identity. FLAG_NO_CREATE prevents cleanup from creating a new token.
     */
    fun cancelIfPresent(
        operationId: String,
        partIndex: Int,
        subscriptionId: Int
    ) {
        val callbackIntent = callbackIntent(operationId, partIndex, subscriptionId)
        val flags = pendingIntentFlags() or PendingIntent.FLAG_NO_CREATE
        PendingIntent.getBroadcast(context, partIndex, callbackIntent, flags)?.cancel()
    }

    private fun callbackIntent(
        operationId: String,
        partIndex: Int,
        subscriptionId: Int
    ): Intent {
        require(SmsSentCallbackContract.isValidOperationId(operationId))
        require(partIndex >= 0)
        require(subscriptionId >= 0)
        return Intent(context, SmsSentCallbackReceiver::class.java).apply {
            action = SmsSentCallbackContract.ACTION_PART_SENT
            data = Uri.Builder()
                .scheme("smscenter")
                .authority("sent")
                .appendPath(operationId)
                .appendPath(partIndex.toString())
                .build()
            putExtra(SmsSentCallbackContract.EXTRA_SCHEMA_VERSION, SmsSentCallbackContract.SCHEMA_VERSION)
            putExtra(SmsSentCallbackContract.EXTRA_OPERATION_ID, operationId)
            putExtra(SmsSentCallbackContract.EXTRA_PART_INDEX, partIndex)
            putExtra(SmsSentCallbackContract.EXTRA_SUBSCRIPTION_ID, subscriptionId)
        }
    }
}

/**
 * Receives explicit app-internal callbacks. goAsync() keeps disk I/O off the
 * main thread and PendingResult is finished on every executor/consumer path.
 */
class SmsSentCallbackReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val event = try {
            parseEvent(intent)
        } catch (_: RuntimeException) {
            null
        } ?: return

        val consumer = context.applicationContext as? SmsSentCallbackConsumer ?: return
        val pendingResult = goAsync()
        try {
            consumer.callbackExecutor.execute {
                try {
                    consumer.onSmsPartSent(event)
                } catch (_: RuntimeException) {
                    // Never log message-related callback metadata.
                } finally {
                    pendingResult.finish()
                }
            }
        } catch (_: RejectedExecutionException) {
            pendingResult.finish()
        } catch (_: RuntimeException) {
            pendingResult.finish()
        }
    }

    private fun parseEvent(intent: Intent?): SmsSentCallbackEvent? {
        intent ?: return null
        if (intent.action != SmsSentCallbackContract.ACTION_PART_SENT) return null

        val version = intent.getIntExtra(SmsSentCallbackContract.EXTRA_SCHEMA_VERSION, -1)
        if (version != SmsSentCallbackContract.SCHEMA_VERSION) return null

        val operationId = intent.getStringExtra(SmsSentCallbackContract.EXTRA_OPERATION_ID) ?: return null
        if (!SmsSentCallbackContract.isValidOperationId(operationId)) return null

        val partIndex = intent.getIntExtra(SmsSentCallbackContract.EXTRA_PART_INDEX, -1)
        val subscriptionId = intent.getIntExtra(SmsSentCallbackContract.EXTRA_SUBSCRIPTION_ID, -1)
        if (partIndex < 0 || subscriptionId < 0) return null

        val expectedData = Uri.Builder()
            .scheme("smscenter")
            .authority("sent")
            .appendPath(operationId)
            .appendPath(partIndex.toString())
            .build()
        if (intent.data != expectedData) return null

        return if (resultCode == Activity.RESULT_OK) {
            SmsSentCallbackEvent(
                operationId, partIndex, subscriptionId,
                SmsSentCallbackEvent.Result.SENT_TO_NETWORK, null
            )
        } else {
            SmsSentCallbackEvent(
                operationId, partIndex, subscriptionId,
                SmsSentCallbackEvent.Result.FAILED, resultCode
            )
        }
    }
}
