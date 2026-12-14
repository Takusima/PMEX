package app.pmex.client.protocol

import app.pmex.client.domain.model.Chat
import app.pmex.client.domain.model.Message

/** Protocol boundary. Implement only after behavior and message schemas are confirmed. */
interface MaxGateway {
    suspend fun getChats(): Result<List<Chat>>
    suspend fun getMessages(chatId: String, cursor: String?): Result<List<Message>>
    suspend fun sendText(chatId: String, text: String): Result<Message>
}
