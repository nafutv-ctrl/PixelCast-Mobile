package tv.own.owntv.mobile.ui.admin

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import tv.own.owntv.mobile.R

/**
 * The code prompt behind the seven taps. A wrong code closes nothing and reveals nothing — it just
 * says so, so a customer tapping around gets a dialog they can cancel and no way in.
 */
@Composable
fun AdminCodeDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.admin_code_title)) },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(stringResource(R.string.admin_code_body))
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        wrong = false
                    },
                    singleLine = true,
                    isError = wrong,
                    supportingText = if (wrong) ({ Text(stringResource(R.string.admin_code_wrong)) }) else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // A right code only reveals the tools for this session; the shell then draws the
                    // Admin row in Settings, which is where the panel is actually opened from.
                    if (AdminMode.unlock(context, code)) onClose() else wrong = true
                },
                enabled = code.isNotBlank(),
            ) { Text(stringResource(R.string.admin_code_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
