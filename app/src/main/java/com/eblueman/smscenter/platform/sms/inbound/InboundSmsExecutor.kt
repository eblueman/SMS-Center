package com.eblueman.smscenter.platform.sms.inbound

import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * One worker and no backlog: overloaded broadcasts fail fast instead of waiting
 * with an outstanding PendingResult until Android's broadcast deadline.
 */
internal fun createInboundSmsExecutor(): ThreadPoolExecutor =
    ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        SynchronousQueue()
    ) { task ->
        Thread(task, "sms-center-inbound-io").apply { isDaemon = true }
    }
