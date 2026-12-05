package com.eblueman.smscenter.platform.sms

import android.app.PendingIntent
import android.content.ComponentName
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidSmsSentPendingIntentFactoryTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun pendingIntentIdentityDiffersAcrossPartsAndOperations() {
        val factory = AndroidSmsSentPendingIntentFactory(context)
        val first = factory.create("op-001", 0, 1)
        val secondPart = factory.create("op-001", 1, 1)
        val secondOperation = factory.create("op-002", 0, 1)

        assertNotEquals(first, secondPart)
        assertNotEquals(first, secondOperation)
        assertNotEquals(secondPart, secondOperation)

        first.cancel()
        secondPart.cancel()
        secondOperation.cancel()
    }

    @Test
    fun cancelIfPresentCancelsExactExistingCallbackWithoutCreatingAnother() {
        val factory = AndroidSmsSentPendingIntentFactory(context)
        val operationId = "cleanup-pi-test-unique"
        val partIndex = 2
        val subscriptionId = 1

        val pendingIntent = factory.create(operationId, partIndex, subscriptionId)
        factory.cancelIfPresent(operationId, partIndex, subscriptionId)
        factory.cancelIfPresent(operationId, partIndex, subscriptionId)

        var canceled = false
        try {
            pendingIntent.send()
        } catch (_: PendingIntent.CanceledException) {
            canceled = true
        }

        assertTrue("The exact callback PendingIntent should be canceled.", canceled)
    }

    @Suppress("DEPRECATION")
    @Test
    fun pendingIntentIsImmutableAndTargetsNonExportedReceiver() {
        val factory = AndroidSmsSentPendingIntentFactory(context)
        val pendingIntent = factory.create("op-003", 0, 2)
        try {
            // isImmutable() was added after the minSdk. On API 26 verify the exact
            // flags supplied to the framework; API 31+ additionally verifies the
            // framework-created PendingIntent itself.
            val creationFlags = factory.pendingIntentFlags()
            assertTrue(
                "Factory must always request FLAG_IMMUTABLE",
                creationFlags and PendingIntent.FLAG_IMMUTABLE != 0
            )
            assertTrue(
                "Factory must retain one-shot callback semantics",
                creationFlags and PendingIntent.FLAG_ONE_SHOT != 0
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                assertTrue(pendingIntent.isImmutable)
            }

            val receiver = ComponentName(context, SmsSentCallbackReceiver::class.java)
            val info = context.packageManager.getReceiverInfo(receiver, 0)
            assertEquals(false, info.exported)
        } finally {
            pendingIntent.cancel()
        }
    }
}
