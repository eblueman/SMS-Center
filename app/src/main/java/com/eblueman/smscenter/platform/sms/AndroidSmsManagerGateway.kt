package com.eblueman.smscenter.platform.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager

/**
 * Thin Android framework adapter. The messaging layer supplies one unique,
 * explicit PendingIntent handle per part. Receiver/persistence ownership is
 * intentionally kept outside this adapter.
 */
class AndroidPendingIntentCallbackHandle(
    internal val pendingIntent: PendingIntent
) : SmsPartSentCallbackHandle {
    override fun cancel() {
        pendingIntent.cancel()
    }
}

class SmsPlatformUnavailableException(message: String) : IllegalStateException(message)

class SmsPermissionOrRoleException(message: String) : SecurityException(message)

class AndroidSmsManagerGateway(
    private val context: Context
) : SmsPlatformGateway {

    override fun divideMessage(
        subscriptionId: Int,
        messageBody: String
    ): List<String> {
        require(subscriptionId >= 0) { "A resolved subscription ID is required." }
        require(messageBody.isNotEmpty()) { "Message body must not be empty." }
        return smsManagerFor(subscriptionId).divideMessage(messageBody).toList()
    }

    override fun sendMultipartTextMessage(
        subscriptionId: Int,
        destinationAddress: String,
        parts: List<String>,
        sentCallbacks: List<SmsPartSentCallbackHandle>
    ) {
        require(subscriptionId >= 0) { "A resolved subscription ID is required." }
        require(destinationAddress.isNotBlank()) { "Destination address must not be blank." }
        require(parts.isNotEmpty()) { "At least one SMS part is required." }
        require(parts.size == sentCallbacks.size) {
            "Exactly one sent callback is required for every SMS part."
        }
        require(sentCallbacks.all { it is AndroidPendingIntentCallbackHandle }) {
            "All callback handles must be Android PendingIntent handles."
        }
        ensureSmsRoleAndPermission()

        val manager = smsManagerFor(subscriptionId)
        val pendingIntents = sentCallbacks.map {
            (it as AndroidPendingIntentCallbackHandle).pendingIntent
        }
        // SMS-only dispatch. This adapter has no MMS API and no MMS fallback.
        manager.sendMultipartTextMessage(
            destinationAddress,
            null,
            ArrayList(parts),
            ArrayList(pendingIntents),
            null
        )
    }

    private fun smsManagerFor(subscriptionId: Int): SmsManager {
        if (!context.packageManager.hasSystemFeature(
                PackageManager.FEATURE_TELEPHONY_MESSAGING
            )
        ) {
            throw SmsPlatformUnavailableException("SMS telephony messaging is unavailable.")
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val baseManager = context.getSystemService(SmsManager::class.java)
                ?: throw SmsPlatformUnavailableException("SmsManager service is unavailable.")
            baseManager.createForSubscriptionId(subscriptionId)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        }
    }

    private fun ensureSmsRoleAndPermission() {
        val hasSmsRole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(android.app.role.RoleManager::class.java)
                ?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
        if (!hasSmsRole) {
            throw SmsPermissionOrRoleException("The application is not the default SMS handler.")
        }
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SmsPermissionOrRoleException("SEND_SMS permission has not been granted.")
        }
    }
}
