package com.llamacpp.mobile

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.ui.chat.DateMessageRow
import com.llamacpp.mobile.ui.theme.LlamaChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DateMessageUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersPersistedDateTextAsANote() {
        composeRule.setContent {
            LlamaChatTheme {
                DateMessageRow(
                    message = ChatMessage(
                        id = 1,
                        role = ChatRole.Harness,
                        content = "Today is Friday, 1 January 2027.",
                    ),
                )
            }
        }

        composeRule.onNodeWithText("Today is Friday, 1 January 2027.").assertExists()
    }
}
