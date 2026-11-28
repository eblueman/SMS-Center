package com.eblueman.smscenter.data.send

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface MultipartSendDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertOperation(operation: MultipartSendOperationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertParts(parts: List<MultipartSendPartEntity>)

    @Query("SELECT * FROM multipart_send_operations WHERE operation_id = :operationId LIMIT 1")
    fun findOperation(operationId: String): MultipartSendOperationEntity?

    @Query(
        "SELECT * FROM multipart_send_parts " +
            "WHERE operation_id = :operationId ORDER BY part_index ASC"
    )
    fun findParts(operationId: String): List<MultipartSendPartEntity>

    @Query(
        "SELECT * FROM multipart_send_parts " +
            "WHERE operation_id = :operationId AND part_index = :partIndex LIMIT 1"
    )
    fun findPart(operationId: String, partIndex: Int): MultipartSendPartEntity?

    @Query("SELECT * FROM multipart_send_operations WHERE status = :status")
    fun findOperationsByStatus(status: String): List<MultipartSendOperationEntity>

    @Query(
        "UPDATE multipart_send_operations " +
            "SET status = :status, updated_at_epoch_millis = :updatedAtEpochMillis " +
            "WHERE operation_id = :operationId"
    )
    fun updateOperationStatus(
        operationId: String,
        status: String,
        updatedAtEpochMillis: Long
    ): Int

    @Update
    fun updatePart(part: MultipartSendPartEntity): Int
}
