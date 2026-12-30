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
import java.math.BigDecimal
import java.math.MathContext

data class PhysicsFormula(
    val id: String,
    val title: String,
    val expression: String,
    val variableA: String,
    val variableB: String,
    val resultName: String,
    val explanation: String,
    val unit: String,
)

object PhysicsCatalog {
    val formulas = listOf(
        PhysicsFormula("speed","Velocidad media","v = d / t","Distancia d (m)","Tiempo t (s)","Velocidad v","Distancia recorrida dividida entre tiempo.","m/s"),
        PhysicsFormula("acceleration","Aceleración media","a = Δv / Δt","Cambio de velocidad Δv (m/s)","Tiempo Δt (s)","Aceleración a","Variación de velocidad por unidad de tiempo.","m/s²"),
        PhysicsFormula("force","Segunda ley de Newton","F = m · a","Masa m (kg)","Aceleración a (m/s²)","Fuerza F","Fuerza neta de un cuerpo.","N"),
        PhysicsFormula("work","Trabajo mecánico","W = F · d","Fuerza F (N)","Desplazamiento d (m)","Trabajo W","Supone fuerza paralela al desplazamiento.","J"),
        PhysicsFormula("kinetic","Energía cinética","Eₖ = ½ · m · v²","Masa m (kg)","Velocidad v (m/s)","Energía Eₖ","Energía de movimiento (modelo clásico).","J"),
        PhysicsFormula("potential","Energía potencial gravitatoria","Eₚ = m · g · h","Masa m (kg)","Altura h (m)","Energía Eₚ","Usa g = 9.81 m/s², cerca de la superficie terrestre.","J"),
        PhysicsFormula("power","Potencia mecánica","P = W / t","Trabajo W (J)","Tiempo t (s)","Potencia P","Rapidez de realización de trabajo.","W"),
        PhysicsFormula("density","Densidad","ρ = m / V","Masa m (kg)","Volumen V (m³)","Densidad ρ","Masa por volumen.","kg/m³"),
        PhysicsFormula("pressure","Presión","p = F / A","Fuerza F (N)","Área A (m²)","Presión p","Fuerza perpendicular distribuida en una superficie.","Pa"),
        PhysicsFormula("ohm","Ley de Ohm","V = I · R","Corriente I (A)","Resistencia R (Ω)","Voltaje V","Aproximación de materiales óhmicos.","V"),
        PhysicsFormula("electric","Potencia eléctrica","P = V · I","Tensión V (V)","Corriente I (A)","Potencia P","En corriente continua o con factor de potencia apropiado.","W"),
        PhysicsFormula("frequency","Frecuencia","f = 1 / T","Período T (s)","Factor (introducir 1)","Frecuencia f","Inverso del período. El segundo campo debe valer 1.","Hz"),
    )

    fun solve(id: String,a: Double,b: Double): Result<Double> = runCatching {
        require(a.isFinite() && b.isFinite()) { "Introduce valores finitos." }
        val value=when(id) {
            "speed","acceleration","power","density","pressure" -> {
                require(b!=0.0) { "El divisor no puede ser cero." }
                a/b
            }
            "force","work","ohm","electric" -> a*b
            "kinetic" -> 0.5*a*b*b
            "potential" -> a*9.81*b
            "frequency" -> {
                require(a>0) { "El período debe ser positivo." }
                1/a
            }
            else -> error("Fórmula desconocida")
        }
        require(value.isFinite()) { "Resultado fuera de rango." }
        value
    }
}

@Composable
fun PhysicsToolsScreen() {
    val context=LocalContext.current
    var current by rememberSaveable{mutableStateOf("speed")}
    var a by rememberSaveable{mutableStateOf("100")}
    var b by rememberSaveable{mutableStateOf("10")}
    val formula=PhysicsCatalog.formulas.first{it.id==current}
    // La frecuencia solo depende del período.
    val single=current=="frequency"
    val first=a.replace(',','.').toDoubleOrNull()
    val second=if(single)1.0 else b.replace(',','.').toDoubleOrNull()
    val result=if(first!=null && second!=null)PhysicsCatalog.solve(current,first,second) else null
    ToolColumn {
        Picker(PhysicsCatalog.formulas,formula,label={it.title}) {current=it.id;a="";b=""}
        Panel(color=MaterialTheme.colorScheme.primaryContainer,padding=22.dp) {
            val ink=MaterialTheme.colorScheme.onPrimaryContainer
            Text(formula.expression,Modifier.fillMaxWidth(),textAlign=TextAlign.Center,style=MaterialTheme.typography.displaySmall,color=ink)
            Text(formula.explanation,Modifier.fillMaxWidth(),textAlign=TextAlign.Center,color=ink)
        }
        Field(a,{a=it.take(20)},formula.variableA,keyboard=KeyboardType.Decimal)
        if(!single)Field(b,{b=it.take(20)},formula.variableB,keyboard=KeyboardType.Decimal)
        val shown=result?.getOrNull()?.let{BigDecimal.valueOf(it).round(MathContext(8)).stripTrailingZeros().toPlainString()}
        Panel(onClick={shown?.let{context.copyText("Resultado",it)}}) {
            Text(formula.resultName,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Readout(shown ?: "–",unit=formula.unit,size=34.sp)
        }
        result?.exceptionOrNull()?.message?.let{Note(it,warning=true)}
    }
}
