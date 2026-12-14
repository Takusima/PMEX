package app.pmex.client.ui

import android.Manifest
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.text.DateFormat
import java.util.Date
import app.pmex.client.session.MaxSessionManager
import app.pmex.client.session.PmexChat
import app.pmex.client.session.PmexContact
import app.pmex.client.session.PmexCallRecord
import app.pmex.client.session.PmexAttachment
import app.pmex.client.session.PmexMessage
import app.pmex.client.session.PmexScreen
import app.pmex.client.session.PmexUiState

private enum class MainTab(val label: String, val marker: String) {
    CHATS("Чаты", "▣"),
    CALLS("Звонки", "☎"),
    CONTACTS("Контакты", "●"),
    DIGITAL_ID("Цифровой ID", "▤"),
    SETTINGS("Настройки", "⚙")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PMEXApp(
    session: MaxSessionManager,
    blockScreenshots: Boolean,
    onBlockScreenshotsChange: (Boolean) -> Unit
) {
    val state by session.state.collectAsStateWithLifecycle()
    var showProtection by rememberSaveable { mutableStateOf(false) }
    var featurePage by rememberSaveable { mutableStateOf<MaxFeaturePage?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.CHATS) }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<PmexMessage?>(null) }
    var editingMessage by remember { mutableStateOf<PmexMessage?>(null) }

    Scaffold(
        topBar = {
            if (state.authenticated || state.screen == PmexScreen.CONVERSATION || showProtection || featurePage != null) {
                TopAppBar(
                    title = {
                        Text(
                            text = when {
                                showProtection -> "Защита"
                                featurePage != null -> featurePage!!.title
                                state.screen == PmexScreen.CONVERSATION -> state.activeChat?.title ?: "Чат"
                                else -> selectedTab.label
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (showProtection || featurePage != null || state.screen == PmexScreen.CONVERSATION) {
                            IconButton(onClick = {
                                when {
                                    showProtection -> showProtection = false
                                    featurePage != null -> featurePage = null
                                    else -> session.backToChats()
                                }
                            }) {
                                Text("‹", style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    },
                    actions = {
                        if (state.screen == PmexScreen.CONVERSATION && featurePage == null) {
                            IconButton(onClick = { featurePage = MaxFeaturePage.CHAT_PROFILE }) { Text("ⓘ") }
                        } else if (selectedTab == MainTab.SETTINGS && featurePage == null && state.authenticated) {
                            IconButton(onClick = { featurePage = MaxFeaturePage.PROFILE }) { Text("●") }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (state.authenticated && state.screen != PmexScreen.CONVERSATION && !showProtection && featurePage == null) {
                NavigationBar {
                    MainTab.values().forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { Text(tab.marker, style = MaterialTheme.typography.titleMedium) },
                            label = { Text(tab.label) },
                            alwaysShowLabel = true
                        )
                    }
                }
            }
        }
    ) { padding ->
        when {
            showProtection -> PrivacyScreen(
                modifier = Modifier.padding(padding),
                blockScreenshots = blockScreenshots,
                onBlockScreenshotsChange = onBlockScreenshotsChange,
                onLogout = session::logout,
                authenticated = state.authenticated
            )
            state.screen == PmexScreen.PHONE -> PhoneScreen(
                modifier = Modifier.padding(padding),
                phone = phone,
                onPhoneChange = { phone = it },
                status = state.status,
                connected = state.connected,
                loading = state.loading,
                error = state.error,
                onRequestCode = { session.requestCode(phone) },
                onQrLogin = session::beginQrLogin,
                onRetry = session::retryConnection
            )
            state.screen == PmexScreen.QR -> QrLoginScreen(
                modifier = Modifier.padding(padding),
                qrLink = state.qrLink,
                expiresAt = state.qrExpiresAt,
                pollingIntervalMs = state.qrPollingIntervalMs,
                error = state.error,
                onCancel = session::cancelQrLogin
            )
            state.screen == PmexScreen.CODE -> CodeScreen(
                modifier = Modifier.padding(padding),
                code = code,
                onCodeChange = { code = it },
                loading = state.loading,
                error = state.error,
                onVerify = { session.verifyCode(code) },
                onBack = { code = ""; session.backToPhone() }
            )
            state.screen == PmexScreen.REGISTER -> RegisterScreen(
                modifier = Modifier.padding(padding),
                firstName = firstName,
                lastName = lastName,
                onFirstNameChange = { firstName = it },
                onLastNameChange = { lastName = it },
                loading = state.loading,
                error = state.error,
                onRegister = { session.register(firstName, lastName) }
            )
            state.screen == PmexScreen.PASSWORD -> PasswordScreen(
                modifier = Modifier.padding(padding),
                password = password,
                onPasswordChange = { password = it },
                loading = state.loading,
                error = state.error,
                onSubmit = { session.submitPassword(password) }
            )
            featurePage != null -> MaxFeatureScreen(
                page = featurePage!!,
                state = state,
                onNavigate = { featurePage = it },
                onSaveProfile = session::saveProfile,
                onRefreshFolders = session::refreshFolders,
                onLoadMembers = {
                    state.activeChat?.let(session::loadChatMembers)
                },
                onLoadMedia = session::loadChatMedia,
                onRefreshStickers = session::refreshStickers,
                onSendSticker = session::sendSticker,
                onRefreshSessions = session::refreshDeviceSessions,
                onRefreshBlocked = session::refreshBlockedContacts,
                onLogout = session::logout
            )
            state.screen == PmexScreen.CONVERSATION -> ConversationScreen(
                modifier = Modifier.padding(padding),
                state = state,
                draft = draft,
                replyTarget = replyTarget,
                editingMessage = editingMessage,
                onDraftChange = {
                    draft = it
                    if (it.isNotBlank()) session.sendTyping()
                },
                onSend = { replyToId ->
                    val editing = editingMessage
                    if (editing != null) session.editMessage(editing, draft)
                    else session.sendText(draft, replyToId)
                    draft = ""
                    replyTarget = null
                    editingMessage = null
                },
                onReply = {
                    replyTarget = it
                    editingMessage = null
                    draft = ""
                },
                onEdit = {
                    editingMessage = it
                    replyTarget = null
                    draft = it.text
                },
                onCancelCompose = {
                    replyTarget = null
                    editingMessage = null
                    draft = ""
                },
                onReact = session::reactToMessage,
                onDelete = session::deleteMessage,
                onForward = session::forwardMessage,
                onSearch = session::searchMessages,
                onClearSearch = session::clearMessageSearch,
                onAttach = session::sendFile,
                onResolveAttachment = session::resolveAttachment,
                onStartRecording = session::startVoiceRecording,
                onStopRecording = session::stopVoiceRecordingAndSend,
                onCancelRecording = session::cancelVoiceRecording,
                onOpenStickerPicker = { featurePage = MaxFeaturePage.STICKERS },
                onDismissIncomingCall = session::dismissIncomingCall,
                onRefresh = session::retryConnection
            )
            selectedTab == MainTab.SETTINGS -> MaxFeatureScreen(
                page = MaxFeaturePage.SETTINGS_LIST,
                state = state,
                onNavigate = { featurePage = it },
                onSaveProfile = session::saveProfile,
                onRefreshFolders = session::refreshFolders,
                onLoadMembers = { state.activeChat?.let(session::loadChatMembers) },
                onLoadMedia = session::loadChatMedia,
                onRefreshStickers = session::refreshStickers,
                onSendSticker = session::sendSticker,
                onRefreshSessions = session::refreshDeviceSessions,
                onRefreshBlocked = session::refreshBlockedContacts,
                onLogout = session::logout
            )
            selectedTab == MainTab.DIGITAL_ID -> MaxFeatureScreen(
                page = MaxFeaturePage.DIGITAL_ID,
                state = state,
                onNavigate = { featurePage = it },
                onSaveProfile = session::saveProfile,
                onRefreshFolders = session::refreshFolders,
                onLoadMembers = { state.activeChat?.let(session::loadChatMembers) },
                onLoadMedia = session::loadChatMedia,
                onRefreshStickers = session::refreshStickers,
                onSendSticker = session::sendSticker,
                onRefreshSessions = session::refreshDeviceSessions,
                onRefreshBlocked = session::refreshBlockedContacts,
                onLogout = session::logout
            )
            selectedTab == MainTab.CONTACTS -> ContactsScreen(
                modifier = Modifier.padding(padding),
                contacts = state.contacts,
                onRefresh = session::refreshContacts
            )
            selectedTab == MainTab.CALLS -> CallsScreen(
                modifier = Modifier.padding(padding),
                calls = state.calls,
                loading = state.callsLoading,
                onRefresh = session::refreshCalls
            )
            else -> ChatListScreen(
                modifier = Modifier.padding(padding),
                state = state,
                onOpenChat = session::openChat,
                onRefresh = session::refreshChats,
                onReconnect = session::retryConnection,
                onOpenFolders = { featurePage = MaxFeaturePage.FOLDERS },
                onNewMessage = { featurePage = MaxFeaturePage.START_CONVERSATION },
                onOperateChat = session::operateChat
            )
        }
    }
}

@Composable
private fun PhoneScreen(
    modifier: Modifier,
    phone: String,
    onPhoneChange: (String) -> Unit,
    status: String,
    connected: Boolean,
    loading: Boolean,
    error: String?,
    onRequestCode: () -> Unit,
    onQrLogin: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "MAX",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(30.dp))
        Text(
            "С каким номером телефона хотите войти?",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "На этот номер придёт код подтверждения.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(26.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = onPhoneChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Номер телефона") },
            placeholder = { Text("+7 999 123-45-67") },
            singleLine = true
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onRequestCode,
            enabled = connected && !loading && phone.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("Продолжить")
        }
        TextButton(
            onClick = onQrLogin,
            enabled = connected && !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Войти по QR-коду")
        }
        if (!connected) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    status,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onRetry) { Text("Повторить") }
            }
        }
        ErrorText(error)
        Spacer(Modifier.height(30.dp))
        Text(
            "PMEX — независимый клиент MAX. Неофициальное приложение.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QrLoginScreen(
    modifier: Modifier,
    qrLink: String?,
    expiresAt: Long,
    pollingIntervalMs: Long,
    error: String?,
    onCancel: () -> Unit
) {
    val bitmap = remember(qrLink) {
        runCatching {
            val value = qrLink ?: error("QR link is missing")
            val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 640, 640)
            val pixels = IntArray(640 * 640)
            for (y in 0 until 640) {
                for (x in 0 until 640) {
                    pixels[y * 640 + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(pixels, 640, 640, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Вход по QR-коду", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Откройте MAX на телефоне и отсканируйте этот QR-код.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "QR-код авторизации MAX",
                modifier = Modifier.size(260.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Color.White)
                    .padding(8.dp)
            )
        } else {
            Text("Не удалось построить QR-код.", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Ожидаем подтверждение… Проверка каждые ${(pollingIntervalMs / 1000.0).let { String.format("%.1f", it) }} сек.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (expiresAt > 0L) {
            Text(
                "QR-код действителен до ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(expiresAt))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onCancel) { Text("Назад") }
    }
}

@Composable
private fun CodeScreen(
    modifier: Modifier,
    code: String,
    onCodeChange: (String) -> Unit,
    loading: Boolean,
    error: String?,
    onVerify: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Подтверждение", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Введите код, полученный от MAX.")
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Код подтверждения") },
            singleLine = true
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = onVerify, enabled = !loading && code.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Подтвердить")
        }
        TextButton(onClick = onBack) { Text("Назад") }
        ErrorText(error)
    }
}

@Composable
private fun RegisterScreen(
    modifier: Modifier,
    firstName: String,
    lastName: String,
    onFirstNameChange: (String) -> Unit,
    onLastNameChange: (String) -> Unit,
    loading: Boolean,
    error: String?,
    onRegister: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Создание профиля", style = MaterialTheme.typography.headlineMedium)
        Text("MAX запросил имя для завершения регистрации.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(firstName, onFirstNameChange, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(lastName, onLastNameChange, Modifier.fillMaxWidth(), label = { Text("Фамилия (необязательно)") }, singleLine = true)
        Spacer(Modifier.height(14.dp))
        Button(onClick = onRegister, enabled = firstName.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth()) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Продолжить")
        }
        ErrorText(error)
    }
}

@Composable
private fun PasswordScreen(
    modifier: Modifier,
    password: String,
    onPasswordChange: (String) -> Unit,
    loading: Boolean,
    error: String?,
    onSubmit: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Дополнительная защита", style = MaterialTheme.typography.headlineMedium)
        Text("Для аккаунта требуется облачный пароль MAX.")
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Пароль MAX") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = onSubmit, enabled = password.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth()) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Продолжить")
        }
        ErrorText(error)
    }
}

@Composable
private fun ChatListScreen(
    modifier: Modifier,
    state: PmexUiState,
    onOpenChat: (PmexChat) -> Unit,
    onRefresh: () -> Unit,
    onReconnect: () -> Unit,
    onOpenFolders: () -> Unit,
    onNewMessage: () -> Unit,
    onOperateChat: (PmexChat, String) -> Unit
) {
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val visibleChats = if (searchExpanded && searchQuery.isNotBlank()) {
        state.chats.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.preview.contains(searchQuery, ignoreCase = true)
        }
    } else state.chats

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ваши чаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onNewMessage) { Text("＋") }
            TextButton(onClick = onOpenFolders) { Text("Папки") }
            TextButton(onClick = onRefresh) { Text("Обновить") }
            TextButton(onClick = { searchExpanded = !searchExpanded }) {
                Text(if (searchExpanded) "Скрыть поиск" else "Поиск")
            }
        }
        if (searchExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Название чата") },
                    singleLine = true
                )
                TextButton(
                    onClick = {
                        searchExpanded = false
                        searchQuery = ""
                    }
                ) { Text("Сброс") }
            }
        }
        ErrorText(state.error, Modifier.padding(horizontal = 16.dp))
        if (visibleChats.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (state.loading || !state.authenticated) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(if (state.authenticated) "Загружаем чаты…" else state.status)
                } else if (searchExpanded && searchQuery.isNotBlank()) {
                    Text("Совпадений не найдено", style = MaterialTheme.typography.titleLarge)
                } else {
                    Text("Чатов пока нет", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Сервер MAX не вернул список переписок.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onReconnect) { Text("Переподключиться") }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(visibleChats, key = { it.id }) { chat ->
                    ChatRow(
                        chat = chat,
                        onClick = { onOpenChat(chat) },
                        onOperation = { operation -> onOperateChat(chat, operation) },
                        pinned = chat.id in state.pinnedChatIds,
                        muted = chat.id in state.mutedChatIds
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    viewerId: Long,
    onOpenProtection: () -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(58.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text("M", color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Мой профиль", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text(
                        "ID " + viewerId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            "НАСТРОЙКИ",
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenProtection),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text("◆", color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "Защита PMEX",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Защита экрана, сессии и локальных данных",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text("›", style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("О приложении", style = MaterialTheme.typography.titleMedium)
                Text(
                    "PMEX — сторонний клиент MAX. Дополнительные параметры защиты PMEX находятся в отдельном разделе выше.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Text("Выйти из аккаунта")
        }
    }
}

@Composable
private fun ContactsScreen(
    modifier: Modifier,
    contacts: List<PmexContact>,
    onRefresh: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = if (query.isBlank()) contacts else contacts.filter {
        it.name.contains(query, ignoreCase = true) ||
            it.about.contains(query, ignoreCase = true) ||
            it.id.toString().contains(query)
    }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Контакты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefresh) { Text("Обновить") }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Поиск контактов") },
            singleLine = true
        )
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (contacts.isEmpty()) "MAX пока не вернул контакты участников чатов."
                    else "Контакты не найдены.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(visible, key = { it.id }) { contact ->
                    ContactRow(contact)
                }
            }
        }
    }
}

@Composable
private fun ContactRow(contact: PmexContact) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                contact.name.trim().take(1).uppercase().ifBlank { "?" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleLarge
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(contact.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                contact.about.ifBlank { "ID ${contact.id}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CallsScreen(
    modifier: Modifier,
    calls: List<PmexCallRecord>,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Звонки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefresh, enabled = !loading) { Text("Обновить") }
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            calls.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "История звонков не найдена. Нажмите «Обновить».",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(calls, key = { it.id }) { call ->
                    CallRow(call)
                }
            }
        }
    }
}

@Composable
private fun CallRow(call: PmexCallRecord) {
    val result = when {
        call.durationMs == 0L -> when (call.hangupType.uppercase()) {
            "MISSED", "CANCELED" -> "Пропущен"
            "REJECTED" -> "Отклонён"
            else -> "Не состоялся"
        }
        else -> "Завершён · ${formatCallDuration(call.durationMs)}"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(if (call.callType.equals("VIDEO", true)) "▣" else "☎")
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                call.chatTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${if (call.outgoing) "Исходящий" else "Входящий"} · $result",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(call.time)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatCallDuration(durationMs: Long): String {
    val seconds = durationMs / 1000L
    val minutes = seconds / 60L
    return if (minutes > 0) "${minutes} мин ${seconds % 60} сек" else "${seconds} сек"
}

@Composable
private fun EmptyTabScreen(
    modifier: Modifier,
    title: String,
    description: String
) {
    Column(
        modifier = modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChatRow(
    chat: PmexChat,
    onClick: () -> Unit,
    onOperation: (String) -> Unit,
    pinned: Boolean,
    muted: Boolean
) {
    var menuExpanded by remember(chat.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(50.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                chat.title.trim().take(1).uppercase().ifBlank { "?" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleLarge
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            Modifier.weight(1f).clickable(onClick = onClick),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    chat.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (pinned) Text("⌖", color = MaterialTheme.colorScheme.primary)
                if (muted) Text("◖", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                chat.preview.ifBlank { "Нет сообщений" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (chat.unreadCount > 0) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(chat.unreadCount.coerceAtMost(99).toString(), color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) { Text("⋮") }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                if (!pinned) {
                    DropdownMenuItem(
                        text = { Text("Закрепить") },
                        onClick = { menuExpanded = false; onOperation("pin") }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Архивировать") },
                    onClick = { menuExpanded = false; onOperation("archive") }
                )
                if (!muted) {
                    DropdownMenuItem(
                        text = { Text("Отключить уведомления") },
                        onClick = { menuExpanded = false; onOperation("mute") }
                    )
                }
                if (chat.unreadCount > 0) {
                    DropdownMenuItem(
                        text = { Text("Отметить прочитанным") },
                        onClick = { menuExpanded = false; onOperation("read") }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationScreen(
    modifier: Modifier,
    state: PmexUiState,
    draft: String,
    replyTarget: PmexMessage?,
    editingMessage: PmexMessage?,
    onDraftChange: (String) -> Unit,
    onSend: (Long?) -> Unit,
    onReply: (PmexMessage) -> Unit,
    onEdit: (PmexMessage) -> Unit,
    onCancelCompose: () -> Unit,
    onReact: (PmexMessage, String) -> Unit,
    onDelete: (PmexMessage) -> Unit,
    onForward: (PmexMessage, Long) -> Unit,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onAttach: (Uri) -> Unit,
    onResolveAttachment: (PmexMessage, PmexAttachment) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onOpenStickerPicker: () -> Unit,
    onDismissIncomingCall: () -> Unit,
    onRefresh: () -> Unit
) {
    val microphonePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> if (granted) onStartRecording() }
    )
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let(onAttach) }
    )
    val listState = rememberLazyListState()
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchSubmitted by rememberSaveable { mutableStateOf(false) }
    val visibleMessages = if (searchExpanded && searchSubmitted) state.searchResults else state.messages
    LaunchedEffect(state.activeChat?.id, visibleMessages.size, searchExpanded) {
        if (visibleMessages.isNotEmpty()) listState.animateScrollToItem(visibleMessages.lastIndex)
    }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it; searchSubmitted = false },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Поиск по сообщениям") },
                    singleLine = true
                )
                TextButton(
                    onClick = {
                        searchSubmitted = searchQuery.isNotBlank()
                        onSearch(searchQuery)
                    },
                    enabled = searchQuery.isNotBlank()
                ) { Text("Найти") }
                TextButton(
                    onClick = {
                        searchExpanded = false
                        searchQuery = ""
                        searchSubmitted = false
                        onClearSearch()
                    }
                ) { Text("Закрыть") }
            } else {
                TextButton(onClick = { searchExpanded = true }) { Text("Поиск по сообщениям") }
            }
        }
        if (!state.authenticated) {
            Text(
                "Соединение восстанавливается. Отправка отключена.",
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                style = MaterialTheme.typography.labelMedium
            )
        }
        if (state.typingUserIds.isNotEmpty()) {
            Text(
                "Собеседник печатает…",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium
            )
        }
        state.incomingCall?.takeIf { it.chatId == state.activeChat?.id }?.let { call ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (call.isVideo) "Входящий видеозвонок" else "Входящий аудиозвонок",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Приём звонков через WebRTC ещё не подключён.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = onDismissIncomingCall) { Text("Скрыть") }
                }
            }
        }
        ErrorText(state.error, Modifier.padding(horizontal = 12.dp))
        if (visibleMessages.isEmpty() && state.loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (visibleMessages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (searchExpanded && searchSubmitted) "Совпадений не найдено"
                        else "Сообщений пока нет"
                    )
                    if (!searchExpanded) TextButton(onClick = onRefresh) { Text("Обновить") }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleMessages, key = {
                    if (it.id != 0L) "id:${it.id}" else "cid:${it.cid}"
                }) { message ->
                    MessageBubble(
                        message = message,
                        chats = state.chats,
                        activeChatId = state.activeChat?.id,
                        onReply = onReply,
                        onEdit = onEdit,
                        onReact = { emoji -> onReact(message, emoji) },
                        onDelete = { onDelete(message) },
                        onForward = { targetChatId -> onForward(message, targetChatId) },
                        onResolveAttachment = { attachment -> onResolveAttachment(message, attachment) }
                    )
                }
            }
        }

        if (replyTarget != null || editingMessage != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (editingMessage != null) "Редактирование сообщения" else "Ответ: ${replyTarget?.text.orEmpty()}",
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = onCancelCompose) { Text("Отмена") }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                enabled = state.authenticated && !state.isRecordingVoice
            ) {
                Text("＋", style = MaterialTheme.typography.titleLarge)
            }
            if (state.isRecordingVoice) {
                Text(
                    "Запись аудио…",
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = onCancelRecording) { Text("Отмена") }
                Button(onClick = onStopRecording) { Text("Отправить") }
            } else {
                IconButton(
                    onClick = onOpenStickerPicker,
                    enabled = state.authenticated && !state.loading
                ) {
                    Text("☺", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(
                    onClick = { microphonePermission.launch(Manifest.permission.RECORD_AUDIO) },
                    enabled = state.authenticated && !state.loading
                ) {
                    Text("●", color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text(if (editingMessage != null) "Изменить сообщение" else "Сообщение") },
                maxLines = 4,
                enabled = state.authenticated
            )
            Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSend(replyTarget?.id) },
                    enabled = state.authenticated && draft.isNotBlank() && !state.loading
                ) {
                    Text(if (editingMessage != null) "✓" else "➤")
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: PmexMessage,
    chats: List<PmexChat>,
    activeChatId: Long?,
    onReply: (PmexMessage) -> Unit,
    onEdit: (PmexMessage) -> Unit,
    onReact: (String) -> Unit,
    onDelete: () -> Unit,
    onForward: (Long) -> Unit,
    onResolveAttachment: (PmexAttachment) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    var menuExpanded by remember(message.id, message.cid) { mutableStateOf(false) }
    var forwardDialog by remember(message.id, message.cid) { mutableStateOf(false) }
    var previewUrl by remember(message.id, message.cid) { mutableStateOf<String?>(null) }
    val bubbleColor = if (message.outgoing) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.outgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (message.outgoing) 18.dp else 5.dp,
                        bottomEnd = if (message.outgoing) 5.dp else 18.dp
                    )
                )
                .background(bubbleColor)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (message.text.isNotBlank()) {
                Text(
                    message.text,
                    color = if (message.outgoing) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
            }

            message.attachments.forEach { attachment ->
                val type = attachment.type.uppercase()
                val isImage = type == "PHOTO" || type == "IMAGE"
                val isVideo = type == "VIDEO"
                val url = attachment.url

                when {
                    isImage && url != null -> {
                        AsyncImage(
                            model = url,
                            contentDescription = attachment.name ?: "Изображение",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { previewUrl = url },
                            contentScale = ContentScale.Crop
                        )
                    }
                    isImage -> {
                        TextButton(onClick = { onResolveAttachment(attachment) }) {
                            Text("Загрузить изображение")
                        }
                    }
                    type == "STICKER" && url != null -> {
                        AsyncImage(
                            model = url,
                            contentDescription = "Стикер",
                            modifier = Modifier.size(150.dp).clickable { previewUrl = url },
                            contentScale = ContentScale.Fit
                        )
                    }
                    isVideo -> {
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                .clickable {
                                    if (url != null) runCatching { uriHandler.openUri(url) }
                                    else onResolveAttachment(attachment)
                                }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (url != null && url.startsWith("https://")) {
                                AsyncImage(
                                    model = url,
                                    contentDescription = "Предпросмотр видео",
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Text("▶ Видео", style = MaterialTheme.typography.titleSmall)
                            attachment.name?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    type == "AUDIO" || type == "VOICE" -> {
                        AudioAttachmentPlayer(
                            attachment = attachment,
                            onResolve = { onResolveAttachment(attachment) }
                        )
                    }
                    type == "CALL" -> {
                        Text(
                            "☎ Звонок · ${attachment.durationMs.takeIf { it > 0L }?.let(::formatCallDuration) ?: "без ответа"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    else -> {
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                .clickable {
                                    if (url != null) runCatching { uriHandler.openUri(url) }
                                    else onResolveAttachment(attachment)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📎", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    attachment.name ?: when (type) {
                                        "FILE" -> "Файл"
                                        "LINK" -> "Ссылка"
                                        else -> type
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (attachment.size > 0L) {
                                    Text(
                                        formatAttachmentSize(attachment.size),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (url != null) Text("Открыть", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            if (message.reactions.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    message.reactions.forEach { reaction ->
                        Surface(
                            shape = CircleShape,
                            color = if (message.myReaction == reaction.emoji)
                                MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                        ) {
                            Text(
                                "${reaction.emoji} ${reaction.count}",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            if (message.edited) {
                Text(
                    "Изменено",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (message.pending) {
                Text(
                    "Отправляется",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) { Text("⋮") }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                if (message.id > 0L) {
                    DropdownMenuItem(
                        text = { Text("Ответить") },
                        onClick = { menuExpanded = false; onReply(message) }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Копировать") },
                    onClick = {
                        clipboard.setText(AnnotatedString(message.text))
                        menuExpanded = false
                    }
                )
                if (message.outgoing && message.id > 0L) {
                    DropdownMenuItem(
                        text = { Text("Редактировать") },
                        onClick = { menuExpanded = false; onEdit(message) }
                    )
                }
                if (message.id > 0L) {
                    DropdownMenuItem(
                        text = { Text("Переслать") },
                        onClick = { menuExpanded = false; forwardDialog = true }
                    )
                    DropdownMenuItem(
                        text = { Text("👍 Реакция") },
                        onClick = { menuExpanded = false; onReact("👍") }
                    )
                    DropdownMenuItem(
                        text = { Text("❤️ Реакция") },
                        onClick = { menuExpanded = false; onReact("❤️") }
                    )
                    DropdownMenuItem(
                        text = { Text("😂 Реакция") },
                        onClick = { menuExpanded = false; onReact("😂") }
                    )
                    DropdownMenuItem(
                        text = { Text("Удалить у меня") },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Удалить черновик") },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }

    if (previewUrl != null) {
        Dialog(onDismissRequest = { previewUrl = null }) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(0.9f)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = previewUrl,
                    contentDescription = "Изображение",
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }

    if (forwardDialog) {
        AlertDialog(
            onDismissRequest = { forwardDialog = false },
            title = { Text("Переслать в чат") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    chats.filter { it.id != activeChatId }.take(12).forEach { chat ->
                        TextButton(
                            onClick = {
                                forwardDialog = false
                                onForward(chat.id)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (chats.none { it.id != activeChatId }) {
                        Text("Нет других чатов для пересылки.")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardDialog = false }) { Text("Закрыть") }
            }
        )
    }
}

private fun formatAttachmentSize(size: Long): String = when {
    size >= 1024L * 1024L -> "${"%.1f".format(size / (1024.0 * 1024.0))} МБ"
    size >= 1024L -> "${(size / 1024L)} КБ"
    else -> "$size Б"
}

@Composable
private fun AudioAttachmentPlayer(
    attachment: PmexAttachment,
    onResolve: () -> Unit
) {
    val context = LocalContext.current
    val url = attachment.url
    var prepared by remember(url) { mutableStateOf(false) }
    var playing by remember(url) { mutableStateOf(false) }
    var playerError by remember(url) { mutableStateOf<String?>(null) }
    val player = remember(url) { MediaPlayer() }

    DisposableEffect(player, url) {
        player.setOnPreparedListener {
            prepared = true
            playerError = null
            it.start()
            playing = true
        }
        player.setOnCompletionListener {
            playing = false
            runCatching { it.seekTo(0) }
        }
        player.setOnErrorListener { _, _, _ ->
            playing = false
            playerError = "Не удалось воспроизвести аудио."
            true
        }
        onDispose {
            runCatching { player.reset() }
            runCatching { player.release() }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (url == null) {
                        onResolve()
                    } else if (playing) {
                        runCatching { player.pause() }
                        playing = false
                    } else if (prepared) {
                        runCatching { player.start() }
                        playing = true
                    } else {
                        runCatching {
                            player.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            player.setDataSource(url)
                            player.prepareAsync()
                        }.onFailure {
                            playerError = it.message ?: "Не удалось открыть аудио."
                        }
                    }
                }
            ) {
                Text(
                    when {
                        url == null -> "Загрузить"
                        playing -> "Пауза"
                        prepared -> "Продолжить"
                        else -> "Слушать"
                    }
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Аудиосообщение", style = MaterialTheme.typography.titleSmall)
                Text(
                    formatCallDuration(attachment.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                playerError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

@Composable
private fun PrivacyScreen(
    modifier: Modifier,
    blockScreenshots: Boolean,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    onLogout: () -> Unit,
    authenticated: Boolean
) {
    Column(
        modifier = modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Блокировать скриншоты", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Скрывает окно PMEX из снимков экрана, записи экрана и списка последних приложений.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = blockScreenshots, onCheckedChange = onBlockScreenshotsChange)
            }
        }
        PrivacyInfoCard(
            "Хранение сессии",
            "Токен MAX и идентификатор аккаунта шифруются AES-GCM. Ключи находятся в Android Keystore."
        )
        PrivacyInfoCard(
            "История переписки",
            "В этой версии сообщения и список чатов хранятся только в оперативной памяти. Локальный открытый кэш не создаётся."
        )
        PrivacyInfoCard(
            "Сетевые запросы",
            "PMEX подключается к MAX по защищённому WebSocket. Рекламные SDK, аналитика, трекеры и push-регистрация не добавлены."
        )
        PrivacyInfoCard(
            "Ограничения",
            "MAX по-прежнему получает данные аккаунта и переписку. Шифрование локального токена не является сквозным шифрованием сообщений и не защищает скомпрометированную Android-систему."
        )
        if (authenticated) {
            Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Text("Выйти и удалить локальную сессию")
            }
        }
    }
}

@Composable
private fun PrivacyInfoCard(title: String, description: String) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorText(error: String?, modifier: Modifier = Modifier) {
    if (!error.isNullOrBlank()) {
        Text(
            error,
            modifier = modifier.fillMaxWidth().padding(top = 8.dp),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
