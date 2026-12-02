package tv.own.owntv.mobile.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.core.content.ContextCompat
import tv.own.owntv.mobile.R
import tv.own.owntv.mobile.ui.components.Flashlight
import tv.own.owntv.mobile.ui.components.MobileBottomSheet
import tv.own.owntv.mobile.ui.components.MobileIcons
import tv.own.owntv.mobile.ui.stage.StageSettingRow
import tv.own.owntv.mobile.ui.stage.StageSheetHeader
import tv.own.owntv.mobile.ui.stage.StageSwitch

/**
 * The nav menu's torch: the phone's flash unit on a switch, which is all anyone wants from a torch in
 * a dark room. The sheet only exists while the phone has a flash at all (the bar's lamp is hidden
 * otherwise), so there is no "not available" branch to draw.
 * The nav menu's torch: the phone's flash unit on a switch, which is all anyone wants from a torch in
 * a dark room. The sheet only exists while the phone has a flash at all (the bar's lamp is hidden
 * otherwise), so there is no "not available" branch to draw.
 *
 * Android has required `CAMERA` to drive the torch since Marshmallow, so the first On asks for it;
 * refusing closes the sheet with the lamp off rather than leaving a switch that does nothing. A
 * second permission ask comes not from us but from the system, and the switch just stays off.
 */
@Composable
fun FlashlightSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val on by Flashlight.on.collectAsState()

    fun apply(want: Boolean) {
        if (want && !Flashlight.hasPermission(context)) {
            onDismiss()
            return
        }
        Flashlight.set(context, want)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Flashlight.set(context, true) else onDismiss()
    }

    MobileBottomSheet(onDismissRequest = onDismiss, title = stringResource(R.string.flashlight_title)) {
        StageSheetHeader(title = stringResource(R.string.flashlight_title))
        StageSettingRow(
            title = stringResource(R.string.flashlight),
            icon = MobileIcons.Flashlight,
            subtitle = stringResource(R.string.flashlight_desc),
            role = Role.Switch,
            onClick = {
                val want = !on
                val needsPermission = want && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) permission.launch(Manifest.permission.CAMERA) else apply(want)
            },
            modifier = androidx.compose.ui.Modifier.padding(horizontal = 6.dp),
            minHeight = 48.dp,
        ) { StageSwitch(on) }
    }
}
