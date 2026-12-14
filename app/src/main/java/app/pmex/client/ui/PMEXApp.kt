package app.pmex.client.ui

import app.pmex.client.session.PacketTestStatus

import java.util.Locale

import java.time.format.DateTimeFormatter

import java.time.ZoneId

import java.time.LocalDate

import java.time.Instant

import androidx.compose.ui.unit.sp

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.platform.LocalContext

import androidx.compose.material3.TopAppBarDefaults

import androidx.compose.material3.NavigationBarItemDefaults

import androidx.compose.material.icons.outlined.Send

import androidx.compose.material.icons.outlined.Security

import androidx.compose.material.icons.outlined.Search

import androidx.compose.material.icons.outlined.Refresh

import androidx.compose.material.icons.outlined.Contacts

import androidx.compose.material.icons.outlined.Close

import androidx.compose.material.icons.outlined.ChevronRight

import androidx.compose.material.icons.outlined.ChatBubbleOutline

import androidx.compose.material.icons.outlined.Call

import androidx.compose.material.icons.outlined.ArrowBack

import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings

import androidx.compose.material.icons.Icons

import android.provider.Settings

import android.os.Build

import android.net.Uri

import android.content.pm.PackageManager

import android.content.Intent

import android.content.Context

import android.Manifest

import android.webkit.CookieManager

import org.json.JSONObject

import androidx.compose.ui.viewinterop.AndroidView

import android.webkit.WebResourceRequest

import android.webkit.WebViewClient

import android.webkit.WebView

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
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
import app.pmex.client.session.MaxSessionManager
import app.pmex.client.session.PmexChat
import app.pmex.client.session.PmexContact
import app.pmex.client.session.PmexCall
import app.pmex.client.session.PmexFolder
import app.pmex.client.session.PmexMessage
import app.pmex.client.session.PmexScreen
import app.pmex.client.session.PmexUiState

private enum class MainTab { CONTACTS, CALLS, CHATS, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PMEXApp(
    session: MaxSessionManager,
    blockScreenshots: Boolean,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    minimizeDeviceInfo: Boolean,
    onMinimizeDeviceInfoChange: (Boolean) -> Unit
) {
    val state by session.state.collectAsStateWithLifecycle()
    var showProtection by rememberSaveable { mutableStateOf(false) }
    var showDataPrivacy by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.CHATS) }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    var chatSearchOpen by rememberSaveable { mutableStateOf(false) }
    var chatQuery by rememberSaveable { mutableStateOf("") }
    var selectedFolderId by rememberSaveable { mutableStateOf("all.chat.folder") }
    var contactQuery by rememberSaveable { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (state.authenticated || state.screen == PmexScreen.CONVERSATION ||
                showProtection || showDataPrivacy
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = when {
                                showProtection -> "Защита PMEX"
                                showDataPrivacy -> "Конфиденциальность"
                                state.screen == PmexScreen.CONVERSATION -> state.activeChat?.title ?: "Чат"
                                selectedTab == MainTab.CONTACTS -> "Контакты"
                                selectedTab == MainTab.CALLS -> "Звонки"
                                selectedTab == MainTab.SETTINGS -> "Настройки"
                                else -> "Чаты"
                            },
                            fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (showProtection || showDataPrivacy || state.screen == PmexScreen.CONVERSATION) {
                            IconButton(onClick = {
                                when {
                                    showProtection -> showProtection = false
                                    showDataPrivacy -> showDataPrivacy = false
                                    else -> session.backToChats()
                                }
                            }) {
                                Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад")
                            }
                        }
                    },
                    actions = {
                        if (!showProtection && !showDataPrivacy &&
                            state.screen != PmexScreen.CONVERSATION && selectedTab == MainTab.CALLS
                        ) {
                            IconButton(onClick = { session.loadCallHistory(force = true) }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Обновить")
                            }
                        }
                        if (!showProtection && !showDataPrivacy &&
                            state.screen != PmexScreen.CONVERSATION && selectedTab == MainTab.CHATS
                        ) {
                            IconButton(onClick = {
                                chatSearchOpen = !chatSearchOpen
                                if (!chatSearchOpen) chatQuery = ""
                            }) {
                                Icon(if (chatSearchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                                    contentDescription = "Поиск")
                            }
                            IconButton(onClick = {
                                selectedTab = MainTab.CONTACTS
                                session.loadContacts()
                            }) {
                                Icon(Icons.Outlined.Add, contentDescription = "Новый чат")
                            }
                            IconButton(onClick = session::refreshChats) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Обновить")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        },
        bottomBar = {
            if (state.authenticated && state.screen != PmexScreen.CONVERSATION &&
                !showProtection && !showDataPrivacy
            ) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    MainTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            MainTab.CONTACTS -> Icons.Outlined.Contacts
                            MainTab.CALLS -> Icons.Outlined.Call
                            MainTab.CHATS -> Icons.Outlined.ChatBubbleOutline
                            MainTab.SETTINGS -> Icons.Outlined.Settings
                        }
                        val label = when (tab) {
                            MainTab.CONTACTS -> "Контакты"
                            MainTab.CALLS -> "Звонки"
                            MainTab.CHATS -> "Чаты"
                            MainTab.SETTINGS -> "Настройки"
                        }
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                chatSearchOpen = false
                                chatQuery = ""
                                when (tab) {
                                    MainTab.CONTACTS -> session.loadContacts()
                                    MainTab.CALLS -> session.loadCallHistory()
                                    else -> Unit
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        when {
            showProtection -> PrivacyScreen(
                modifier = Modifier.padding(padding), blockScreenshots = blockScreenshots,
                onBlockScreenshotsChange = onBlockScreenshotsChange,
                onLogout = session::logout, authenticated = state.authenticated
            )
            showDataPrivacy -> DataPrivacyScreen(
                modifier = Modifier.padding(padding), state = state,
                minimizeDeviceInfo = minimizeDeviceInfo,
                onMinimizeDeviceInfoChange = onMinimizeDeviceInfoChange,
                onRunPacketTest = session::runPacketTest
            )
            state.screen == PmexScreen.CAPTCHA -> CaptchaScreen(
                modifier = Modifier.padding(padding), link = state.captchaLink.orEmpty(),
                onToken = session::submitCaptchaToken, onBack = session::cancelCaptcha
            )
            state.screen == PmexScreen.PHONE -> PhoneScreen(
                modifier = Modifier.padding(padding), phone = phone,
                onPhoneChange = { phone = it }, status = state.status,
                connected = state.connected, loading = state.loading, error = state.error,
                onRequestCode = { session.requestCode(phone) }, onRetry = session::retryConnection
            )
            state.screen == PmexScreen.CODE -> CodeScreen(
                modifier = Modifier.padding(padding), code = code,
                onCodeChange = { code = it }, loading = state.loading, error = state.error,
                onVerify = { session.verifyCode(code) }, onBack = { code = ""; session.backToPhone() }
            )
            state.screen == PmexScreen.REGISTER -> RegisterScreen(
                modifier = Modifier.padding(padding), firstName = firstName, lastName = lastName,
                onFirstNameChange = { firstName = it }, onLastNameChange = { lastName = it },
                loading = state.loading, error = state.error,
                onRegister = { session.register(firstName, lastName) }
            )
            state.screen == PmexScreen.PASSWORD -> PasswordScreen(
                modifier = Modifier.padding(padding), password = password,
                onPasswordChange = { password = it }, loading = state.loading,
                error = state.error, onSubmit = { session.submitPassword(password) }
            )
            state.screen == PmexScreen.CONVERSATION -> ConversationScreen(
                modifier = Modifier.padding(padding), state = state, draft = draft,
                onDraftChange = { draft = it },
                onSend = { session.sendText(draft); draft = "" },
                onRefresh = session::retryConnection
            )
            selectedTab == MainTab.SETTINGS -> SettingsScreen(
                modifier = Modifier.padding(padding), viewerId = state.viewerId, viewerName = state.viewerName,
                onOpenProtection = { showProtection = true },
                onOpenDataPrivacy = { showDataPrivacy = true },
                onLogout = session::logout
            )
            selectedTab == MainTab.CONTACTS -> ContactsScreen(
                modifier = Modifier.padding(padding), state = state,
                query = contactQuery, onQueryChange = { contactQuery = it },
                onOpenChat = session::openChat, onRefresh = { session.loadContacts(force = true) }
            )
            selectedTab == MainTab.CALLS -> CallsScreen(
                modifier = Modifier.padding(padding), state = state,
                onRefresh = { session.loadCallHistory(force = true) },
                onOpenCall = { call -> state.chats.firstOrNull { it.id == call.chatId }?.let(session::openChat) }
            )
            else -> ChatListScreen(
                modifier = Modifier.padding(padding), state = state,
                searchOpen = chatSearchOpen, query = chatQuery, selectedFolderId = selectedFolderId,
                onQueryChange = { chatQuery = it }, onFolderChange = { selectedFolderId = it },
                onOpenChat = session::openChat, onReconnect = session::retryConnection
            )
        }
    }
}

@Composable
private fun CaptchaScreen(
    modifier: Modifier,
    link: String,
    onToken: (String) -> Unit,
    onBack: () -> Unit
) {
    var pageError by remember(link) { mutableStateOf<String?>(null) }
    Column(modifier = modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Проверка MAX", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("Назад") }
        }
        Text("Пройдите проверку безопасности. После успешного завершения PMEX повторит запрос SMS-кода.",
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (pageError != null) {
            ErrorText(pageError, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text("Назад и запросить новую проверку")
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val uri = request.url
                            if (uri.scheme == "pmexcaptcha" && uri.host == "success") {
                                val token = uri.getQueryParameter("token")
                                if (!token.isNullOrBlank()) onToken(token)
                                else pageError = "VK ID не вернул токен проверки."
                                return true
                            }
                            if (uri.scheme == "pmexcaptcha" && uri.host == "error") {
                                pageError = uri.getQueryParameter("message")
                                    ?: "Не удалось загрузить проверку. Вернитесь назад и запросите её заново."
                                return true
                            }
                            return false
                        }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest,
                            error: android.webkit.WebResourceError) {
                            if (request.isForMainFrame) pageError =
                                "Не удалось загрузить проверку. Проверьте интернет и попробуйте ещё раз."
                        }
                    }
                    val quotedLink = JSONObject.quote(link)
                    val html = """
                        <!doctype html><html lang="ru"><head>
                        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
                        <meta charset="utf-8"><style>
                        html,body{margin:0;padding:12px;background:#fff;color:#111;font-family:Arial,sans-serif}
                        #captcha{width:100%;min-height:220px}#status{font-size:14px;color:#555;padding:12px}
                        </style></head><body>
                        <div id="status">Загрузка проверки безопасности…</div><div id="captcha"></div>
                        <script type="module">
                          const status = document.getElementById('status');
                          const reportError = (message) => {
                            status.textContent = message;
                            window.location.href = 'pmexcaptcha://error?message=' + encodeURIComponent(message);
                          };
                          try {
                            const { CaptchaWidget } = await import('https://esm.sh/@vkid/captcha@2.0.0');
                            const widget = new CaptchaWidget();
                            widget.on('captcha: success', ({ token }) => {
                              status.textContent = 'Проверка пройдена. Возвращаемся в PMEX…';
                              window.location.href = 'pmexcaptcha://success?token=' + encodeURIComponent(token);
                            });
                            widget.on('captcha: token expired', () => {
                              reportError('Срок проверки истёк. Вернитесь назад и запросите новую проверку.');
                            });
                            await widget.render({ link: $quotedLink, container: '#captcha', lang: 'ru' });
                            status.textContent = 'Подтвердите, что вы не робот.';
                          } catch (error) {
                            reportError('Не удалось загрузить проверку. Проверьте интернет, вернитесь назад и запросите CAPTCHA заново.');
                          }
                        </script></body></html>
                    """.trimIndent()
                    loadDataWithBaseURL("https://web.max.ru/", html, "text/html", "UTF-8", null)
                }
            },
            update = { }
        )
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
    modifier: Modifier, state: PmexUiState, searchOpen: Boolean, query: String, selectedFolderId: String,
    onQueryChange: (String) -> Unit, onFolderChange: (String) -> Unit,
    onOpenChat: (PmexChat) -> Unit, onReconnect: () -> Unit
) {
    val folders = remember(state.folders) {
        state.folders.ifEmpty {
            listOf(
                PmexFolder("all.chat.folder", "Все"),
                PmexFolder("local.unread", "Новые", listOf(0)),
                PmexFolder("chat.channel.folder", "Каналы", listOf(2))
            )
        }
    }
    val activeFolder = folders.firstOrNull { it.id == selectedFolderId } ?: folders.first()
    val filteredChats = remember(state.chats, query, activeFolder) {
        state.chats.filter { chat ->
            val matchesQuery = query.isBlank() || chat.title.contains(query, ignoreCase = true) ||
                chat.preview.contains(query, ignoreCase = true)
            matchesQuery && activeFolder.contains(chat)
        }
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (searchOpen) {
            OutlinedTextField(
                value = query, onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Поиск по чатам") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true, shape = RoundedCornerShape(26.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            folders.forEach { folder ->
                FilterChip(
                    selected = activeFolder.id == folder.id,
                    onClick = { onFolderChange(folder.id) },
                    label = { Text(folder.title) }
                )
            }
        }
        ErrorText(state.error, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        when {
            filteredChats.isEmpty() && (state.loading || !state.authenticated) -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(14.dp))
                        Text(if (state.authenticated) "Загружаем чаты…" else state.status,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            filteredChats.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)) {
                        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(18.dp))
                        Text(if (query.isNotBlank()) "Ничего не найдено" else "Пока нет чатов",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(if (query.isNotBlank()) "Попробуйте изменить поисковый запрос."
                            else "Когда появятся переписки, они будут отображаться здесь.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                        if (query.isBlank() && state.authenticated) {
                            Spacer(Modifier.height(12.dp))
                            TextButton(onClick = onReconnect) { Text("Переподключиться") }
                        }
                    }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(filteredChats, key = { it.id }) { chat ->
                    ChatRow(chat, onClick = { onOpenChat(chat) })
                    Spacer(Modifier.padding(start = 82.dp, end = 16.dp)
                        .fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
    }
}

@Composable
private fun ContactsScreen(
    modifier: Modifier, state: PmexUiState, query: String,
    onQueryChange: (String) -> Unit, onOpenChat: (PmexChat) -> Unit, onRefresh: () -> Unit
) {
    val contactsById = remember(state.contacts) { state.contacts.associateBy { it.id } }
    val dialogs = remember(state.chats, state.contacts, query) {
        state.chats.filter { it.isDialog }.filter { chat ->
            val contact = contactsById[chat.peerId]
            val name = contact?.name ?: chat.title
            query.isBlank() || name.contains(query, ignoreCase = true) ||
                contact?.about?.contains(query, ignoreCase = true) == true
        }
    }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Поиск контактов") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true, shape = RoundedCornerShape(26.dp)
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Контакты из ваших диалогов", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Обновить контакты")
            }
        }
        when {
            state.contactsLoading && dialogs.isEmpty() -> Box(
                Modifier.fillMaxSize(), contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            dialogs.isEmpty() -> EmptyTabScreen(
                modifier = Modifier.weight(1f), icon = Icons.Outlined.Contacts,
                title = if (query.isBlank()) "Контактов пока нет" else "Ничего не найдено",
                description = "PMEX показывает только собеседников из ваших чатов и не читает телефонную книгу Android."
            )
            else -> LazyColumn(Modifier.weight(1f)) {
                items(dialogs, key = { it.id }) { chat ->
                    val contact = contactsById[chat.peerId]
                    ContactRow(
                        name = contact?.name ?: chat.title,
                        subtitle = contact?.about?.ifBlank { chat.preview } ?: chat.preview,
                        onClick = { onOpenChat(chat) }
                    )
                    Spacer(Modifier.padding(start = 82.dp, end = 16.dp).fillMaxWidth()
                        .height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
    }
}

@Composable
private fun ContactRow(name: String, subtitle: String, onClick: () -> Unit) {
    val color = chatAvatarPalette[Math.floorMod(name.hashCode(), chatAvatarPalette.size)]
    val initials = name.trim().split(Regex("\\s+")).mapNotNull { it.firstOrNull()?.toString() }
        .take(2).joinToString("").uppercase(Locale.getDefault()).ifBlank { "?" }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Text(initials, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(subtitle.ifBlank { "Профиль MAX" }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CallsScreen(
    modifier: Modifier, state: PmexUiState, onRefresh: () -> Unit, onOpenCall: (PmexCall) -> Unit
) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Недавние звонки", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Обновить историю звонков")
            }
        }
        when {
            state.callsLoading && state.calls.isEmpty() -> Box(
                Modifier.fillMaxSize(), contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            state.calls.isEmpty() -> EmptyTabScreen(
                modifier = Modifier.weight(1f), icon = Icons.Outlined.Call,
                title = "История звонков пуста",
                description = "История загружается из недавних личных диалогов. PMEX пока не создаёт и не принимает звонки."
            )
            else -> LazyColumn(Modifier.weight(1f)) {
                items(state.calls, key = { it.id }) { call ->
                    CallRow(call, onClick = { onOpenCall(call) })
                    Spacer(Modifier.padding(start = 82.dp, end = 16.dp).fillMaxWidth()
                        .height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
    }
}

@Composable
private fun CallRow(call: PmexCall, onClick: () -> Unit) {
    val color = if (call.missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Call, contentDescription = null, tint = color)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(call.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    call.missed -> "Пропущенный или отменённый ${if (call.video) "видеозвонок" else "звонок"}"
                    call.incoming -> "Входящий ${if (call.video) "видеозвонок" else "звонок"} · ${formatCallDuration(call.durationMs)}"
                    else -> "Исходящий ${if (call.video) "видеозвонок" else "звонок"} · ${formatCallDuration(call.durationMs)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (call.missed) color else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(formatChatTimestamp(call.time), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatCallDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return if (minutes > 0L) "%d:%02d".format(Locale.ROOT, minutes, seconds)
    else "%d с".format(Locale.ROOT, seconds)
}

@Composable
private fun SettingsScreen(
    modifier: Modifier, viewerId: Long, viewerName: String,
    onOpenProtection: () -> Unit, onOpenDataPrivacy: () -> Unit, onLogout: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center) {
                Text(viewerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(viewerName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("ID " + viewerId, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("БЕЗОПАСНОСТЬ И ПРИВАТНОСТЬ", modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Card(modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            ProfileMenuRow(Icons.Outlined.Security, "Защита PMEX",
                "Сессия, снимки экрана и локальные данные", onOpenProtection)
            Spacer(Modifier.padding(start = 56.dp, end = 16.dp).fillMaxWidth()
                .height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))
            ProfileMenuRow(Icons.Outlined.AccountCircle, "Конфиденциальность и данные",
                "Проверка пакетов и сведения об устройстве", onOpenDataPrivacy)
        }
        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String, subtitle: String, onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun EmptyTabScreen(
    modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String, description: String
) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(18.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private val chatAvatarPalette = listOf(
    Color(0xFF4D8FD8), Color(0xFF3D9A83), Color(0xFFB77C56),
    Color(0xFF8975C5), Color(0xFFB76578), Color(0xFF63869B)
)

@Composable
private fun ChatRow(chat: PmexChat, onClick: () -> Unit) {
    val avatarColor = chatAvatarPalette[Math.floorMod(chat.title.hashCode(), chatAvatarPalette.size)]
    val initials = chat.title.trim().split(Regex("\\s+"))
        .mapNotNull { it.firstOrNull()?.toString() }
        .take(2).joinToString("").uppercase(Locale.getDefault()).ifBlank { "?" }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(avatarColor),
            contentAlignment = Alignment.Center) {
            Text(initials, color = Color.White, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(chat.title, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (chat.unreadCount > 0) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
                Text(formatChatTimestamp(chat.lastEventTime), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(chat.preview.ifBlank { "Нет сообщений" }, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                if (chat.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 7.dp, vertical = 3.dp)) {
                        Text(chat.unreadCount.coerceAtMost(99).toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun formatChatTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val millis = if (timestamp < 100_000_000_000L) timestamp * 1000L else timestamp
    val dateTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val today = LocalDate.now(ZoneId.systemDefault())
    return when (dateTime.toLocalDate()) {
        today -> dateTime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
        today.minusDays(1) -> "вчера"
        else -> dateTime.format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
    }
}

@Suppress("DEPRECATION")
private fun readRequestedPermissions(context: Context): List<String> {
    val packageInfo = if (Build.VERSION.SDK_INT >= 33) {
        context.packageManager.getPackageInfo(context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
    } else {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    }
    return packageInfo.requestedPermissions?.toList().orEmpty()
}

@Composable
private fun DataPrivacyScreen(
    modifier: Modifier, state: PmexUiState, minimizeDeviceInfo: Boolean,
    onMinimizeDeviceInfoChange: (Boolean) -> Unit, onRunPacketTest: () -> Unit
) {
    val context = LocalContext.current
    val permissions = remember(context.packageName) {
        runCatching { readRequestedPermissions(context) }.getOrDefault(emptyList())
    }
    val internetPermission = permissions.contains(Manifest.permission.INTERNET)
    val sensitivePermissions = listOf(
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_SMS,
        Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CALL_LOG,
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO
    )
    val requestedSensitive = sensitivePermissions.filter { it in permissions }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Проверка обмена пакетами", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text("Отправляется безопасный запрос чтения списка чатов. Он проверяет отправку, ответ MAX и задержку, не меняя переписки.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (state.packetTestStatus) {
                    PacketTestStatus.IDLE -> Text("Проверка ещё не запускалась.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PacketTestStatus.RUNNING -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(state.packetTestMessage ?: "Ожидаем ответ…")
                    }
                    PacketTestStatus.SUCCESS -> Text(
                        (state.packetTestMessage ?: "Ответ получен.") +
                            " Время ответа: " + (state.packetTestLatencyMs ?: 0L) + " мс.",
                        color = MaterialTheme.colorScheme.primary)
                    PacketTestStatus.FAILED -> Text(state.packetTestMessage ?: "Проверка не пройдена.",
                        color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = onRunPacketTest,
                    enabled = state.packetTestStatus != PacketTestStatus.RUNNING && state.authenticated) {
                    Text("Проверить отправку пакета")
                }
                if (!state.authenticated) {
                    Text("Для проверки требуется активная авторизованная сессия MAX.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Какие сведения используются", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text("При подключении к MAX PMEX передаёт серверу:", style = MaterialTheme.typography.bodyMedium)
                PrivacyBullet("Имя устройства, версия Android и данные экрана.")
                PrivacyBullet("Язык, часовой пояс и строку User-Agent браузера.")
                PrivacyBullet("Случайный ID установки PMEX, созданный приложением; это не IMEI и не серийный номер.")
                PrivacyBullet("IP-адрес соединения и данные аккаунта; номер телефона используется при авторизации.")
                Text("Эти данные видит сервер MAX, а не рекламный SDK PMEX. IP-адрес и сведения аккаунта нельзя скрыть, сохранив сетевую работу мессенджера.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Минимизация данных устройства", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Не отправлять точную модель и параметры устройства",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Вместо модели, версии Android, размеров экрана, точной локали и часового пояса передаются общие значения. Для применения PMEX переподключится к MAX.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = minimizeDeviceInfo, onCheckedChange = onMinimizeDeviceInfoChange)
                }
                Text("В этом режиме остаются видимыми IP-адрес, аккаунт, номер при авторизации и случайный ID установки PMEX. Полностью скрыть эти данные от MAX можно только прекратив подключение.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Разрешения Android", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(if (internetPermission) "Запрошено: доступ к интернету."
                    else "Приложение не запрашивает доступ к интернету в манифесте.",
                    style = MaterialTheme.typography.bodyMedium)
                if (requestedSensitive.isEmpty()) {
                    Text("Не запрашиваются разрешения на чтение состояния телефона, SMS, контактов и журнала вызовов, геолокацию, камеру или микрофон.",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Обнаружены чувствительные разрешения: " +
                        requestedSensitive.joinToString { it.substringAfterLast('.') },
                        color = MaterialTheme.colorScheme.error)
                }
                Text("Список формируется из фактического AndroidManifest установленной сборки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null))
                    context.startActivity(intent)
                }) { Text("Открыть настройки разрешений Android") }
            }
        }

        PrivacyInfoCard("Сторонние трекеры",
            "В текущих зависимостях PMEX нет рекламных, аналитических или crash-reporting SDK. Это проверка исходного состава проекта, а не гарантия поведения самого сервера MAX.")
        Text("Если нужно полностью прекратить передачу сетевых данных, выйдите из аккаунта и отключите интернет для PMEX в системных настройках. В таком режиме сообщения и синхронизация работать не будут.",
            modifier = Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PrivacyBullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("•", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ConversationScreen(
    modifier: Modifier, state: PmexUiState, draft: String,
    onDraftChange: (String) -> Unit, onSend: () -> Unit, onRefresh: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.activeChat?.id, state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!state.authenticated) {
            Text("Соединение восстанавливается. Отправка отключена.",
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ErrorText(state.error, Modifier.padding(horizontal = 12.dp))
        if (state.messages.isEmpty() && state.loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Сообщений пока нет", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onRefresh) { Text("Обновить") }
                }
            }
        } else {
            LazyColumn(state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(state.messages, key = { msg ->
                    if (msg.id != 0L) "id:" + msg.id else "cid:" + msg.cid
                }) { message ->
                    MessageBubble(message)
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft, onValueChange = onDraftChange,
                    modifier = Modifier.weight(1f), placeholder = { Text("Сообщение") },
                    maxLines = 4, enabled = state.authenticated, shape = RoundedCornerShape(25.dp)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onSend, enabled = state.authenticated && draft.isNotBlank(),
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(
                        if (state.authenticated && draft.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Icon(Icons.Outlined.Send, contentDescription = "Отправить",
                        tint = if (state.authenticated && draft.isNotBlank())
                            MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
