package app.pmex.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pmex.client.session.MaxSessionManager
import app.pmex.client.session.PmexChat
import app.pmex.client.session.PmexMessage
import app.pmex.client.session.PmexScreen
import app.pmex.client.session.PmexUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PMEXApp(
    session: MaxSessionManager,
    blockScreenshots: Boolean,
    onBlockScreenshotsChange: (Boolean) -> Unit
) {
    val state by session.state.collectAsStateWithLifecycle()
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = when {
                                showPrivacy -> "Приватность"
                                state.screen == PmexScreen.CONVERSATION -> state.activeChat?.title ?: "Чат"
                                else -> "PMEX"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!showPrivacy && state.screen != PmexScreen.PHONE &&
                            state.screen != PmexScreen.CODE && state.screen != PmexScreen.REGISTER &&
                            state.screen != PmexScreen.PASSWORD
                        ) {
                            Text(
                                text = state.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (showPrivacy || state.screen == PmexScreen.CONVERSATION) {
                        IconButton(onClick = {
                            if (showPrivacy) showPrivacy = false else session.backToChats()
                        }) {
                            Text("←", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                },
                actions = {
                    if (!showPrivacy) {
                        TextButton(onClick = { showPrivacy = true }) { Text("Защита") }
                    }
                    if (state.authenticated && !showPrivacy) {
                        TextButton(onClick = session::logout) { Text("Выйти") }
                    }
                }
            )
        }
    ) { padding ->
        when {
            showPrivacy -> PrivacyScreen(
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
                onRetry = session::retryConnection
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
            state.screen == PmexScreen.CONVERSATION -> ConversationScreen(
                modifier = Modifier.padding(padding),
                state = state,
                draft = draft,
                onDraftChange = { draft = it },
                onSend = {
                    session.sendText(draft)
                    draft = ""
                },
                onRefresh = session::retryConnection
            )
            else -> ChatListScreen(
                modifier = Modifier.padding(padding),
                state = state,
                onOpenChat = session::openChat,
                onRefresh = session::refreshChats,
                onReconnect = session::retryConnection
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
    onRetry: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text("PMEX", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Клиент MAX с упором на локальную приватность",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Вход в MAX", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Введите номер телефона, привязанный к аккаунту MAX.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = onPhoneChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Номер телефона") },
                    placeholder = { Text("+7…") },
                    singleLine = true
                )
                Button(
                    onClick = onRequestCode,
                    enabled = connected && !loading && phone.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Получить код")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(
                        if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    ))
                    Spacer(Modifier.width(8.dp))
                    Text(status, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    if (!connected) TextButton(onClick = onRetry) { Text("Повторить") }
                }
                ErrorText(error)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "PMEX не является официальным приложением MAX. Для работы используется соединение с серверами MAX; локальное шифрование не скрывает данные от самого сервиса.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
    onReconnect: () -> Unit
) {
    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ваши чаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefresh) { Text("Обновить") }
        }
        ErrorText(state.error, Modifier.padding(horizontal = 16.dp))
        if (state.chats.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (state.loading || !state.authenticated) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(if (state.authenticated) "Загружаем чаты…" else state.status)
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
                items(state.chats, key = { it.id }) { chat ->
                    ChatRow(chat = chat, onClick = { onOpenChat(chat) })
                }
            }
        }
    }
}

@Composable
private fun ChatRow(chat: PmexChat, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(50.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                chat.title.trim().take(1).uppercase().ifBlank { "?" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleLarge
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(chat.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    }
}

@Composable
private fun ConversationScreen(
    modifier: Modifier,
    state: PmexUiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onRefresh: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.activeChat?.id, state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    Column(modifier.fillMaxSize()) {
        if (!state.authenticated) {
            Text(
                "Соединение восстанавливается. Отправка отключена.",
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                style = MaterialTheme.typography.labelMedium
            )
        }
        ErrorText(state.error, Modifier.padding(horizontal = 12.dp))
        if (state.messages.isEmpty() && state.loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Сообщений пока нет")
                    TextButton(onClick = onRefresh) { Text("Обновить") }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.messages, key = {
                    if (it.id != 0L) "id:${it.id}" else "cid:${it.cid}"
                }) { message ->
                    MessageBubble(message)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Сообщение") },
                maxLines = 4,
                enabled = state.authenticated
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onSend,
                enabled = state.authenticated && draft.isNotBlank()
            ) {
                Text("➤")
            }
        }
    }
}

@Composable
private fun MessageBubble(message: PmexMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.outgoing) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (message.outgoing) 18.dp else 5.dp,
                        bottomEnd = if (message.outgoing) 5.dp else 18.dp
                    )
                )
                .background(
                    if (message.outgoing) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                message.text,
                color = if (message.outgoing) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
            if (message.pending) {
                Text(
                    "Отправляется",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
