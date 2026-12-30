package pe.todoenuno.education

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
import androidx.compose.ui.text.drawText
import kotlin.math.sqrt
import java.util.Locale

enum class NotableTriangle(val label: String,val small:Double,val large:Double,val hyp:Double,val angles:String) {
    TRIANGLE_45("45°–45°–90°",1.0,1.0,sqrt(2.0),"45°, 45° y 90°"),
    TRIANGLE_30("30°–60°–90°",1.0,sqrt(3.0),2.0,"30°, 60° y 90°"),
    TRIANGLE_345("3–4–5",3.0,4.0,5.0,"≈36.87°, ≈53.13° y 90°"),
}
enum class KnownSide(val label:String){SMALL("Cateto menor"),LARGE("Cateto mayor"),HYP("Hipotenusa")}
data class TriangleSolution(val small:Double,val large:Double,val hyp:Double)

object TriangleMath {
    fun solve(type:NotableTriangle,side:KnownSide,length:Double):TriangleSolution {
        require(length>0.0 && length.isFinite()) { "Introduce una longitud positiva." }
        val base=when(side){
            KnownSide.SMALL->type.small
            KnownSide.LARGE->type.large
            KnownSide.HYP->type.hyp
        }
        val factor=length/base
        return TriangleSolution(type.small*factor,type.large*factor,type.hyp*factor)
    }
}

@Composable
fun NotableTrianglesScreen() {
    var type by rememberSaveable { mutableStateOf(NotableTriangle.TRIANGLE_30) }
    var side by rememberSaveable { mutableStateOf(KnownSide.SMALL) }
    var length by rememberSaveable { mutableStateOf("5") }
    val solution=length.replace(',','.').toDoubleOrNull()?.let { runCatching {TriangleMath.solve(type,side,it)}.getOrNull() }
    val scheme=MaterialTheme.colorScheme
    val measurer=androidx.compose.ui.text.rememberTextMeasurer()
    ToolColumn {
        Picker(NotableTriangle.entries,type,label={it.label}){type=it}
        Panel {
            Canvas(Modifier.fillMaxWidth().height(230.dp).padding(12.dp)) {
                // Se dibuja con las proporciones reales del triángulo elegido.
                val scale=minOf((size.width-70.dp.toPx())/type.large.toFloat(),(size.height-40.dp.toPx())/type.small.toFloat())
                val w=type.large.toFloat()*scale;val h=type.small.toFloat()*scale
                val corner=Offset((size.width-w)/2+16.dp.toPx(),(size.height+h)/2-10.dp.toPx())
                val top=corner-Offset(0f,h);val right=corner+Offset(w,0f)
                val shape=Path().apply{moveTo(corner.x,corner.y);lineTo(top.x,top.y);lineTo(right.x,right.y);close()}
                drawPath(shape,scheme.primaryContainer)
                drawPath(shape,scheme.primary,style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(),join=StrokeJoin.Round))
                val mark=14.dp.toPx()
                drawLine(scheme.primary,corner-Offset(0f,mark),corner+Offset(mark,-mark),2.dp.toPx())
                drawLine(scheme.primary,corner+Offset(mark,-mark),corner+Offset(mark,0f),2.dp.toPx())
                fun label(text:String,at:Offset) {
                    val m=measurer.measure(text,androidx.compose.ui.text.TextStyle(fontFamily=Digits,fontSize=15.sp,color=scheme.onSurface))
                    drawText(m,topLeft=at-Offset(m.size.width/2f,m.size.height/2f))
                }
                label(solution?.small?.format()?:"a",Offset(corner.x-28.dp.toPx(),corner.y-h/2))
                label(solution?.large?.format()?:"b",Offset(corner.x+w/2,corner.y+16.dp.toPx()))
                label(solution?.hyp?.format()?:"c",Offset(corner.x+w/2+22.dp.toPx(),corner.y-h/2-14.dp.toPx()))
            }
            Text("Ángulos: ${type.angles}",color=scheme.onSurfaceVariant)
        }
        Text("Conozco…",style=MaterialTheme.typography.titleMedium)
        Picker(KnownSide.entries,side,label={it.label}){side=it}
        Field(length,{length=it.take(16)},side.label,keyboard=KeyboardType.Decimal,error=solution==null)
        StatGrid(listOf(Triple(Ph.triangle,"Cateto menor",solution?.small?.format()?:"–"),
            Triple(Ph.triangle,"Cateto mayor",solution?.large?.format()?:"–"),
            Triple(Ph.triangle,"Hipotenusa",solution?.hyp?.format()?:"–")),columns=3)
    }
}
private fun Double.format():String=String.format(Locale.ROOT,"%.3f",this).trimEnd('0').trimEnd('.')
