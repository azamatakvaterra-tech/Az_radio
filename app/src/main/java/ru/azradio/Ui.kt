package ru.azradio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzRadioApp(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var searching by rememberSaveable { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    if (searching) SearchField(vm)
                    else Text("Az_radio", fontWeight = FontWeight.Bold)
                },
                actions = {
                    IconButton(onClick = { showAdd = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Добавить станцию")
                    }
                    IconButton(onClick = {
                        if (searching) vm.onQuery("")
                        searching = !searching
                    }) {
                        Icon(
                            if (searching) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Поиск"
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Настройки")
                    }
                }
            )
        },
        bottomBar = {
            val s = vm.current
            if (s != null) MiniPlayer(vm, s)
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!searching) CategoryRow(vm)
            if (vm.loading && vm.visible.isNotEmpty()) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (vm.offlineCache && !searching && vm.tab >= FIRST_CATEGORY_TAB) {
                Text(
                    "Показан список из приложения (онлайн-обновление недоступно)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { StationList(vm) }
        }
    }

    if (showSettings) SettingsDialog(vm) { showSettings = false }
    if (showAdd) AddStationDialog(vm) { showAdd = false }
}

@Composable
private fun SearchField(vm: MainViewModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = vm.query,
        onValueChange = vm::onQuery,
        singleLine = true,
        placeholder = { Text("Поиск станции") },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        )
    )
}

@Composable
private fun CategoryRow(vm: MainViewModel) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        itemsIndexed(TABS) { i, title ->
            FilterChip(
                selected = vm.tab == i,
                onClick = { vm.selectTab(i) },
                label = { Text(title) }
            )
        }
    }
}

@Composable
private fun StationList(vm: MainViewModel) {
    val list = vm.visible
    when {
        list.isEmpty() && vm.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            CircularProgressIndicator()
        }

        list.isEmpty() && vm.error != null && (vm.tab >= FIRST_CATEGORY_TAB || vm.query.isNotBlank()) ->
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(vm.error ?: "", textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = vm::reload) { Text("Повторить") }
            }

        list.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text(
                when {
                    vm.query.isNotBlank() -> "Ничего не найдено"
                    vm.tab == 0 -> "Здесь будут ваши любимые станции.\nНажмите ♡ рядом со станцией."
                    vm.tab == 1 -> "Здесь появятся станции, которые вы слушали."
                    vm.tab == 2 -> "Нажмите + вверху и вставьте ссылку на поток станции."
                    else -> "Станции не найдены"
                },
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { s ->
                StationRow(
                    s = s,
                    selected = vm.current?.id == s.id,
                    favorite = vm.isFavorite(s),
                    onClick = { vm.play(s) },
                    onFavorite = { vm.toggleFavorite(s) },
                    onDelete = if (s.id.startsWith("custom-")) ({ vm.removeCustom(s) }) else null
                )
            }
        }
    }
}

@Composable
private fun StationRow(
    s: Station,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Logo(s, 48.dp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                s.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                s.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Удалить",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onFavorite) {
            Icon(
                if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "Избранное",
                tint = if (favorite) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Logo(s: Station, size: Dp) {
    var loaded by remember(s.logo) { mutableStateOf(false) }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (!loaded) {
            Text(
                s.name.firstOrNull()?.uppercase() ?: "♪",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (s.logo.startsWith("http")) {
            AsyncImage(
                model = s.logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun MiniPlayer(vm: MainViewModel, s: Station) {
    val end by SleepTimer.endAt.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(end) {
        while (end != null) {
            now = SystemClock.elapsedRealtime()
            delay(10_000)
        }
    }
    var menu by remember { mutableStateOf(false) }
    val np = vm.nowPlaying
    val status = when {
        vm.buffering -> "Подключение…"
        np != null -> np
        else -> LIVE_TITLE
    }
    val timerLabel = end?.let { "Таймер: ${maxOf(1L, (it - now) / 60_000L + 1)} мин" } ?: "Таймер сна"

    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Logo(s, 44.dp)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = vm::toggle) {
                    Icon(
                        painterResource(if (vm.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = if (vm.isPlaying) "Пауза" else "Играть",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = vm::stop) {
                    Icon(painterResource(R.drawable.ic_stop), contentDescription = "Стоп")
                }
            }
            Box(Modifier.padding(start = 8.dp)) {
                TextButton(onClick = { menu = true }) { Text(timerLabel) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf(15, 30, 45, 60, 90).forEach { m ->
                        DropdownMenuItem(
                            text = { Text("Выключить через $m мин") },
                            onClick = { SleepTimer.start(m); menu = false }
                        )
                    }
                    if (end != null) {
                        DropdownMenuItem(
                            text = { Text("Отключить таймер") },
                            onClick = { SleepTimer.cancel(); menu = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
        title = { Text("Настройки") },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Только российские станции", Modifier.weight(1f))
                    Switch(checked = vm.russiaOnly, onCheckedChange = vm::onRussiaOnly)
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Az_radio — без рекламы, аккаунтов и сбора данных. " +
                        "Каталог станций: radio-browser.info.\nВерсия 1.4",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun AddStationDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { if (vm.addCustom(name, url)) onDismiss() else bad = true }) {
                Text("Добавить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        title = { Text("Своя станция") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; bad = false },
                    singleLine = true,
                    label = { Text("Название") }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; bad = false },
                    singleLine = true,
                    isError = bad,
                    label = { Text("Ссылка на поток (http…)") }
                )
                if (bad) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Нужны название и ссылка, начинающаяся с http:// или https://",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    )
}
