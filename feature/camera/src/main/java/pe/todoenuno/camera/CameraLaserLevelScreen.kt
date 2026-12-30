package pe.todoenuno.camera

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.tan

/**
 * Nivel tipo láser VISUAL: dibuja líneas sobre la cámara; NO proyecta luz real.
 * La inclinación es orientativa y debe calibrarse en cada dispositivo.
 */
@Composable
fun CameraLaserLevelScreen() {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current
    val sensors=remember(context){
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val sensor=remember(sensors) {
        sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    var roll by remember { mutableFloatStateOf(0f) }
    var reference by remember { mutableFloatStateOf(0f) }
    var granted by remember { mutableStateOf(
        ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED
    ) }
    var error by remember { mutableStateOf<String?>(null) }
    val launch=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        granted=it
    }
    val previewView=remember(context){
        PreviewView(context).apply {
            implementationMode=PreviewView.ImplementationMode.COMPATIBLE
            scaleType=PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(sensors,sensor) {
        val listener=object:SensorEventListener {
            override fun onSensorChanged(e:SensorEvent) {
                val x=e.values[0].toDouble()
                val y=e.values[1].toDouble()
                if(x.isFinite() && y.isFinite()) {
                    val degrees=Math.toDegrees(atan2(x,y)).toFloat()
                    roll=roll*0.82f+degrees*0.18f
                }
            }
            override fun onAccuracyChanged(s:Sensor?,accuracy:Int){}
        }
        if(sensor!=null)sensors.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_UI)
        onDispose{sensors.unregisterListener(listener)}
    }
    DisposableEffect(granted,lifecycle,previewView) {
        if(!granted)return@DisposableEffect onDispose {}
        val future=ProcessCameraProvider.getInstance(context)
        var cameraProvider:ProcessCameraProvider?=null
        var disposed=false
        future.addListener({
            if(!disposed) {
                runCatching {
                    val provider=future.get()
                    cameraProvider=provider
                    val preview=Preview.Builder().build().apply {
                        setSurfaceProvider(previewView.surfaceProvider)
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycle,CameraSelector.DEFAULT_BACK_CAMERA,preview)
                }.onFailure{ error="No fue posible iniciar la cámara." }
            }
        },ContextCompat.getMainExecutor(context))
        onDispose {
            disposed=true
            cameraProvider?.unbindAll()
        }
    }
    val adjusted=roll-reference
    val aligned=abs(adjusted)<1f
    if(!granted) {
        ToolColumn(centered=true) {
            PermissionCard(Ph.camera,"La cámara muestra lo que quieres alinear, por ejemplo un cuadro. No toma fotos.","Permitir cámara") {
                launch.launch(Manifest.permission.CAMERA)
            }
        }
        return
    }
    KeepScreenOn()
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp).padding(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(Color.Black)) {
            androidx.compose.ui.viewinterop.AndroidView(factory={previewView},modifier=Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()){
                val color=if(aligned)Color(0xFF6BFFA0) else Color(0xFFFFCB45)
                val middle=size.height/2
                val tilt=tan(Math.toRadians(adjusted.coerceIn(-60f,60f).toDouble())).toFloat()
                val raise=(size.width*tilt/2).coerceIn(-size.height/3,size.height/3)
                val lean=(size.height*tilt/2).coerceIn(-size.width/2,size.width/2)
                val a=Offset(0f,middle-raise)
                val b=Offset(size.width,middle+raise)
                drawLine(Color.Black.copy(alpha=.5f),a,b,strokeWidth=4.dp.toPx())
                drawLine(color,a,b,strokeWidth=2.dp.toPx())
                drawLine(color.copy(alpha=.7f),Offset(size.width/2+lean,0f),Offset(size.width/2-lean,size.height),strokeWidth=1.dp.toPx())
            }
            Readout("%.1f°".format(java.util.Locale.ROOT,abs(adjusted)),Modifier.align(Alignment.TopCenter).padding(16.dp),
                size=38.sp,color=if(aligned)Color(0xFF6BFFA0) else Color.White)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            SoftButton("Usar como cero",Modifier.weight(1f),Ph.target,enabled=sensor!=null){reference=roll}
            if(reference!=0f)SoftButton("Restablecer",Modifier.weight(1f),Ph.arrowCounterClockwise){reference=0f}
        }
        if(sensor==null)Note("Este teléfono no tiene el sensor necesario.",warning=true)
        error?.let{Note(it,warning=true)}
        Note("Las líneas siguen la horizontal real aunque gires el teléfono.")
    }
}
