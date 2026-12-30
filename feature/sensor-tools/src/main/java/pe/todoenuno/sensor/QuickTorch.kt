package pe.todoenuno.sensor

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Interruptor de linterna para el inicio. Refleja el estado real aunque se cambie desde el sistema. */
class QuickTorch internal constructor(private val manager: CameraManager, private val id: String?) {
    val available get() = id != null
    var on by mutableStateOf(false)
        internal set

    fun toggle() { id?.let { runCatching { manager.setTorchMode(it, !on) } } }

    internal val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) on = enabled }
        override fun onTorchModeUnavailable(cameraId: String) { if (cameraId == id) on = false }
    }
}

@Composable
fun rememberQuickTorch(): QuickTorch {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val torch = remember(manager) {
        QuickTorch(manager, runCatching {
            manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull())
    }
    DisposableEffect(torch) {
        if (torch.available) manager.registerTorchCallback(torch.callback, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterTorchCallback(torch.callback) }
    }
    return torch
}
