package pe.todoenuno.peru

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
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import kotlin.math.sqrt

@Composable
fun ParanormalScreen() {
    val context=LocalContext.current
    val manager=remember(context){context.getSystemService(Context.SENSOR_SERVICE) as SensorManager}
    val sensor=remember(manager){manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)}
    var field by remember { mutableStateOf<Float?>(null) }
    var boardLetter by remember { mutableStateOf("?") }
    var boardHistory by remember { mutableStateOf("") }
    var light by remember { mutableIntStateOf(0) }
    var spiritText by remember { mutableStateOf("Silencio") }
    var soundEnabled by remember { mutableStateOf(false) }
    val tone=remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC,45) }.getOrNull() }
    DisposableEffect(tone) { onDispose { tone?.release() } }
    fun beep() {
        if(soundEnabled) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP,120) }
    }
    DisposableEffect(manager,sensor) {
        val listener=object:SensorEventListener {
            override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
            override fun onSensorChanged(event:SensorEvent) {
                if(event.values.size>=3) {
                    val x=event.values[0];val y=event.values[1];val z=event.values[2]
                    field=sqrt(x*x+y*y+z*z)
                }
            }
        }
        if(sensor!=null) manager.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { manager.unregisterListener(listener) }
    }
    var part by rememberSaveable { mutableIntStateOf(0) }
    ToolColumn {
        Note("Solo es un juego. Nada de esto detecta espíritus: las respuestas salen al azar.")
        Picker(listOf(0,1,2,3),part,label={listOf("Tablero","Radio","Sensor","Luz")[it]},
            icon={listOf(Ph.ghost,Ph.broadcast,Ph.magnet,Ph.flashlight)[it]}){part=it}
        when(part) {
            0 -> {
                Text(boardLetter,Modifier.fillMaxWidth(),textAlign=TextAlign.Center,fontSize=64.sp,lineHeight=72.sp,
                    fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                Text(boardHistory.ifBlank{"Haz una pregunta y mueve el indicador"},Modifier.fillMaxWidth(),textAlign=TextAlign.Center)
                fun mark(value:String) {boardLetter=value;boardHistory=(boardHistory+value).takeLast(60)}
                Panel(padding=10.dp,spacing=5.dp) {
                    listOf("ABCDEFG","HIJKLMN","OPQRSTU","VWXYZ").forEach { row ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            row.forEach { letter ->
                                val on=boardLetter==letter.toString()
                                Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if(on)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable{mark(letter.toString())},contentAlignment=Alignment.Center) {
                                    Text(letter.toString(),color=if(on)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf("SÍ","NO","ADIÓS").forEach { word -> SoftButton(word,Modifier.weight(1f)){mark(" $word ")} }
                }
                MainButton("Mover al azar",Modifier.fillMaxWidth(),Ph.shuffle){mark(('A'..'Z').random().toString());beep()}
                TextButton({boardHistory="";boardLetter="?"}){Text("Limpiar")}
            }
            1 -> {
                Text(spiritText,Modifier.fillMaxWidth().padding(vertical=30.dp),textAlign=TextAlign.Center,style=MaterialTheme.typography.headlineMedium)
                MainButton("Barrer frecuencias",Modifier.fillMaxWidth(),Ph.broadcast) {
                    spiritText=listOf("…ruido blanco…","¿Hola?","…interferencia…","Aquí","…silencio…","Tal vez","Vete","Hace frío").random()
                    beep()
                }
                SwitchRow("Pitidos",soundEnabled){soundEnabled=it}
            }
            2 -> {
                Gauge(((field?:0f)/200f),Modifier.fillMaxWidth().height(260.dp)) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Readout(field?.let{"%.0f".format(it)}?:"–",size=60.sp);Text("µT")
                    }
                }
                Text(if(field==null)"Tu teléfono no tiene este sensor" else "Lectura real del sensor magnético. Cambia con metales y aparatos eléctricos.",
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> {
                val colors=listOf(Color(0xFFB00020),Color(0xFF1238C9),Color(0xFF0B7A3B),Color(0xFF6A1B9A))
                Box(Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(28.dp)).background(colors[light%4]))
                MainButton("Cambiar color",Modifier.fillMaxWidth(),Ph.palette){light++}
            }
        }
    }
}
