package com.llamacpp.mobile

import com.llamacpp.mobile.data.local.ChatDao
import com.llamacpp.mobile.data.local.ConversationEntity
import com.llamacpp.mobile.data.local.MessageEntity
import com.llamacpp.mobile.data.repo.ChatRepository
import com.llamacpp.mobile.data.repo.buildRequestMessages
import com.llamacpp.mobile.data.repo.formatDateMessage
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.Conversation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class DateMessageTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val berlin = ZoneId.of("Europe/Berlin")
    private val jan1Morning = ZonedDateTime.of(2027, 1, 1, 10, 0, 0, 0, berlin)

    @Test
    fun firstUserMessageInsertsOneDateMessageBeforeIt() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.newConversation()

        harness.repo.insertUserMessage(userMessage(conversation.id, "hello"))

        val messages = harness.repo.messages(conversation.id).first()
        assertEquals(listOf(ChatRole.Harness, ChatRole.User), messages.map { it.role })
        assertEquals("Today is Friday, 1 January 2027.", messages[0].content)
        assertEquals("hello", messages[1].content)
    }

    @Test
    fun legacyConversationWithoutDateMessageGetsOneBeforeNextUserMessage() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.newConversation()
        harness.repo.insertMessage(userMessage(conversation.id, "old question"))
        harness.repo.insertMessage(assistantMessage(conversation.id, "old answer"))
        val before = harness.repo.messages(conversation.id).first()
        val wireBefore = buildRequestMessages(before, system = "Be brief.")

        harness.repo.insertUserMessage(userMessage(conversation.id, "new question"))

        val after = harness.repo.messages(conversation.id).first()
        assertEquals(
            listOf(ChatRole.User, ChatRole.Assistant, ChatRole.Harness, ChatRole.User),
            after.map { it.role },
        )
        val wireAfter = buildRequestMessages(after, system = "Be brief.")
        assertEquals(wireBefore, wireAfter.take(wireBefore.size))
    }

    @Test
    fun formatsDateMessageInDeviceLocalTime() {
        val localTime = Instant.parse("2027-01-01T23:30:00Z").atZone(berlin)
        assertEquals("Today is Saturday, 2 January 2027.", formatDateMessage(localTime))
    }

    @Test
    fun sameDayMessageAddsNoDateMessageAndKeepsHistoryPrefixStable() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.firstTurn()
        val before = harness.repo.messages(conversation.id).first()
        val wireBefore = buildRequestMessages(before, system = "Be brief.")

        harness.now = ZonedDateTime.of(2027, 1, 1, 23, 59, 30, 0, berlin)
        harness.repo.insertUserMessage(userMessage(conversation.id, "second"))

        val after = harness.repo.messages(conversation.id).first()
        assertEquals(
            listOf(ChatRole.Harness, ChatRole.User, ChatRole.Assistant, ChatRole.User),
            after.map { it.role },
        )
        assertEquals(1, after.count { it.role == ChatRole.Harness })
        assertEquals("Today is Friday, 1 January 2027.", after.first().content)
        val wireAfter = buildRequestMessages(after, system = "Be brief.")
        assertEquals(wireBefore, wireAfter.take(wireBefore.size))
    }

    @Test
    fun nextDayMessageInsertsOneDateMessageBetweenPriorHistoryAndNewUser() = runBlocking {
        assertDayChangeInsertsDateMessage(
            from = ZonedDateTime.of(2027, 1, 1, 23, 0, 0, 0, berlin),
            to = ZonedDateTime.of(2027, 1, 2, 9, 0, 0, 0, berlin),
            expectedDateMessage = "Today is Saturday, 2 January 2027.",
        )
    }

    @Test
    fun crossingLocalMidnightInsertsOneDateMessage() = runBlocking {
        assertDayChangeInsertsDateMessage(
            from = ZonedDateTime.of(2027, 1, 1, 23, 59, 59, 0, berlin),
            to = ZonedDateTime.of(2027, 1, 2, 0, 0, 1, 0, berlin),
            expectedDateMessage = "Today is Saturday, 2 January 2027.",
        )
    }

    @Test
    fun persistedDateMessageSurvivesReloadWithIdenticalTextAndOrder() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.firstTurn()
        val before = harness.repo.messages(conversation.id).first()

        val reloaded = ChatRepository(harness.dao, json, nowProvider = { jan1Morning })
        val after = reloaded.messages(conversation.id).first()

        assertEquals(before, after)
        assertEquals(ChatRole.Harness, after.first().role)
        assertEquals("Today is Friday, 1 January 2027.", after.first().content)
        assertEquals(
            buildRequestMessages(before, system = "Be brief."),
            buildRequestMessages(after, system = "Be brief."),
        )
    }

    @Test
    fun regenerateKeepsExistingDateMessage() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.firstTurn()
        val before = harness.repo.messages(conversation.id).first()
        val dateMessageBefore = before.first { it.role == ChatRole.Harness }
        val assistantId = before.first { it.role == ChatRole.Assistant }.id

        harness.repo.deleteMessagesFrom(conversation.id, assistantId)
        harness.repo.insertMessage(assistantMessage(conversation.id, "regenerated answer"))

        val after = harness.repo.messages(conversation.id).first()
        assertEquals(listOf(ChatRole.Harness, ChatRole.User, ChatRole.Assistant), after.map { it.role })
        assertEquals(dateMessageBefore, after.first())
    }

    @Test
    fun editMessageKeepsExistingDateMessage() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.newConversation()
        harness.repo.insertUserMessage(userMessage(conversation.id, "hello"))
        val before = harness.repo.messages(conversation.id).first()
        val dateMessageBefore = before.first { it.role == ChatRole.Harness }
        val userId = before.first { it.role == ChatRole.User }.id

        harness.repo.deleteMessagesFrom(conversation.id, userId)
        harness.repo.insertMessage(userMessage(conversation.id, "edited"))

        val after = harness.repo.messages(conversation.id).first()
        assertEquals(listOf(ChatRole.Harness, ChatRole.User), after.map { it.role })
        assertEquals(dateMessageBefore, after.first())
        assertEquals("edited", after[1].content)
    }

    @Test
    fun furtherSameDaySendsReuseTheSameDateMessage() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.firstTurn()
        val dateMessageBefore = harness.repo.messages(conversation.id).first()
            .first { it.role == ChatRole.Harness }

        harness.repo.insertUserMessage(userMessage(conversation.id, "second"))

        val messages = harness.repo.messages(conversation.id).first()
        val dateMessages = messages.filter { it.role == ChatRole.Harness }
        assertEquals(1, dateMessages.size)
        assertEquals(dateMessageBefore, dateMessages.single())
        assertEquals(
            listOf(ChatRole.Harness, ChatRole.User, ChatRole.Assistant, ChatRole.User),
            messages.map { it.role },
        )
    }

    @Test
    fun exportIncludesDateMessageAsNoteAndNotAsUserTurn() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.newConversation()
        harness.repo.insertUserMessage(userMessage(conversation.id, "hello"))
        harness.repo.insertMessage(assistantMessage(conversation.id, "hi"))

        val markdown = harness.repo.exportMarkdown(conversation.id)!!

        assertTrue(markdown.contains("_Today is Friday, 1 January 2027._"))
        assertTrue(markdown.contains("## You\n\nhello"))
        assertFalse(markdown.contains("## You\n\nToday is"))
    }

    @Test
    fun dateMessageIsNeverTreatedAsTheFirstUserMessage() = runBlocking {
        val harness = ConversationHarness(json, jan1Morning)
        val conversation = harness.newConversation()
        harness.repo.insertUserMessage(userMessage(conversation.id, "hello"))

        val messages = harness.repo.messages(conversation.id).first()
        assertEquals("hello", messages.first { it.role == ChatRole.User }.content)
        harness.repo.autoTitleFromFirstMessage(conversation.id, "hello topic")
        assertEquals("hello topic", harness.repo.conversation(conversation.id)?.title)
    }

    private suspend fun assertDayChangeInsertsDateMessage(
        from: ZonedDateTime,
        to: ZonedDateTime,
        expectedDateMessage: String,
    ) {
        val harness = ConversationHarness(json, from)
        val conversation = harness.firstTurn()
        val before = harness.repo.messages(conversation.id).first()
        val wireBefore = buildRequestMessages(before, system = "Be brief.")

        harness.now = to
        harness.repo.insertUserMessage(userMessage(conversation.id, "second"))

        val after = harness.repo.messages(conversation.id).first()
        assertEquals(
            listOf(ChatRole.Harness, ChatRole.User, ChatRole.Assistant, ChatRole.Harness, ChatRole.User),
            after.map { it.role },
        )
        assertEquals(expectedDateMessage, after[3].content)
        val wireAfter = buildRequestMessages(after, system = "Be brief.")
        assertEquals(wireBefore, wireAfter.take(wireBefore.size))
    }
}

private class ConversationHarness(
    json: Json,
    initialNow: ZonedDateTime,
) {
    var now: ZonedDateTime = initialNow
    val dao = FakeChatDao()
    val repo = ChatRepository(dao, json, nowProvider = { now })

    suspend fun newConversation(): Conversation =
        repo.createConversation("server", "model", "Be brief.")

    suspend fun firstTurn(): Conversation {
        val conversation = newConversation()
        repo.insertUserMessage(userMessage(conversation.id, "first"))
        repo.insertMessage(assistantMessage(conversation.id, "answer"))
        return conversation
    }
}

private fun userMessage(conversationId: String, content: String) = ChatMessage(
    conversationId = conversationId,
    role = ChatRole.User,
    content = content,
)

private fun assistantMessage(conversationId: String, content: String) = ChatMessage(
    conversationId = conversationId,
    role = ChatRole.Assistant,
    content = content,
)

private class FakeChatDao : ChatDao {
    private val conversationRows = linkedMapOf<String, ConversationEntity>()
    private val messageFlows = mutableMapOf<String, MutableStateFlow<List<MessageEntity>>>()
    private var nextMessageId = 1L

    private fun messageFlow(conversationId: String): MutableStateFlow<List<MessageEntity>> =
        messageFlows.getOrPut(conversationId) { MutableStateFlow(emptyList()) }

    override fun conversations(serverId: String): Flow<List<ConversationEntity>> =
        MutableStateFlow(conversationRows.values.filter { it.serverId == serverId })

    override fun searchConversations(serverId: String, query: String): Flow<List<ConversationEntity>> =
        conversations(serverId)

    override suspend fun getConversation(id: String): ConversationEntity? = conversationRows[id]

    override suspend fun upsertConversation(entity: ConversationEntity) {
        conversationRows[entity.id] = entity
    }

    override suspend fun renameConversation(id: String, title: String, now: Long) {
        conversationRows[id]?.let { conversationRows[id] = it.copy(title = title, updatedAt = now) }
    }

    override suspend fun setModel(id: String, model: String?, now: Long) {
        conversationRows[id]?.let { conversationRows[id] = it.copy(model = model, updatedAt = now) }
    }

    override suspend fun setSystemPrompt(id: String, prompt: String, now: Long) {
        conversationRows[id]?.let { conversationRows[id] = it.copy(systemPrompt = prompt, updatedAt = now) }
    }

    override suspend fun touch(id: String, now: Long) {
        conversationRows[id]?.let { conversationRows[id] = it.copy(updatedAt = now) }
    }

    override suspend fun deleteConversation(id: String) {
        conversationRows.remove(id)
    }

    override fun messages(conversationId: String): Flow<List<MessageEntity>> =
        messageFlow(conversationId).map { list -> list.sortedBy { it.id } }

    override suspend fun insertMessage(entity: MessageEntity): Long {
        val id = if (entity.id != 0L) entity.id else nextMessageId++
        if (id >= nextMessageId) nextMessageId = id + 1
        val stored = entity.copy(id = id)
        val flow = messageFlow(entity.conversationId)
        flow.value = flow.value.filterNot { it.id == id } + stored
        return id
    }

    override suspend fun updateMessage(entity: MessageEntity) {
        val flow = messageFlow(entity.conversationId)
        flow.value = flow.value.map { if (it.id == entity.id) entity else it }
    }

    override suspend fun deleteMessage(id: Long) {
        messageFlows.values.forEach { flow ->
            flow.value = flow.value.filterNot { it.id == id }
        }
    }

    override suspend fun deleteMessagesFrom(conversationId: String, fromId: Long) {
        val flow = messageFlow(conversationId)
        flow.value = flow.value.filterNot { it.id >= fromId }
    }

    override suspend fun deleteMessages(conversationId: String) {
        messageFlow(conversationId).value = emptyList()
    }

    override suspend fun lastMessageCreatedAt(conversationId: String, role: String): Long? =
        messageFlow(conversationId).value
            .sortedBy { it.id }
            .lastOrNull { it.role == role }
            ?.createdAt
}
