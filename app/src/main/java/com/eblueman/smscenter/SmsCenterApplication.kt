package com.eblueman.smscenter

import android.app.Application
import com.eblueman.smscenter.data.send.RoomMultipartSendOperationRepository
import com.eblueman.smscenter.data.send.SmsCenterDatabase
import com.eblueman.smscenter.domain.send.SmsPartCallbackResult
import com.eblueman.smscenter.platform.sms.AndroidSmsManagerGateway
import com.eblueman.smscenter.platform.sms.AndroidSmsSentCallbackHandleFactory
import com.eblueman.smscenter.platform.sms.DispatchReadiness
import com.eblueman.smscenter.platform.sms.PersistedMultipartSmsDispatcher
import com.eblueman.smscenter.platform.sms.SmsMultipartSender
import com.eblueman.smscenter.platform.sms.SmsSentCallbackConsumer
import com.eblueman.smscenter.platform.sms.SmsSentCallbackEvent
import com.eblueman.smscenter.platform.sms.inbound.AndroidInboundSmsPduDecoder
import com.eblueman.smscenter.platform.sms.inbound.AndroidTelephonySmsInboxWriter
import com.eblueman.smscenter.platform.sms.inbound.InboundSmsIngestionPipeline
import com.eblueman.smscenter.platform.sms.inbound.InboundSmsReceiverHost
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class SmsCenterApplication : Application(), SmsSentCallbackConsumer, DispatchReadiness,
    InboundSmsReceiverHost {

    private val callbackIoExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "sms-center-callback-io").apply { isDaemon = true }
    }

    /**
     * No waiting queue: an occupied receiver worker rejects a new delivery
     * immediately rather than allowing goAsync() to expire while waiting.
     */
    private val inboundSmsIoExecutor = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        SynchronousQueue()
    ) { task ->
        Thread(task, "sms-center-inbound-io").apply { isDaemon = true }
    }

    override val inboundSmsExecutor: Executor
        get() = inboundSmsIoExecutor

    override val inboundSmsPipeline: InboundSmsIngestionPipeline by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        InboundSmsIngestionPipeline(
            decoder = AndroidInboundSmsPduDecoder(),
            store = AndroidTelephonySmsInboxWriter(this)
        )
    }

    override val callbackExecutor: Executor
        get() = callbackIoExecutor

    private lateinit var repository: RoomMultipartSendOperationRepository
    private val callbackHandleFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AndroidSmsSentCallbackHandleFactory(this)
    }

    /**
     * Application-scoped production composition for SMS-only multipart dispatch.
     * The dispatcher shares this application's durable repository and readiness gate.
     */
    val multipartSmsDispatcher: PersistedMultipartSmsDispatcher by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        PersistedMultipartSmsDispatcher(
            repository = repository,
            sender = SmsMultipartSender(AndroidSmsManagerGateway(this)),
            callbackFactory = callbackHandleFactory,
            readiness = this
        )
    }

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
                val recovered = repository.reconcileInterruptedOperations()
                recovered
                    .filter { it.status == com.eblueman.smscenter.domain.send.MultipartSendStatus.NOT_DISPATCHED }
                    .forEach { operation ->
                        operation.parts.forEach { part ->
                            callbackHandleFactory.cancelIfPresent(
                                operation.operationId,
                                part.index,
                                operation.subscriptionId
                            )
                        }
                    }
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
