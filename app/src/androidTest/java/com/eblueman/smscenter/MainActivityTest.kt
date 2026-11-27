package com.eblueman.smscenter

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launch_displaysProductNameAndBootstrapNotice() {
        composeRule.onNodeWithText("SMS-Center").assertIsDisplayed()
        composeRule.onNodeWithText("نسخهٔ پایهٔ برنامه آمادهٔ توسعه است.").assertIsDisplayed()
    }
}
