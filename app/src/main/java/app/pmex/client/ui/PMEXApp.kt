package app.pmex.client.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.platform.LocalClipboardManager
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
import java.text.DateFormat
import java.util.Date
import com.freemax.api.protocol.NetworkAuditEntry
import app.pmex.client.session.MaxSessionManager
import app.pmex.client.session.PmexChat
import app.pmex.client.session.PmexContact
import app.pmex.client.session.PmexCallRecord
import app.pmex.client.session.PmexMessage
import app.pmex.client.session.PmexScreen
import app.pmex.client.session.PmexUiState

private enum class MainTab(val label: String, val marker: String) {
    CONTACTS("Контакты", "●"),
    CALLS("Звонки", "☎"),
    CHATS("Чаты", "▣"),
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
    val networkAudit by session.networkAudit.collectAsStateWithLifecycle()
    var showProtection by rememberSaveable { mutableStateOf(false) }
    var showNetworkAudit by rememberSaveable { mutableStateOf(false) }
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
            if (state.authenticated || state.screen == PmexScreen.CONVERSATION || showProtection || showNetworkAudit) {
                TopAppBar(
                    title = {
                        Text(
                            text = when {
                                showNetworkAudit -> "Сетевой аудит"
                                showProtection -> "Защита"
                                state.screen == PmexScreen.CONVERSATION -> state.activeChat?.title ?: "Чат"
                                selectedTab == MainTab.CONTACTS -> "Контакты"
                                selectedTab == MainTab.CALLS -> "Звонки"
                                selectedTab == MainTab.SETTINGS -> "Настройки"
                                else -> "Чаты"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (showProtection || showNetworkAudit || state.screen == PmexScreen.CONVERSATION) {
                            IconButton(onClick = {
                                when {
                                    showNetworkAudit -> showNetworkAudit = false
                                    showProtection -> showProtection = false
                                    else -> session.backToChats()
                                }
                            }) {
                                Text("‹", style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (state.authenticated && state.screen != PmexScreen.CONVERSATION && !showProtection && !showNetworkAudit) {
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
            showNetworkAudit -> NetworkAuditScreen(
                modifier = Modifier.padding(padding),
                events = networkAudit,
                onClear = session::clearNetworkAudit
            )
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
                replyTarget = replyTarget,
                editingMessage = editingMessage,
                onDraftChange = { draft = it },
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
                onRefresh = session::retryConnection
            )
            selectedTab == MainTab.SETTINGS -> SettingsScreen(
                modifier = Modifier.padding(padding),
                viewerId = state.viewerId,
                onOpenProtection = { showProtection = true },
                onOpenNetworkAudit = { showNetworkAudit = true },
                networkAuditCount = networkAudit.size,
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
                    ChatRow(chat = chat, onClick = { onOpenChat(chat) })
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
    onOpenNetworkAudit: () -> Unit,
    networkAuditCount: Int,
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

        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenNetworkAudit),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text("↗", color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Сетевой аудит", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text(
                        "Куда PMEX подключается и какие поля отправляет",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$networkAuditCount", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text("событий", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(4.dp))
                Text("›", style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onRefresh: () -> Unit
) {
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
                        onForward = { targetChatId -> onForward(message, targetChatId) }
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
                enabled = state.authenticated
            ) {
                Text("＋", style = MaterialTheme.typography.titleLarge)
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
                enabled = state.authenticated && draft.isNotBlank()
            ) {
                Text(if (editingMessage != null) "✓" else "➤")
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
    onForward: (Long) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var menuExpanded by remember(message.id, message.cid) { mutableStateOf(false) }
    var forwardDialog by remember(message.id, message.cid) { mutableStateOf(false) }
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
private fun NetworkAuditScreen(
    modifier: Modifier,
    events: List<NetworkAuditEntry>,
    onClear: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Локальный журнал запросов",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Показывает сетевые операции, которые PMEX передал своему сетевому слою: домен, протокол, команду, поля и объём.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Значения токенов, паролей, сообщений и файлов не сохраняются. Для WSS/TLS содержимое зашифровано и здесь не расшифровывается. «В очереди» означает принятие OkHttp, а не подтверждение сервера.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Журнал хранится только в памяти, максимум 200 событий. Это не перехватчик трафика других приложений или всей системы.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "События: ${events.size}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall
                )
                TextButton(onClick = onClear, enabled = events.isNotEmpty()) {
                    Text("Очистить")
                }
            }
        }
        if (events.isEmpty()) {
            item {
                Card {
                    Text(
                        "Пока запросов нет. Подключись к MAX или выполни действие в чате — новые исходящие операции появятся здесь.",
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(events.asReversed(), key = { it.id }) { event ->
            NetworkAuditEventCard(event)
        }
    }
}

@Composable
private fun NetworkAuditEventCard(event: NetworkAuditEntry) {
    val failed = event.outcome.startsWith("Ошибка", ignoreCase = true) ||
        event.outcome.contains("отклонила", ignoreCase = true) ||
        event.outcome.startsWith("Не отправлено", ignoreCase = true)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    event.host,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(event.timestampMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "${event.transport} · ${event.method} · ${event.path}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                auditOperationLabel(event),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                "${if (event.transport == "WSS") "Кадр" else "Тело POST"}: ${formatAuditBytes(event.byteCount)} · ${event.outcome}${event.responseCode?.let { " · HTTP $it" } ?: ""}",
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            if (event.fieldNames.isNotEmpty()) {
                Text(
                    "Что передано",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    event.fieldNames.take(12).joinToString(" · ") { auditFieldLabel(it) } +
                        if (event.fieldNames.size > 12) " · ещё ${event.fieldNames.size - 12}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Значения полей скрыты и не записываются.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun auditOperationLabel(event: NetworkAuditEntry): String {
    if (event.operation == "WSS handshake") return "Установка защищённого WebSocket-соединения"
    if (event.operation == "ACK") return "Служебное подтверждение сервера · opcode ${event.opcode}"
    if (event.operation == "Загрузка файла") return "Загрузка файла на сервер MAX · HTTP POST"
    return when (event.opcode) {
        6 -> "Авторизация / LOGIN"
        17 -> "Запрос кода входа"
        18 -> "Проверка кода"
        19 -> "Синхронизация авторизованной сессии"
        23 -> "Регистрация профиля"
        48 -> "Загрузка списка чатов"
        49 -> "Загрузка истории сообщений"
        58 -> "Открытие чата"
        64 -> "Отправка сообщения"
        66 -> "Удаление сообщений"
        67 -> "Редактирование сообщения"
        73 -> "Поиск по сообщениям"
        74 -> "Отметка прочтения"
        79 -> "История звонков"
        87 -> "Запрос ссылки для загрузки файла"
        else -> "Команда MAX · opcode ${event.opcode ?: "—"}"
    }
}

private fun auditFieldLabel(path: String): String {
    return when (path.substringAfterLast('.').removeSuffix("[]").lowercase()) {
        "token" -> "токен (значение скрыто)"
        "password" -> "пароль (значение скрыто)"
        "code", "verifycode" -> "код подтверждения (значение скрыто)"
        "phone" -> "номер телефона (значение скрыто)"
        "text" -> "текст сообщения (значение скрыто)"
        "query" -> "поисковый запрос (значение скрыто)"
        "chatid" -> "ID чата"
        "messageid", "messageids" -> "ID сообщения"
        "viewerid" -> "ID аккаунта"
        "deviceid" -> "ID установки"
        "useragent" -> "профиль клиента"
        "devicename" -> "название устройства"
        "osversion" -> "версия ОС (обобщённая)"
        "timezone" -> "часовой пояс"
        "locale", "devicelocale" -> "язык"
        "filename" -> "имя файла"
        "file" -> "содержимое файла"
        "contenttype" -> "тип содержимого"
        "size" -> "размер файла/вложения"
        "firstname" -> "имя"
        "lastname" -> "фамилия"
        "message" -> "объект сообщения"
        "attaches" -> "вложения"
        "elements" -> "элементы сообщения"
        else -> path
    }
}

private fun formatAuditBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes Б"
    bytes < 1024L * 1024L -> "${bytes / 1024L} КБ"
    else -> "${bytes / (1024L * 1024L)} МБ"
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
