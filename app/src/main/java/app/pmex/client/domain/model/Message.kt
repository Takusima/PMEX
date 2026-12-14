package app.pmex.client.domain.model

data class Message(val id: String, val chatId: String, val text: String, val timestampEpochMillis: Long, val outgoing: Boolean)
