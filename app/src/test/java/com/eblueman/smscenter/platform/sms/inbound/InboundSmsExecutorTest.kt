package com.eblueman.smscenter.platform.sms.inbound

import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Test

class InboundSmsExecutorTest {

    @Test
    fun rejectsConcurrentDeliveryImmediatelyInsteadOfQueueing() {
        val executor = createInboundSmsExecutor()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)

        try {
            executor.execute {
                started.countDown()
                release.await(2, TimeUnit.SECONDS)
            }

            assertTrue("First task did not start", started.await(1, TimeUnit.SECONDS))
            org.junit.Assert.assertThrows(RejectedExecutionException::class.java) {
                executor.execute { }
            }
        } finally {
            release.countDown()
            executor.shutdown()
            assertTrue("Executor did not terminate", executor.awaitTermination(3, TimeUnit.SECONDS))
        }
    }
}
