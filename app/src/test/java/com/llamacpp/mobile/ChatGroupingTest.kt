package com.llamacpp.mobile

import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.ui.chat.ChatItem
import com.llamacpp.mobile.ui.chat.groupIntoTurns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGroupingTest {

    @Test
    fun dateMessageRendersBetweenTurnsWithoutJoiningUserOrAssistantItems() {
        val messages = listOf(
            ChatMessage(id = 1, role = ChatRole.Harness, content = "Today is Friday, 1 January 2027."),
            ChatMessage(id = 2, role = ChatRole.User, content = "hello"),
            ChatMessage(id = 3, role = ChatRole.Assistant, content = "hi"),
            ChatMessage(id = 4, role = ChatRole.Harness, content = "Today is Saturday, 2 January 2027."),
            ChatMessage(id = 5, role = ChatRole.User, content = "next day"),
        )

        val items = groupIntoTurns(messages)

        assertEquals(5, items.size)
        assertTrue(items[0] is ChatItem.DateMessage)
        assertTrue(items[1] is ChatItem.User)
        assertTrue(items[2] is ChatItem.Assistant)
        assertTrue(items[3] is ChatItem.DateMessage)
        assertTrue(items[4] is ChatItem.User)
        assertEquals(
            listOf("Today is Friday, 1 January 2027.", "Today is Saturday, 2 January 2027."),
            items.filterIsInstance<ChatItem.DateMessage>().map { it.message.content },
        )
    }
}
