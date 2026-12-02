package tv.own.owntv.mobile.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tv.own.owntv.core.companion.SupportRequest
import tv.own.owntv.mobile.R

/**
 * The one thing standing between a technician and this phone's data. Worded plainly, always shown,
 * never remembered: every request asks again, because "yes to a screenshot on Tuesday" is not "yes
 * to anything on Wednesday".
 */
@Composable
fun SupportConsentDialog(
    request: SupportRequest,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
) {
    val (title, body) = when (request) {
        SupportRequest.SCREENSHOT ->
            stringResource(R.string.support_consent_shot_title) to stringResource(R.string.support_consent_shot_body)
        SupportRequest.SYNC_PUSH_PLAYLISTS ->
            stringResource(R.string.support_consent_sync_title) to stringResource(R.string.support_consent_sync_body)
    }
    AlertDialog(
        onDismissRequest = onDeny,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(body, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.support_consent_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAllow) { Text(stringResource(R.string.support_consent_allow)) }
        },
        dismissButton = {
            TextButton(onClick = onDeny) { Text(stringResource(R.string.support_consent_deny)) }
        },
    )
}
