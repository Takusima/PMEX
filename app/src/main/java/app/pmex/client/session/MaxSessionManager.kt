package app.pmex.client.session

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.MediaRecorder
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.freemax.api.MaxClient
import com.freemax.api.protocol.MsgPack
import com.freemax.api.protocol.Opcodes
import com.freemax.api.protocol.WsFrame
import com.freemax.api.transport.MaxWebSocket
import app.pmex.client.storage.secure.AndroidEncryptedPayloadCodec
import app.pmex.client.storage.secure.KeystoreSecureTokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.util.UUID
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first

enum class PmexScreen {
    PHONE, QR, CODE, REGISTER, PASSWORD, CHAT_LIST, CONVERSATION
}

data class PmexChat(
    val id: Long,
    val title: String,
    val preview: String,
    val lastEventTime: Long,
    val unreadCount: Int,
    val participantIds: List<Long> = emptyList(),
    val type: String = "DIALOG",
    val status: String = "ACTIVE",
    val ownerId: Long = 0L,
    val access: String = "PRIVATE",
    val description: String = "",
    val avatarUrl: String? = null,
    val participantCount: Int = 0,
    val admins: List<Long> = emptyList()
)

data class PmexProfile(
    val id: Long,
    val displayName: String,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val about: String,
    val avatarUrl: String?
)

data class PmexFolder(
    val id: String,
    val title: String,
    val filters: List<Int>,
    val includedChatIds: List<Long>,
    val updateTime: Long
)

data class PmexStickerSet(
    val id: String,
    val title: String,
    val stickerSetIds: List<Long>,
    val totalCount: Int
)

data class PmexSticker(
    val id: Long,
    val setId: Long,
    val type: String,
    val imageUrl: String?,
    val animationUrl: String?,
    val width: Int,
    val height: Int,
    val tags: List<String>
)

data class PmexAttachment(
    val type: String,
    val url: String? = null,
    val name: String? = null,
    val size: Long = 0L,
    val token: String? = null,
    val fileId: String? = null,
    val mediaId: Long = 0L,
    val durationMs: Long = 0L,
    val stickerId: Long = 0L,
    val stickerSetId: Long = 0L,
    val stickerType: String? = null
)

data class PmexContact(
    val id: Long,
    val name: String,
    val about: String,
    val avatarUrl: String?,
    val online: Boolean = false,
    val lastSeen: Long = 0L
)

data class PmexReactionCounter(
    val emoji: String,
    val count: Int
)

data class PmexIncomingCall(
    val chatId: Long,
    val callerId: Long,
    val conversationId: String,
    val isVideo: Boolean,
    val receivedAt: Long
)

data class PmexDeviceSession(
    val client: String,
    val location: String,
    val info: String,
    val current: Boolean,
    val time: Long
)

data class PmexCallRecord(
    val id: Long,
    val chatId: Long,
    val chatTitle: String,
    val time: Long,
    val callType: String,
    val durationMs: Long,
    val hangupType: String,
    val peerId: Long,
    val outgoing: Boolean
)

data class PmexMessage(
    val id: Long,
    val cid: Long,
    val chatId: Long,
    val senderId: Long,
    val text: String,
    val time: Long,
    val outgoing: Boolean,
    val pending: Boolean = false,
    val attachments: List<PmexAttachment> = emptyList(),
    val edited: Boolean = false,
    val replyToId: Long? = null,
    val reactions: List<PmexReactionCounter> = emptyList(),
    val myReaction: String? = null
)

data class PmexUiState(
    val screen: PmexScreen = PmexScreen.PHONE,
    val status: String = "Запуск",
    val connected: Boolean = false,
    val authenticated: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val chats: List<PmexChat> = emptyList(),
    val contacts: List<PmexContact> = emptyList(),
    val blockedContacts: List<PmexContact> = emptyList(),
    val blockedLoading: Boolean = false,
    val deviceSessions: List<PmexDeviceSession> = emptyList(),
    val sessionsLoading: Boolean = false,
    val profile: PmexProfile? = null,
    val folders: List<PmexFolder> = emptyList(),
    val foldersLoading: Boolean = false,
    val stickerSets: List<PmexStickerSet> = emptyList(),
    val stickers: List<PmexSticker> = emptyList(),
    val stickersLoading: Boolean = false,
    val calls: List<PmexCallRecord> = emptyList(),
    val callsLoading: Boolean = false,
    val typingUserIds: Set<Long> = emptySet(),
    val incomingCall: PmexIncomingCall? = null,
    val readMarks: Map<Long, Long> = emptyMap(),
    val pinnedChatIds: Set<Long> = emptySet(),
    val mutedChatIds: Set<Long> = emptySet(),
    val isRecordingVoice: Boolean = false,
    val activeChat: PmexChat? = null,
    val messages: List<PmexMessage> = emptyList(),
    val searchResults: List<PmexMessage> = emptyList(),
    val mediaMessages: List<PmexMessage> = emptyList(),
    val mediaLoading: Boolean = false,
    val viewerId: Long = 0L,
    val qrLink: String? = null,
    val qrExpiresAt: Long = 0L,
    val qrPollingIntervalMs: Long = 5000L
)

/**
 * The MAX protocol is isolated behind this manager. Conversation data is kept
 * in memory only in this MVP; no plaintext chat/message cache is written to disk.
 */
class MaxSessionManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenStore = KeystoreSecureTokenStore(appContext)
    private val metadataStore = EncryptedInstallMetadata(appContext)
    private val deviceIdResult = runCatching { metadataStore.getOrCreateDeviceId() }
    private val deviceId = deviceIdResult.getOrElse { UUID.randomUUID().toString() }

    private val client = run {
        // Never allow frame payloads, raw frames or message content into Logcat.
        MaxWebSocket.debug = false
        MaxClient(
            scope = scope,
            stableDeviceId = deviceId,
            deviceName = "Android device",
            osVersion = "Android",
            browserUserAgent = "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36",
            screen = "unknown",
            timezone = "UTC",
            locale = "ru"
        )
    }

    private val _state = MutableStateFlow(PmexUiState())
    val state: StateFlow<PmexUiState> = _state.asStateFlow()

    private var authToken: String? = null
    private var passwordTrackId: String? = null
    private var pendingPhone: String = ""
    private var activeChatId: Long? = null
    private var lastTypingSentAt: Long = 0L
    private var voiceRecorder: MediaRecorder? = null
    private var voiceRecordingFile: File? = null
    private var voiceRecordingStartedAt: Long = 0L
    private var qrPollingJob: Job? = null
    private var qrTrackId: String? = null

    init {
        deviceIdResult.exceptionOrNull()?.let {
            _state.value = _state.value.copy(
                status = "Защищённое хранилище недоступно",
                error = "Не удалось открыть ключи Android Keystore. Сессия не будет загружена; очистите данные приложения и войдите заново."
            )
        } ?: observeClient()

        if (deviceIdResult.isSuccess) {
            scope.launch {
                restoreSession()
            }
        }
    }

    private fun observeClient() {
        scope.launch {
            client.state.collect { connection ->
                val connected = client.isConnected()
                _state.value = _state.value.copy(
                    connected = connected,
                    status = when {
                        client.isAuthed() -> "Подключено"
                        connected -> "Соединение установлено"
                        else -> "Подключение к MAX…"
                    }
                )
            }
        }

        scope.launch {
            client.authState.collect { authenticated ->
                _state.value = _state.value.copy(
                    authenticated = authenticated,
                    status = if (authenticated) "Подключено" else "Ожидание авторизации"
                )
                if (authenticated) {
                    _state.value = _state.value.copy(
                        screen = if (_state.value.screen == PmexScreen.CONVERSATION) {
                            PmexScreen.CONVERSATION
                        } else {
                            PmexScreen.CHAT_LIST
                        },
                        loading = true,
                        error = null
                    )
                    client.loadChats()
                }
            }
        }

        scope.launch {
            client.frames.collect { frame -> handleFrame(frame) }
        }
    }

    private suspend fun restoreSession() {
        try {
            val token = tokenStore.readToken()
            val viewerId = metadataStore.readViewerId()
            if (!token.isNullOrBlank()) {
                _state.value = _state.value.copy(
                    screen = PmexScreen.CHAT_LIST,
                    status = "Восстановление защищённой сессии…",
                    viewerId = viewerId
                )
                client.connectWithToken(token, viewerId)
            } else {
                client.connect()
            }
        } catch (_: Exception) {
            _state.value = _state.value.copy(
                status = "Ошибка защищённой сессии",
                error = "Не удалось расшифровать сохранённую сессию. Данные не будут отправлены в сеть. Выйдите из аккаунта или очистите данные приложения."
            )
        }
    }

    fun beginQrLogin() {
        if (!client.isConnected()) {
            setError("Нет соединения с MAX. Дождитесь подключения и повторите.")
            return
        }
        qrPollingJob?.cancel()
        qrPollingJob = null
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            val payload = client.request(
                Opcodes.QR_AUTH_REQUEST,
                emptyMap(),
                timeoutMs = 15000
            )?.payload
            val qrLink = payload?.get("qrLink")?.toString().orEmpty()
            val trackId = payload?.get("trackId")?.toString().orEmpty()
            val uri = runCatching { Uri.parse(qrLink) }.getOrNull()
            if (
                trackId.isBlank() ||
                !uri?.scheme.equals("https", true) ||
                uri?.host != "qr.max.ru"
            ) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = "MAX не вернул корректный QR-код авторизации."
                )
                return@launch
            }
            val now = System.currentTimeMillis()
            val expiresAt = asLong(payload?.get("expiresAt")).takeIf { it > now }
                ?: now + asLong(payload?.get("ttl")).coerceIn(10000L, 300000L)
            val pollingMs = asLong(payload?.get("pollingInterval")).coerceIn(1500L, 10000L)
            qrTrackId = trackId
            _state.value = _state.value.copy(
                screen = PmexScreen.QR,
                qrLink = qrLink,
                qrExpiresAt = expiresAt,
                qrPollingIntervalMs = pollingMs,
                loading = false,
                error = null
            )
            qrPollingJob = scope.launch {
                while (
                    _state.value.screen == PmexScreen.QR &&
                    System.currentTimeMillis() < expiresAt &&
                    client.isConnected()
                ) {
                    delay(pollingMs)
                    val frame = client.request(
                        Opcodes.QR_AUTH_POLL,
                        mapOf("trackId" to trackId),
                        timeoutMs = 10000
                    )
                    val response = frame?.payload
                    if (frame?.cmd == 3) {
                        if (_state.value.screen == PmexScreen.QR) {
                            _state.value = _state.value.copy(
                                loading = false,
                                error = serverError(response.orEmpty(), "Не удалось проверить QR-авторизацию.")
                            )
                        }
                        break
                    }
                    if (response?.containsKey("tokenAttrs") == true) {
                        handleVerifyResponse(response)
                    }
                }
                if (_state.value.screen == PmexScreen.QR) {
                    _state.value = _state.value.copy(
                        loading = false,
                        error = if (System.currentTimeMillis() >= expiresAt) {
                            "Срок действия QR-кода истёк. Запросите новый."
                        } else {
                            "Соединение прервано. Повторите вход по QR-коду."
                        }
                    )
                }
            }
        }
    }

    fun cancelQrLogin() {
        qrPollingJob?.cancel()
        qrPollingJob = null
        qrTrackId = null
        _state.value = _state.value.copy(
            screen = PmexScreen.PHONE,
            qrLink = null,
            qrExpiresAt = 0L,
            loading = false,
            error = null
        )
    }

    fun requestCode(phone: String) {
        val normalized = phone.trim().filter { it.isDigit() || it == '+' }
        val digitCount = normalized.count(Char::isDigit)
        if (digitCount !in 8..15) {
            setError("Проверьте номер телефона")
            return
        }
        if (!client.isConnected()) {
            setError("Нет соединения с MAX. Дождитесь подключения и повторите.")
            return
        }
        pendingPhone = normalized
        _state.value = _state.value.copy(loading = true, error = null)
        client.requestCode(normalized)
    }

    fun verifyCode(code: String) {
        val token = authToken
        if (token.isNullOrBlank()) {
            setError("Срок действия запроса истёк. Запросите код ещё раз.")
            return
        }
        val value = code.filter(Char::isDigit)
        if (value.length !in 4..8) {
            setError("Проверьте код подтверждения")
            return
        }
        _state.value = _state.value.copy(loading = true, error = null)
        client.verifyCode(token, value)
    }

    fun register(firstName: String, lastName: String) {
        val token = authToken
        val first = firstName.trim()
        if (token.isNullOrBlank() || first.isBlank()) {
            setError("Введите имя")
            return
        }
        _state.value = _state.value.copy(loading = true, error = null)
        client.register(token, first, lastName.trim())
    }

    fun submitPassword(password: String) {
        val track = passwordTrackId
        if (track.isNullOrBlank() || password.isBlank()) {
            setError("Не найден запрос пароля. Вернитесь и запросите код заново.")
            return
        }
        _state.value = _state.value.copy(loading = true, error = null)
        client.loginPassword(track, password)
    }

    private fun handleFrame(frame: WsFrame) {
        val payload = frame.payload ?: return

        if (frame.cmd == 3) {
            _state.value = _state.value.copy(
                loading = false,
                error = serverError(
                    payload,
                    "MAX отклонил запрос. Проверьте номер и повторите попытку."
                )
            )
            return
        }

        when (frame.opcode) {
            Opcodes.AUTH_REQUEST -> handlePhoneAuthResponse(payload)
            Opcodes.AUTH -> handleVerifyResponse(payload)
            Opcodes.REGISTER, Opcodes.LOGIN_PASSWORD -> handleTokenResponse(payload)
            Opcodes.AUTH_SYNC, Opcodes.LOAD_CHATS, Opcodes.LOAD_MORE_CHATS -> {
                val profileData = payload["profile"] as? Map<*, *>
                if (profileData != null) {
                    val parsedProfile = parseProfile(profileData)
                    val viewerId = parsedProfile?.id ?: _state.value.viewerId
                    _state.value = _state.value.copy(
                        profile = parsedProfile ?: _state.value.profile,
                        viewerId = viewerId
                    )
                    if (viewerId > 0L) {
                        scope.launch {
                            runCatching { metadataStore.saveViewerId(viewerId) }
                        }
                    }
                }
                if (payload["chats"] is List<*>) handleChatsPayload(payload)
            }
            Opcodes.LOAD_CONTACTS -> handleContactsPayload(payload)
            Opcodes.FOLDER_SYNC -> handleFoldersPayload(payload)
            Opcodes.LOAD_MESSAGES -> handleMessagesPayload(payload)
            Opcodes.SEARCH_MESSAGES -> handleSearchMessagesPayload(payload)
            Opcodes.NOTIF_MESSAGE -> handleMessagePush(payload)
            Opcodes.NOTIF_TYPING -> handleTypingPush(payload)
            Opcodes.NOTIF_PRESENCE -> handlePresencePush(payload)
            Opcodes.NOTIF_REACTION -> handleReactionPush(payload)
            Opcodes.NOTIF_MSG_DELETE -> handleMessageDeletePush(payload)
            Opcodes.NOTIF_MSG_DELETE_RANGE -> handleMessageDeleteRangePush(payload)
            Opcodes.NOTIF_READ -> handleReadPush(payload)
            Opcodes.NOTIF_INCOMING_CALL -> handleIncomingCallPush(payload)
        }
    }

    private fun handlePhoneAuthResponse(payload: Map<String, Any?>) {
        val token = payload["token"]?.toString()?.takeIf { it.isNotBlank() }
        if (token != null) {
            authToken = token
            _state.value = _state.value.copy(
                screen = PmexScreen.CODE,
                loading = false,
                error = null
            )
        } else {
            _state.value = _state.value.copy(
                loading = false,
                error = serverError(
                    payload,
                    "MAX не выдал токен подтверждения. Код не был подтверждён сервером."
                )
            )
        }
    }

    private fun handleVerifyResponse(payload: Map<String, Any?>) {
        val tokenAttrs = payload["tokenAttrs"] as? Map<*, *>
        val loginToken = (tokenAttrs?.get("LOGIN") as? Map<*, *>)?.get("token")?.toString()
        if (!loginToken.isNullOrBlank()) {
            handleTokenResponse(payload + ("token" to loginToken))
            return
        }

        val registerToken = (tokenAttrs?.get("REGISTER") as? Map<*, *>)?.get("token")?.toString()
            ?: payload["registerToken"]?.toString()?.takeIf { it.isNotBlank() }
        if (!registerToken.isNullOrBlank()) {
            authToken = registerToken
            passwordTrackId = null
            _state.value = _state.value.copy(
                screen = PmexScreen.REGISTER,
                loading = false,
                error = null
            )
            return
        }

        val passwordChallenge = payload["passwordChallenge"]
        val passwordChallengeMap = passwordChallenge as? Map<*, *>
        val track = passwordChallengeMap?.get("trackId")?.toString()
            ?: payload["trackId"]?.toString()
            ?: passwordChallenge?.toString()?.takeIf {
                it.isNotBlank() && it != "true" && it != "false"
            }
        if (!track.isNullOrBlank()) {
            passwordTrackId = track
            _state.value = _state.value.copy(
                screen = PmexScreen.PASSWORD,
                loading = false,
                error = null
            )
            return
        }

        _state.value = _state.value.copy(
            loading = false,
            error = serverError(payload, "Код не принят. Проверьте его и повторите.")
        )
    }

    private fun serverError(payload: Map<String, Any?>, fallback: String): String {
        val code = payload["error"]?.toString()?.lowercase().orEmpty()
        return when (code) {
            "login.flood", "too.many.requests" ->
                "Слишком много запросов. Подождите и попробуйте позже."
            "login.blocked" ->
                "MAX временно ограничил вход с этого номера. Попробуйте позже."
            "auth.invalid.code", "verify.code.wrong", "code.invalid" ->
                "Неверный код подтверждения."
            "captcha.required", "captcha.invalid", "captcha.expired" ->
                "MAX запросил дополнительную CAPTCHA. В PMEX пока нет встроенного экрана этой проверки; SMS не отправлена."
            "auth.blocked", "error.profile.blocked", "error.profile.suspended" ->
                "Профиль заблокирован. Восстановление доступно через поддержку MAX."
            else -> payload["localizedMessage"]?.toString()?.takeIf { it.isNotBlank() }
                ?: payload["message"]?.toString()?.takeIf { it.isNotBlank() }
                ?: fallback
        }
    }

    private fun handleTokenResponse(payload: Map<String, Any?>) {
        val token = ((payload["tokenAttrs"] as? Map<*, *>)?.get("LOGIN") as? Map<*, *>)?.get("token")?.toString()
            ?: payload["token"]?.toString()
        val userId = asLong(payload["uid"])
            .takeIf { it > 0L }
            ?: asLong((payload["profile"] as? Map<*, *>)?.let { (it["contact"] as? Map<*, *>)?.get("id") })

        if (token.isNullOrBlank()) {
            _state.value = _state.value.copy(
                loading = false,
                error = "MAX не вернул токен авторизации. Попробуйте подтвердить номер ещё раз."
            )
            return
        }

        scope.launch {
            try {
                tokenStore.writeToken(token)
                if (userId > 0L) metadataStore.saveViewerId(userId)
                authToken = null
                passwordTrackId = null
                client.disconnect()
                _state.value = _state.value.copy(
                    screen = PmexScreen.CHAT_LIST,
                    viewerId = userId,
                    loading = true,
                    error = null,
                    status = "Авторизация подтверждена. Подключение…"
                )
                client.connectWithToken(token, userId)
            } catch (_: Exception) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = "Не удалось сохранить сессию в Android Keystore. Авторизация не будет сохранена."
                )
            }
        }
    }

    private fun parseProfile(profile: Map<*, *>): PmexProfile? {
        val contact = profile["contact"] as? Map<*, *> ?: profile
        val id = asLong(contact["id"])
        if (id <= 0L) return null
        val names = contact["names"] as? List<*>
        val parsedNames = names.orEmpty().mapNotNull { item ->
            val field = item as? Map<*, *> ?: return@mapNotNull null
            val name = field["name"]?.toString()?.trim().orEmpty()
            if (name.isBlank()) null else field["type"]?.toString().orEmpty() to name
        }
        val firstName = parsedNames.firstOrNull { it.first == "FIRST_NAME" }?.second
            ?: parsedNames.firstOrNull { it.first == "FULL_NAME" }?.second?.substringBefore(" ").orEmpty()
        val lastName = parsedNames.firstOrNull { it.first == "LAST_NAME" }?.second
            ?: parsedNames.firstOrNull { it.first == "FULL_NAME" }?.second?.substringAfter(" ", "").orEmpty()
        val displayName = parsedNames.firstOrNull { it.first == "FULL_NAME" }?.second
            ?: listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
        val phone = (contact["phones"] as? List<*>)?.firstNotNullOfOrNull { item ->
            (item as? Map<*, *>)?.get("number")?.toString()?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val picture = contact["picture"] as? Map<*, *>
        return PmexProfile(
            id = id,
            displayName = displayName.ifBlank { "Пользователь $id" },
            firstName = firstName,
            lastName = lastName,
            phone = phone,
            about = contact["about"]?.toString().orEmpty(),
            avatarUrl = picture?.get("url")?.toString()?.takeIf { it.startsWith("https://") }
        )
    }

    private fun handleChatsPayload(payload: Map<String, Any?>) {
        val rawChats = payload["chats"] as? List<*> ?: return
        val chats = rawChats.mapNotNull { item -> parseChat(item as? Map<*, *> ?: return@mapNotNull null) }
            .distinctBy { it.id }
            .sortedWith(compareByDescending<PmexChat> { it.lastEventTime })
        _state.value = _state.value.copy(
            chats = chats,
            loading = false,
            screen = if (_state.value.screen == PmexScreen.CONVERSATION) {
                PmexScreen.CONVERSATION
            } else {
                PmexScreen.CHAT_LIST
            },
            error = null
        )
        loadContactsFromKnownChats(chats)
    }

    private fun parseChat(map: Map<*, *>): PmexChat? {
        if (!map.containsKey("id") && !map.containsKey("cid")) return null
        val id = asLong(map["id"]).takeIf { map.containsKey("id") } ?: asLong(map["cid"])
        val title = (map["title"]?.toString() ?: map["name"]?.toString())
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: when (map["type"]?.toString()) {
                "DIALOG" -> "Личный чат"
                "CHANNEL" -> "Канал"
                else -> "Группа"
            }
        val lastMessage = map["lastMessage"] as? Map<*, *>
        val preview = lastMessage?.get("text")?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: if ((lastMessage?.get("attaches") as? List<*>)?.isNotEmpty() == true) {
                "Вложение"
            } else {
                map["description"]?.toString().orEmpty()
            }
        val participants = map["participants"] as? Map<*, *>
        val participantIds = participants?.keys?.mapNotNull {
            it.toString().toLongOrNull()
        }.orEmpty()
        val picture = map["picture"] as? Map<*, *>
        val admins = (map["admins"] as? List<*>)?.mapNotNull { it.toString().toLongOrNull() }.orEmpty()
        return PmexChat(
            id = id,
            title = title,
            preview = preview,
            lastEventTime = asLong(map["lastEventTime"]),
            unreadCount = asLong(map["newMessages"]).toInt().coerceAtLeast(0),
            participantIds = participantIds,
            type = map["type"]?.toString() ?: "DIALOG",
            status = map["status"]?.toString() ?: "ACTIVE",
            ownerId = asLong(map["owner"]),
            access = map["access"]?.toString() ?: "PRIVATE",
            description = map["description"]?.toString().orEmpty(),
            avatarUrl = (
                picture?.get("url") ?: map["baseIconUrl"] ?: map["baseRawIconUrl"]
            )?.toString()?.takeIf { it.startsWith("https://") },
            participantCount = asLong(map["participantsCount"]).toInt().coerceAtLeast(0),
            admins = admins
        )
    }

    private fun loadContactsFromKnownChats(chats: List<PmexChat>) {
        val ids = chats.asSequence()
            .flatMap { it.participantIds.asSequence() }
            .filter { it > 0L && it != _state.value.viewerId }
            .distinct()
            .take(500)
            .toList()
        if (ids.isNotEmpty() && client.isAuthed()) {
            client.loadContacts(ids)
        }
    }

    fun refreshContacts() {
        loadContactsFromKnownChats(_state.value.chats)
    }

    private fun handleContactsPayload(payload: Map<String, Any?>) {
        val rawContacts = payload["contacts"] as? List<*> ?: return
        val contacts = rawContacts.mapNotNull { item ->
            val contact = item as? Map<*, *> ?: return@mapNotNull null
            val id = asLong(contact["id"])
            if (id <= 0L) return@mapNotNull null
            val names = contact["names"] as? List<*>
            val name = names.orEmpty().mapNotNull { entry ->
                val field = entry as? Map<*, *> ?: return@mapNotNull null
                val value = field["name"]?.toString()?.trim().orEmpty()
                if (value.isBlank()) null else field["type"]?.toString() to value
            }.let { values ->
                values.firstOrNull { it.first == "FULL_NAME" }?.second
                    ?: values.joinToString(" ") { it.second }.ifBlank { "Пользователь $id" }
            }
            val picture = contact["picture"] as? Map<*, *>
            PmexContact(
                id = id,
                name = name,
                about = contact["about"]?.toString().orEmpty(),
                avatarUrl = picture?.get("url")?.toString()?.takeIf { it.startsWith("https://") }
            )
        }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
        _state.value = _state.value.copy(contacts = contacts)
    }

    fun openChat(chat: PmexChat) {
        if (!client.isAuthed()) {
            setError("Нет активной сессии MAX")
            return
        }
        activeChatId?.takeIf { it != chat.id }?.let(client::unsubscribeChat)
        activeChatId = chat.id
        _state.value = _state.value.copy(
            screen = PmexScreen.CONVERSATION,
            activeChat = chat,
            messages = emptyList(),
            typingUserIds = emptySet(),
            incomingCall = null,
            loading = true,
            error = null
        )
        client.openChat(chat.id)
        client.subscribeChat(chat.id)
        client.loadMessages(chat.id, 40)
    }

    fun backToChats() {
        activeChatId?.let(client::unsubscribeChat)
        activeChatId = null
        _state.value = _state.value.copy(
            screen = PmexScreen.CHAT_LIST,
            activeChat = null,
            messages = emptyList(),
            typingUserIds = emptySet(),
            incomingCall = null,
            error = null
        )
    }

    private fun handleMessagesPayload(payload: Map<String, Any?>) {
        val chatId = activeChatId ?: return
        val rawMessages = payload["messages"] as? List<*> ?: return
        val parsed = rawMessages.mapNotNull {
            parseMessage(it as? Map<*, *> ?: return@mapNotNull null, chatId)
        }.sortedBy { it.time }
        val merged = mergeMessages(emptyList(), parsed)
        _state.value = _state.value.copy(
            messages = merged,
            loading = false,
            error = null,
            chats = _state.value.chats.map {
                if (it.id == chatId) it.copy(unreadCount = 0) else it
            }
        )
        val lastIncoming = merged.lastOrNull { !it.outgoing && it.id > 0L }
        if (lastIncoming != null && client.isAuthed()) {
            scope.launch {
                val response = client.request(
                    Opcodes.MARK_READ,
                    mapOf(
                        "type" to "READ_MESSAGE",
                        "chatId" to MsgPack.BigInt(chatId),
                        "messageId" to lastIncoming.id.toString(),
                        "mark" to MsgPack.BigInt(lastIncoming.time)
                    ),
                    timeoutMs = 8000
                )
                if (response?.cmd == 1) {
                    _state.value = _state.value.copy(
                        readMarks = _state.value.readMarks + (chatId to lastIncoming.time)
                    )
                }
            }
        }
    }

    private fun handleSearchMessagesPayload(payload: Map<String, Any?>) {
        val chatId = activeChatId ?: return
        val rawResults = payload["result"] as? List<*> ?: emptyList<Any?>()
        val parsed = rawResults.mapNotNull { item ->
            val result = item as? Map<*, *> ?: return@mapNotNull null
            val message = result["message"] as? Map<*, *> ?: result
            parseMessage(message, chatId)
        }.sortedByDescending { it.time }
        _state.value = _state.value.copy(
            searchResults = parsed,
            loading = false,
            error = null
        )
    }

    private fun handleMessagePush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val rawMessage = payload["message"] as? Map<*, *> ?: payload
        if (!rawMessage.containsKey("text") && !rawMessage.containsKey("attaches")) return
        val parsed = parseMessage(rawMessage, chatId) ?: return

        if (activeChatId == parsed.chatId) {
            _state.value = _state.value.copy(
                messages = mergeMessages(_state.value.messages, listOf(parsed))
            )
            if (!parsed.outgoing && parsed.id > 0L && client.isAuthed()) {
                scope.launch {
                    val response = client.request(
                        Opcodes.MARK_READ,
                        mapOf(
                            "type" to "READ_MESSAGE",
                            "chatId" to MsgPack.BigInt(parsed.chatId),
                            "messageId" to parsed.id.toString(),
                            "mark" to MsgPack.BigInt(parsed.time)
                        ),
                        timeoutMs = 8000
                    )
                    if (response?.cmd == 1) {
                        _state.value = _state.value.copy(
                            readMarks = _state.value.readMarks + (parsed.chatId to parsed.time)
                        )
                    }
                }
            }
        } else if (chatId != 0L || _state.value.chats.any { it.id == 0L }) {
            val chats = _state.value.chats.map { chat ->
                if (chat.id == chatId) {
                    chat.copy(
                        preview = parsed.text,
                        lastEventTime = parsed.time,
                        unreadCount = if (parsed.outgoing) chat.unreadCount else chat.unreadCount + 1
                    )
                } else chat
            }.sortedByDescending { it.lastEventTime }
            _state.value = _state.value.copy(chats = chats)
        }
    }

    private fun handleTypingPush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val userId = asLong(payload["userId"])
        if (chatId <= 0L || userId <= 0L || chatId != activeChatId) return
        _state.value = _state.value.copy(typingUserIds = _state.value.typingUserIds + userId)
        scope.launch {
            delay(5500L)
            if (activeChatId == chatId) {
                _state.value = _state.value.copy(
                    typingUserIds = _state.value.typingUserIds - userId
                )
            }
        }
    }

    private fun handlePresencePush(payload: Map<String, Any?>) {
        val userId = asLong(payload["userId"])
        if (userId <= 0L) return
        val presence = payload["presence"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
        val online = asLong(presence["status"]) == 1L
        val seen = asLong(presence["seen"])
        _state.value = _state.value.copy(
            contacts = _state.value.contacts.map { contact ->
                if (contact.id == userId) contact.copy(online = online, lastSeen = seen) else contact
            }
        )
    }

    private fun handleReactionPush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val messageId = asLong(payload["messageId"])
        val info = payload["reactionInfo"] as? Map<*, *> ?: return
        if (messageId <= 0L) return
        val counters = (info["counters"] as? List<*>)?.mapNotNull { item ->
            val counter = item as? Map<*, *> ?: return@mapNotNull null
            val emoji = counter["reaction"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PmexReactionCounter(emoji, asLong(counter["count"]).toInt().coerceAtLeast(0))
        }.orEmpty()
        val myReaction = info["yourReaction"]?.toString()?.takeIf { it.isNotBlank() }
        fun update(items: List<PmexMessage>) = items.map { message ->
            if (message.id == messageId && (chatId == 0L || message.chatId == chatId)) {
                message.copy(reactions = counters, myReaction = myReaction)
            } else message
        }
        _state.value = _state.value.copy(
            messages = update(_state.value.messages),
            searchResults = update(_state.value.searchResults),
            mediaMessages = update(_state.value.mediaMessages)
        )
    }

    private fun handleMessageDeletePush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val ids = buildSet {
            (payload["messageIds"] as? List<*>)?.forEach { asLong(it).takeIf { id -> id > 0L }?.let(::add) }
            asLong(payload["messageId"]).takeIf { it > 0L }?.let(::add)
        }
        if (ids.isEmpty()) return
        fun retain(items: List<PmexMessage>) = items.filterNot {
            it.id in ids && (chatId == 0L || it.chatId == chatId)
        }
        _state.value = _state.value.copy(
            messages = retain(_state.value.messages),
            searchResults = retain(_state.value.searchResults),
            mediaMessages = retain(_state.value.mediaMessages)
        )
    }

    private fun handleMessageDeleteRangePush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val ids = (payload["messageIds"] as? List<*>)?.mapNotNull {
            asLong(it).takeIf { id -> id > 0L }
        }?.toSet().orEmpty()
        if (ids.isEmpty()) return
        fun retain(items: List<PmexMessage>) = items.filterNot {
            it.id in ids && (chatId == 0L || it.chatId == chatId)
        }
        _state.value = _state.value.copy(
            messages = retain(_state.value.messages),
            searchResults = retain(_state.value.searchResults),
            mediaMessages = retain(_state.value.mediaMessages)
        )
    }

    private fun handleReadPush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val mark = asLong(payload["mark"])
        if (chatId <= 0L || mark <= 0L) return
        _state.value = _state.value.copy(
            readMarks = _state.value.readMarks + (chatId to mark)
        )
    }

    private fun handleIncomingCallPush(payload: Map<String, Any?>) {
        val chatId = asLong(payload["chatId"])
        val callerId = asLong(payload["userId"] ?: payload["callerId"])
        val conversationId = payload["conversationId"]?.toString().orEmpty()
        if (chatId <= 0L || conversationId.isBlank()) return
        _state.value = _state.value.copy(
            incomingCall = PmexIncomingCall(
                chatId = chatId,
                callerId = callerId,
                conversationId = conversationId,
                isVideo = payload["isVideo"] == true,
                receivedAt = System.currentTimeMillis()
            )
        )
    }

    fun dismissIncomingCall() {
        _state.value = _state.value.copy(incomingCall = null)
    }

    private fun isSafeMediaSource(value: String): Boolean {
        if (value.startsWith("data:image/", ignoreCase = true)) return true
        val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrBlank()) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "oneme.ru" || host.endsWith(".oneme.ru") ||
            host == "okcdn.ru" || host.endsWith(".okcdn.ru") ||
            host == "ok.ru" || host.endsWith(".ok.ru") ||
            host == "max.ru" || host.endsWith(".max.ru") ||
            host == "mycdn.me" || host.endsWith(".mycdn.me")
    }

    private fun parseMessage(map: Map<*, *>, chatId: Long): PmexMessage? {
        val id = asLong(map["id"])
        val mid = asLong(map["mid"])
        val cid = asLong(map["cid"])
        if (id == 0L && mid == 0L && cid == 0L) return null
        val senderId = asLong(map["userId"] ?: map["sender"])
        val attaches = map["attaches"] as? List<*> ?: emptyList<Any?>()
        val parsedAttachments = attaches.mapNotNull { item ->
            val attach = item as? Map<*, *> ?: return@mapNotNull null
            val type = attach["_type"]?.toString() ?: return@mapNotNull null
            val mediaUrl = listOf("fileUrl", "url", "previewUrl", "previewData", "downloadUrl")
                .firstNotNullOfOrNull { key ->
                    attach[key]?.toString()?.takeIf(::isSafeMediaSource)
                }
            PmexAttachment(
                type = type,
                url = mediaUrl,
                name = (attach["fileName"] ?: attach["name"])?.toString(),
                size = asLong(attach["fileSize"] ?: attach["size"]).coerceAtLeast(0L),
                token = attach["token"]?.toString(),
                fileId = attach["fileId"]?.toString(),
                mediaId = asLong(attach["audioId"] ?: attach["videoId"] ?: attach["fileId"]),
                durationMs = asLong(attach["duration"]).coerceAtLeast(0L),
                stickerId = asLong(attach["stickerId"]),
                stickerSetId = asLong(attach["setId"]),
                stickerType = attach["stickerType"]?.toString()
            )
        }
        val text = map["text"]?.toString()?.takeIf { it.isNotBlank() }
            ?: if (parsedAttachments.isNotEmpty()) "Вложение" else ""
        if (text.isBlank() && parsedAttachments.isEmpty()) return null
        val actualChatId = asLong(map["chatId"]).takeIf { it != 0L } ?: chatId
        val viewerId = _state.value.viewerId
        val link = map["link"] as? Map<*, *>
        return PmexMessage(
            id = if (id != 0L) id else mid,
            cid = cid,
            chatId = actualChatId,
            senderId = senderId,
            text = text,
            time = asLong(map["time"]).takeIf { it > 0L } ?: System.currentTimeMillis(),
            outgoing = senderId == 0L || senderId == viewerId,
            attachments = parsedAttachments,
            edited = map["status"]?.toString() == "EDITED",
            replyToId = asLong(link?.get("messageId")).takeIf { it > 0L },
            reactions = ((map["reactionInfo"] as? Map<*, *>)?.get("counters") as? List<*>)?.mapNotNull { item ->
                val counter = item as? Map<*, *> ?: return@mapNotNull null
                val emoji = counter["reaction"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                PmexReactionCounter(emoji, asLong(counter["count"]).toInt().coerceAtLeast(0))
            }.orEmpty(),
            myReaction = (map["reactionInfo"] as? Map<*, *>)?.get("yourReaction")?.toString()
                ?.takeIf { it.isNotBlank() }
        )
    }

    private fun mergeMessages(existing: List<PmexMessage>, incoming: List<PmexMessage>): List<PmexMessage> {
        val merged = LinkedHashMap<String, PmexMessage>()
        (existing + incoming).forEach { message ->
            val key = when {
                message.cid != 0L -> "cid:${message.cid}"
                message.id != 0L -> "id:${message.id}"
                else -> "time:${message.time}:${message.text.hashCode()}"
            }
            merged[key] = message
        }
        return merged.values.sortedBy { it.time }
    }

    fun resolveAttachment(message: PmexMessage, attachment: PmexAttachment) {
        val chatId = message.chatId
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        if (attachment.url != null) return
        val messageId = message.id
        if (messageId <= 0L) {
            setError("Ссылка на это вложение ещё не доступна.")
            return
        }
        scope.launch {
            val request = when (attachment.type.uppercase()) {
                "AUDIO", "VOICE" -> Opcodes.AUDIO_UPLOAD to mapOf(
                    "audioId" to MsgPack.BigInt(attachment.mediaId),
                    "chatId" to MsgPack.BigInt(chatId),
                    "messageId" to messageId.toString(),
                    "token" to attachment.token.orEmpty()
                )
                "VIDEO" -> Opcodes.VIDEO_UPLOAD to mapOf(
                    "videoId" to MsgPack.BigInt(attachment.mediaId),
                    "token" to attachment.token.orEmpty(),
                    "chatId" to MsgPack.BigInt(chatId),
                    "postId" to MsgPack.BigInt(messageId),
                    "messageId" to messageId.toString()
                )
                "FILE" -> Opcodes.FILE_DOWNLOAD to mapOf(
                    "fileId" to attachment.fileId.orEmpty(),
                    "chatId" to MsgPack.BigInt(chatId),
                    "messageId" to messageId.toString(),
                    "itemType" to "FILE"
                )
                else -> {
                    setError("Для этого типа вложения ссылка не поддерживается.")
                    return@launch
                }
            }
            val response = client.request(request.first, request.second, timeoutMs = 15000)?.payload
            val rawUrl = response?.let { payload ->
                listOf("MP4_1080", "MP4_720", "MP4_480", "M4A", "MP3", "OPUS", "url", "fileUrl", "downloadUrl", "EXTERNAL")
                    .firstNotNullOfOrNull { key ->
                        payload[key]?.toString()?.takeIf { it.startsWith("https://", true) }
                    }
            }
            val safeUrl = rawUrl?.takeIf(::isSafeMediaSource)
            if (safeUrl == null) {
                setError("MAX не вернул безопасную ссылку для вложения.")
                return@launch
            }
            fun update(items: List<PmexMessage>): List<PmexMessage> = items.map { current ->
                val same = current.id == message.id && current.chatId == message.chatId
                if (!same) current else current.copy(
                    attachments = current.attachments.map { item ->
                        if (
                            item.type == attachment.type &&
                            item.mediaId == attachment.mediaId &&
                            item.stickerId == attachment.stickerId
                        ) item.copy(url = safeUrl) else item
                    }
                )
            }
            _state.value = _state.value.copy(
                messages = update(_state.value.messages),
                searchResults = update(_state.value.searchResults),
                mediaMessages = update(_state.value.mediaMessages),
                error = null
            )
        }
    }

    fun loadChatMedia(attachTypes: List<String> = listOf("PHOTO", "VIDEO", "FILE", "AUDIO", "SHARE")) {
        val chatId = activeChatId ?: return
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        val anchorId = _state.value.messages.lastOrNull { it.id > 0L }?.id?.toString().orEmpty()
        if (anchorId.isBlank()) {
            setError("Сначала загрузите сообщения чата.")
            return
        }
        val safeTypes = attachTypes.distinct().filter {
            it in setOf("PHOTO", "VIDEO", "FILE", "AUDIO", "SHARE")
        }
        if (safeTypes.isEmpty()) return
        _state.value = _state.value.copy(mediaLoading = true, mediaMessages = emptyList(), error = null)
        scope.launch {
            val pages = safeTypes.map { type ->
                async {
                    val frame = client.request(
                        Opcodes.GET_MEDIA,
                        mapOf(
                            "chatId" to MsgPack.BigInt(chatId),
                            "messageId" to anchorId,
                            "attachTypes" to listOf(type),
                            "forward" to 25,
                            "backward" to 25
                        ),
                        timeoutMs = 15000
                    )
                    val payload = frame?.payload ?: return@async emptyList<PmexMessage>()
                    val rawMessages = payload["messages"] as? List<*> ?: return@async emptyList<PmexMessage>()
                    rawMessages.mapNotNull { item ->
                        parseMessage(item as? Map<*, *> ?: return@mapNotNull null, chatId)
                    }
                }
            }.awaitAll().flatten()
            val merged = mergeMessages(emptyList(), pages)
            _state.value = _state.value.copy(
                mediaMessages = merged,
                mediaLoading = false,
                error = null
            )
        }
    }

    fun clearChatMedia() {
        _state.value = _state.value.copy(mediaMessages = emptyList(), mediaLoading = false)
    }

    fun searchMessages(query: String) {
        val chatId = activeChatId ?: return
        val value = query.trim()
        if (value.isBlank()) {
            clearMessageSearch()
            return
        }
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(searchResults = emptyList(), loading = true, error = null)
        client.searchMessages(chatId, value)
    }

    fun clearMessageSearch() {
        _state.value = _state.value.copy(searchResults = emptyList())
    }

    fun startVoiceRecording() {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            setError("Для записи аудиосообщения нужен доступ к микрофону.")
            return
        }
        if (voiceRecorder != null) return

        val file = File(appContext.cacheDir, "voice-${UUID.randomUUID()}.m4a")
        val recorder = MediaRecorder()
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(64000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            voiceRecorder = recorder
            voiceRecordingFile = file
            voiceRecordingStartedAt = System.currentTimeMillis()
            _state.value = _state.value.copy(isRecordingVoice = true, error = null)
        } catch (error: Exception) {
            runCatching { recorder.release() }
            file.delete()
            setError(error.message ?: "Не удалось начать запись аудио.")
        }
    }

    fun cancelVoiceRecording() {
        val recorder = voiceRecorder
        voiceRecorder = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        voiceRecordingFile?.delete()
        voiceRecordingFile = null
        voiceRecordingStartedAt = 0L
        _state.value = _state.value.copy(isRecordingVoice = false)
    }

    fun stopVoiceRecordingAndSend() {
        val recorder = voiceRecorder ?: return
        val file = voiceRecordingFile
        val duration = (System.currentTimeMillis() - voiceRecordingStartedAt).coerceAtLeast(0L)
        voiceRecorder = null
        voiceRecordingFile = null
        voiceRecordingStartedAt = 0L
        val stopped = runCatching { recorder.stop() }
        runCatching { recorder.release() }
        _state.value = _state.value.copy(isRecordingVoice = false)
        if (stopped.isFailure || file == null || !file.exists() || file.length() == 0L || duration < 300L) {
            file?.delete()
            setError("Запись слишком короткая или не сохранилась.")
            return
        }
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                uploadAudioFile(file, duration)
                _state.value = _state.value.copy(loading = false, error = null)
            } catch (error: Exception) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = error.message ?: "Не удалось отправить аудиосообщение."
                )
            } finally {
                file.delete()
            }
        }
    }

    private suspend fun uploadAudioFile(file: File, durationMs: Long) {
        val chatId = activeChatId ?: error("Чат уже закрыт.")
        if (!client.isAuthed()) error("Нет активного соединения с MAX.")
        val response = client.request(
            Opcodes.GET_UPLOAD_SLOT,
            mapOf("count" to 1, "type" to 2, "uploaderType" to 1),
            timeoutMs = 15000
        )?.payload ?: error("MAX не выдал ссылку для аудиозагрузки.")
        val info = (response["info"] as? List<*>)?.firstOrNull() as? Map<*, *>
            ?: error("MAX вернул неверный ответ аудиозагрузки.")
        val uploadUrl = info["url"]?.toString().orEmpty()
        val audioId = asLong(info["videoId"])
        val token = info["token"]?.toString().orEmpty()
        require(audioId > 0L && token.isNotBlank()) {
            "MAX не вернул идентификатор или токен аудиофайла."
        }

        val uri = URL(uploadUrl)
        require(
            uri.protocol.equals("https", true) &&
                (uri.host.equals("au.oneme.ru", true) || uri.host.endsWith(".oneme.ru", true))
        ) { "MAX вернул недоверенный адрес аудиозагрузки." }

        val pendingAttach = scope.async {
            withTimeout(30000) {
                client.frames.first { it.opcode == Opcodes.NOTIF_ATTACH && it.cmd == 0 }
            }
        }
        try {
            val connection = uri.openConnection() as? HttpURLConnection
                ?: error("Неверный URL аудиозагрузки.")
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.useCaches = false
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Content-Type", "application/octet-stream")
                connection.setRequestProperty("Content-Range", "bytes 0-${file.length() - 1}/${file.length()}")
                connection.setFixedLengthStreamingMode(file.length())
                connection.outputStream.use { output ->
                    file.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
                    output.flush()
                }
                val status = connection.responseCode
                if (status !in 200..299) error("MAX отклонил аудиозагрузку: HTTP $status.")
            } finally {
                connection.disconnect()
            }
            pendingAttach.await()
            client.sendMessage(
                chatId = chatId,
                text = "",
                postId = System.currentTimeMillis(),
                attaches = listOf(
                    mapOf(
                        "_type" to "AUDIO",
                        "audioId" to MsgPack.BigInt(audioId),
                        "token" to token,
                        "wave" to ByteArray(80),
                        "duration" to durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    )
                )
            )
        } catch (error: Exception) {
            pendingAttach.cancel()
            throw error
        }
    }

    fun sendFile(uri: Uri) {
        val chatId = activeChatId ?: return
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            var attachAck: kotlinx.coroutines.Deferred<WsFrame>? = null
            try {
                val name = queryDisplayName(uri).orEmpty().ifBlank { "attachment.bin" }
                    .replace("\\", "_")
                    .replace("/", "_")
                    .replace("\r", "_")
                    .replace("\n", "_")
                    .replace("\"", "_")
                val size = queryFileSize(uri)
                require(size in 1..(50L * 1024L * 1024L)) {
                    "Размер файла должен быть от 1 байта до 50 МБ."
                }
                val extension = name.substringAfterLast('.', "bin")
                    .lowercase().take(12).ifBlank { "bin" }
                val slot = client.request(
                    Opcodes.FILE_UPLOAD_SLOT,
                    mapOf("name" to name, "size" to size, "ext" to extension, "count" to 1),
                    timeoutMs = 15000
                )?.payload ?: error("MAX не выдал ссылку для загрузки файла.")
                val info = (slot["info"] as? List<*>)?.firstOrNull() as? Map<*, *>
                    ?: error("MAX вернул неверный ответ загрузки файла.")
                val uploadUrl = info["url"]?.toString().orEmpty()
                val fileId = info["fileId"]?.toString().orEmpty()
                val token = info["token"]?.toString().orEmpty()
                require(fileId.isNotBlank() && token.isNotBlank()) {
                    "MAX не вернул идентификатор или токен файла."
                }
                val pendingAttach = scope.async {
                    withTimeout(30000) {
                        client.frames.first {
                            it.opcode == Opcodes.NOTIF_ATTACH && it.cmd == 0
                        }
                    }
                }
                attachAck = pendingAttach
                uploadFile(uri, uploadUrl, name, size)
                pendingAttach.await()
                client.sendMessage(
                    chatId = chatId,
                    text = "",
                    postId = System.currentTimeMillis(),
                    attaches = listOf(
                        mapOf(
                            "_type" to "FILE",
                            "fileId" to fileId,
                            "token" to token,
                            "name" to name,
                            "size" to size
                        )
                    )
                )
                _state.value = _state.value.copy(loading = false, error = null)
            } catch (error: Exception) {
                attachAck?.cancel()
                _state.value = _state.value.copy(
                    loading = false,
                    error = error.message ?: "Не удалось отправить файл."
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )
            if (cursor?.moveToFirst() == true) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        } finally {
            cursor?.close()
        }
    }

    private fun queryFileSize(uri: Uri): Long {
        val resolver = appContext.contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) {
                    cursor.getLong(index).takeIf { it > 0L }?.let { return it }
                }
            }
        }
        return resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            ?: throw IllegalArgumentException("Не удалось определить размер файла.")
    }

    private fun uploadFile(uri: Uri, uploadUrl: String, name: String, size: Long) {
        val url = URL(uploadUrl)
        require(
            url.protocol.equals("https", true) &&
                (url.host.equals("oneme.ru", true) || url.host.endsWith(".oneme.ru", true))
        ) { "MAX вернул недоверенный адрес загрузки." }

        val boundary = "PMEX-${UUID.randomUUID()}"
        val safeName = name.replace("\"", "_")
        val prefix = (
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val connection = url.openConnection() as? HttpURLConnection
            ?: throw IllegalArgumentException("Неверный URL загрузки.")
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.useCaches = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setRequestProperty("Accept", "*/*")
            connection.setFixedLengthStreamingMode(
                prefix.size.toLong() + size + suffix.size.toLong()
            )
            connection.outputStream.use { output ->
                output.write(prefix)
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= size) { "Размер файла изменился во время загрузки." }
                        output.write(buffer, 0, count)
                    }
                    require(total == size) { "Файл был прочитан не полностью." }
                } ?: throw IllegalArgumentException("Не удалось открыть выбранный файл.")
                output.write(suffix)
                output.flush()
            }
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw IllegalStateException("Сервер MAX отклонил загрузку файла: HTTP $statusCode.")
            }
        } finally {
            connection.disconnect()
        }
    }

    fun sendTyping() {
        val chatId = activeChatId ?: return
        if (!client.isAuthed()) return
        val now = System.currentTimeMillis()
        if (now - lastTypingSentAt < 2500L) return
        lastTypingSentAt = now
        client.sendTyping(chatId)
    }

    fun sendText(text: String, replyToId: Long? = null) {
        val message = text.trim()
        val chatId = activeChatId
        if (message.isBlank() || chatId == null) return
        if (!client.isAuthed()) {
            setError("Соединение с MAX потеряно. Сообщение не отправлено.")
            return
        }
        val cid = System.currentTimeMillis()
        val optimistic = PmexMessage(
            id = 0L,
            cid = cid,
            chatId = chatId,
            senderId = _state.value.viewerId,
            text = message,
            time = cid,
            outgoing = true,
            pending = true
        )
        _state.value = _state.value.copy(
            messages = mergeMessages(_state.value.messages, listOf(optimistic)),
            error = null
        )
        client.sendMessage(chatId, message, postId = cid, replyToId = replyToId)
    }

    fun editMessage(message: PmexMessage, newText: String) {
        val chatId = activeChatId ?: return
        val text = newText.trim()
        if (message.id <= 0L || text.isBlank() || !message.outgoing) return
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        client.editMessage(chatId, message.id, text)
        _state.value = _state.value.copy(
            messages = _state.value.messages.map {
                if (it.id == message.id) it.copy(text = text) else it
            },
            error = null
        )
    }

    fun deleteMessage(message: PmexMessage) {
        val chatId = activeChatId ?: return
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        // Delete only for the current user. The server's forMe=false path
        // has a documented cascade-delete hazard when CHAT_ACTIVITY was used.
        if (message.id > 0L) {
            client.deleteMessages(chatId, listOf(message.id), forAll = false)
        }
        _state.value = _state.value.copy(
            messages = _state.value.messages.filterNot {
                (message.id > 0L && it.id == message.id) ||
                    (message.id <= 0L && it.cid == message.cid)
            },
            error = null
        )
    }

    fun reactToMessage(message: PmexMessage, emoji: String) {
        val chatId = activeChatId ?: return
        if (message.id <= 0L || !client.isAuthed()) return
        client.addReaction(chatId, message.id, emoji)
    }

    fun forwardMessage(message: PmexMessage, targetChatId: Long) {
        val sourceChatId = activeChatId ?: return
        if (message.id <= 0L || targetChatId == sourceChatId || !client.isAuthed()) return
        client.forwardMessage(targetChatId, sourceChatId, message.id)
    }

    fun logout() {
        qrPollingJob?.cancel()
        qrPollingJob = null
        qrTrackId = null
        client.disconnect()
        activeChatId = null
        authToken = null
        passwordTrackId = null
        scope.launch {
            try {
                tokenStore.clear()
                metadataStore.clearViewerId()
                _state.value = PmexUiState(
                    status = "Подключение к MAX…",
                    connected = false
                )
                client.connect()
            } catch (_: Exception) {
                _state.value = PmexUiState(
                    status = "Ошибка очистки сессии",
                    error = "Не удалось безопасно удалить сохранённую сессию."
                )
            }
        }
    }

    fun refreshCalls() {
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        val chats = _state.value.chats.take(20)
        if (chats.isEmpty()) {
            _state.value = _state.value.copy(calls = emptyList(), callsLoading = false)
            return
        }
        _state.value = _state.value.copy(calls = emptyList(), callsLoading = true, error = null)
        scope.launch {
            val records = chats.map { chat ->
                async {
                    val frame = client.request(
                        Opcodes.CALL_HISTORY,
                        mapOf(
                            "chatId" to MsgPack.BigInt(chat.id),
                            "count" to 50
                        ),
                        timeoutMs = 7000
                    )
                    parseCallHistory(frame?.payload, chat)
                }
            }.awaitAll().flatten()
            _state.value = _state.value.copy(
                calls = records.distinctBy { it.id }.sortedByDescending { it.time },
                callsLoading = false
            )
        }
    }

    private fun parseCallHistory(
        payload: Map<String, Any?>?,
        chat: PmexChat
    ): List<PmexCallRecord> {
        val history = payload?.get("history") as? List<*> ?: return emptyList()
        return history.flatMap { entry ->
            val item = entry as? Map<*, *> ?: return@flatMap emptyList()
            val message = item["message"] as? Map<*, *> ?: return@flatMap emptyList()
            val senderId = asLong(message["sender"] ?: message["userId"])
            val messageId = asLong(message["id"])
            val time = asLong(message["time"])
            val attaches = message["attaches"] as? List<*> ?: emptyList<Any?>()
            attaches.mapNotNull { rawAttach ->
                val attach = rawAttach as? Map<*, *> ?: return@mapNotNull null
                if (attach["_type"]?.toString() != "CALL") return@mapNotNull null
                val id = messageId
                if (id <= 0L) return@mapNotNull null
                val contactIds = attach["contactIds"] as? List<*>
                PmexCallRecord(
                    id = id,
                    chatId = asLong(item["chatId"]).takeIf { it != 0L } ?: chat.id,
                    chatTitle = chat.title,
                    time = time,
                    callType = attach["callType"]?.toString() ?: "AUDIO",
                    durationMs = asLong(attach["duration"]).coerceAtLeast(0L),
                    hangupType = attach["hangupType"]?.toString() ?: "UNKNOWN",
                    peerId = contactIds?.firstOrNull()?.let(::asLong) ?: senderId,
                    outgoing = senderId == _state.value.viewerId
                )
            }
        }
    }

    fun refreshStickers() {
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(stickersLoading = true, error = null)
        scope.launch {
            try {
                val catalog = client.request(
                    Opcodes.STICKER_DATA,
                    mapOf("type" to "STICKER", "sync" to 0),
                    timeoutMs = 15000
                )?.payload ?: error("MAX не вернул каталог стикеров.")
                val sets = parseStickerSections(catalog)
                val orderedIds = extractStickerIds(catalog)
                val pagedIds = mutableListOf<Long>()
                var marker = 0L
                var pageCount = 0
                do {
                    val page = client.request(
                        Opcodes.STICKER_SYNC,
                        mapOf(
                            "sectionId" to "NEW_STICKER_SETS",
                            "from" to marker,
                            "count" to 100
                        ),
                        timeoutMs = 12000
                    )?.payload ?: break
                    val ids = (page["stickerSets"] as? List<*>)?.mapNotNull { it.toString().toLongOrNull() }.orEmpty()
                    pagedIds += ids
                    marker = asLong(page["marker"])
                    pageCount++
                } while (marker > 0L && pageCount < 10)

                val stickerIds = (orderedIds + extractRecentStickerIds(catalog)).distinct().take(500)
                val stickers = stickerIds.chunked(80).flatMap { batch ->
                    val response = client.request(
                        Opcodes.STICKER_OBJECTS,
                        mapOf("type" to "STICKER", "ids" to batch.map { MsgPack.BigInt(it) }),
                        timeoutMs = 15000
                    )?.payload ?: return@flatMap emptyList<PmexSticker>()
                    parseStickerObjects(response)
                }.distinctBy { it.id }

                val mergedSets = (sets + pagedIds.distinct().map { id ->
                    PmexStickerSet(
                        id = "set:$id",
                        title = "Набор $id",
                        stickerSetIds = listOf(id),
                        totalCount = 0
                    )
                }).distinctBy { it.id }
                _state.value = _state.value.copy(
                    stickerSets = mergedSets,
                    stickers = stickers,
                    stickersLoading = false,
                    error = if (stickers.isEmpty()) "MAX вернул список наборов, но не вернул доступные объекты стикеров." else null
                )
            } catch (error: Exception) {
                _state.value = _state.value.copy(
                    stickersLoading = false,
                    error = error.message ?: "Не удалось загрузить стикеры."
                )
            }
        }
    }

    private fun parseStickerSections(payload: Map<String, Any?>): List<PmexStickerSet> {
        val sections = payload["sections"] as? List<*> ?: return emptyList()
        return sections.mapNotNull { raw ->
            val section = raw as? Map<*, *> ?: return@mapNotNull null
            val ids = (section["stickerSets"] as? List<*>)?.mapNotNull {
                it.toString().toLongOrNull()
            }.orEmpty()
            val sectionId = section["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (ids.isEmpty()) return@mapNotNull null
            PmexStickerSet(
                id = sectionId,
                title = section["title"]?.toString()?.ifBlank { sectionId } ?: sectionId,
                stickerSetIds = ids,
                totalCount = asLong(section["totalCount"]).toInt().coerceAtLeast(ids.size)
            )
        }
    }

    private fun extractStickerIds(payload: Map<String, Any?>): List<Long> {
        val raw = payload["stickersOrder"] as? List<*> ?: return emptyList()
        return raw.mapNotNull { it.toString().toLongOrNull() }
    }

    private fun extractRecentStickerIds(payload: Map<String, Any?>): List<Long> {
        val sections = payload["sections"] as? List<*> ?: return emptyList()
        return sections.flatMap { raw ->
            val section = raw as? Map<*, *> ?: return@flatMap emptyList()
            (section["recentsList"] as? List<*>)?.mapNotNull { item ->
                when (item) {
                    is Number -> item.toLong()
                    is Map<*, *> -> asLong(item["id"] ?: item["stickerId"]).takeIf { it > 0L }
                    else -> item.toString().toLongOrNull()
                }
            }.orEmpty()
        }
    }

    private fun parseStickerObjects(payload: Map<String, Any?>): List<PmexSticker> {
        val raw = (payload["stickers"] ?: payload["items"] ?: payload["result"]) as? List<*>
            ?: return emptyList()
        return raw.mapNotNull { item ->
            val sticker = item as? Map<*, *> ?: return@mapNotNull null
            val id = asLong(sticker["id"])
            if (id <= 0L) return@mapNotNull null
            val image = (sticker["url"] ?: sticker["iconUrl"])?.toString()?.takeIf(::isSafeMediaSource)
            val animation = sticker["lottieUrl"]?.toString()?.takeIf(::isSafeMediaSource)
            PmexSticker(
                id = id,
                setId = asLong(sticker["setId"]),
                type = sticker["type"]?.toString() ?: "IMAGE",
                imageUrl = image,
                animationUrl = animation,
                width = asLong(sticker["width"]).toInt().coerceIn(0, 2048),
                height = asLong(sticker["height"]).toInt().coerceIn(0, 2048),
                tags = (sticker["tags"] as? List<*>)?.map { it.toString() }.orEmpty()
            )
        }
    }

    fun sendSticker(sticker: PmexSticker) {
        val chatId = activeChatId ?: return
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        if (sticker.setId <= 0L) {
            setError("У стикера отсутствует ID набора.")
            return
        }
        val serverStickerType = when (sticker.type.uppercase()) {
            "IMAGE", "WEBP" -> "STATIC"
            else -> {
                setError("Этот формат стикера пока не имеет подтверждённого формата отправки.")
                return
            }
        }
        client.sendMessage(
            chatId = chatId,
            text = "",
            postId = System.currentTimeMillis(),
            attaches = listOf(
                mapOf(
                    "_type" to "STICKER",
                    "stickerType" to serverStickerType,
                    "setId" to MsgPack.BigInt(sticker.setId),
                    "stickerId" to MsgPack.BigInt(sticker.id)
                )
            )
        )
    }

    fun refreshDeviceSessions() {
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(sessionsLoading = true, error = null)
        scope.launch {
            val payload = client.request(
                Opcodes.GET_SESSIONS,
                emptyMap(),
                timeoutMs = 12000
            )?.payload
            val raw = payload?.get("sessions") as? List<*>
            if (raw == null) {
                _state.value = _state.value.copy(
                    sessionsLoading = false,
                    error = "MAX не вернул список активных сеансов."
                )
                return@launch
            }
            val sessions = raw.mapNotNull { item ->
                val row = item as? Map<*, *> ?: return@mapNotNull null
                PmexDeviceSession(
                    client = row["client"]?.toString().orEmpty(),
                    location = row["location"]?.toString().orEmpty(),
                    info = row["info"]?.toString().orEmpty(),
                    current = row["current"] == true,
                    time = asLong(row["time"])
                )
            }.sortedWith(compareByDescending<PmexDeviceSession> { it.current }.thenByDescending { it.time })
            _state.value = _state.value.copy(deviceSessions = sessions, sessionsLoading = false)
        }
    }

    fun refreshBlockedContacts() {
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(blockedLoading = true, error = null)
        scope.launch {
            val payload = client.request(
                Opcodes.GET_BLOCKED,
                mapOf("status" to "BLOCKED", "count" to 100, "from" to 0),
                timeoutMs = 12000
            )?.payload
            if (payload == null) {
                _state.value = _state.value.copy(
                    blockedLoading = false,
                    error = "MAX не вернул список заблокированных контактов."
                )
                return@launch
            }
            val raw = payload["contacts"] as? List<*> ?: emptyList<Any?>()
            val blocked = raw.mapNotNull { item ->
                val contact = item as? Map<*, *> ?: return@mapNotNull null
                val id = asLong(contact["id"])
                if (id <= 0L) return@mapNotNull null
                val names = contact["names"] as? List<*>
                val name = names.orEmpty().mapNotNull { entry ->
                    val field = entry as? Map<*, *> ?: return@mapNotNull null
                    val value = field["name"]?.toString()?.trim().orEmpty()
                    if (value.isBlank()) null else field["type"]?.toString() to value
                }.let { values ->
                    values.firstOrNull { it.first == "FULL_NAME" }?.second
                        ?: values.joinToString(" ") { it.second }.ifBlank { "Пользователь $id" }
                }
                val picture = contact["picture"] as? Map<*, *>
                PmexContact(
                    id = id,
                    name = name,
                    about = contact["about"]?.toString().orEmpty(),
                    avatarUrl = picture?.get("url")?.toString()?.takeIf(::isSafeMediaSource)
                )
            }.distinctBy { it.id }
            _state.value = _state.value.copy(blockedContacts = blocked, blockedLoading = false)
        }
    }

    fun saveProfile(firstName: String, lastName: String) {
        val first = firstName.trim()
        if (first.isBlank()) {
            setError("Имя не может быть пустым.")
            return
        }
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(loading = true, error = null)
        client.updateProfile(firstName = first, lastName = lastName.trim())
        _state.value.profile?.let { profile ->
            _state.value = _state.value.copy(
                profile = profile.copy(
                    firstName = first,
                    lastName = lastName.trim(),
                    displayName = listOf(first, lastName.trim()).filter { it.isNotBlank() }.joinToString(" ")
                ),
                loading = false
            )
        }
    }

    fun refreshFolders() {
        if (!client.isAuthed()) {
            setError("Нет активного соединения с MAX.")
            return
        }
        _state.value = _state.value.copy(foldersLoading = true, error = null)
        scope.launch {
            val frame = client.request(
                Opcodes.FOLDER_SYNC,
                mapOf("chatId" to MsgPack.BigInt(0L), "folderSync" to 0),
                timeoutMs = 12000
            )
            val responsePayload = frame?.payload
            if (frame?.cmd == 1 && responsePayload != null) {
                handleFoldersPayload(responsePayload)
            } else {
                _state.value = _state.value.copy(
                    foldersLoading = false,
                    error = "Не удалось получить папки чатов."
                )
            }
        }
    }

    private fun handleFoldersPayload(payload: Map<String, Any?>) {
        val rawFolders = payload["folders"] as? List<*> ?: emptyList<Any?>()
        val folders = rawFolders.mapNotNull { raw ->
            val folder = raw as? Map<*, *> ?: return@mapNotNull null
            val id = folder["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PmexFolder(
                id = id,
                title = folder["title"]?.toString()?.ifBlank { "Папка" } ?: "Папка",
                filters = (folder["filters"] as? List<*>)?.mapNotNull { it.toString().toIntOrNull() }.orEmpty(),
                includedChatIds = (folder["include"] as? List<*>)?.mapNotNull { it.toString().toLongOrNull() }.orEmpty(),
                updateTime = asLong(folder["updateTime"])
            )
        }
        _state.value = _state.value.copy(folders = folders, foldersLoading = false)
    }

    fun operateChat(chat: PmexChat, operation: String) {
        if (operation !in setOf("pin", "archive", "mute", "read")) return
        val viewerId = _state.value.viewerId
        if (!client.isAuthed() || viewerId <= 0L) {
            setError("Нет подтверждённой сессии MAX.")
            return
        }
        scope.launch {
            val response = client.request(
                Opcodes.CHAT_OPERATION,
                mapOf(
                    "operation" to operation,
                    "chatId" to MsgPack.BigInt(chat.id),
                    "userIds" to listOf(MsgPack.BigInt(viewerId))
                ),
                timeoutMs = 12000
            )
            if (response?.cmd != 1) {
                _state.value = _state.value.copy(error = "MAX не подтвердил действие с чатом.")
                return@launch
            }
            val current = _state.value
            val updated = when (operation) {
                "pin" -> current.copy(pinnedChatIds = current.pinnedChatIds + chat.id, error = null)
                "archive" -> current.copy(chats = current.chats.filterNot { it.id == chat.id }, error = null)
                "mute" -> current.copy(mutedChatIds = current.mutedChatIds + chat.id, error = null)
                "read" -> current.copy(
                    chats = current.chats.map { if (it.id == chat.id) it.copy(unreadCount = 0) else it },
                    error = null
                )
                else -> current
            }
            _state.value = updated.copy(
                chats = updated.chats.sortedWith(
                    compareByDescending<PmexChat> { it.id in updated.pinnedChatIds }
                        .thenByDescending { it.lastEventTime }
                )
            )
        }
    }

    fun markConversationRead(message: PmexMessage) {
        if (!client.isAuthed() || message.id <= 0L) return
        scope.launch {
            val response = client.request(
                Opcodes.MARK_READ,
                mapOf(
                    "type" to "READ_MESSAGE",
                    "chatId" to MsgPack.BigInt(message.chatId),
                    "messageId" to message.id.toString(),
                    "mark" to MsgPack.BigInt(message.time)
                ),
                timeoutMs = 8000
            )
            if (response?.cmd == 1) {
                _state.value = _state.value.copy(
                    chats = _state.value.chats.map {
                        if (it.id == message.chatId) it.copy(unreadCount = 0) else it
                    }
                )
            }
        }
    }

    fun showChat(chat: PmexChat, visible: Boolean) {
        if (!client.isAuthed()) return
        client.sendRaw(
            Opcodes.SHOW_HIDE_CHAT,
            mapOf("chatId" to MsgPack.BigInt(chat.id), "show" to visible)
        )
        _state.value = _state.value.copy(
            chats = if (visible) _state.value.chats else _state.value.chats.filterNot { it.id == chat.id }
        )
    }

    fun loadChatMembers(chat: PmexChat) {
        if (!client.isAuthed()) return
        client.loadMembers(chat.id)
        client.loadContacts(chat.participantIds)
    }

    fun refreshChats() {
        if (client.isAuthed()) {
            _state.value = _state.value.copy(loading = true, error = null)
            client.loadChats()
        } else {
            retryConnection()
        }
    }

    fun backToPhone() {
        authToken = null
        passwordTrackId = null
        _state.value = _state.value.copy(screen = PmexScreen.PHONE, loading = false, error = null)
    }

    fun retryConnection() {
        if (!client.isConnected()) client.reconnectNow()
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private fun setError(message: String) {
        _state.value = _state.value.copy(error = message, loading = false)
    }

    private fun asLong(value: Any?): Long = when (value) {
        is Number -> value.toLong()
        is MsgPack.BigInt -> value.value
        is ByteArray -> decodePackedInteger(value)
        is String -> value.toLongOrNull() ?: 0L
        else -> 0L
    }

    private fun decodePackedInteger(bytes: ByteArray): Long {
        if (bytes.isEmpty()) return 0L
        var offset = 0
        when {
            bytes.size == 5 && (bytes[0].toInt() and 0xff) in setOf(0xD2, 0xCE) -> offset = 1
            bytes.size == 9 && (bytes[0].toInt() and 0xff) in setOf(0xCF, 0xD3) -> offset = 1
            bytes.size >= 4 && (bytes[0].toInt() and 0xff) == 0xC7 -> {
                if (bytes.size >= 4) {
                    val inner = bytes[3].toInt() and 0xff
                    if (inner in setOf(0xCF, 0xD3, 0xCE, 0xD2)) offset = 4 else offset = 3
                }
            }
        }
        var result = 0L
        for (index in offset until bytes.size) {
            result = (result shl 8) or (bytes[index].toInt() and 0xff).toLong()
        }
        if (bytes.isNotEmpty() && (bytes[0].toInt() and 0xff) == 0xD2 &&
            result and 0x80000000L != 0L
        ) {
            result = result or -0x100000000L
        }
        return result
    }
}

/** Encrypted metadata contains only install ID and viewer ID; token uses a separate key. */
private class EncryptedInstallMetadata(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "pmex.secure_metadata.v1",
        Context.MODE_PRIVATE
    )
    private val codec = AndroidEncryptedPayloadCodec()

    @Synchronized
    fun getOrCreateDeviceId(): String {
        val metadata = readMetadata()
        val existing = metadata.optString("deviceId", "")
        if (existing.isNotBlank()) return existing
        val created = UUID.randomUUID().toString()
        metadata.put("deviceId", created)
        writeMetadata(metadata)
        return created
    }

    @Synchronized
    fun readViewerId(): Long = readMetadata().optString("viewerId", "0").toLongOrNull() ?: 0L

    @Synchronized
    fun saveViewerId(viewerId: Long) {
        val metadata = readMetadata().put("viewerId", viewerId.toString())
        writeMetadata(metadata)
    }

    @Synchronized
    fun clearViewerId() {
        val metadata = readMetadata()
        metadata.remove("viewerId")
        writeMetadata(metadata)
    }

    private fun readMetadata(): JSONObject {
        val encoded = preferences.getString("encrypted", null) ?: return JSONObject()
        val ciphertext = Base64.decode(encoded, Base64.NO_WRAP)
        val plaintext = codec.decrypt(ciphertext)
        return try {
            JSONObject(plaintext.toString(Charsets.UTF_8))
        } finally {
            plaintext.fill(0)
        }
    }

    private fun writeMetadata(metadata: JSONObject) {
        val plaintext = metadata.toString().toByteArray(Charsets.UTF_8)
        try {
            val encoded = Base64.encodeToString(codec.encrypt(plaintext), Base64.NO_WRAP)
            check(preferences.edit().putString("encrypted", encoded).commit()) {
                "Unable to write encrypted metadata"
            }
        } finally {
            plaintext.fill(0)
        }
    }
}
