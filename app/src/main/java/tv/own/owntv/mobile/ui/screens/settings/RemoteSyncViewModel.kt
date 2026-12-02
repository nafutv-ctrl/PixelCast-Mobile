package tv.own.owntv.mobile.ui.screens.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import tv.own.owntv.core.backup.BackupManager
import tv.own.owntv.core.sync.remote.RemoteSyncManager

/**
 * Drives the "sync over remote access" send flow: choose sections, send them to the paired device
 * over the relay. Receiving is applied automatically by core's [RemoteSyncManager] on a long-lived
 * scope, so this ViewModel only needs to own the send half.
 */
class RemoteSyncViewModel(
    private val remoteSync: RemoteSyncManager,
) : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var showSend by mutableStateOf(false)
    var sent by mutableStateOf(false)
        private set
    val lastError = remoteSync.lastError
    val received = remoteSync.received

    fun openSend() { showSend = true }

    fun send(sections: Set<BackupManager.Section>) {
        showSend = false
        viewModelScope.launch {
            busy = true
            remoteSync.send(sections)
                .onSuccess { sent = true }
                .onFailure { /* surfaced via remoteSync.lastError */ }
            busy = false
        }
    }
}
