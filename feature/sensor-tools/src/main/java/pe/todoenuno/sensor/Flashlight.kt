package pe.todoenuno.sensor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import pe.todoenuno.design.*
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.random.Random

private enum class TorchMode(val title:String){
    NORMAL("Normal"),SOS("SOS"),STROBE("Estrobo"),CANDLE("Vela")
}

/** Flash físico opcional. Apaga la luz siempre al salir de la pantalla. */
@Composable
fun FlashlightScreen() {
    val context=LocalContext.current
    val manager=remember(context){context.getSystemService(Context.CAMERA_SERVICE) as CameraManager}
    val flashId=remember(manager) {
        runCatching{
            manager.cameraIdList.firstOrNull{
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)==true
            }
        }.getOrNull()
    }
    val maxStrength=remember(manager,flashId) {
        if(Build.VERSION.SDK_INT>=33 && flashId!=null)
            runCatching{
                manager.getCameraCharacteristics(flashId).get(
                    CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL
                )?:1
            }.getOrDefault(1)
        else 1
    }.coerceAtLeast(1)
    var strength by remember { mutableFloatStateOf(1f) }
    var enabled by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(TorchMode.NORMAL) }
    var owned by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var autoOffMinutes by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOwned by rememberUpdatedState(owned)
    val latestMode by rememberUpdatedState(mode)

    fun switch(on:Boolean,level:Int=strength.toInt()) {
        val id=flashId?:return
        runCatching {
            if(on && Build.VERSION.SDK_INT>=33 && maxStrength>1)
                manager.turnOnTorchWithStrengthLevel(id,level.coerceIn(1,maxStrength))
            else manager.setTorchMode(id,on)
        }.onSuccess {
            owned=on;enabled=on;error=null
        }.onFailure {
            error="El flash no está disponible o está ocupado por otra app."
            enabled=false
        }
    }

    DisposableEffect(lifecycleOwner, manager, flashId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                mode = TorchMode.NORMAL
                if (latestOwned && flashId != null) {
                    runCatching { manager.setTorchMode(flashId, false) }
                    owned = false
                    enabled = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(enabled, mode, autoOffMinutes) {
        if (enabled && mode == TorchMode.NORMAL && autoOffMinutes > 0) {
            delay(autoOffMinutes * 60_000L)
            switch(false)
        }
    }

    DisposableEffect(manager,flashId) {
        val callback=object:CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId:String,isEnabled:Boolean) {
                if(cameraId==flashId)enabled=isEnabled
            }
            override fun onTorchModeUnavailable(cameraId:String) {
                if(cameraId==flashId)enabled=false
            }
        }
        if(flashId!=null)manager.registerTorchCallback(callback,Handler(Looper.getMainLooper()))
        onDispose {
            if(flashId!=null) {
                if(latestOwned || latestMode!=TorchMode.NORMAL)
                    runCatching{manager.setTorchMode(flashId,false)}
                manager.unregisterTorchCallback(callback)
            }
        }
    }
    LaunchedEffect(mode,flashId) {
        if(mode==TorchMode.NORMAL || flashId==null)return@LaunchedEffect
        try {
            when(mode) {
                TorchMode.SOS -> while(true) {
                    // Morse: S (...), O (---), S (...)
                    for((count,duration) in listOf(3 to 200L,3 to 600L,3 to 200L)) {
                        repeat(count) {
                            switch(true)
                            delay(duration)
                            switch(false)
                            delay(200L)
                        }
                        delay(450L)
                    }
                    delay(1300L)
                }
                TorchMode.STROBE -> while(true) {
                    switch(true);delay(250L)
                    switch(false);delay(250L)
                }
                TorchMode.CANDLE -> {
                    switch(true,level=1)
                    while(true){
                        if(Build.VERSION.SDK_INT>=33 && maxStrength>1)
                            switch(true,level=Random.nextInt(1,maxStrength+1).coerceAtMost(2))
                        delay(600L)
                    }
                }
                TorchMode.NORMAL -> Unit
            }
        } finally {
            runCatching{manager.setTorchMode(flashId,false)}
            owned=false
            enabled=false
        }
    }

    val on=enabled || mode!=TorchMode.NORMAL
    ToolColumn(centered=true,spacing=20.dp) {
        RoundAction(Ph.flashlight,if(on)"Apagar" else "Encender",size=208.dp,enabled=flashId!=null,
            primary=on,color=Tone.AMBER.from) {
            if(mode!=TorchMode.NORMAL)mode=TorchMode.NORMAL else switch(!enabled)
        }
        Text(when {
            flashId==null->"Este teléfono no tiene flash"
            mode!=TorchMode.NORMAL->"Modo ${mode.title}"
            enabled->"Encendida"
            else->"Toca para encender"
        },style=MaterialTheme.typography.titleLarge)
        if(flashId!=null)Picker(TorchMode.entries,mode,centered=true,label={it.title}) { option ->
            if(enabled)switch(false)
            mode=option
        }
        if(Build.VERSION.SDK_INT>=33 && maxStrength>1 && mode==TorchMode.NORMAL) Panel {
            Text("Intensidad",style=MaterialTheme.typography.titleMedium)
            Slider(
                value=strength,
                onValueChange={strength=it.coerceIn(1f,maxStrength.toFloat())},
                valueRange=1f..maxStrength.toFloat(),
                onValueChangeFinished={if(enabled)switch(true)}
            )
        }
        if(flashId!=null && mode==TorchMode.NORMAL) Panel {
            Text("Apagado automático",style=MaterialTheme.typography.titleMedium)
            Picker(listOf(0,1,5,10),autoOffMinutes,label={if(it==0)"No" else "$it min"}){autoOffMinutes=it}
        }
        error?.let {Note(it,warning=true)}
        if(mode==TorchMode.STROBE)Note("El parpadeo puede afectar a personas fotosensibles.",warning=true)
        if(mode==TorchMode.SOS)Note("Es una señal de luz. No llama a emergencias.")
    }
}
