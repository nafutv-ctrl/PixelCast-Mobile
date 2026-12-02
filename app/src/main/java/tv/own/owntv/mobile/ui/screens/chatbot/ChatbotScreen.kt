package tv.own.owntv.mobile.ui.screens.chatbot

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.core.companion.RemoteControlCommand
import tv.own.owntv.mobile.ui.remote.RemoteControlSheet
import tv.own.owntv.core.companion.RemotePlayKind
import tv.own.owntv.core.companion.RemotePlayRequest
import tv.own.owntv.mobile.R
import tv.own.owntv.mobile.ui.components.MobileIcons

@Composable
fun ChatbotScreen(
    onPlayChannel: (Long) -> Unit,
    onOpenMovie: (Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vm: ChatbotViewModel = koinViewModel()
    val provider = AiSettings.provider(context)
    val apiKey = AiSettings.apiKey(context)
    val model = AiSettings.model(context).ifBlank { provider.defaultModel }
    val webSearch = AiSettings.webSearch(context)

    val messages by vm.messages.collectAsState()
    val results by vm.results.collectAsState()
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val category by vm.category.collectAsState()
    val onlineDevices by vm.onlineDevices.collectAsState()
    var pendingTvRequest by remember { mutableStateOf<RemotePlayRequest?>(null) }
    var showTvPicker by remember { mutableStateOf(false) }
    var showRemote by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val noKeyMessage = stringResource(R.string.chatbot_no_key)

    // Re-check which paired TVs are online whenever a fresh set of results lands.
    LaunchedEffect(results) { vm.refreshOnline() }

    // Pin the conversation to its newest message — also on return from opening a channel.
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.scrollToItem(messages.size - 1) }

    fun requestTvPlay(request: RemotePlayRequest) {
        val online = onlineDevices
        when {
            online.size == 1 -> scope.launch { vm.playOnTv(online.first(), request) }
            online.size > 1 -> { pendingTvRequest = request; showTvPicker = true }
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || loading) return
        input = ""
        loading = true
        scope.launch {
            vm.send(AiClient.Config(provider, apiKey, model, webSearch), text, noKeyMessage)
            loading = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (messages.isEmpty() && !loading) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                    Icon(MobileIcons.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                    Text(stringResource(R.string.chatbot_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(if (apiKey.isBlank()) R.string.chatbot_no_key else R.string.chatbot_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                        val bubble = Modifier
                            .widthIn(max = 300.dp)
                            .background(
                                if (msg.fromUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                        if (msg.fromUser) {
                            Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = bubble)
                        } else {
                            MarkdownText(msg.text, modifier = bubble)
                        }
                    }
                }
                if (loading) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.chatbot_thinking), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                // Channel / programme / movie / series buttons (scoped by the selected category)
                results?.let { r ->
                    val live = category == null || category == SearchCategory.LIVE
                    val movScope = category == null || category == SearchCategory.MOVIES
                    val serScope = category == null || category == SearchCategory.SERIES
                    val prog = if (live) r.programmes else emptyList()
                    val chans = if (live) r.channels else emptyList()
                    val movs = if (movScope) r.movies else emptyList()
                    val sers = if (serScope) r.series else emptyList()
                    if (prog.isNotEmpty() || chans.isNotEmpty() || movs.isNotEmpty() || sers.isNotEmpty()) {
                        item {
                            val castOn = onlineDevices.isNotEmpty()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                prog.take(6).forEach { p ->
                                    ResultButton(
                                        title = p.programme.title,
                                        subtitle = p.channel.name,
                                        onClick = { onPlayChannel(p.channel.id) },
                                        onPlayOnTv = if (castOn) {{ requestTvPlay(RemotePlayRequest(RemotePlayKind.CHANNEL, p.channel.name, p.channel.remoteId)) }} else null,
                                    )
                                }
                                chans.take(6).forEach { c ->
                                    ResultButton(
                                        title = c.channel.name,
                                        subtitle = null,
                                        onClick = { onPlayChannel(c.channel.id) },
                                        onPlayOnTv = if (castOn) {{ requestTvPlay(RemotePlayRequest(RemotePlayKind.CHANNEL, c.channel.name, c.channel.remoteId)) }} else null,
                                    )
                                }
                                movs.take(6).forEach { m ->
                                    ResultButton(
                                        title = m.name,
                                        subtitle = stringResource(R.string.chatbot_movie),
                                        onClick = { onOpenMovie(m.id) },
                                        onPlayOnTv = if (castOn) {{ requestTvPlay(RemotePlayRequest(RemotePlayKind.MOVIE, m.name, m.remoteId)) }} else null,
                                    )
                                }
                                sers.take(6).forEach { s ->
                                    ResultButton(
                                        title = s.name,
                                        subtitle = stringResource(R.string.chatbot_series),
                                        onClick = { onOpenSeries(s.id) },
                                        onPlayOnTv = if (castOn) {{ requestTvPlay(RemotePlayRequest(RemotePlayKind.SERIES, s.name, s.remoteId)) }} else null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                CategoryChip(stringResource(R.string.chatbot_category_all), selected = category == null) { vm.setCategory(null) }
                CategoryChip(stringResource(R.string.common_nav_live_tv), selected = category == SearchCategory.LIVE) { vm.setCategory(SearchCategory.LIVE) }
                CategoryChip(stringResource(R.string.common_nav_movies), selected = category == SearchCategory.MOVIES) { vm.setCategory(SearchCategory.MOVIES) }
                CategoryChip(stringResource(R.string.common_nav_series), selected = category == SearchCategory.SERIES) { vm.setCategory(SearchCategory.SERIES) }
                if (onlineDevices.isNotEmpty()) {
                    CategoryChip(stringResource(R.string.chatbot_remote), selected = false) { showRemote = true }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(stringResource(R.string.chatbot_hint)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    shape = RoundedCornerShape(24.dp),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { send() }, enabled = input.isNotBlank() && !loading) {
                    Icon(MobileIcons.AutoAwesome, contentDescription = stringResource(R.string.chatbot_send))
                }
            }
        }
    }

    if (showTvPicker && pendingTvRequest != null) {
        AlertDialog(
            onDismissRequest = { showTvPicker = false; pendingTvRequest = null },
            title = { Text(stringResource(R.string.chatbot_choose_tv)) },
            text = {
                Column {
                    onlineDevices.forEach { device ->
                        TextButton(onClick = {
                            showTvPicker = false
                            val request = pendingTvRequest
                            pendingTvRequest = null
                            if (request != null) scope.launch { vm.playOnTv(device, request) }
                        }) {
                            Text(device.name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {},
        )
    }

    if (showRemote && onlineDevices.isNotEmpty()) {
        RemoteControlSheet(
            onCommand = { command ->
                val device = onlineDevices.first()
                scope.launch { vm.sendCommand(device, command) }
            },
            onDismiss = { showRemote = false },
        )
    }
}

@Composable
private fun ResultButton(title: String, subtitle: String?, onClick: () -> Unit, onPlayOnTv: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Icon(MobileIcons.LiveTv, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (onPlayOnTv != null) {
            IconButton(onClick = onPlayOnTv) {
                Icon(MobileIcons.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
        Icon(MobileIcons.OpenInFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}


