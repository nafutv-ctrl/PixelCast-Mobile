package tv.own.owntv.mobile.ui.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.own.owntv.core.companion.RemotePlayKind
import tv.own.owntv.core.companion.RemotePlayRequest
import tv.own.owntv.core.remote.RemoteRelayManager
import tv.own.owntv.core.sync.local.LocalSyncManager
import tv.own.owntv.core.sync.local.PairedDevice
import tv.own.owntv.mobile.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import org.koin.compose.koinInject

/**
 * App-wide "play on TV" state: which paired televisions answer on the network right now, and the
 * call that sends a channel/movie/series to one of them. Shared so the channel list, the library and
 * the chatbot all offer the same remote-play affordance without each pinging devices itself.
 */
class RemotePlayController(
    private val localSync: LocalSyncManager,
    private val remoteRelay: RemoteRelayManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _online = MutableStateFlow<List<PairedDevice>>(emptyList())
    val online: StateFlow<List<PairedDevice>> = _online.asStateFlow()

    /** Whether an internet (relay) peer is connected, for playing on a TV not on the same LAN. */
    val relayConnected: StateFlow<Boolean> = remoteRelay.connected

    init {
        // Keep the "is a TV online" picture fresh so a TV switched on after the phone does get
        // noticed without the user reopening a screen. A hello ping is one lightweight HTTP call.
        scope.launch {
            while (true) {
                refresh()
                delay(10_000)
            }
        }
    }

    /** Pings each paired TV; [online] ends up holding the ones that answer. */
    fun refresh() {
        scope.launch {
            val result = mutableListOf<PairedDevice>()
            for (device in localSync.pairedDevices.first()) {
                if (localSync.isReachable(device)) result.add(device)
            }
            _online.value = result
        }
    }

    /** Sends a channel/movie/series to [device]; true when the command was accepted. Also pushes it
     *  to the relay peer when one is connected (a no-op otherwise). */
    suspend fun play(device: PairedDevice, request: RemotePlayRequest): Boolean {
        remoteRelay.send(request)
        return localSync.remotePlay(device, request).isSuccess
    }

    /** Sends to the relay peer only (internet remote control). */
    fun sendViaRelay(request: RemotePlayRequest) = remoteRelay.send(request)
}

/**
 * A reusable "play this on the TV" action: pings the paired TVs, sends the request to the first one
 * that answers, or shows a "no device online" toast. Returns a lambda that takes a [RemotePlayRequest]
 * so any screen (channel list, library, resume sheet) can offer the same action.
 */
@Composable
fun rememberPlayOnTv(): (RemotePlayRequest) -> Unit {
    val remotePlay = koinInject<RemotePlayController>()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return { request ->
        scope.launch {
            remotePlay.refresh()
            val target = remotePlay.online.value.firstOrNull()
            when {
                target != null -> remotePlay.play(target, request)
                remotePlay.relayConnected.value -> remotePlay.sendViaRelay(request)
                else -> android.widget.Toast.makeText(context, R.string.content_play_on_tv_no_device, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}
