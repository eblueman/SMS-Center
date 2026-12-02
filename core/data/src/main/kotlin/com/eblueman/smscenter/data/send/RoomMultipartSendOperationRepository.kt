package com.eblueman.smscenter.data.send

import androidx.room.RoomDatabase
import com.eblueman.smscenter.domain.send.MultipartSendOperation
import com.eblueman.smscenter.domain.send.MultipartSendOperationRepository
import com.eblueman.smscenter.domain.send.MultipartSendStateMachine
import com.eblueman.smscenter.domain.send.MultipartSendStatus
import com.eblueman.smscenter.domain.send.RepositoryMutation
import com.eblueman.smscenter.domain.send.RepositoryRejection
import com.eblueman.smscenter.domain.send.SendTransition
import com.eblueman.smscenter.domain.send.SmsPartCallbackResult
import com.eblueman.smscenter.domain.send.SmsPartResult
import com.eblueman.smscenter.domain.send.SmsPartStatus
import java.util.concurrent.Callable

/**
 * Synchronous Room adapter for the domain repository contract.
 *
 * Every mutation runs in a single SQLite transaction. Callers must use an
 * application-owned I/O executor; this class intentionally does not create
 * threads or silently switch dispatch contexts.
 */
class RoomMultipartSendOperationRepository(
    private val database: SmsCenterDatabase,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis
) : MultipartSendOperationRepository {

    private val dao: MultipartSendDao
        get() = database.multipartSendDao()

    override fun insertQueued(operation: MultipartSendOperation): RepositoryMutation =
        database.runInTransaction(Callable {
            if (
                operation.status != MultipartSendStatus.QUEUED ||
                operation.parts.any { it.status != SmsPartStatus.PENDING }
            ) {
                return@Callable RepositoryMutation.Rejected(
                    RepositoryRejection.INVALID_OPERATION_STATUS
                )
            }
            if (dao.findOperation(operation.operationId) != null) {
                return@Callable RepositoryMutation.AlreadyExists(operation.operationId)
            }

            val now = nowEpochMillis()
            dao.insertOperation(
                MultipartSendOperationEntity(
                    operationId = operation.operationId,
                    subscriptionId = operation.subscriptionId,
                    status = operation.status.name,
                    createdAtEpochMillis = now,
                    updatedAtEpochMillis = now
                )
            )
            dao.insertParts(
                operation.parts.map { part ->
                    MultipartSendPartEntity(
                        operationId = operation.operationId,
                        partIndex = part.index,
                        status = part.status.name,
                        failureCode = part.failureCode
                    )
                }
            )
            RepositoryMutation.Applied(operation)
        })

    override fun beginDispatch(operationId: String): RepositoryMutation =
        database.runInTransaction(Callable {
            val current = load(operationId)
                ?: return@Callable RepositoryMutation.NotFound
            when (val transition = MultipartSendStateMachine.startDispatch(current)) {
                is SendTransition.Rejected -> RepositoryMutation.Rejected(
                    RepositoryRejection.INVALID_OPERATION_STATUS
                )
                is SendTransition.Applied -> {
                    check(
                        dao.updateOperationStatus(
                            operationId,
                            transition.operation.status.name,
                            nowEpochMillis()
                        ) == 1
                    ) { "Expected exactly one operation row to enter DISPATCHING." }
                    RepositoryMutation.Applied(transition.operation)
                }
            }
        })

    override fun markNotDispatched(operationId: String): RepositoryMutation =
        database.runInTransaction(Callable {
            val current = load(operationId)
                ?: return@Callable RepositoryMutation.NotFound
            when (val transition = MultipartSendStateMachine.markNotDispatched(current)) {
                is SendTransition.Rejected -> RepositoryMutation.Rejected(
                    RepositoryRejection.INVALID_OPERATION_STATUS
                )
                is SendTransition.Applied -> {
                    check(
                        dao.updateOperationStatus(
                            operationId,
                            transition.operation.status.name,
                            nowEpochMillis()
                        ) == 1
                    ) { "Expected exactly one queued operation row to be terminalized." }
                    RepositoryMutation.Applied(transition.operation)
                }
            }
        })

    override fun recordPartCallback(
        operationId: String,
        partIndex: Int,
        result: SmsPartCallbackResult
    ): RepositoryMutation = database.runInTransaction(Callable {
        val current = load(operationId)
            ?: return@Callable RepositoryMutation.NotFound
        val existingPart = dao.findPart(operationId, partIndex)
            ?: return@Callable RepositoryMutation.Rejected(
                RepositoryRejection.INVALID_PART_INDEX
            )

        val targetStatus = when (result) {
            SmsPartCallbackResult.SentToNetwork -> SmsPartStatus.SENT_TO_NETWORK
            is SmsPartCallbackResult.Failed -> SmsPartStatus.FAILED
        }
        val targetFailureCode = (result as? SmsPartCallbackResult.Failed)?.failureCode

        if (existingPart.status != SmsPartStatus.PENDING.name) {
            return@Callable if (
                existingPart.status == targetStatus.name &&
                existingPart.failureCode == targetFailureCode
            ) {
                RepositoryMutation.Duplicate(current)
            } else {
                RepositoryMutation.Rejected(
                    RepositoryRejection.PART_ALREADY_RESOLVED_WITH_DIFFERENT_RESULT
                )
            }
        }

        val transition = when (result) {
            SmsPartCallbackResult.SentToNetwork ->
                MultipartSendStateMachine.recordPartSent(current, partIndex)
            is SmsPartCallbackResult.Failed ->
                MultipartSendStateMachine.recordPartFailure(
                    current,
                    partIndex,
                    result.failureCode
                )
        }

        when (transition) {
            is SendTransition.Rejected -> RepositoryMutation.Rejected(
                when (transition.reason) {
                    com.eblueman.smscenter.domain.send.SendTransitionRejection.INVALID_PART_INDEX ->
                        RepositoryRejection.INVALID_PART_INDEX
                    com.eblueman.smscenter.domain.send.SendTransitionRejection.PART_ALREADY_RESOLVED ->
                        RepositoryRejection.PART_ALREADY_RESOLVED_WITH_DIFFERENT_RESULT
                    com.eblueman.smscenter.domain.send.SendTransitionRejection.INVALID_STATUS ->
                        RepositoryRejection.INVALID_OPERATION_STATUS
                }
            )
            is SendTransition.Applied -> {
                val updated = transition.operation
                check(
                    dao.updatePart(
                        existingPart.copy(
                            status = targetStatus.name,
                            failureCode = targetFailureCode
                        )
                    ) == 1
                ) { "Expected exactly one pending part row to be updated." }
                check(
                    dao.updateOperationStatus(
                        operationId,
                        updated.status.name,
                        nowEpochMillis()
                    ) == 1
                ) { "Expected exactly one operation row to be updated." }
                RepositoryMutation.Applied(updated)
            }
        }
    })

    override fun reconcileInterruptedOperations(): List<MultipartSendOperation> =
        database.runInTransaction(Callable {
            // Snapshot existing terminal rows before queued operations are
            // transitioned below; otherwise those rows are returned twice.
            val previouslyNotDispatched =
                dao.findOperationsByStatus(MultipartSendStatus.NOT_DISPATCHED.name)
                    .mapNotNull { load(it.operationId) }

            val notDispatched = dao.findOperationsByStatus(MultipartSendStatus.QUEUED.name)
                .mapNotNull { entity ->
                    val current = load(entity.operationId) ?: return@mapNotNull null
                    when (val transition = MultipartSendStateMachine.markNotDispatched(current)) {
                        is SendTransition.Rejected -> null
                        is SendTransition.Applied -> {
                            check(
                                dao.updateOperationStatus(
                                    entity.operationId,
                                    transition.operation.status.name,
                                    nowEpochMillis()
                                ) == 1
                            ) { "Expected exactly one queued operation row to be terminalized." }
                            transition.operation
                        }
                    }
                }

            val reconciliationRequired =
                dao.findOperationsByStatus(MultipartSendStatus.DISPATCHING.name).mapNotNull { entity ->
                    val current = load(entity.operationId) ?: return@mapNotNull null
                    when (val transition = MultipartSendStateMachine.requireReconciliation(current)) {
                        is SendTransition.Rejected -> null
                        is SendTransition.Applied -> {
                            check(
                                dao.updateOperationStatus(
                                    entity.operationId,
                                    transition.operation.status.name,
                                    nowEpochMillis()
                                ) == 1
                            ) { "Expected exactly one interrupted operation row to be reconciled." }
                            transition.operation
                        }
                    }
                }

            previouslyNotDispatched + notDispatched + reconciliationRequired
        })

    override fun find(operationId: String): MultipartSendOperation? =
        database.runInTransaction(Callable { load(operationId) })

    private fun load(operationId: String): MultipartSendOperation? {
        val operation = dao.findOperation(operationId) ?: return null
        val parts = dao.findParts(operationId).map { part ->
            SmsPartResult(
                index = part.partIndex,
                status = SmsPartStatus.valueOf(part.status),
                failureCode = part.failureCode
            )
        }
        return MultipartSendOperation(
            operationId = operation.operationId,
            subscriptionId = operation.subscriptionId,
            status = MultipartSendStatus.valueOf(operation.status),
            parts = parts
        )
    }
}
