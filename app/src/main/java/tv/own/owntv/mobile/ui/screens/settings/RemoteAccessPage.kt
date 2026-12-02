package tv.own.owntv.mobile.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import tv.own.owntv.core.remote.RemoteRelayManager
import tv.own.owntv.core.sync.local.SyncDirection
import tv.own.owntv.mobile.ui.remote.RemoteControlSheet
import tv.own.owntv.mobile.R
import tv.own.owntv.mobile.ui.components.MobileIcons
import tv.own.owntv.mobile.ui.stage.StageButton
import tv.own.owntv.mobile.ui.stage.StageButtonStyle
import tv.own.owntv.mobile.ui.stage.StageTextRow

/**
 * Settings › App › Remote access: pair this phone with a TV over the internet (OwnTV relay) so the
 * "play on TV" / remote control reach a TV that is not on the same Wi-Fi. Enter the code the TV shows.
 */
@Composable
fun RemoteAccessPage(modifier: Modifier = Modifier) {
    val remoteRelay = koinInject<RemoteRelayManager>()
    val syncVm: RemoteSyncViewModel = koinViewModel()
    val connected by remoteRelay.connected.collectAsStateWithLifecycle()
    val lastError by remoteRelay.lastError.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(remoteRelay.peerLabel() ?: "") }
    var showRemote by remember { mutableStateOf(false) }
    val syncError by syncVm.lastError.collectAsStateWithLifecycle()
    val receivedAt by syncVm.received.collectAsStateWithLifecycle()

    SettingsStagePage(modifier) {
        item(key = "status") {
            PageNote(if (connected) stringResource(R.string.remote_access_connected) else stringResource(R.string.remote_access_not_connected))
        }
        lastError?.let { item(key = "error") { PageNote(it) } }
        syncError?.let { item(key = "syncerror") { PageNote(stringResource(R.string.remote_sync_error, it)) } }
        if (receivedAt > 0L) item(key = "received") { PageNote(stringResource(R.string.remote_sync_received)) }
        if (syncVm.sent) item(key = "sent") { PageNote(stringResource(R.string.remote_sync_sent)) }
        if (!connected) {
            item(key = "code") {
                StageTextRow(
                    icon = MobileIcons.Lock,
                    label = stringResource(R.string.remote_access_code_hint),
                    value = code,
                    onSave = { code = it },
                )
            }
            item(key = "connect") {
                StageButton(
                    onClick = { scope.launch { remoteRelay.connect("Phone", code.trim()) } },
                    text = stringResource(R.string.remote_access_connect),
                    style = StageButtonStyle.PRIMARY,
                )
            }
        } else {
            item(key = "remote") {
                StageButton(
                    onClick = { showRemote = true },
                    text = stringResource(R.string.chatbot_remote),
                    icon = MobileIcons.Tv,
                    style = StageButtonStyle.PRIMARY,
                )
            }
            item(key = "name") {
                StageTextRow(
                    icon = MobileIcons.Edit,
                    label = stringResource(R.string.remote_access_name),
                    value = name,
                    onSave = { name = it; remoteRelay.setPeerLabel(it) },
                )
            }
            item(key = "sync") {
                StageButton(
                    onClick = { syncVm.openSend() },
                    text = stringResource(R.string.remote_sync_button),
                    icon = MobileIcons.Sync,
                    style = StageButtonStyle.SECONDARY,
                )
            }
            item(key = "disconnect") {
                StageButton(
                    onClick = { remoteRelay.disconnect() },
                    text = stringResource(R.string.remote_access_disconnect),
                    style = StageButtonStyle.SECONDARY,
                )
            }
        }
    }

    if (showRemote) {
        RemoteControlSheet(onCommand = { remoteRelay.send(it) }, onDismiss = { showRemote = false })
    }

    if (syncVm.showSend) {
        SectionsSheet(
            direction = SyncDirection.SEND,
            busy = syncVm.busy,
            onStart = { syncVm.send(it) },
            onDismiss = { syncVm.showSend = false },
        )
    }
}
