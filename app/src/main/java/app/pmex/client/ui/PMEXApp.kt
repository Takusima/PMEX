package app.pmex.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PMEXApp(blockScreenshots: Boolean, onBlockScreenshotsChange: (Boolean) -> Unit) {
    var selectedPage by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("PMEX") }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = selectedPage == 0, onClick = { selectedPage = 0 },
                    icon = { Text("●") }, label = { Text("Статус") })
                NavigationBarItem(selected = selectedPage == 1, onClick = { selectedPage = 1 },
                    icon = { Text("◆") }, label = { Text("Приватность") })
            }
        }
    ) { contentPadding ->
        when (selectedPage) {
            0 -> StatusScreen(Modifier.padding(contentPadding))
            else -> PrivacyScreen(blockScreenshots, onBlockScreenshotsChange, Modifier.padding(contentPadding))
        }
    }
}

@Composable
private fun StatusScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Приватный клиент MAX", style = MaterialTheme.typography.headlineSmall)
        StatusCard("MAX не подключён", "В этой сборке ещё нет авторизации и сетевого обмена с MAX. Приложение пока не отправляет данные в сеть.")
        StatusCard("Сбор данных приложения", "Нет рекламных SDK, аналитики, трекеров и сторонних crash-reporting сервисов.")
        StatusCard("Локальная защита", "Реализовано хранилище токена на Android Keystore и AES-GCM. Оно ещё не связано с авторизацией MAX.")
        StatusCard("Разрешения Android", "Сейчас приложению не выданы разрешения на интернет, контакты, геолокацию, камеру, микрофон или уведомления.")
    }
}

@Composable
private fun PrivacyScreen(
    blockScreenshots: Boolean,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Настройки приватности", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Блокировать скриншоты", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Запрещает обычные скриншоты, запись экрана и показ содержимого PMEX в превью недавних приложений.",
                        style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = blockScreenshots, onCheckedChange = onBlockScreenshotsChange)
            }
        }
        StatusCard("Сетевое взаимодействие", "Пока отсутствует: разрешение INTERNET не добавлено. Оно появится только вместе с проверенным сетевым модулем.")
        StatusCard("Шифрование", "Сессионный токен предназначен для хранения в отдельном AES-GCM контейнере с неэкспортируемым ключом Android Keystore.")
        StatusCard("Граница защиты", "Это защищает локальные данные приложения, но не скрывает сообщения и метаданные от серверов MAX и не защищает скомпрометированную ОС.")
    }
}

@Composable
private fun StatusCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
