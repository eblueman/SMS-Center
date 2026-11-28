package com.eblueman.smscenter

import android.app.Application
import com.eblueman.smscenter.data.send.RoomMultipartSendOperationRepository
import com.eblueman.smscenter.data.send.SmsCenterDatabase
import com.eblueman.smscenter.domain.send.SmsPartCallbackResult
import com.eblueman.smscenter.platform.sms.DispatchReadiness
import com.eblueman.smscenter.platform.sms.SmsSentCallbackConsumer
import com.eblueman.smscenter.platform.sms.SmsSentCallbackEvent
import java.util.concurrent.Executor
import java.util.concurrent.Executors

class SmsCenterApplication : Application(), SmsSentCallbackConsumer, DispatchReadiness {
    private val callbackIoExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "sms-center-callback-io").apply { isDaemon = true }
    }

    override val callbackExecutor: Executor
        get() = callbackIoExecutor

    private lateinit var repository: RoomMultipartSendOperationRepository

    @Volatile
    private var startupRecoveryReady = false

    /** Dispatch stays fail-closed until durable startup recovery has completed. */
    override fun isReady(): Boolean = startupRecoveryReady

    override fun onCreate() {
        super.onCreate()
        repository = RoomMultipartSendOperationRepository(SmsCenterDatabase.open(this))

        // Queue recovery before any callback work on the same serial executor.
        callbackIoExecutor.execute {
            try {
                repository.reconcileInterruptedOperations()
                startupRecoveryReady = true
            } catch (_: RuntimeException) {
                // Do not log callback metadata or let diagnostics affect messaging.
                // A later process start will retry conservative reconciliation.
            }
        }
    }

    override fun onSmsPartSent(event: SmsSentCallbackEvent) {
        val operation = repository.find(event.operationId) ?: return
        if (operation.subscriptionId != event.subscriptionId) return

        val result = when (event.result) {
            SmsSentCallbackEvent.Result.SENT_TO_NETWORK ->
                SmsPartCallbackResult.SentToNetwork
            SmsSentCallbackEvent.Result.FAILED ->
                SmsPartCallbackResult.Failed(requireNotNull(event.failureCode))
        }
        repository.recordPartCallback(event.operationId, event.partIndex, result)
    }
}
