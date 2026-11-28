package com.eblueman.smscenter.platform.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSentCallbackContractTest {
    @Test
    fun operationIdAllowsOnlyBoundedNonSensitiveIdentityCharacters() {
        assertTrue(SmsSentCallbackContract.isValidOperationId("op-123_ABC"))
        assertFalse(SmsSentCallbackContract.isValidOperationId(""))
        assertFalse(SmsSentCallbackContract.isValidOperationId("../sms-body"))
        assertFalse(SmsSentCallbackContract.isValidOperationId("x".repeat(65)))
    }

    @Test
    fun callbackEventRequiresFailureCodeOnlyForFailedResult() {
        SmsSentCallbackEvent(
            "op-1", 0, 1, SmsSentCallbackEvent.Result.SENT_TO_NETWORK, null
        )
        SmsSentCallbackEvent(
            "op-1", 0, 1, SmsSentCallbackEvent.Result.FAILED, 1
        )
        assertThrows(IllegalArgumentException::class.java) {
            SmsSentCallbackEvent(
                "op-1", 0, 1, SmsSentCallbackEvent.Result.FAILED, null
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            SmsSentCallbackEvent(
                "op-1", 0, 1, SmsSentCallbackEvent.Result.SENT_TO_NETWORK, 1
            )
        }
    }
}
