package tv.own.owntv.mobile.ui.stream

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * A tiny local HTTP server that re-streams the current channel to a browser on the same Wi-Fi.
 *
 * MPEG-TS (`.ts`) cannot play in a browser, so this transmuxes it to HLS on the fly with the bundled
 * static FFmpeg binary — video is copied (H.264 stays H.264, no re-encode), only the audio is
 * transcoded to AAC (EAC3 is not a browser codec) and the container is remuxed to HLS segments. The
 * server then serves those files at `/stream.m3u8` + `/seg_*.ts` behind a small hls.js page.
 */
class LocalStreamServer(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var server: ServerSocket? = null
    private var outputDir: File? = null
    private var ffmpegProcess: Process? = null
    @Volatile private var running = false

    /** The reason the last [start] failed, for the UI to show (instead of a generic message). */
    var lastError: String? = null
        private set

    /** Extracts the right-ABI static ffmpeg binary from assets once, then returns its path. */
    private val ffmpegBinary: File? by lazy {
        val abi = Build.SUPPORTED_ABIS.firstOrNull { it == "arm64-v8a" || it == "x86_64" }
            ?: "arm64-v8a"
        runCatching {
            // codeCacheDir, not filesDir: some devices mount the data partition noexec, and
            // codeCacheDir is the one dir Android guarantees is executable.
            val dest = File(context.codeCacheDir, "ffmpeg-$abi")
            if (!dest.exists()) {
                context.assets.open("ffmpeg/$abi/ffmpeg").use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.setExecutable(true, true)
            }
            // The NDK C++ runtime, extracted beside it so LD_LIBRARY_PATH can satisfy the
            // binary's libc++_shared.so NEEDED entry (it is not in /system).
            val cxx = File(context.codeCacheDir, "libc++_shared.so")
            if (!cxx.exists()) {
                context.assets.open("ffmpeg/$abi/libc++_shared.so").use { input ->
                    cxx.outputStream().use { output -> input.copyTo(output) }
                }
            }
            Log.e("CastWeb", "ffmpeg extracted to $dest (${dest.length()} bytes, exec=${dest.canExecute()})")
            dest
        }.onFailure { Log.e("CastWeb", "ffmpeg extract failed: ${it.message}") }.getOrNull()
    }

    /** Starts on [port] (0 = auto) and returns the base URL `http://ip:port/`; null on failure. */
    fun start(url: String, port: Int = 0): String? {
        stop()
        lastError = null
        val dir = File(context.cacheDir, "cast").apply { deleteRecursively(); mkdirs() }
        val process = startTranscode(url, dir)
        if (process == null) {
            lastError = lastError ?: "FFmpeg start failed"
            return null
        }
        ffmpegProcess = process
        outputDir = dir
        return runCatching {
            val s = ServerSocket(port)
            server = s
            running = true
            scope.launch { acceptLoop(s) }
            val ip = localIp() ?: "127.0.0.1"
            "http://$ip:${s.localPort}/"
        }.getOrNull().also { base ->
            if (base == null) {
                lastError = "ServerSocket start failed"
                process.destroyForcibly()
                dir.deleteRecursively()
                ffmpegProcess = null
                outputDir = null
            }
        }
    }

    fun stop() {
        running = false
        ffmpegProcess?.destroyForcibly()
        ffmpegProcess = null
        runCatching { server?.close() }
        server = null
        outputDir?.deleteRecursively()
        outputDir = null
    }

    private fun startTranscode(url: String, dir: File): Process? {
        val binary = ffmpegBinary
        if (binary == null) {
            lastError = "ffmpeg binary not extracted"
            return null
        }
        val args = listOf(
            "-i", url,
            "-c:v", "copy",
            "-c:a", "aac",
            "-b:a", "128k",
            "-ac", "2",
            "-f", "hls",
            "-hls_time", "2",
            "-hls_list_size", "6",
            "-hls_flags", "delete_segments",
            "-hls_segment_filename", File(dir, "seg_%05d.ts").absolutePath,
            File(dir, "index.m3u8").absolutePath,
        )
        return runCatching {
            val pb = ProcessBuilder(listOf(binary.absolutePath) + args).redirectErrorStream(true)
            // The FFmpeg binary links libc++_shared.so (the NDK C++ runtime). That is NOT in
            // /system, so the dynamic linker only finds it via LD_LIBRARY_PATH pointing at the
            // app's native-lib dir — without this, exec fails with ENOENT.
            runCatching { pb.environment()["LD_LIBRARY_PATH"] = context.codeCacheDir.absolutePath }
            pb.start()
        }.onFailure { Log.e("CastWeb", "ProcessBuilder failed: ${it.message}"); lastError = it.message }.getOrNull()
    }

    private fun acceptLoop(s: ServerSocket) {
        while (running) {
            val socket = runCatching { s.accept() }.getOrNull() ?: break
            scope.launch { handle(socket) }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val path = parts[1].substringBefore('?')
            val out: OutputStream = s.getOutputStream()
            when {
                path == "/" -> servePlayer(out)
                path == "/stream.m3u8" -> serveFile("index.m3u8", "application/vnd.apple.mpegurl", out)
                else -> serveFile(path.removePrefix("/"), "video/mp2t", out)
            }
            out.flush()
        }
    }

    private fun serveFile(name: String, contentType: String, out: OutputStream) {
        val dir = outputDir ?: return serve404(out)
        if (name.isEmpty() || name.contains("..") || name.contains('/')) return serve404(out)
        val f = File(dir, name)
        if (!f.isFile) return serve404(out)
        writeResponse(out, contentType, f.readBytes())
    }

    private fun servePlayer(out: OutputStream) {
        val html = """
            <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <script src="https://cdn.jsdelivr.net/npm/hls.js@1"></script>
            <style>body{background:#000;margin:0}video{width:100%;height:100vh}</style></head><body>
            <video id="v" controls autoplay></video>
            <script>if(Hls.isSupported()){var h=new Hls();h.loadSource('/stream.m3u8');h.attachMedia(v)}else if(v.canPlayType('application/vnd.apple.mpegurl')){v.src='/stream.m3u8'}</script>
            </body></html>
        """.trimIndent()
        writeResponse(out, "text/html; charset=utf-8", html.toByteArray())
    }

    private fun serve404(out: OutputStream) = writeResponse(out, "text/plain", "not found".toByteArray(), code = 404)

    private fun writeResponse(out: OutputStream, contentType: String, body: ByteArray, code: Int = 200) {
        val status = if (code == 200) "200 OK" else "404 Not Found"
        val header = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray())
        out.write(body)
    }

    private fun localIp(): String? = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it.isSiteLocalAddress && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()
}
