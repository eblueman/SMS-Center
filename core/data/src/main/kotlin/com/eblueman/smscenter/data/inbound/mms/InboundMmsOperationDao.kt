package com.eblueman.smscenter.data.inbound.mms

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface InboundMmsOperationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(operation: InboundMmsOperationEntity)

    @Query(
        "SELECT * FROM inbound_mms_operations " +
            "WHERE operation_id = :operationId LIMIT 1"
    )
    fun findById(operationId: String): InboundMmsOperationEntity?

    @Query(
        "SELECT * FROM inbound_mms_operations " +
            "WHERE subscription_id = :subscriptionId " +
            "AND transaction_id_digest = :transactionIdDigest LIMIT 1"
    )
    fun findByIdempotencyKey(
        subscriptionId: Int,
        transactionIdDigest: String
    ): InboundMmsOperationEntity?

    @Query(
        "SELECT * FROM inbound_mms_operations " +
            "WHERE status IN (:statuses) AND updated_at_epoch_millis <= :staleBeforeEpochMillis " +
            "ORDER BY updated_at_epoch_millis ASC"
    )
    fun findRecoveryCandidates(
        statuses: List<String>,
        staleBeforeEpochMillis: Long
    ): List<InboundMmsOperationEntity>

    /**
     * Compare-and-set transition. The repository must validate the state
     * machine before calling this method; a stale worker gets 0 affected rows.
     */
    @Query(
        "UPDATE inbound_mms_operations " +
            "SET status = :nextStatus, updated_at_epoch_millis = :updatedAtEpochMillis, " +
            "failure_code = :failureCode, " +
            "attempt_count = attempt_count + :attemptIncrement " +
            "WHERE operation_id = :operationId AND status = :expectedStatus"
    )
    fun transition(
        operationId: String,
        expectedStatus: String,
        nextStatus: String,
        updatedAtEpochMillis: Long,
        failureCode: Int?,
        attemptIncrement: Int
    ): Int

    @Query(
        "UPDATE inbound_mms_operations " +
            "SET download_content_uri = :contentUri, updated_at_epoch_millis = :updatedAtEpochMillis " +
            "WHERE operation_id = :operationId AND status = :expectedStatus"
    )
    fun recordDownloadContentUri(
        operationId: String,
        expectedStatus: String,
        contentUri: String,
        updatedAtEpochMillis: Long
    ): Int

    @Query(
        "UPDATE inbound_mms_operations " +
            "SET provider_message_uri = :messageUri, updated_at_epoch_millis = :updatedAtEpochMillis " +
            "WHERE operation_id = :operationId AND status IN (:allowedStatuses)"
    )
    fun recordProviderMessageUri(
        operationId: String,
        allowedStatuses: List<String>,
        messageUri: String,
        updatedAtEpochMillis: Long
    ): Int

    @Query(
        "UPDATE inbound_mms_operations " +
            "SET download_content_uri = NULL, updated_at_epoch_millis = :updatedAtEpochMillis " +
            "WHERE operation_id = :operationId"
    )
    fun clearDownloadContentUri(operationId: String, updatedAtEpochMillis: Long): Int
}
