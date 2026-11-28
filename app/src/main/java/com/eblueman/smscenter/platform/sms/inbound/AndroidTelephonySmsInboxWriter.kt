package com.eblueman.smscenter.platform.sms.inbound

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.BaseColumns
import android.provider.Telephony
import android.telephony.SubscriptionManager
import com.eblueman.smscenter.domain.inbound.InboundSmsCommand

/**
 * Writes to the system inbox. Android permits writes to the Telephony SMS
 * Provider only for the current default SMS application.
 *
 * Duplicate reconciliation is provider-first: exact address/body/timestamp and
 * subscription matching is checked before insert. No message body/address is
 * copied into a second local database or diagnostic store.
 */
class AndroidTelephonySmsInboxWriter(
    context: Context,
    private val resolver: ContentResolver = context.contentResolver
) : InboundSmsStore {

    private val appContext = context.applicationContext

    @Synchronized
    override fun persist(command: InboundSmsCommand): InboundSmsPersistenceResult {
        requireDefaultSmsEligibility()

        if (findExisting(command) != null) {
            return InboundSmsPersistenceResult.DUPLICATE
        }

        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, command.originatingAddress)
            put(Telephony.Sms.BODY, command.body)
            put(Telephony.Sms.DATE, command.receivedAtEpochMillis)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            put(
                Telephony.Sms.SUBSCRIPTION_ID,
                command.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
            )
        }

        val inserted = resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            ?: throw IllegalStateException("Telephony Provider did not return an inserted row.")

        return InboundSmsPersistenceResult.INSERTED
    }

    private fun requireDefaultSmsEligibility() {
        check(
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING)
        ) { "SMS messaging is not supported on this device." }

        check(Telephony.Sms.getDefaultSmsPackage(appContext) == appContext.packageName) {
            "The application is not the current default SMS handler."
        }
    }

    private fun findExisting(command: InboundSmsCommand): String? {
        val selection = buildString {
            append("${Telephony.Sms.ADDRESS} = ?")
            append(" AND ${Telephony.Sms.BODY} = ?")
            append(" AND ${Telephony.Sms.DATE} = ?")
            if (command.subscriptionId == null) {
                append(
                    " AND (${Telephony.Sms.SUBSCRIPTION_ID} < 0 OR " +
                        "${Telephony.Sms.SUBSCRIPTION_ID} IS NULL)"
                )
            } else {
                append(" AND ${Telephony.Sms.SUBSCRIPTION_ID} = ?")
            }
        }

        val selectionArgs = buildList {
            add(command.originatingAddress)
            add(command.body)
            add(command.receivedAtEpochMillis.toString())
            command.subscriptionId?.let { add(it.toString()) }
        }.toTypedArray()

        val cursor: Cursor = resolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(BaseColumns._ID),
            selection,
            selectionArgs,
            null
        ) ?: throw IllegalStateException("Telephony Provider query returned no cursor.")

        cursor.use {
            return if (it.moveToFirst()) it.getString(0) else null
        }
    }
}
