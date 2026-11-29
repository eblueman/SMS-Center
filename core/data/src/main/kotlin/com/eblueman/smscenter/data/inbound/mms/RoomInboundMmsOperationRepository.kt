package com.eblueman.smscenter.data.inbound.mms

import android.net.Uri
import com.eblueman.smscenter.data.send.SmsCenterDatabase
import java.util.UUID
import java.util.concurrent.Callable

sealed interface InboundMmsOperationCreateResult {
    data class Created(val operation: InboundMmsOperationEntity) : InboundMmsOperationCreateResult
    data class Duplicate(val existing: InboundMmsOperationEntity) : InboundMmsOperationCreateResult
}

/**
 * Transactional boundary for the inbound MMS journal.
 *
 * It validates state-machine edges and URI ownership before allowing DAO
 * mutations. Network calls and Telephony Provider writes must remain outside
 * Room transactions.
 */
class RoomInboundMmsOperationRepository(
    private val database: SmsCenterDatabase,
    private val privateDownloadAuthority: String,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val operationIdFactory: () -> String = { UUID.randomUUID().toString() }
) {
    private val dao: InboundMmsOperationDao
        get() = database.inboundMmsOperationDao()

    init {
        require(privateDownloadAuthority.matches(Regex("^[A-Za-z0-9._-]+$")))
        require(privateDownloadAuthority != MMS_PROVIDER_AUTHORITY)
    }

    fun createReceived(
        subscriptionId: Int,
        transactionId: String
    ): InboundMmsOperationCreateResult = database.runInTransaction(Callable {
        val digest = InboundMmsOperationIdentity.transactionIdDigest(
            subscriptionId,
            transactionId
        )
        dao.findByIdempotencyKey(subscriptionId, digest)?.let {
            return@Callable InboundMmsOperationCreateResult.Duplicate(it)
        }

        val now = nowEpochMillis().also {
            require(it >= 0L) { "Clock returned a negative timestamp." }
        }
        val operation = InboundMmsOperationEntity(
            operationId = operationIdFactory(),
            subscriptionId = subscriptionId,
            transactionIdDigest = digest,
            status = InboundMmsOperationStatus.RECEIVED.persistedValue,
            downloadContentUri = null,
            providerMessageUri = null,
            failureCode = null,
            attemptCount = 0,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now
        )
        dao.insert(operation)
        InboundMmsOperationCreateResult.Created(operation)
    })

    fun find(operationId: String): InboundMmsOperationEntity? =
        dao.findById(operationId)

    fun transition(
        operationId: String,
        expected: InboundMmsOperationStatus,
        next: InboundMmsOperationStatus,
        failureCode: Int? = null,
        incrementAttempt: Boolean = false
    ): Boolean = database.runInTransaction(Callable {
        require(expected.canTransitionTo(next)) {
            "Illegal inbound MMS operation state transition."
        }
        val current = dao.findById(operationId) ?: return@Callable false
        if (current.status != expected.persistedValue) return@Callable false

        if (next == InboundMmsOperationStatus.DOWNLOAD_READY ||
            next == InboundMmsOperationStatus.PERSISTING
        ) {
            check(!current.downloadContentUri.isNullOrBlank()) {
                "A durable private download URI is required before this state transition."
            }
        }
        if (next == InboundMmsOperationStatus.PROVIDER_STAGED ||
            next == InboundMmsOperationStatus.PERSISTED
        ) {
            check(!current.providerMessageUri.isNullOrBlank()) {
                "A Telephony Provider message URI is required before this state transition."
            }
        }

        dao.transition(
            operationId = operationId,
            expectedStatus = expected.persistedValue,
            nextStatus = next.persistedValue,
            updatedAtEpochMillis = nowEpochMillis().also {
                require(it >= current.updatedAtEpochMillis)
            },
            failureCode = failureCode,
            attemptIncrement = if (incrementAttempt) 1 else 0
        ) == 1
    })

    fun recordDownloadContentUri(operationId: String, contentUri: String): Boolean {
        val uri = Uri.parse(contentUri)
        require(
            uri.scheme == ContentResolverScheme &&
                uri.authority == privateDownloadAuthority &&
                uri.query == null &&
                uri.fragment == null &&
                uri.pathSegments.isNotEmpty() &&
                uri.pathSegments.none { it.isBlank() }
        ) { "Download URI must belong to the configured app-private provider." }

        return database.runInTransaction(Callable {
            val current = dao.findById(operationId) ?: return@Callable false
            dao.recordDownloadContentUri(
                operationId = operationId,
                expectedStatus = InboundMmsOperationStatus.DOWNLOADING.persistedValue,
                contentUri = uri.toString(),
                updatedAtEpochMillis = nowEpochMillis().also {
                    require(it >= current.updatedAtEpochMillis)
                }
            ) == 1
        })
    }

    fun recordProviderMessageUri(operationId: String, messageUri: String): Boolean {
        val uri = Uri.parse(messageUri)
        require(
            uri.scheme == ContentResolverScheme &&
                uri.authority == MMS_PROVIDER_AUTHORITY &&
                uri.query == null &&
                uri.fragment == null &&
                uri.pathSegments.size == 1 &&
                uri.lastPathSegment?.let { it.isNotBlank() && it.all { character -> character.isDigit() } } == true
        ) { "Provider URI must be a numeric Telephony MMS message item URI." }

        return database.runInTransaction(Callable {
            val current = dao.findById(operationId) ?: return@Callable false
            dao.recordProviderMessageUri(
                operationId = operationId,
                allowedStatuses = listOf(
                    InboundMmsOperationStatus.PERSISTING.persistedValue,
                    InboundMmsOperationStatus.PROVIDER_STAGED.persistedValue
                ),
                messageUri = uri.toString(),
                updatedAtEpochMillis = nowEpochMillis().also {
                    require(it >= current.updatedAtEpochMillis)
                }
            ) == 1
        })
    }

    fun findRecoveryCandidates(
        statuses: Set<InboundMmsOperationStatus>,
        staleBeforeEpochMillis: Long
    ): List<InboundMmsOperationEntity> {
        require(statuses.isNotEmpty())
        require(staleBeforeEpochMillis >= 0L)
        return dao.findRecoveryCandidates(
            statuses.map { it.persistedValue },
            staleBeforeEpochMillis
        )
    }

    fun clearDownloadContentUri(operationId: String): Boolean =
        database.runInTransaction(Callable {
            val current = dao.findById(operationId) ?: return@Callable false
            if (current.status != InboundMmsOperationStatus.PERSISTED.persistedValue) {
                return@Callable false
            }
            dao.clearDownloadContentUri(
                operationId,
                nowEpochMillis().also { require(it >= current.updatedAtEpochMillis) }
            ) == 1
        })

    private companion object {
        const val ContentResolverScheme = "content"
        const val MMS_PROVIDER_AUTHORITY = "mms"
    }
}
