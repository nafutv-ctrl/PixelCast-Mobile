package tv.own.owntv.mobile.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import tv.own.owntv.core.companion.RemoteControlCommand
import tv.own.owntv.mobile.R
import tv.own.owntv.mobile.ui.components.MobileIcons

/** The television's remote (play/pause, volume, channel, stop), shared by the chatbot and Remote access. */
@Composable
fun RemoteControlSheet(onCommand: (RemoteControlCommand) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1C1C1E), RoundedCornerShape(28.dp))
                .padding(vertical = 22.dp, horizontal = 16.dp),
        ) {
            Text(
                stringResource(R.string.chatbot_remote),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.padding(bottom = 18.dp),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RemoteKeyButton(MobileIcons.KeyboardArrowUp, stringResource(R.string.remote_ch_up)) { onCommand(RemoteControlCommand.CHANNEL_UP) }
                RemoteKeyButton(MobileIcons.KeyboardArrowDown, stringResource(R.string.remote_ch_down)) { onCommand(RemoteControlCommand.CHANNEL_DOWN) }
            }

            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                RemoteKeyButton(MobileIcons.FastRewind, stringResource(R.string.remote_seek_back)) { onCommand(RemoteControlCommand.SEEK_BACK) }
                RemotePlayButton { onCommand(RemoteControlCommand.TOGGLE_PLAY_PAUSE) }
                RemoteKeyButton(MobileIcons.FastForward, stringResource(R.string.remote_seek_forward)) { onCommand(RemoteControlCommand.SEEK_FORWARD) }
            }

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RemoteKeyButton(MobileIcons.VolumeDown, stringResource(R.string.remote_vol_down)) { onCommand(RemoteControlCommand.VOLUME_DOWN) }
                RemoteKeyButton(MobileIcons.VolumeOff, stringResource(R.string.remote_mute)) { onCommand(RemoteControlCommand.MUTE) }
                RemoteKeyButton(MobileIcons.VolumeUp, stringResource(R.string.remote_vol_up)) { onCommand(RemoteControlCommand.VOLUME_UP) }
            }

            Spacer(Modifier.height(16.dp))

            RemoteKeyButton(MobileIcons.Stop, stringResource(R.string.remote_stop)) { onCommand(RemoteControlCommand.STOP) }
        }
    }
}

@Composable
private fun RemoteKeyButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2C2C2E))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFB0B0B5), maxLines = 1)
    }
}

@Composable
private fun RemotePlayButton(onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(Color(0xFF3A86FF))
            .clickable(onClick = onClick),
    ) {
        Icon(MobileIcons.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
    }
}
