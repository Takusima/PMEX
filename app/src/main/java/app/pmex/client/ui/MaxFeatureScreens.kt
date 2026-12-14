package app.pmex.client.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pmex.client.session.PmexUiState
import app.pmex.client.session.PmexSticker
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import java.text.DateFormat
import java.util.Date

enum class MaxFeaturePage(val title: String) {
    PROFILE("Профиль"), PROFILE_EDIT("Редактировать профиль"), DIGITAL_ID("Цифровой ID"),
    STICKERS("Стикеры"), SETTINGS_LIST("Настройки"), SETTINGS_NOTIFICATIONS("Уведомления"), SETTINGS_PRIVACY("Приватность"),
    SETTINGS_BLOCKED("Заблокированные контакты"),
    SETTINGS_TWO_FACTOR("Пароль для входа"), SETTINGS_MEDIA("Медиа"), SETTINGS_STORAGE("Память"),
    SETTINGS_DEVICES("Устройства"), SETTINGS_MESSAGES("Сообщения"), SETTINGS_APPEARANCE("Оформление"),
    SETTINGS_LANGUAGE("Язык"), SETTINGS_RINGTONES("Звуки"), SETTINGS_STICKERS("Стикеры"),
    SETTINGS_ABOUT("О приложении"), FOLDERS("Папки чатов"), CHAT_PROFILE("Информация о чате"),
    CHAT_MEMBERS("Участники"), CHAT_ADMINS("Администраторы"), CHAT_INVITE("Пригласить участников"),
    START_CONVERSATION("Новое сообщение"), MEDIA("Медиафайлы"), LINKS("Ссылки и файлы"),
    CHAT_NOTIFICATIONS("Уведомления чата")
}

private data class FeatureItem(val title: String, val detail: String, val page: MaxFeaturePage)

@Composable
fun MaxFeatureScreen(
    page: MaxFeaturePage,
    state: PmexUiState,
    onNavigate: (MaxFeaturePage) -> Unit,
    onSaveProfile: (String, String) -> Unit,
    onRefreshFolders: () -> Unit,
    onLoadMembers: () -> Unit,
    onLoadMedia: () -> Unit,
    onRefreshStickers: () -> Unit,
    onSendSticker: (PmexSticker) -> Unit,
    onRefreshSessions: () -> Unit,
    onRefreshBlocked: () -> Unit,
    onLogout: () -> Unit
) {
    when (page) {
        MaxFeaturePage.PROFILE -> ProfilePage(state, onNavigate, onLogout)
        MaxFeaturePage.PROFILE_EDIT -> ProfileEditPage(state, onSaveProfile)
        MaxFeaturePage.DIGITAL_ID -> DigitalIdPage(state)
        MaxFeaturePage.SETTINGS_LIST -> SettingsListPage(onNavigate)
        MaxFeaturePage.SETTINGS_DEVICES -> DeviceSessionsPage(state, onRefreshSessions)
        MaxFeaturePage.SETTINGS_BLOCKED -> BlockedContactsPage(state, onRefreshBlocked)
        MaxFeaturePage.SETTINGS_PRIVACY -> PrivacyFeaturePage(onNavigate)
        MaxFeaturePage.FOLDERS -> FoldersPage(state, onRefreshFolders)
        MaxFeaturePage.CHAT_PROFILE -> ChatProfilePage(state, onNavigate, onLoadMembers)
        MaxFeaturePage.CHAT_MEMBERS, MaxFeaturePage.CHAT_ADMINS -> MembersPage(state, page)
        MaxFeaturePage.MEDIA -> MediaGalleryPage(state, onLoadMedia)
        MaxFeaturePage.STICKERS -> StickerPickerPage(state, onRefreshStickers, onSendSticker)
        else -> SettingsDetailPage(page)
    }
}

@Composable
private fun ProfilePage(state: PmexUiState, onNavigate: (MaxFeaturePage) -> Unit, onLogout: () -> Unit) {
    val profile = state.profile
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(Modifier.fillMaxWidth().clickable { onNavigate(MaxFeaturePage.PROFILE_EDIT) }) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(profile?.displayName ?: "Мой профиль", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("ID ${profile?.id ?: state.viewerId}", style = MaterialTheme.typography.bodySmall)
                profile?.phone?.takeIf { it.isNotBlank() }?.let { Text(it) }
                profile?.about?.takeIf { it.isNotBlank() }?.let { Text(it) }
                Text("Изменить профиль", color = MaterialTheme.colorScheme.primary)
            }
        }
        MenuRow("Приватность", "Безопасность аккаунта и видимость данных", MaxFeaturePage.SETTINGS_PRIVACY, onNavigate)
        MenuRow("Устройства", "Активные сеансы аккаунта", MaxFeaturePage.SETTINGS_DEVICES, onNavigate)
        MenuRow("Настройки", page = MaxFeaturePage.SETTINGS_LIST, onNavigate = onNavigate)
        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
    }
}

@Composable
private fun ProfileEditPage(state: PmexUiState, onSave: (String, String) -> Unit) {
    val profile = state.profile
    var first by rememberSaveable(profile?.id, profile?.firstName) { mutableStateOf(profile?.firstName.orEmpty()) }
    var last by rememberSaveable(profile?.id, profile?.lastName) { mutableStateOf(profile?.lastName.orEmpty()) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(first, { first = it }, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
        OutlinedTextField(last, { last = it }, Modifier.fillMaxWidth(), label = { Text("Фамилия") }, singleLine = true)
        Text("Изменение имени и фамилии синхронизируется с профилем MAX.")
        Button(onClick = { onSave(first, last) }, enabled = first.isNotBlank() && !state.loading, modifier = Modifier.fillMaxWidth()) { Text("Сохранить") }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun DigitalIdPage(state: PmexUiState) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Цифровой ID", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text("ID аккаунта MAX")
        Text((state.profile?.id ?: state.viewerId).toString(), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text("Подтверждённые документы и QR-код выдаются серверной системой цифрового ID. PMEX не создаёт фиктивный документ или QR-код.")
    }
}

@Composable
private fun SettingsListPage(onNavigate: (MaxFeaturePage) -> Unit) {
    val items = listOf(
        FeatureItem("Уведомления", "Звуки, вибрация и системные уведомления", MaxFeaturePage.SETTINGS_NOTIFICATIONS),
        FeatureItem("Приватность", "Безопасность аккаунта и видимость данных", MaxFeaturePage.SETTINGS_PRIVACY),
        FeatureItem("Медиа", "Автозагрузка и автовоспроизведение", MaxFeaturePage.SETTINGS_MEDIA),
        FeatureItem("Память", "Кэш и хранение медиа", MaxFeaturePage.SETTINGS_STORAGE),
        FeatureItem("Устройства", "Активные сеансы", MaxFeaturePage.SETTINGS_DEVICES),
        FeatureItem("Сообщения", "Отправка и реакции", MaxFeaturePage.SETTINGS_MESSAGES),
        FeatureItem("Оформление", "Тема и внешний вид", MaxFeaturePage.SETTINGS_APPEARANCE),
        FeatureItem("Язык", "Язык интерфейса", MaxFeaturePage.SETTINGS_LANGUAGE),
        FeatureItem("Звуки", "Мелодии и вибрация", MaxFeaturePage.SETTINGS_RINGTONES),
        FeatureItem("Стикеры", "Наборы и недавние стикеры", MaxFeaturePage.SETTINGS_STICKERS),
        FeatureItem("О приложении", "Версия и сведения", MaxFeaturePage.SETTINGS_ABOUT)
    )
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        items(items, key = { it.page.name }) { item ->
            Column(Modifier.fillMaxWidth().clickable { onNavigate(item.page) }.padding(vertical = 12.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingsDetailPage(page: MaxFeaturePage) {
    val rows = when (page) {
        MaxFeaturePage.SETTINGS_NOTIFICATIONS -> listOf("Показывать содержимое в системных уведомлениях", "Push-уведомления в приложении", "Личные чаты", "Группы", "Прочие уведомления", "Звуки и вибрация", "Работа в фоне")
        MaxFeaturePage.SETTINGS_PRIVACY -> listOf("Номер телефона", "Поиск по номеру", "Статус «в сети»", "Последняя активность", "Чёрный список", "Безопасный режим", "Пароль для входа")
        MaxFeaturePage.SETTINGS_TWO_FACTOR -> listOf("Пароль для входа", "Email для восстановления", "Подсказка пароля")
        MaxFeaturePage.SETTINGS_MEDIA -> listOf("Автозагрузка фотографий", "Автозагрузка видео", "Автозагрузка аудиосообщений", "Автозагрузка GIF", "Загружать медиа в роуминге", "Автовоспроизведение видео", "Качество видео")
        MaxFeaturePage.SETTINGS_STORAGE -> listOf("Хранить медиа в кэше устройства", "Фото", "Видео", "Аудиосообщения", "Файлы", "Стикеры", "Очистить кэш")
        MaxFeaturePage.SETTINGS_DEVICES -> listOf("Активные сеансы", "Завершить другие сеансы")
        MaxFeaturePage.SETTINGS_MESSAGES -> listOf("Отправка по вводу", "Выбранная реакция", "Настройки стикеров")
        MaxFeaturePage.SETTINGS_APPEARANCE -> listOf("Светлая тема", "Тёмная тема", "Как в системе")
        MaxFeaturePage.SETTINGS_LANGUAGE -> listOf("Русский", "English", "Язык системы")
        MaxFeaturePage.SETTINGS_RINGTONES -> listOf("Рингтон", "Звук звонка", "Вибрация")
        MaxFeaturePage.SETTINGS_STICKERS -> listOf("Мои наборы", "Недавние", "Поиск стикеров")
        MaxFeaturePage.SETTINGS_ABOUT -> listOf("MAX", "Официальное приложение MAX", "Политика конфиденциальности")
        MaxFeaturePage.CHAT_NOTIFICATIONS -> listOf("Уведомления чата", "Звук", "Исключения")
        MaxFeaturePage.CHAT_INVITE -> listOf("Выбрать участников", "Скопировать ссылку приглашения")
        MaxFeaturePage.START_CONVERSATION -> listOf("Найти пользователя", "Создать групповой чат", "Создать канал")
        MaxFeaturePage.MEDIA -> listOf("Фото", "Видео", "Аудио", "Файлы")
        MaxFeaturePage.LINKS -> listOf("Ссылки", "Файлы")
        else -> emptyList()
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (page == MaxFeaturePage.SETTINGS_ABOUT) {
            Text("PMEX — независимая реализация интерфейса MAX. Собственная аналитика и рекламные SDK не используются.")
        } else if (page == MaxFeaturePage.SETTINGS_TWO_FACTOR) {
            Text("Проверка, создание и восстановление облачного пароля выполняются отдельными серверными сценариями MAX.")
        }
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(row, Modifier.weight(1f))
                Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PrivacyFeaturePage(onNavigate: (MaxFeaturePage) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MenuRow("Заблокированные контакты", "Список блокировок, полученный с сервера MAX", MaxFeaturePage.SETTINGS_BLOCKED, onNavigate)
        Text(
            "Настройки видимости номера и статуса требуют дополнительных серверных сценариев и здесь пока не меняются локально.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun DeviceSessionsPage(state: PmexUiState, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Активные сеансы", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onRefresh, enabled = !state.sessionsLoading) { Text("Обновить") }
        }
        when {
            state.sessionsLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.deviceSessions.isEmpty() -> Text("Нажмите «Обновить», чтобы получить список сеансов MAX.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn {
                items(state.deviceSessions, key = { "${it.client}:${it.time}:${it.location}" }) { session ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(session.client.ifBlank { "Сеанс MAX" }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                if (session.current) {
                                    Text("Текущий", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (session.info.isNotBlank()) Text(session.info, style = MaterialTheme.typography.bodySmall)
                            if (session.location.isNotBlank()) Text(session.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (session.time > 0L) {
                                Text(
                                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(session.time)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Завершение других сеансов пока не подключено: в изученном протоколе нет подтверждённой операции завершения отдельной сессии.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun BlockedContactsPage(state: PmexUiState, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Заблокированные", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onRefresh, enabled = !state.blockedLoading) { Text("Обновить") }
        }
        when {
            state.blockedLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.blockedContacts.isEmpty() -> Text("Заблокированных контактов нет или MAX не вернул список.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn {
                items(state.blockedContacts, key = { it.id }) { contact ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(contact.name, style = MaterialTheme.typography.titleMedium)
                        Text("ID ${contact.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text(
            "Удаление из чёрного списка не добавлено без подтверждённого серверного сценария.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun FoldersPage(state: PmexUiState, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Папки чатов", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onRefresh, enabled = !state.foldersLoading) { Text("Обновить") }
        }
        when {
            state.foldersLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.folders.isEmpty() -> Text("Папки не загружены. Нажмите «Обновить».", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn {
                items(state.folders, key = { it.id }) { folder ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(folder.title, style = MaterialTheme.typography.titleMedium)
                        Text(if (folder.filters.isEmpty()) "Все чаты" else "Фильтры: ${folder.filters.joinToString()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ChatProfilePage(state: PmexUiState, onNavigate: (MaxFeaturePage) -> Unit, onLoadMembers: () -> Unit) {
    val chat = state.activeChat
    if (chat == null) { PlaceholderPage("Нет активного чата"); return }
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(chat.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(when (chat.type) { "CHANNEL" -> "Канал"; "CHAT" -> "Групповой чат"; else -> "Личный чат" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
        chat.description.takeIf { it.isNotBlank() }?.let { Text(it) }
        Text("Участников: ${chat.participantCount}")
        Text("Доступ: ${chat.access}")
        MenuRow("Участники", page = MaxFeaturePage.CHAT_MEMBERS) { onLoadMembers(); onNavigate(it) }
        MenuRow("Администраторы", page = MaxFeaturePage.CHAT_ADMINS) { onLoadMembers(); onNavigate(it) }
        MenuRow("Уведомления", page = MaxFeaturePage.CHAT_NOTIFICATIONS, onNavigate = onNavigate)
        MenuRow("Медиа", page = MaxFeaturePage.MEDIA, onNavigate = onNavigate)
        MenuRow("Ссылки и файлы", page = MaxFeaturePage.LINKS, onNavigate = onNavigate)
    }
}

@Composable
private fun MediaGalleryPage(state: PmexUiState, onLoad: () -> Unit) {
    val items = state.mediaMessages.flatMap { message ->
        message.attachments.map { attachment -> message to attachment }
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Медиафайлы", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onLoad, enabled = !state.mediaLoading) { Text("Обновить") }
        }
        when {
            state.mediaLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            items.isEmpty() -> Text("В этом чате не найдены медиафайлы или сервер не вернул результаты.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { (message, attachment) -> "${message.id}:${attachment.type}:${attachment.mediaId}" }) { (message, attachment) ->
                    val kind = attachment.type.uppercase()
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if ((kind == "PHOTO" || kind == "IMAGE") && attachment.url != null) {
                                AsyncImage(
                                    model = attachment.url,
                                    contentDescription = attachment.name ?: "Фото",
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 230.dp),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    when (kind) {
                                        "VIDEO" -> "▶ Видео"
                                        "AUDIO" -> "♫ Аудиосообщение"
                                        "FILE" -> "📎 Файл"
                                        "SHARE" -> "↗ Ссылка"
                                        else -> kind
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                attachment.name ?: message.text.ifBlank { "Вложение" },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(message.time)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun StickerPickerPage(
    state: PmexUiState,
    onRefresh: () -> Unit,
    onSend: (PmexSticker) -> Unit
) {
    var selectedSet by rememberSaveable { mutableStateOf("all") }
    val visible = if (selectedSet == "all") state.stickers else {
        val setId = selectedSet.removePrefix("set:").toLongOrNull() ?: return
        state.stickers.filter { it.setId == setId }
    }
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Стикеры", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onRefresh, enabled = !state.stickersLoading) { Text("Загрузить") }
        }
        if (state.stickerSets.isNotEmpty()) {
            LazyColumn(
                Modifier.fillMaxWidth().height(46.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedSet == "all",
                            onClick = { selectedSet = "all" },
                            label = { Text("Все") }
                        )
                        state.stickerSets.forEach { set ->
                            FilterChip(
                                selected = selectedSet == set.id,
                                onClick = { selectedSet = set.id },
                                label = { Text(set.title, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
        when {
            state.stickersLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            visible.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Стикеры пока не загружены.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onRefresh) { Text("Загрузить наборы") }
                }
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(visible, key = { "${it.setId}:${it.id}" }) { sticker ->
                    val canSend = sticker.type.uppercase() in setOf("IMAGE", "WEBP")
                    Card(
                        Modifier.fillMaxWidth().clickable(enabled = canSend) { onSend(sticker) }
                    ) {
                        if (sticker.imageUrl != null) {
                            AsyncImage(
                                model = sticker.imageUrl,
                                contentDescription = "Стикер",
                                modifier = Modifier.fillMaxWidth().height(76.dp).padding(5.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Box(Modifier.fillMaxWidth().height(76.dp), contentAlignment = Alignment.Center) {
                                Text("✦")
                            }
                        }
                    }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun MembersPage(state: PmexUiState, page: MaxFeaturePage) {
    val chat = state.activeChat
    val contacts = state.contacts.filter { chat == null || chat.participantIds.contains(it.id) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(page.title, style = MaterialTheme.typography.titleLarge)
        if (contacts.isEmpty()) Text("Список участников пока не загружен сервером.", Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyColumn {
            items(contacts, key = { it.id }) { contact ->
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Text(contact.name, style = MaterialTheme.typography.titleMedium)
                    Text("ID ${contact.id}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PlaceholderPage(title: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text("$title — серверный сценарий ещё не подключён.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MenuRow(
    title: String,
    detail: String = "",
    page: MaxFeaturePage,
    onNavigate: (MaxFeaturePage) -> Unit
) {
    Column(Modifier.fillMaxWidth().clickable { onNavigate(page) }.padding(vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}
