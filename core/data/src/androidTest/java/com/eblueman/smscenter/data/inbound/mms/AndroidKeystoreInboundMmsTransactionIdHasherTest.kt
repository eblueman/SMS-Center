package com.eblueman.smscenter.data.inbound.mms

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidKeystoreInboundMmsTransactionIdHasherTest {

    @Test
    fun digestSurvivesHasherRecreationAndIsSubscriptionScoped() {
        val firstHasher = AndroidKeystoreInboundMmsTransactionIdHasher()
        val first = firstHasher.digest(2, "transaction-001")

        val recreatedHasher = AndroidKeystoreInboundMmsTransactionIdHasher()
        val afterRecreation = recreatedHasher.digest(2, "transaction-001")
        val otherSubscription = recreatedHasher.digest(3, "transaction-001")

        assertEquals(64, first.length)
        assertTrue(first.matches(Regex("^[0-9a-f]{64}$")))
        assertEquals(first, afterRecreation)
        assertNotEquals(first, otherSubscription)
    }
}
