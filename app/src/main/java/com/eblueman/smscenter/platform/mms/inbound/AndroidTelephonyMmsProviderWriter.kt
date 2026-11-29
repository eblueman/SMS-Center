package com.eblueman.smscenter.platform.mms.inbound

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsAddress
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsAddressType
import com.eblueman.smscenter.domain.inbound.mms.InboundMmsPart
import com.eblueman.smscenter.domain.inbound.mms.ValidatedInboundMms
import java.io.OutputStream

/**
 * Narrow seam around the public Telephony Provider APIs. Keeping this seam
 * injectable makes the write protocol testable without Android's hidden test
 * mock provider classes.
 */
internal interface TelephonyMmsProviderGateway {
    fun insert(uri: Uri, values: ContentValues): Uri?
    fun update(uri: Uri, values: ContentValues): Int
    fun delete(uri: Uri): Int
    fun openOutputStream(uri: Uri): OutputStream?
}

private class ContentResolverTelephonyMmsProviderGateway(
    private val resolver: ContentResolver
) : TelephonyMmsProviderGateway {
    override fun insert(uri: Uri, values: ContentValues): Uri? = resolver.insert(uri, values)

    override fun update(uri: Uri, values: ContentValues): Int =
        resolver.update(uri, values, null, null)

    override fun delete(uri: Uri): Int = resolver.delete(uri, null, null)

    override fun openOutputStream(uri: Uri): OutputStream? = resolver.openOutputStream(uri)
}

/**
 * Persists one already-validated RetrieveConf into the platform Telephony MMS
 * Provider. This adapter is deliberately not wired to a receiver or manifest.
 *
 * The Provider has no cross-table transaction API. We stage the parent in
 * Drafts, add children, then promote it to Inbox. Any failure triggers best-
 * effort deletion of the parent (and Provider-owned children). A failed
 * compensation is attached as a suppressed exception for reconciliation.
 *
 * This is not an exactly-once or crash-atomic implementation. Callers must
 * retain a durable operation record and reconcile abandoned drafts before
 * production integration.
 */
class AndroidTelephonyMmsProviderWriter internal constructor(
    private val provider: TelephonyMmsProviderGateway,
    private val requireDefaultSmsEligibility: () -> Unit
) {
    constructor(
        context: Context,
        resolver: ContentResolver = context.contentResolver
    ) : this(
        ContentResolverTelephonyMmsProviderGateway(resolver),
        { verifyDefaultSmsEligibility(context.applicationContext) }
    )

    /**
     * [threadId] must be resolved for the exact participant set and subscription
     * before calling this method. An unresolved conversation must not be guessed.
     */
    @Synchronized
    fun persist(message: ValidatedInboundMms, threadId: Long): Uri {
        require(threadId > 0L) { "A resolved positive MMS thread ID is required." }
        requireDefaultSmsEligibility()

        val draftUri = provider.insert(
            Telephony.Mms.Draft.CONTENT_URI,
            createMessageValues(message, threadId)
        ) ?: throw IllegalStateException("Telephony Provider did not return an MMS draft URI.")

        try {
            val messageId = draftUri.lastPathSegment
                ?.takeIf { segment -> segment.isNotBlank() && segment.all { it.isDigit() } }
                ?: throw IllegalStateException("Telephony Provider returned an invalid MMS row URI.")

            persistAddresses(messageId, message.addresses)
            persistParts(messageId, message.parts)

            val promoted = provider.update(
                draftUri,
                ContentValues().apply {
                    put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
                    put(Telephony.Mms.READ, 0)
                    put(Telephony.Mms.SEEN, 0)
                }
            )
            check(promoted == 1) {
                "Telephony Provider did not promote exactly one staged MMS row to Inbox."
            }
            return draftUri
        } catch (failure: Exception) {
            try {
                val deleted = provider.delete(draftUri)
                check(deleted == 1) {
                    "Telephony Provider did not remove the incomplete staged MMS row."
                }
            } catch (cleanupFailure: Exception) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    private fun createMessageValues(message: ValidatedInboundMms, threadId: Long) =
        ContentValues().apply {
            // MMS PDU message-type value for RetrieveConf (WAP-209 MMS Encapsulation).
            put(Telephony.Mms.MESSAGE_TYPE, MMS_MESSAGE_TYPE_RETRIEVE_CONF)
            put(Telephony.Mms.DATE, message.receivedAtEpochMillis / MILLIS_PER_SECOND)
            put(Telephony.Mms.MESSAGE_SIZE, message.messageSizeBytes)
            put(Telephony.Mms.CONTENT_TYPE, message.contentType)
            put(Telephony.Mms.SUBSCRIPTION_ID, message.subscriptionId)
            put(Telephony.Mms.THREAD_ID, threadId)
            put(Telephony.Mms.READ, 0)
            put(Telephony.Mms.SEEN, 0)
            // AOSP marks more than two parts as non-text-only even if all are text/SMIL.
            put(
                Telephony.Mms.TEXT_ONLY,
                if (message.parts.size <= 2 && message.parts.all(::isInlineTextPart)) 1 else 0
            )
            message.subject?.let {
                put(Telephony.Mms.SUBJECT, it)
                put(Telephony.Mms.SUBJECT_CHARSET, MMS_DEFAULT_CHARSET_UTF8)
            }
            message.transactionId?.let { put(Telephony.Mms.TRANSACTION_ID, it) }
        }

    private fun persistAddresses(messageId: String, addresses: List<InboundMmsAddress>) {
        val addressUri = childCollectionUri(messageId, MMS_ADDRESS_PATH)
        addresses.forEach { address ->
            val values = ContentValues().apply {
                put(Telephony.Mms.Addr.ADDRESS, address.address)
                put(Telephony.Mms.Addr.TYPE, address.type.toProviderAddressType())
                put(Telephony.Mms.Addr.CHARSET, MMS_DEFAULT_CHARSET_UTF8)
            }
            checkNotNull(provider.insert(addressUri, values)) {
                "Telephony Provider rejected an MMS address row."
            }
        }
    }

    private fun persistParts(messageId: String, parts: List<InboundMmsPart>) {
        val partUri = childCollectionUri(messageId, MMS_PART_PATH)
        parts.forEachIndexed { index, part ->
            val providerContentType = normalizeProviderContentType(part.contentType)
            val values = ContentValues().apply {
                // AOSP Messaging reserves SEQ=-1 so the SMIL root is read first.
                put(
                    Telephony.Mms.Part.SEQ,
                    if (part.contentType == MIME_APPLICATION_SMIL) MMS_SMIL_SEQUENCE else index
                )
                put(Telephony.Mms.Part.CONTENT_TYPE, providerContentType)
                part.charset?.let { put(Telephony.Mms.Part.CHARSET, it) }
                part.contentId?.let { put(Telephony.Mms.Part.CONTENT_ID, it) }
                part.contentDisposition?.let {
                    put(Telephony.Mms.Part.CONTENT_DISPOSITION, it)
                }
                if (isInlineTextPart(part)) {
                    put(Telephony.Mms.Part.TEXT, requireNotNull(part.textContent))
                }
                // Never persist sender-controlled Content-Location, filename, or _data.
            }
            val insertedPartUri = checkNotNull(provider.insert(partUri, values)) {
                "Telephony Provider rejected an MMS part row."
            }

            if (!isInlineTextPart(part)) {
                val output = checkNotNull(provider.openOutputStream(insertedPartUri)) {
                    "Telephony Provider did not open the inserted MMS part stream."
                }
                output.use { destination ->
                    part.openStream().use { source -> source.copyTo(destination) }
                }
            }
        }
    }

    private fun childCollectionUri(messageId: String, childPath: String): Uri =
        Telephony.Mms.CONTENT_URI.buildUpon()
            .appendPath(messageId)
            .appendPath(childPath)
            .build()

    private fun InboundMmsAddressType.toProviderAddressType(): Int = when (this) {
        InboundMmsAddressType.BCC -> MMS_ADDRESS_TYPE_BCC
        InboundMmsAddressType.CC -> MMS_ADDRESS_TYPE_CC
        InboundMmsAddressType.FROM -> MMS_ADDRESS_TYPE_FROM
        InboundMmsAddressType.TO -> MMS_ADDRESS_TYPE_TO
    }

    private fun isInlineTextPart(part: InboundMmsPart): Boolean =
        part.contentType == MIME_TEXT_PLAIN || part.contentType == MIME_APPLICATION_SMIL

    private fun normalizeProviderContentType(contentType: String): String =
        if (contentType == MIME_IMAGE_JPG) MIME_IMAGE_JPEG else contentType

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
        const val MMS_MESSAGE_TYPE_RETRIEVE_CONF = 0x84
        const val MMS_ADDRESS_PATH = "addr"
        const val MMS_PART_PATH = "part"
        const val MMS_ADDRESS_TYPE_BCC = 129
        const val MMS_ADDRESS_TYPE_CC = 130
        const val MMS_ADDRESS_TYPE_FROM = 137
        const val MMS_ADDRESS_TYPE_TO = 151
        const val MMS_DEFAULT_CHARSET_UTF8 = 106
        const val MMS_SMIL_SEQUENCE = -1
        const val MIME_TEXT_PLAIN = "text/plain"
        const val MIME_APPLICATION_SMIL = "application/smil"
        const val MIME_IMAGE_JPG = "image/jpg"
        const val MIME_IMAGE_JPEG = "image/jpeg"

        fun verifyDefaultSmsEligibility(context: Context) {
            check(context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
                "Telephony radio support is not available on this device."
            }
            check(Telephony.Sms.getDefaultSmsPackage(context) == context.packageName) {
                "The application is not the current default SMS handler."
            }
        }
    }
}
