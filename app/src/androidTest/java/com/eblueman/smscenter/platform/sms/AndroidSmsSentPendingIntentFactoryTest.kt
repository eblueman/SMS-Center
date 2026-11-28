package com.eblueman.smscenter.platform.sms

import android.app.PendingIntent
import android.content.ComponentName
import android.content.pm.PackageManager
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

    @Suppress("DEPRECATION")
    @Test
    fun pendingIntentIsImmutableOneShotAndTargetsNonExportedReceiver() {
        val factory = AndroidSmsSentPendingIntentFactory(context)
        val pendingIntent = factory.create("op-003", 0, 2)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                assertTrue(pendingIntent.isImmutable)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                assertTrue(pendingIntent.isOneShot)
            }
            val receiver = ComponentName(context, SmsSentCallbackReceiver::class.java)
            val info = context.packageManager.getReceiverInfo(receiver, 0)
            assertEquals(false, info.exported)
        } finally {
            pendingIntent.cancel()
        }
    }
}
