package com.eblueman.smscenter.platform.sms.inbound

import android.content.Intent
import android.net.Uri
import com.eblueman.smscenter.domain.inbound.InboundSmsCommand

fun interface InboundSmsDecoder {
    fun decode(intent: Intent): InboundSmsCommand
}

enum class InboundSmsPersistenceResult {
    INSERTED,
    DUPLICATE
}

fun interface InboundSmsStore {
    fun persist(command: InboundSmsCommand): InboundSmsPersistenceResult
}

/**
 * Keeps Android intent decoding and persistence orchestration outside the receiver.
 * The result contains no sender/body data and is emitted only after provider outcome.
 */
class InboundSmsIngestionPipeline(
    private val decoder: InboundSmsDecoder,
    private val store: InboundSmsStore
) {
    fun ingest(intent: Intent): InboundSmsPersistenceResult {
        val command = decoder.decode(intent)
        return store.persist(command)
    }
}
