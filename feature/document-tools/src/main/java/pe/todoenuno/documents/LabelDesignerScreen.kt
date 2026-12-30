package pe.todoenuno.documents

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LabelDesignerScreen() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var title by rememberSaveable{mutableStateOf("Producto")}
    var subtitle by rememberSaveable{mutableStateOf("Descripción breve")}
    var price by rememberSaveable{mutableStateOf("S/ 19.90")}
    var code by rememberSaveable{mutableStateOf("SKU-001")}
    var quantity by rememberSaveable{mutableStateOf("24")}
    var theme by rememberSaveable{mutableStateOf(LabelTheme.COMMERCIAL)}
    var status by remember{mutableStateOf("")}
    var exporting by remember{mutableStateOf(false)}
    val count=quantity.toIntOrNull()?.takeIf{it in 1..96}
    val launcher=rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if(uri==null) return@rememberLauncherForActivityResult
        val number=count?:return@rememberLauncherForActivityResult
        exporting=true
        val spec=LabelData(title,subtitle,price,code,number,theme)
        scope.launch{
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use{LabelPdf.write(it,spec)}
                        ?: error("El sistema no permitió crear el PDF.")
                }
            }.onSuccess {status="PDF exportado: $it página(s) A4."}
                .onFailure {status="No se pudo exportar: ${it.localizedMessage}"}
            exporting=false
        }
    }
    ToolColumn {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(18.dp)) {
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                val ink=Color(0xFF192B58)
                Text(title.ifBlank{"Producto"},style=MaterialTheme.typography.titleLarge,maxLines=1,
                    color=if(theme==LabelTheme.COMMERCIAL)Color.White else ink,
                    modifier=if(theme==LabelTheme.COMMERCIAL)Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E3D79)).padding(horizontal=10.dp,vertical=6.dp) else Modifier)
                Text(subtitle,color=ink,maxLines=1)
                Text(price,color=ink,style=MaterialTheme.typography.headlineSmall,maxLines=1)
                if(code.isNotBlank())Text("Código: $code",color=ink,style=MaterialTheme.typography.labelSmall,maxLines=1)
            }
            if(code.isNotBlank())Ico(Ph.qrCode,Modifier.align(Alignment.CenterEnd),56.dp,Color.Black)
        }
        Picker(LabelTheme.entries,theme,label={it.title}){theme=it}
        Field(title,{title=it.take(70)},"Nombre del producto",error=title.isBlank())
        Field(subtitle,{subtitle=it.take(70)},"Descripción")
        Field(price,{price=it.take(70)},"Precio o texto destacado")
        Field(code,{code=it.take(70)},"Código para el QR (opcional)")
        Field(quantity,{quantity=it.filter(Char::isDigit).take(2)},"Cantidad de etiquetas",
            keyboard=KeyboardType.Number,error=count==null)
        MainButton(if(exporting)"Creando PDF…" else "Guardar PDF para imprimir",Modifier.fillMaxWidth(),Ph.filePdf,
            enabled=!exporting && count!=null && title.isNotBlank()) {status="";launcher.launch("Etiquetas-Todo-en-Uno.pdf")}
        Note(if(count!=null)"Salen ${LabelLayout.pages(count)} hoja(s) A4 con 24 etiquetas cada una." else "Puedes crear entre 1 y 96 etiquetas.")
        if(status.isNotBlank())Note(status)
    }
}
