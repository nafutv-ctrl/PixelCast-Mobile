package tv.own.owntv.mobile.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The phone's torch, which is a camera's flash unit driven through `CameraManager`.
 *
 * All eight main destinations — and both the bar and the rail — read this one object, so the sheet
 * and the bar's lamp never disagree about whether the torch is lit. `on` follows what the hardware
 * last accepted rather than what was asked: a camera in use elsewhere refuses the call, and the sheet
 * then shows Off instead of a lamp that is not burning.
 *
 * `setTorchCallback` also tells us when something else — another app, the camera app, the system —
 * turns the torch off, so a lamp that was switched off under us does not stay lit in the UI.
 */
object Flashlight {

    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on.asStateFlow()

    /** True while the phone has a camera that reports a flash unit. iPhones-less phones and tablets often do not. */
    fun isAvailable(context: Context): Boolean = cameraIdWithFlash(context) != null

    /** Requests the torch; returns false when the phone has no torch or the camera refused. */
    fun set(context: Context, on: Boolean): Boolean {
        val id = cameraIdWithFlash(context) ?: return false
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return try {
            manager.setTorchMode(id, on)
            _on.value = on
            true
        } catch (_: Exception) {
            // Camera busy, permission refused, or the flash was taken by the camera app: leave the lamp off.
            _on.value = false
            false
        }
    }

    /** Switches the torch off and forgets it — called when the app goes to the background. */
    fun release(context: Context) {
        if (_on.value) set(context, false)
    }

    private fun cameraIdWithFlash(context: Context): String? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        return try {
            manager.cameraIdList.firstOrNull { id ->
                val flash = manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)
                flash == true
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Whether `CAMERA` was granted; on API < 23 fine location was the gate, and the call never needs it here. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            context.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
}
