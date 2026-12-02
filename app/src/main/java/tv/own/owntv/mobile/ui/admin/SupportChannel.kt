package tv.own.owntv.mobile.ui.admin

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tv.own.owntv.mobile.R
import tv.own.owntv.core.backup.BackupManager
import tv.own.owntv.core.remote.RemoteRelayManager
import tv.own.owntv.core.sync.local.LocalSyncManager
import java.io.File

/**
 * The support technician's actions, on top of the pairing [RemoteRelayManager] already provides.
 *
 * **The customer's device is never given this phone's data, and this phone never takes the
 * customer's beyond playlists.** Every transfer below names its sections explicitly and there is no
 * "send everything" path on purpose: the technician's own profiles, favourites and history have no
 * way into a customer's file, and a pull only ever asks for [CUSTOMER_PULL].
 *
 * Two transports, because the two sides of a pair are not symmetric:
 * - **Push** is the class's own direction. The technician exports a profile and the relay streams it
 *   to the customer, who imports it through the app's normal restore path.
 * - **Pull** cannot be a plain transfer: sending is the caller's job in the relay design (see
 *   [tv.own.owntv.core.sync.remote.RemoteSyncManager]), so the customer has to be the one who sends.
 *   The panel therefore triggers the customer app's own "send my playlists" action over the encrypted
 *   channel and waits for the file to land in [taken].
 * - **Screenshots** are a request the customer answers with their consent dialog, never a pull.
 */
class SupportChannel(
    private val context: Context,
    private val relay: RemoteRelayManager,
    private val localSync: LocalSyncManager,
    private val backups: BackupManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _busy = MutableStateFlow<String?>(null)
    /** The action running right now ("pull", "push", "screenshot"), or null when idle. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _imported = MutableStateFlow<String?>(null)
    /** Set once a customer pull has been imported, for the panel's confirmation line. */
    val imported: StateFlow<String?> = _imported.asStateFlow()

    /**
     * Asks the paired customer to send their playlists, then imports them into [profileId].
     *
     * [profileId] is a profile the technician created for this customer — the whole reason the import
     * lands there is that it is not one of the technician's own.
     */
    fun pull(profileId: Long) {
        run("pull") {
            if (!relay.connected.value) error(context.getString(R.string.admin_err_not_paired))
            val file = awaitPull(profileId, timeoutMs = 120_000) ?: error(context.getString(R.string.admin_err_no_answer))
            val payload = localSync.previewIncoming(file, CUSTOMER_PULL).getOrThrow()
            // profileOverride steers the merge into the customer's profile; without it the file would
            // land in whichever profile matched by name, i.e. possibly the technician's own.
            localSync.apply(
                payload.file,
                CUSTOMER_PULL,
                payload.password,
                deviceSettings = false,
                profileOverride = profileId,
            ).getOrThrow()
            _imported.value = file.name
            file.delete()
        }
    }

    /** Sends the playlists of [profileId] to the customer; they log in to the provider themselves. */
    fun push(profileId: Long) {
        run("push") {
            if (!relay.connected.value) error(context.getString(R.string.admin_err_not_paired))
            val folder = File(context.cacheDir, "support-outgoing").apply {
                mkdirs()
                listFiles()?.forEach { it.delete() }
            }
            val path = backups.export(
                folder,
                sections = PUSH_SECTIONS,
                backupPassword = null,
                profileIds = setOf(profileId),
                recordAsBackup = false,
            ).getOrThrow()
            relay.sendSyncFile(File(path))
        }
    }

    /**
     * Asks the customer for one screenshot. Their device shows its own consent dialog; declining
     * answers nothing at all, so the request just times out and the panel says so.
     */
    fun requestScreenshot() {
        run("screenshot") {
            if (!relay.connected.value) error(context.getString(R.string.admin_err_not_paired))
            relay.requestScreenshot()
        }
    }

    fun clearError() {
        _lastError.value = null
    }

    private fun run(tag: String, block: suspend () -> Unit) {
        scope.launch {
            _lastError.value = null
            _busy.value = tag
            runCatching { block() }
                .onFailure { _lastError.value = it.message ?: it.javaClass.simpleName }
            _busy.value = null
        }
    }

    /**
     * Nudges the customer and waits for their file. The import is scoped to [profileId] by the
     * caller's profile choice, so the file itself only has to arrive.
     */
    private suspend fun awaitPull(profileId: Long, timeoutMs: Long): File? {
        relay.requestSyncTargeted(profileId)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            pulledFile()?.let { return it }
            delay(250)
        }
        return null
    }

    /** The next file the customer sends, drained so the same file is not imported twice. */
    private fun pulledFile(): File? = pendingPull.value.also { if (it != null) pendingPull.value = null }

    private val pendingPull = MutableStateFlow<File?>(null)

    init {
        scope.launch { relay.syncFiles.collect { pendingPull.value = it } }
    }

    companion object {
        /** What a pull may take from the customer: their playlists and the logins that come with them. */
        val CUSTOMER_PULL: Set<BackupManager.Section> = setOf(BackupManager.Section.SOURCES)

        /** What a push may send: the playlists the technician built for this customer, nothing else. */
        val PUSH_SECTIONS: Set<BackupManager.Section> = setOf(BackupManager.Section.SOURCES)
    }
}
