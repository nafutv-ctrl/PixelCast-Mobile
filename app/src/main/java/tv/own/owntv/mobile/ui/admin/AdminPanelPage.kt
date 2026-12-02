package tv.own.owntv.mobile.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import tv.own.owntv.core.remote.RemoteRelayManager
import tv.own.owntv.mobile.R

/**
 * The support panel: pairing, the three actions, and the "this is what leaves your phone" text that
 * sits above them. Reached only from Settings → Admin, behind the code.
 */
@Composable
fun AdminPanelPage(
    relay: RemoteRelayManager,
    support: SupportChannel,
    customerProfiles: List<Pair<Long, String>>,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val connected by relay.connected.collectAsStateWithLifecycle()
    val busy by support.busy.collectAsStateWithLifecycle()
    val error by support.lastError.collectAsStateWithLifecycle()
    var showCode by remember { mutableStateOf(false) }
    var selected by remember(customerProfiles) { mutableStateOf(customerProfiles.firstOrNull()?.first) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                stringResource(R.string.admin_title),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (connected) stringResource(R.string.admin_paired_on) else stringResource(R.string.admin_not_paired),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (!connected) {
                        Text(
                            stringResource(R.string.admin_pair_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = { showCode = true }) {
                            Text(stringResource(R.string.remote_access_connect))
                        }
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.admin_profile_pick),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        item {
            if (customerProfiles.isEmpty()) {
                Text(
                    stringResource(R.string.admin_no_customer_profile),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    customerProfiles.forEach { (id, name) ->
                        AssistChip(
                            onClick = { selected = id },
                            enabled = selected != id,
                            label = { Text(name) },
                        )
                    }
                }
            }
        }
        item {
            val profile = selected
            OutlinedButton(
                onClick = { profile?.let { support.pull(it) } },
                enabled = connected && profile != null && busy == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        if (busy == "pull") R.string.admin_working else R.string.admin_pull,
                    ),
                )
            }
        }
        item {
            val profile = selected
            OutlinedButton(
                onClick = { profile?.let { support.push(it) } },
                enabled = connected && profile != null && busy == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (busy == "push") R.string.admin_working else R.string.admin_push))
            }
        }
        item {
            OutlinedButton(
                onClick = { support.requestScreenshot() },
                enabled = connected && busy == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        if (busy == "screenshot") R.string.admin_working else R.string.admin_screenshot,
                    ),
                )
            }
        }
        item {
            Text(
                stringResource(R.string.admin_scope_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Last, and the only thing that puts the panel away: a technician hands the phone back
        // without this, and the next person is one tap from the tools.
        item {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    AdminMode.hide()
                    onDone()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.admin_hide))
            }
        }
        // The panel forgets nothing on its own; forgetting is a deliberate, separate action.
        item {
            TextButton(
                onClick = {
                    AdminMode.forget(context)
                    onDone()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.admin_forget))
            }
        }
    }

    if (showCode) {
        PairingCodeDialog(
            onPair = { code ->
                showCode = false
                scope.launch { relay.connect("Technician", code) }
            },
            onDismiss = { showCode = false },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { support.clearError() },
            title = { Text(stringResource(R.string.admin_action_failed)) },
            text = { Text(it) },
            confirmButton = {
                TextButton(onClick = { support.clearError() }) { Text(stringResource(android.R.string.ok)) }
            },
        )
    }
}

@Composable
private fun PairingCodeDialog(onPair: (String) -> Unit, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remote_access_connect)) },
        text = {
            Column {
                Text(stringResource(R.string.remote_access_code_hint), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPair(code) }, enabled = code.isNotBlank()) {
                Text(stringResource(R.string.remote_access_connect))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
