package tv.own.owntv.mobile.ui.stream

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.koin.compose.koinInject
import tv.own.owntv.mobile.R
import tv.own.owntv.player.OwnTVPlayer

private enum class ScanState { SCAN, CONNECTING, CONNECTED, ERROR }

/**
 * The "Cast to web" sheet. The phone scans the QR that 0x.pe is showing (a random session token),
 * then starts its own local HLS server and registers that token's stream URL with 0x.pe, which
 * redirects the other screen's browser onto the phone's stream.
 */
@Composable
fun StreamToBrowserSheet(onDismiss: () -> Unit) {
    val server = koinInject<LocalStreamServer>()
    val player = koinInject<OwnTVPlayer>()
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(ScanState.SCAN) }
    var failRes by remember { mutableStateOf<Int?>(null) }
    var failText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) { onDispose { server.stop() } }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.stream_to_browser_title), style = MaterialTheme.typography.titleLarge)
                when (state) {
                    ScanState.SCAN -> {
                        Text(
                            stringResource(R.string.stream_to_browser_scan_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        QrCameraScanner { token ->
                            if (state != ScanState.SCAN) return@QrCameraScanner
                            state = ScanState.CONNECTING
                            scope.launch(Dispatchers.IO) {
                                val base = player.currentStreamUrl?.let { server.start(it) }
                                when {
                                    base == null -> {
                                        failRes = R.string.stream_to_browser_start_failed
                                        failText = server.lastError
                                        state = ScanState.ERROR
                                    }
                                    !registerWithOxpe(token, base) -> {
                                        server.stop()
                                        failRes = R.string.stream_to_browser_register_failed
                                        state = ScanState.ERROR
                                    }
                                    else -> state = ScanState.CONNECTED
                                }
                            }
                        }
                    }
                    ScanState.CONNECTING -> {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.stream_to_browser_connecting), style = MaterialTheme.typography.bodyMedium)
                    }
                    ScanState.CONNECTED -> {
                        Text(
                            stringResource(R.string.stream_to_browser_connected),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        DoneRow(onDismiss)
                    }
                    ScanState.ERROR -> {
                        Text(
                            failText ?: stringResource(failRes ?: R.string.stream_to_browser_register_failed),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        DoneRow(onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneRow(onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(onClick = onDismiss) { Text(stringResource(R.string.stream_to_browser_done)) }
    }
}

private const val OXPE_REGISTER = "https://0x.pe/register"

private fun registerWithOxpe(token: String, url: String): Boolean = runCatching {
    val body = """{"token":"$token","url":"$url"}"""
    val req = Request.Builder().url(OXPE_REGISTER)
        .post(body.toRequestBody("application/json".toMediaType()))
        .build()
    OkHttpClient().newCall(req).execute().use { it.isSuccessful }
}.getOrDefault(false)

@Composable
private fun QrCameraScanner(onScanned: (String) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) request.launch(Manifest.permission.CAMERA) }
    if (granted) {
        CameraPreview(onScanned)
    } else {
        Text(stringResource(R.string.local_sync_camera_denied), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CameraPreview(onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onScanned)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val handled = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    AndroidView(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f).padding(vertical = 12.dp),
        factory = { ctx ->
            val view = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    val text = image.decodeQr()
                    image.close()
                    if (text != null && handled.compareAndSet(false, true)) {
                        view.post { callback(text) }
                    }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(ctx))
            view
        },
    )
}

private fun ImageProxy.decodeQr(): String? = runCatching {
    val buffer = planes[0].buffer
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    val source = PlanarYUVLuminanceSource(bytes, planes[0].rowStride, height, 0, 0, width, height, false)
    MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
    }.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
}.getOrNull()
