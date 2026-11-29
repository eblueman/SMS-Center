package com.eblueman.smscenter.data.inbound.mms

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

fun interface InboundMmsTransactionIdHasher {
    fun digest(subscriptionId: Int, transactionId: String): String
}

/**
 * Uses a non-exportable Android Keystore HMAC key. A plain SHA-256 digest of a
 * short protocol transaction ID would be vulnerable to offline dictionary
 * recovery if the Room database were copied.
 */
class AndroidKeystoreInboundMmsTransactionIdHasher : InboundMmsTransactionIdHasher {

    override fun digest(subscriptionId: Int, transactionId: String): String =
        InboundMmsOperationIdentity.transactionIdDigest(
            subscriptionId,
            transactionId,
            loadOrCreateKey()
        )

    private fun loadOrCreateKey(): SecretKey = synchronized(KEY_LOCK) {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return@synchronized it }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
            ANDROID_KEY_STORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            ).setDigests(KeyProperties.DIGEST_SHA256).build()
        )
        generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "com.eblueman.smscenter.inbound_mms_transaction_hmac.v1"
        val KEY_LOCK = Any()
    }
}

object InboundMmsOperationIdentity {
    /**
     * Produces a stable per-subscription keyed deduplication token. The raw
     * transaction ID and the HMAC key are never persisted.
     */
    fun transactionIdDigest(
        subscriptionId: Int,
        transactionId: String,
        key: SecretKey
    ): String {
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
        return Mac.getInstance(HMAC_SHA256).run {
            init(key)
            doFinal(input)
        }.joinToString(separator = "") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private const val HMAC_SHA256 = "HmacSHA256"
    private const val MAX_TRANSACTION_ID_BYTES = 128
}
