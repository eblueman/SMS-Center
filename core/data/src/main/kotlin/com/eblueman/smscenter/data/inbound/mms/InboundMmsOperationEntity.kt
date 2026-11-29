package com.eblueman.smscenter.data.inbound.mms

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

enum class InboundMmsOperationStatus(val persistedValue: String) {
    RECEIVED("received"),
    VALIDATED("validated"),
    DOWNLOADING("downloading"),
    DOWNLOAD_READY("download_ready"),
    PERSISTING("persisting"),
    PROVIDER_STAGED("provider_staged"),
    PERSISTED("persisted"),
    FAILED_RETRYABLE("failed_retryable"),
    FAILED_TERMINAL("failed_terminal"),
    CLEANUP_REQUIRED("cleanup_required");

    fun canTransitionTo(next: InboundMmsOperationStatus): Boolean =
        next in allowedTransitions.getValue(this)

    companion object {
        private val allowedTransitions = mapOf(
            RECEIVED to setOf(VALIDATED, FAILED_TERMINAL),
            VALIDATED to setOf(DOWNLOADING, FAILED_TERMINAL),
            DOWNLOADING to setOf(
                DOWNLOAD_READY,
                FAILED_RETRYABLE,
                FAILED_TERMINAL,
                CLEANUP_REQUIRED
            ),
            DOWNLOAD_READY to setOf(PERSISTING, FAILED_TERMINAL, CLEANUP_REQUIRED),
            PERSISTING to setOf(
                PROVIDER_STAGED,
                PERSISTED,
                FAILED_RETRYABLE,
                FAILED_TERMINAL,
                CLEANUP_REQUIRED
            ),
            PROVIDER_STAGED to setOf(PERSISTED, CLEANUP_REQUIRED),
            PERSISTED to emptySet(),
            FAILED_RETRYABLE to setOf(DOWNLOADING, PERSISTING, FAILED_TERMINAL, CLEANUP_REQUIRED),
            FAILED_TERMINAL to emptySet(),
            CLEANUP_REQUIRED to setOf(FAILED_RETRYABLE, FAILED_TERMINAL, PERSISTED)
        )

        fun fromPersistedValue(value: String): InboundMmsOperationStatus =
            entries.firstOrNull { it.persistedValue == value }
                ?: throw IllegalArgumentException("Unknown inbound MMS operation status.")
    }
}

/**
 * Durable progress record only. Never store raw PDU bytes, phone numbers,
 * subject text, or sender-controlled Content-Location in this table.
 *
 * transactionIdDigest is SHA-256 over the subscription ID and bounded
 * transaction ID; the raw transaction ID is not persisted.
 */
@Entity(
    tableName = "inbound_mms_operations",
    indices = [
        Index(
            value = ["subscription_id", "transaction_id_digest"],
            unique = true
        ),
        Index(value = ["status", "updated_at_epoch_millis"])
    ]
)
data class InboundMmsOperationEntity(
    @PrimaryKey
    @ColumnInfo(name = "operation_id")
    val operationId: String,
    @ColumnInfo(name = "subscription_id")
    val subscriptionId: Int,
    @ColumnInfo(name = "transaction_id_digest")
    val transactionIdDigest: String,
    val status: String,
    @ColumnInfo(name = "download_content_uri")
    val downloadContentUri: String?,
    @ColumnInfo(name = "provider_message_uri")
    val providerMessageUri: String?,
    @ColumnInfo(name = "failure_code")
    val failureCode: Int?,
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
) {
    init {
        require(operationId.isNotBlank())
        require(subscriptionId >= 0)
        require(transactionIdDigest.matches(Regex("^[0-9a-f]{64}$")))
        require(attemptCount >= 0)
        require(createdAtEpochMillis >= 0L)
        require(updatedAtEpochMillis >= createdAtEpochMillis)
    }
}

object InboundMmsOperationIdentity {
    /**
     * Produces a stable per-subscription deduplication key without persisting
     * the raw transaction ID. A missing transaction ID is not deduplicable.
     */
    fun transactionIdDigest(subscriptionId: Int, transactionId: String): String {
        require(subscriptionId >= 0) { "Subscription ID must be explicit and non-negative." }
        val transactionBytes = transactionId.toByteArray(StandardCharsets.UTF_8)
        require(transactionBytes.isNotEmpty() && transactionBytes.size <= MAX_TRANSACTION_ID_BYTES) {
            "Transaction ID is empty or exceeds the byte limit."
        }
        require(transactionId.none { it.isISOControl() }) {
            "Transaction ID contains a control character."
        }

        val input = ByteBuffer.allocate(Int.SIZE_BYTES + transactionBytes.size)
            .putInt(subscriptionId)
            .put(transactionBytes)
            .array()
        return MessageDigest.getInstance("SHA-256")
            .digest(input)
            .joinToString(separator = "") { byte ->
                (byte.toInt() and 0xff).toString(16).padStart(2, '0')
            }
    }

    private const val MAX_TRANSACTION_ID_BYTES = 128
}
