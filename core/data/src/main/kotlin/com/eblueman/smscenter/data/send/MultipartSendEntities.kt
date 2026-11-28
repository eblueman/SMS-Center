package com.eblueman.smscenter.data.send

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "multipart_send_operations")
data class MultipartSendOperationEntity(
    @PrimaryKey
    @ColumnInfo(name = "operation_id")
    val operationId: String,
    @ColumnInfo(name = "subscription_id")
    val subscriptionId: Int,
    val status: String,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
)

@Entity(
    tableName = "multipart_send_parts",
    primaryKeys = ["operation_id", "part_index"],
    foreignKeys = [
        ForeignKey(
            entity = MultipartSendOperationEntity::class,
            parentColumns = ["operation_id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["operation_id"])]
)
data class MultipartSendPartEntity(
    @ColumnInfo(name = "operation_id")
    val operationId: String,
    @ColumnInfo(name = "part_index")
    val partIndex: Int,
    val status: String,
    @ColumnInfo(name = "failure_code")
    val failureCode: Int?
)
