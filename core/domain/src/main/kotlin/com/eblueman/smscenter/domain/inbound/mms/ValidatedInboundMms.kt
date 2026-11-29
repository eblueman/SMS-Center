package com.eblueman.smscenter.domain.inbound.mms

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale

/**
 * Immutable in-memory MMS part. The input byte array is copied at construction
 * and is never exposed; each call to [openStream] returns a fresh stream.
 *
 * This object is transient transport data, not a persistence entity. Callers
 * must not log, serialize, or retain its payload beyond the persistence task.
 */
class InboundMmsPart private constructor(
    val contentType: String,
    val contentId: String?,
    val contentLocation: String?,
    val fileName: String?,
    val charset: Int?,
    val contentDisposition: String?,
    private val payload: ByteArray?,
    val textContent: String?
) {
    val sizeBytes: Int
        get() = payload?.size ?: textContent.orEmpty().toByteArray(StandardCharsets.UTF_8).size

    fun openStream(): InputStream = ByteArrayInputStream(
        requireNotNull(payload) { "Inline text and SMIL parts are stored in the Provider TEXT column." }
    )

    companion object {
        fun create(
            contentType: String,
            payload: ByteArray? = null,
            contentId: String? = null,
            contentLocation: String? = null,
            fileName: String? = null,
            charset: Int? = null,
            contentDisposition: String? = null,
            textContent: String? = null
        ): InboundMmsPart {
            val normalizedContentType = contentType.lowercase(Locale.ROOT)
            require(isValidMimeType(normalizedContentType)) { "Part content type is invalid." }
            val isInlineText = normalizedContentType == "text/plain" ||
                normalizedContentType == "application/smil"
            require(if (isInlineText) payload == null && textContent != null else payload != null && textContent == null) {
                "text/plain and application/smil require inline text; other parts require binary payload."
            }
            require(payload == null || payload.size <= ValidatedInboundMms.MAX_TOTAL_PART_BYTES) {
                "Part payload exceeds the supported size limit."
            }
            val safePayload = payload?.copyOf()
            val payloadSize = safePayload?.size
                ?: textContent.orEmpty().toByteArray(StandardCharsets.UTF_8).size
            require(payloadSize <= ValidatedInboundMms.MAX_TOTAL_PART_BYTES) {
                "Part payload exceeds the supported size limit."
            }
            validateOptionalText(contentId, MAX_CONTENT_ID_CHARS, "Content-ID")
            validateOptionalText(
                contentLocation,
                MAX_CONTENT_LOCATION_CHARS,
                "Content-Location"
            )
            validateFileName(fileName)
            require(charset == null || charset in 0..65_535) { "Part charset is out of range." }
            validateOptionalText(contentDisposition, 128, "Content-Disposition")
            return InboundMmsPart(
                contentType = normalizedContentType,
                contentId = contentId,
                contentLocation = contentLocation,
                fileName = fileName,
                charset = charset,
                contentDisposition = contentDisposition,
                payload = safePayload,
                textContent = textContent
            )
        }
    }
}

/** Address role written to the Telephony MMS address table. */
enum class InboundMmsAddressType {
    FROM,
    TO,
    CC,
    BCC
}

/** A validated address value; it is never interpreted as a URI or file path. */
class InboundMmsAddress private constructor(
    val address: String,
    val type: InboundMmsAddressType
) {
    companion object {
        fun create(address: String, type: InboundMmsAddressType): InboundMmsAddress {
            require(address.isNotBlank()) { "MMS address must not be blank." }
            require(address.length <= MAX_ADDRESS_CHARS) { "MMS address is too long." }
            require(address.none { it.isISOControl() }) {
                "MMS address contains control characters."
            }
            return InboundMmsAddress(address, type)
        }
    }
}

/**
 * Fully validated input for one inbound RetrieveConf persistence operation.
 *
 * Creation is the validation boundary: no provider writer should accept raw
 * parser objects or unvalidated collections. A non-negative explicit
 * subscription ID is mandatory; this model intentionally has no "default SIM"
 * or unknown-subscription representation.
 */
class ValidatedInboundMms private constructor(
    val subscriptionId: Int,
    val receivedAtEpochMillis: Long,
    val transactionId: String?,
    val subject: String?,
    val contentType: String,
    val messageSizeBytes: Long,
    addresses: List<InboundMmsAddress>,
    parts: List<InboundMmsPart>
) {
    val addresses: List<InboundMmsAddress> =
        Collections.unmodifiableList(ArrayList(addresses))

    val parts: List<InboundMmsPart> =
        Collections.unmodifiableList(ArrayList(parts))

    companion object {
        const val MAX_PARTS = 64
        const val MAX_ADDRESSES = 32
        const val MAX_TOTAL_PART_BYTES = 8 * 1024 * 1024
        const val MAX_MESSAGE_SIZE_BYTES = 8L * 1024L * 1024L
        const val MAX_TRANSACTION_ID_BYTES = 128
        const val MAX_SUBJECT_CHARS = 1_024

        fun create(
            subscriptionId: Int,
            receivedAtEpochMillis: Long,
            contentType: String,
            messageSizeBytes: Long,
            addresses: List<InboundMmsAddress>,
            parts: List<InboundMmsPart>,
            transactionId: String? = null,
            subject: String? = null
        ): ValidatedInboundMms {
            // Snapshot caller-owned collections before validating so a later mutation
            // cannot change the exact data that crosses the Provider boundary.
            val addressSnapshot = ArrayList(addresses)
            val partSnapshot = ArrayList(parts)

            require(subscriptionId >= 0) {
                "An explicit non-negative subscription ID is required."
            }
            require(receivedAtEpochMillis >= 0L) {
                "Receive timestamp must not be negative."
            }
            val normalizedContentType = contentType.lowercase(Locale.ROOT)
            require(isValidMimeType(normalizedContentType)) { "MMS content type is invalid." }
            require(messageSizeBytes in 0L..MAX_MESSAGE_SIZE_BYTES) {
                "MMS message size exceeds the supported limit."
            }
            validateOptionalText(
                transactionId,
                MAX_TRANSACTION_ID_BYTES,
                "Transaction ID",
                countUtf8Bytes = true
            )
            validateOptionalText(subject, MAX_SUBJECT_CHARS, "Subject")
            require(addressSnapshot.size in 1..MAX_ADDRESSES) {
                "MMS address count is outside the supported range."
            }
            require(addressSnapshot.count { it.type == InboundMmsAddressType.FROM } == 1) {
                "Exactly one sender address is required."
            }
            require(partSnapshot.size in 1..MAX_PARTS) {
                "MMS part count is outside the supported range."
            }

            val totalPartBytes = partSnapshot.fold(0L) { total, part ->
                total + part.sizeBytes.toLong()
            }
            require(totalPartBytes <= MAX_TOTAL_PART_BYTES.toLong()) {
                "Combined MMS part payload exceeds the supported limit."
            }

            return ValidatedInboundMms(
                subscriptionId = subscriptionId,
                receivedAtEpochMillis = receivedAtEpochMillis,
                transactionId = transactionId,
                subject = subject,
                contentType = normalizedContentType,
                messageSizeBytes = messageSizeBytes,
                addresses = addressSnapshot,
                parts = partSnapshot
            )
        }
    }
}

private const val MAX_ADDRESS_CHARS = 512
private const val MAX_CONTENT_ID_CHARS = 256
private const val MAX_CONTENT_LOCATION_CHARS = 2_048
private const val MAX_FILE_NAME_CHARS = 255

private fun isValidMimeType(value: String): Boolean {
    if (value.length !in 3..128) return false
    val slash = value.indexOf('/')
    if (slash <= 0 || slash != value.lastIndexOf('/') || slash == value.lastIndex) {
        return false
    }
    return value.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "!#$&^_.+-/" }
}

private fun validateOptionalText(
    value: String?,
    maxLength: Int,
    label: String,
    countUtf8Bytes: Boolean = false
) {
    if (value == null) return
    require(value.isNotBlank()) { "$label must not be blank when present." }
    val length = if (countUtf8Bytes) {
        value.toByteArray(StandardCharsets.UTF_8).size
    } else {
        value.length
    }
    require(length <= maxLength) { "$label is too long." }
    require(value.none { it.isISOControl() }) { "$label contains control characters." }
}

private fun validateFileName(value: String?) {
    if (value == null) return
    require(value.isNotBlank()) { "File name must not be blank when present." }
    require(value.length <= MAX_FILE_NAME_CHARS) { "File name is too long." }
    require(value.none { it.isISOControl() }) { "File name contains control characters." }
    require('/' !in value && '\\\\' !in value) {
        "File name must be metadata only and must not contain path separators."
    }
}
