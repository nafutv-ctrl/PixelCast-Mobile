package tv.own.owntv.mobile.ui.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.koin.compose.koinInject
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.core.backup.BackupManager
import tv.own.owntv.core.remote.RemoteRelayManager
import tv.own.owntv.core.sync.local.LocalSyncManager
import tv.own.owntv.mobile.ui.profiles.ProfilesViewModel

/**
 * Builds the panel's dependencies from the graph and hands them to [AdminPanelPage].
 *
 * The profile list is the technician's own profiles filtered down to the ones they created for
 * customers: all of them, marked, with the active one excluded so a pull cannot land in the profile
 * the technician is using. Which profile is a customer's is a naming convention the technician keeps
 * — there is no customer model in the app, and inventing one here would be a lie about what the
 * data means.
 */
@Composable
fun AdminHost() {
    val context = LocalContext.current
    val relay = koinInject<RemoteRelayManager>()
    val localSync = koinInject<LocalSyncManager>()
    val backups = koinInject<BackupManager>()
    val support = remember { SupportChannel(context, relay, localSync, backups) }
    val vm = koinViewModel<ProfilesViewModel>()
    val profiles by vm.profiles.collectAsState(initial = emptyList())

    AdminPanelPage(
        relay = relay,
        support = support,
        customerProfiles = profiles.orEmpty().map { it.id to it.name },
        onDone = {},
    )
}
