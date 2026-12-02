package tv.own.owntv.mobile.ui.admin

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import tv.own.owntv.core.companion.SupportRequest
import tv.own.owntv.core.remote.RemoteRelayManager
import tv.own.owntv.core.sync.local.LocalSyncManager
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * The customer's side of a technician's request.
 *
 * Mounted once by the app shell. Every request lands in a consent dialog first — the technician
 * cannot screenshot this phone or make it send anything without the person holding it saying yes,
 * and a "no" is final: nothing is captured, nothing is sent, nothing is logged to the far side.
 */
@Composable
fun SupportConsentHost(relay: RemoteRelayManager, localSync: LocalSyncManager, profileIds: Set<Long>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pending by remember { mutableStateOf<SupportRequest?>(null) }
    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        // Declining the system's own capture dialog counts as declining ours.
        if (result.resultCode != Activity.RESULT_OK || result.data == null) return@rememberLauncherForActivityResult
        scope.launch { captureAndSend(context, result.resultCode, result.data!!, relay) }
    }

    LaunchedEffect(Unit) {
        relay.supportRequests.collect { request -> pending = request }
    }

    val request = pending ?: return
    SupportConsentDialog(
        request = request,
        onAllow = {
            pending = null
            when (request) {
                SupportRequest.SCREENSHOT -> {
                    // The system dialog is the real consent; ours only chooses whether to raise it.
                    val manager = context.getSystemService(MediaProjectionManager::class.java)
                    projectionLauncher.launch(manager.createScreenCaptureIntent())
                }
                SupportRequest.SYNC_PUSH_PLAYLISTS ->
                    scope.launch { sendPlaylists(localSync, profileIds) }
            }
        },
        onDeny = { pending = null },
    )
}

/**
 * Sends every profile the customer has, since a technician diagnosing "my playlist is broken" needs
 * to see the playlists, not an arbitrary subset. The file is the ordinary sealed sync container; the
 * logins in it only open for the paired device.
 */
private suspend fun sendPlaylists(localSync: LocalSyncManager, profiles: Set<Long>) {
    if (profiles.isEmpty()) return
    val device = localSync.pairedDevices.first().firstOrNull() ?: return
    localSync.send(device, setOf(tv.own.owntv.core.backup.BackupManager.Section.SOURCES), profiles)
}

/** Grabs one frame of the screen and hands it to the relay. Nothing is recorded; one image. */
private suspend fun captureAndSend(
    context: Context,
    resultCode: Int,
    data: android.content.Intent,
    relay: RemoteRelayManager,
) {
    val manager = context.getSystemService(MediaProjectionManager::class.java)
    val metrics = DisplayMetrics().also {
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .defaultDisplay.getRealMetrics(it)
    }
    val reader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels, android.graphics.PixelFormat.RGBA_8888, 1)
    val projection = manager.getMediaProjection(resultCode, data) ?: return
    val virtual = projection.createVirtualDisplay(
        "owntv-support-shot",
        metrics.widthPixels,
        metrics.heightPixels,
        metrics.densityDpi,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
        reader.surface,
        null,
        null,
    )
    // One frame. The delay gives the display time to mirror before the surface is read.
    kotlinx.coroutines.delay(350)
    val file = runCatching {
        reader.acquireLatestImage()?.use { image ->
            val plane = image.planes[0]
            val bitmap = Bitmap.createBitmap(
                plane.buffer.let { buf ->
                    buf.rewind()
                    val bmp = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
                    bmp.copyPixelsFromBuffer(buf)
                    bmp
                },
            )
            File(context.cacheDir, "support-shot.png").also { out ->
                out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
    }.getOrNull()
    runCatching { virtual?.release() }
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) projection.stop()
        else @Suppress("DEPRECATION") projection.stop()
    }
    runCatching { reader.close() }
    if (file != null) relay.sendScreenshot(file)
}
