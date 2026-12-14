package app.pmex.client.session

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.webkit.WebSettings
import com.freemax.api.MaxClient
import com.freemax.api.protocol.MsgPack
import com.freemax.api.protocol.Opcodes
import com.freemax.api.protocol.WsFrame
import com.freemax.api.transport.MaxWebSocket
import app.pmex.client.storage.secure.AndroidEncryptedPayloadCodec
import app.pmex.client.storage.secure.KeystoreSecureTokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

enum class PmexScreen {
    PHONE, CAPTCHA, CODE, REGISTER, PASSWORD, CHAT_LIST, CONVERSATION
}

enum class PacketTestStatus {
    IDLE, RUNNING, SUCCESS, FAILED
}

data class PmexChat(
    val id: Long,
    val title: String,
    val preview: String,
    val lastEventTime: Long,
    val unreadCount: Int,
    val type: String = "CHAT",
    val peerId: Long = 0L
) {
    val isDialog: Boolean get() = type == "DIALOG"
    val isGroup: Boolean get() = type == "CHAT"
    val isChannel: Boolean get() = type == "CHANNEL"
}

data class PmexContact(
    val id: Long,
    val name: String,
    val about: String = ""
)

data class PmexFolder(
    val id: String,
    val title: String,
    val filters: List<Int> = emptyList(),
    val includeChatIds: Set<Long> = emptySet(),
    val sourceId: Long = 1L
) {
    /** Unknown MAX filter types are intentionally not guessed. */
    fun contains(chat: PmexChat): Boolean = when {
        filters.isEmpty() -> true
        filters == listOf(0) -> chat.unreadCount > 0
        filters == listOf(2) -> chat.isChannel
        filters == listOf(13) -> chat.id in includeChatIds
        includeChatIds.isNotEmpty() -> chat.id in includeChatIds
        else -> false
    }
}

data class PmexCall(
    val id: String,
    val chatId: Long,
    val title: String,
    val time: Long,
    val durationMs: Long,
    val video: Boolean,
    val incoming: Boolean,
    val missed: Boolean
)

data class PmexMessage(
    val id: Long,
    val cid: Long,
    val chatId: Long,
    val senderId: Long,
    val text: String,
    val time: Long,
    val outgoing: Boolean,
    val pending: Boolean = false
)

data class PmexUiState(
    val screen: PmexScreen = PmexScreen.PHONE,
    val status: String = "Запуск",
    val connected: Boolean = false,
    val authenticated: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val captchaLink: String? = null,
    val packetTestStatus: PacketTestStatus = PacketTestStatus.IDLE,
    val packetTestMessage: String? = null,
    val packetTestLatencyMs: Long? = null,
    val chats: List<PmexChat> = emptyList(),
    val folders: List<PmexFolder> = emptyList(),
    val foldersLoading: Boolean = false,
    val contacts: List<PmexContact> = emptyList(),
    val contactsLoading: Boolean = false,
    val calls: List<PmexCall> = emptyList(),
    val callsLoading: Boolean = false,
    val activeChat: PmexChat? = null,
    val messages: List<PmexMessage> = emptyList(),
    val viewerId: Long = 0L,
    val viewerName: String = "Аккаунт"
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
        val metrics = appContext.resources.displayMetrics
        val screen = "${metrics.widthPixels}x${metrics.heightPixels} ${metrics.densityDpi}dpi"
        val userAgent = runCatching { WebSettings.getDefaultUserAgent(appContext) }
            .getOrDefault("Mozilla/5.0 (Linux; Android) AppleWebKit/537.36")
        MaxClient(
            scope = scope,
            stableDeviceId = deviceId,
            deviceName = listOf(Build.MANUFACTURER, Build.MODEL)
                .filter { it.isNotBlank() }.distinct().joinToString(" ").ifBlank { "Android device" },
            osVersion = "Android ${Build.VERSION.RELEASE}",
            browserUserAgent = userAgent,
            screen = screen,
            timezone = TimeZone.getDefault().id,
            locale = Locale.getDefault().toLanguageTag()
        )
    }

    private val _state = MutableStateFlow(PmexUiState())
    val state: StateFlow<PmexUiState> = _state.asStateFlow()

    private var authToken: String? = null
    private var passwordTrackId: String? = null
    private var pendingPhone: String = ""
    private var activeChatId: Long? = null
    private val requestedContactIds = mutableSetOf<Long>()
    private val contactRequestSequences = mutableSetOf<Int>()
    private val requestedCallHistoryChatIds = mutableSetOf<Long>()
    private val callHistorySequences = mutableMapOf<Int, Long>()
    private var foldersRequestSeq: Int? = null
    private var pendingPacketTestSeq: Int? = null
    private var packetTestStartedAt: Long = 0L
    private var privacyModeEnabled = false

    fun setPrivacyMode(enabled: Boolean) {
        if (privacyModeEnabled == enabled) return
        privacyModeEnabled = enabled
        client.setPrivacyMode(enabled)
        pendingPacketTestSeq = null
        if (!started) return
        if (client.isConnected()) {
            _state.value = _state.value.copy(
                status = "Применяем настройки конфиденциальности…",
                packetTestStatus = PacketTestStatus.IDLE,
                packetTestMessage = null,
                packetTestLatencyMs = null
            )
            client.reconnectNow()
        }
    }

    fun runPacketTest() {
        if (!client.isAuthed()) {
            _state.value = _state.value.copy(
                packetTestStatus = PacketTestStatus.FAILED,
                packetTestMessage = "Нет активного соединения с MAX. Повторите после подключения.",
                packetTestLatencyMs = null
            )
            return
        }
        val seq = client.loadChats()
        pendingPacketTestSeq = seq
        packetTestStartedAt = SystemClock.elapsedRealtime()
        _state.value = _state.value.copy(
            packetTestStatus = PacketTestStatus.RUNNING,
            packetTestMessage = "Отправлен безопасный запрос чтения списка чатов. Ожидаем ответ сервера…",
            packetTestLatencyMs = null
        )
        scope.launch {
            delay(12_000L)
            if (pendingPacketTestSeq == seq) {
                pendingPacketTestSeq = null
                _state.value = _state.value.copy(
                    packetTestStatus = PacketTestStatus.FAILED,
                    packetTestMessage = "Ответ MAX не получен за 12 секунд.",
                    packetTestLatencyMs = null
                )
            }
        }
    }

    @Volatile private var started = false

    /** Apply persisted privacy preferences before any network connection is opened. */
    fun start(minimizeDeviceInfo: Boolean) {
        if (started) return
        started = true
        privacyModeEnabled = minimizeDeviceInfo
        client.setPrivacyMode(minimizeDeviceInfo)

        deviceIdResult.exceptionOrNull()?.let {
            _state.value = _state.value.copy(
                status = "Защищённое хранилище недоступно",
                error = "Не удалось открыть ключи Android Keystore. Сессия не будет загружена; очистите данные приложения и войдите заново."
            )
        } ?: observeClient()

        if (deviceIdResult.isSuccess) {
            scope.launch { restoreSession() }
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
                    loadFolders()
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
        _state.value = _state.value.copy(loading = true, error = null, captchaLink = null)
        if (client.requestCode(normalized) < 0) {
            _state.value = _state.value.copy(
                loading = false,
                error = "Не удалось отправить запрос: соединение с MAX потеряно. Подключитесь и повторите."
            )
        }
    }

    fun submitCaptchaToken(token: String) {
        if (token.isBlank() || pendingPhone.isBlank()) {
            setError("Проверка CAPTCHA завершилась без токена. Запросите её заново.")
            return
        }
        if (!client.isConnected()) {
            _state.value = _state.value.copy(
                screen = PmexScreen.PHONE,
                captchaLink = null,
                loading = false,
                error = "Соединение с MAX потеряно во время проверки. Дождитесь подключения и запросите новую проверку."
            )
            return
        }
        _state.value = _state.value.copy(
            screen = PmexScreen.PHONE,
            captchaLink = null,
            loading = true,
            error = null
        )
        if (client.requestCode(pendingPhone, captchaToken = token) < 0) {
            _state.value = _state.value.copy(
                loading = false,
                error = "Не удалось отправить проверенный запрос: соединение потеряно. Запросите новую проверку."
            )
        }
    }

    fun cancelCaptcha() {
        _state.value = _state.value.copy(screen = PmexScreen.PHONE, captchaLink = null, loading = false, error = null)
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
        val callHistoryChatId = callHistorySequences.remove(frame.seq)
        val isContactResponse = contactRequestSequences.remove(frame.seq)
        val isFoldersResponse = foldersRequestSeq == frame.seq
        if (isFoldersResponse) foldersRequestSeq = null

        if (frame.cmd == 3) {
            if (callHistoryChatId != null) {
                _state.value = _state.value.copy(callsLoading = callHistorySequences.isNotEmpty())
                return
            }
            if (isContactResponse) _state.value = _state.value.copy(contactsLoading = false)
            if (isFoldersResponse) _state.value = _state.value.copy(foldersLoading = false)
        }

        val payload = frame.payload ?: run {
            if (isContactResponse) _state.value = _state.value.copy(contactsLoading = false)
            if (isFoldersResponse) _state.value = _state.value.copy(foldersLoading = false)
            if (callHistoryChatId != null) _state.value = _state.value.copy(callsLoading = callHistorySequences.isNotEmpty())
            return
        }

        if (frame.seq == pendingPacketTestSeq && frame.opcode == Opcodes.LOAD_CHATS) {
            pendingPacketTestSeq = null
            val elapsed = (SystemClock.elapsedRealtime() - packetTestStartedAt).coerceAtLeast(0L)
            if (frame.cmd == 3) {
                _state.value = _state.value.copy(
                    packetTestStatus = PacketTestStatus.FAILED,
                    packetTestMessage = serverError(payload, "MAX отклонил диагностический запрос."),
                    packetTestLatencyMs = elapsed
                )
            } else {
                _state.value = _state.value.copy(
                    packetTestStatus = PacketTestStatus.SUCCESS,
                    packetTestMessage = "Пакет отправлен, ответ MAX получен.",
                    packetTestLatencyMs = elapsed
                )
            }
        }

        if (frame.cmd == 3) {
            if (frame.opcode == Opcodes.AUTH_REQUEST) {
                if (isTerminalAuthError(payload)) {
                    _state.value = _state.value.copy(
                        loading = false,
                        captchaLink = null,
                        error = serverError(payload, "MAX отклонил запрос. Попробуйте позже.")
                    )
                    return
                }
                _state.value = _state.value.copy(
                    loading = true,
                    error = null,
                    status = "MAX запросил дополнительную проверку…"
                )
                if (client.requestCaptcha(pendingPhone) < 0) {
                    _state.value = _state.value.copy(
                        loading = false,
                        error = "Соединение с MAX потеряно. Повторите запрос после подключения."
                    )
                }
                return
            }
            val message = if (frame.opcode == Opcodes.PHONE_AUTH_REQUEST) {
                "MAX не выдал ссылку на CAPTCHA. " + serverError(payload, "Подождите немного и попробуйте снова.")
            } else serverError(payload, "MAX отклонил запрос. Проверьте данные и повторите попытку.")
            _state.value = _state.value.copy(loading = false, captchaLink = null, error = message)
            return
        }

        when (frame.opcode) {
            Opcodes.PHONE_AUTH_REQUEST -> handleCaptchaResponse(payload)
            Opcodes.AUTH_REQUEST -> handlePhoneAuthResponse(payload)
            Opcodes.AUTH -> handleVerifyResponse(payload)
            Opcodes.REGISTER, Opcodes.LOGIN_PASSWORD -> handleTokenResponse(payload)
            Opcodes.AUTH_SYNC, Opcodes.LOAD_CHATS, Opcodes.LOAD_MORE_CHATS -> {
                if (payload.containsKey("profile")) {
                    val profile = payload["profile"] as? Map<*, *>
                    val contact = profile?.get("contact") as? Map<*, *>
                    val id = asLong(contact?.get("id"))
                    val nameEntries = (contact?.get("names") as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()
                    val displayName = nameEntries.firstOrNull { it["type"]?.toString() == "FULL_NAME" }
                        ?.get("name")?.toString()?.takeIf { it.isNotBlank() }
                        ?: listOf(contact?.get("firstName")?.toString(), contact?.get("lastName")?.toString())
                            .filterNotNull().filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Аккаунт" }
                    _state.value = _state.value.copy(
                        viewerId = if (id > 0L) id else _state.value.viewerId,
                        viewerName = displayName
                    )
                    if (id > 0L) scope.launch { runCatching { metadataStore.saveViewerId(id) } }
                }
                handleChatsPayload(payload)
            }
            Opcodes.LOAD_MESSAGES -> handleMessagesPayload(payload)
            Opcodes.LOAD_CONTACTS -> handleContactsPayload(payload)
            Opcodes.LOAD_FOLDERS -> handleFoldersPayload(payload)
            Opcodes.GET_CALL_HISTORY -> handleCallHistoryPayload(payload, callHistoryChatId)
            Opcodes.NOTIF_MESSAGE -> handleMessagePush(payload)
        }
    }

    private fun handleCaptchaResponse(payload: Map<String, Any?>) {
        val link = payload["link"]?.toString()?.takeIf {
            it.startsWith("https://id.vk.ru/") || it.startsWith("https://id.vk.com/")
        }
        if (link.isNullOrBlank()) {
            _state.value = _state.value.copy(loading = false,
                error = serverError(payload, "MAX запросил дополнительную проверку, но не прислал ссылку CAPTCHA."))
            return
        }
        _state.value = _state.value.copy(screen = PmexScreen.CAPTCHA, captchaLink = link,
            loading = false, error = null, status = "Пройдите проверку MAX")
    }

    private fun handlePhoneAuthResponse(payload: Map<String, Any?>) {
        val token = payload["token"]?.toString()?.takeIf { it.isNotBlank() }
        if (token != null) {
            authToken = token
            _state.value = _state.value.copy(
                screen = PmexScreen.CODE,
                captchaLink = null,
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

    private fun isTerminalAuthError(payload: Map<String, Any?>): Boolean {
        val nestedError = payload["error"] as? Map<*, *>
        val code = (
            nestedError?.get("code")
                ?: nestedError?.get("type")
                ?: payload["errorCode"]
                ?: payload["error"]
            )?.toString()?.lowercase().orEmpty()

        val terminalMarkers = listOf(
            "flood",
            "blocked",
            "suspended",
            "rate.limit",
            "rate_limit",
            "too.many"
        )
        return terminalMarkers.any(code::contains)
    }

    private fun serverError(payload: Map<String, Any?>, fallback: String): String {
        val nestedError = payload["error"] as? Map<*, *>
        val code = (nestedError?.get("code") ?: nestedError?.get("type")
            ?: payload["errorCode"] ?: payload["error"])?.toString()?.lowercase().orEmpty()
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
            else -> nestedError?.get("message")?.toString()?.takeIf { it.isNotBlank() }
                ?: payload["localizedMessage"]?.toString()?.takeIf { it.isNotBlank() }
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
    }

    private fun parseChat(map: Map<*, *>): PmexChat? {
        if (!map.containsKey("id") && !map.containsKey("cid")) return null
        val id = asLong(map["id"]).takeIf { map.containsKey("id") } ?: asLong(map["cid"])
        val type = map["type"]?.toString()?.uppercase(Locale.ROOT) ?: "CHAT"
        val participants = map["participants"] as? Map<*, *>
        val peerId = participants?.keys?.mapNotNull { it.toString().toLongOrNull() }
            ?.firstOrNull { it != _state.value.viewerId } ?: 0L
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
        return PmexChat(
            id = id,
            title = title,
            preview = preview,
            lastEventTime = asLong(map["lastEventTime"]),
            unreadCount = asLong(map["newMessages"]).toInt().coerceAtLeast(0),
            type = type,
            peerId = peerId
        )
    }

    private fun handleFoldersPayload(payload: Map<String, Any?>) {
        val rawFolders = payload["folders"] as? List<*>
        if (rawFolders == null) {
            _state.value = _state.value.copy(foldersLoading = false)
            return
        }
        val order = (payload["foldersOrder"] as? List<*>)?.map { it.toString() }.orEmpty()
        val orderIndex = order.withIndex().associate { it.value to it.index }
        val folders = rawFolders.mapNotNull { item ->
            val folder = item as? Map<*, *> ?: return@mapNotNull null
            val id = folder["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = folder["title"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val filters = (folder["filters"] as? List<*>)?.mapNotNull { it.toString().toIntOrNull() }.orEmpty()
            val include = (folder["include"] as? List<*>)?.mapNotNull { it.toString().toLongOrNull() }?.toSet().orEmpty()
            PmexFolder(
                id = id, title = title, filters = filters, includeChatIds = include,
                sourceId = asLong(folder["sourceId"]).takeIf { it > 0L } ?: 1L
            )
        }.distinctBy { it.id }.sortedWith(
            compareBy<PmexFolder> { orderIndex[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
        _state.value = _state.value.copy(folders = folders, foldersLoading = false)
    }

    private fun handleContactsPayload(payload: Map<String, Any?>) {
        val rawContacts = payload["contacts"] as? List<*>
        if (rawContacts == null) {
            _state.value = _state.value.copy(contactsLoading = false)
            return
        }
        val contacts = rawContacts.mapNotNull { item ->
            val contact = item as? Map<*, *> ?: return@mapNotNull null
            val id = asLong(contact["id"])
            if (id <= 0L) return@mapNotNull null
            val names = contact["names"] as? List<*>
            val nameEntries = names.orEmpty().mapNotNull { it as? Map<*, *> }
            val fullName = nameEntries.firstOrNull { it["type"]?.toString() == "FULL_NAME" }
                ?.get("name")?.toString()
            val name = fullName?.takeIf { it.isNotBlank() }
                ?: nameEntries.mapNotNull { it["name"]?.toString()?.takeIf(String::isNotBlank) }
                    .joinToString(" ").ifBlank { "Контакт" }
            PmexContact(id = id, name = name, about = contact["about"]?.toString().orEmpty())
        }.distinctBy { it.id }.sortedBy { it.name.lowercase(Locale.ROOT) }
        _state.value = _state.value.copy(contacts = contacts, contactsLoading = false)
    }

    private fun handleCallHistoryPayload(payload: Map<String, Any?>, requestedChatId: Long?) {
        val history = payload["history"] as? List<*> ?: emptyList<Any>()
        val parsed = history.mapNotNull { item ->
            val entry = item as? Map<*, *> ?: return@mapNotNull null
            val message = entry["message"] as? Map<*, *> ?: return@mapNotNull null
            val attaches = message["attaches"] as? List<*> ?: return@mapNotNull null
            val call = attaches.mapNotNull { it as? Map<*, *> }
                .firstOrNull { it["_type"]?.toString() == "CALL" } ?: return@mapNotNull null
            val chatId = asLong(entry["chatId"]).takeIf { it > 0L } ?: requestedChatId ?: return@mapNotNull null
            val time = asLong(message["time"])
            val duration = asLong(call["duration"]).coerceAtLeast(0L)
            val senderId = asLong(message["sender"] ?: message["userId"])
            val title = _state.value.chats.firstOrNull { it.id == chatId }?.title ?: "Звонок"
            val messageId = message["id"]?.toString()?.takeIf { it.isNotBlank() }
                ?: "$chatId:$time:${duration}"
            PmexCall(
                id = "$chatId:$messageId",
                chatId = chatId,
                title = title,
                time = time,
                durationMs = duration,
                video = call["callType"]?.toString() == "VIDEO",
                incoming = senderId > 0L && senderId != _state.value.viewerId,
                missed = duration == 0L
            )
        }
        _state.value = _state.value.copy(
            calls = (_state.value.calls + parsed).distinctBy { it.id }
                .sortedByDescending { it.time }.take(100),
            callsLoading = callHistorySequences.isNotEmpty()
        )
    }

    /** Fetch only contacts already present in PMEX dialogs; never reads Android's address book. */
    fun loadContacts(force: Boolean = false) {
        if (!client.isAuthed()) return
        val ids = _state.value.chats.asSequence()
            .filter { it.isDialog }
            .map { it.peerId }
            .filter { it > 0L }
            .distinct()
            .take(100)
            .toList()
        if (ids.isEmpty()) {
            _state.value = _state.value.copy(contactsLoading = false)
            return
        }
        if (force) requestedContactIds.removeAll(ids.toSet())
        val pending = ids.filterNot { it in requestedContactIds }
        if (pending.isEmpty()) return
        requestedContactIds.addAll(pending)
        _state.value = _state.value.copy(contactsLoading = true)
        contactRequestSequences.add(client.loadContacts(pending))
    }

    /** Load real folder definitions using the server-provided order. */
    fun loadFolders(force: Boolean = false) {
        if (!client.isAuthed()) return
        if (foldersRequestSeq != null && !force) return
        _state.value = _state.value.copy(foldersLoading = true)
        foldersRequestSeq = client.loadFolders(chatId = 0L, folderSync = 0L)
    }

    /** MAX exposes per-dialog call history, so keep requests bounded and lazy. */
    fun loadCallHistory(force: Boolean = false) {
        if (!client.isAuthed()) return
        val recentDialogs = _state.value.chats.asSequence()
            .filter { it.isDialog }
            .sortedByDescending { it.lastEventTime }
            .take(12)
            .toList()
        if (force) {
            requestedCallHistoryChatIds.removeAll(recentDialogs.map { it.id }.toSet())
            _state.value = _state.value.copy(calls = emptyList())
        }
        val pending = recentDialogs.filterNot { it.id in requestedCallHistoryChatIds }
        if (pending.isEmpty()) {
            if (callHistorySequences.isEmpty()) _state.value = _state.value.copy(callsLoading = false)
            return
        }
        requestedCallHistoryChatIds.addAll(pending.map { it.id })
        _state.value = _state.value.copy(callsLoading = true)
        pending.forEach { chat ->
            val seq = client.loadCallHistory(chat.id, count = 10)
            callHistorySequences[seq] = chat.id
        }
        scope.launch {
            delay(15_000L)
            if (callHistorySequences.isNotEmpty()) {
                callHistorySequences.clear()
                _state.value = _state.value.copy(callsLoading = false)
            }
        }
    }

    fun openChat(chat: PmexChat) {
        if (!client.isAuthed()) {
            setError("Нет активной сессии MAX")
            return
        }
        activeChatId = chat.id
        _state.value = _state.value.copy(
            screen = PmexScreen.CONVERSATION,
            activeChat = chat,
            messages = emptyList(),
            loading = true,
            error = null
        )
        client.openChat(chat.id)
        client.subscribeChat(chat.id)
        client.loadMessages(chat.id, 40)
    }

    fun backToChats() {
        activeChatId = null
        _state.value = _state.value.copy(
            screen = PmexScreen.CHAT_LIST,
            activeChat = null,
            messages = emptyList(),
            error = null
        )
    }

    private fun handleMessagesPayload(payload: Map<String, Any?>) {
        val chatId = activeChatId ?: return
        val rawMessages = payload["messages"] as? List<*> ?: return
        val parsed = rawMessages.mapNotNull {
            parseMessage(it as? Map<*, *> ?: return@mapNotNull null, chatId)
        }.sortedBy { it.time }
        _state.value = _state.value.copy(
            messages = mergeMessages(emptyList(), parsed),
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

    private fun parseMessage(map: Map<*, *>, chatId: Long): PmexMessage? {
        val id = asLong(map["id"])
        val mid = asLong(map["mid"])
        val cid = asLong(map["cid"])
        if (id == 0L && mid == 0L && cid == 0L) return null
        val senderId = asLong(map["userId"])
        val attaches = map["attaches"] as? List<*>
        val text = map["text"]?.toString()?.takeIf { it.isNotBlank() }
            ?: if (!attaches.isNullOrEmpty()) "Вложение" else ""
        if (text.isBlank()) return null
        val actualChatId = asLong(map["chatId"]).takeIf { it != 0L } ?: chatId
        val viewerId = _state.value.viewerId
        return PmexMessage(
            id = if (id != 0L) id else mid,
            cid = cid,
            chatId = actualChatId,
            senderId = senderId,
            text = text,
            time = asLong(map["time"]).takeIf { it > 0L } ?: System.currentTimeMillis(),
            outgoing = senderId == 0L || senderId == viewerId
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

    fun sendText(text: String) {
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
        client.sendMessage(chatId, message, postId = cid)
    }

    fun logout() {
        client.disconnect()
        activeChatId = null
        authToken = null
        passwordTrackId = null
        requestedContactIds.clear()
        contactRequestSequences.clear()
        requestedCallHistoryChatIds.clear()
        callHistorySequences.clear()
        foldersRequestSeq = null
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
