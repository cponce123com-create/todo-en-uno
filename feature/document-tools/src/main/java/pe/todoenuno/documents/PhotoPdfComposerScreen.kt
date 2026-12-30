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
import androidx.compose.ui.layout.ContentScale
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mini editor de composición local, máximo 10 fotos por documento.
 * Ajustes por imagen y layouts A4 de 1/2/4 imágenes, sin subir fotos a la nube.
 */
@Composable
fun PhotoPdfComposerScreen() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var images by remember {mutableStateOf<List<PhotoLayout>>(emptyList())}
    var selected by remember{mutableStateOf(0)}
    var grid by remember{mutableStateOf(PhotoGrid.FULL)}
    var thumbnail by remember{mutableStateOf<Bitmap?>(null)}
    var status by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { selectedUris ->
        val unique=selectedUris.distinct().filterNot {uri->images.any{it.uri==uri}}
        val free=PhotoPdfComposer.MAX_IMAGES-images.size
        images=images+unique.take(free).map{PhotoLayout(it)}
        if(selectedUris.size>free)status="Se añadieron como máximo 10 imágenes."
        selected=selected.coerceIn(0,(images.size-1).coerceAtLeast(0))
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri ->
        if(uri!=null && images.isNotEmpty()) {
            busy=true
            val snapshot=images.toList()
            val type=grid
            scope.launch{
                runCatching {
                    withContext(Dispatchers.IO){
                        context.contentResolver.openOutputStream(uri)?.use{
                            PhotoPdfComposer.compose(context,snapshot,type,it)
                        }?:error("No se pudo crear el archivo.")
                    }
                }.onSuccess{status="PDF guardado correctamente ($it página/s)."}
                    .onFailure{status="Error al exportar: ${it.message}"}
                busy=false
            }
        }
    }
    val current=images.getOrNull(selected)
    LaunchedEffect(current?.uri) {
        thumbnail=null
        if(current!=null)thumbnail=withContext(Dispatchers.IO){runCatching{Photos.read(context,current.uri,900)}.getOrNull()}
    }
    fun change(update:(PhotoLayout)->PhotoLayout) {
        images=images.mapIndexed {i,old->if(i==selected)update(old) else old}
    }
    fun move(by:Int) {
        val to=selected+by
        if(to !in images.indices)return
        images=images.toMutableList().apply{add(to,removeAt(selected))}
        selected=to
    }
    ToolColumn {
        if(images.isEmpty()) {
            EmptyState(Ph.filePdf,"Convierte tus fotos en un PDF","Hasta 10 fotos. Se procesan en tu teléfono.")
            MainButton("Elegir fotos",Modifier.fillMaxWidth(),Ph.image){pick.launch("image/*")}
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                images.forEachIndexed {index,_->
                    val on=index==selected
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                        .background(if(on)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable{selected=index},contentAlignment=Alignment.Center) {
                        Text("${index+1}",color=if(on)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            style=MaterialTheme.typography.titleMedium)
                    }
                }
                if(images.size<PhotoPdfComposer.MAX_IMAGES)IconAction(Ph.plus,"Añadir fotos",filled=true){pick.launch("image/*")}
            }
            if(current!=null) {
                Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(18.dp)).background(Color.White),contentAlignment=Alignment.Center) {
                    val bmp=thumbnail
                    if(bmp!=null)Image(bmp.asImageBitmap(),"Foto ${selected+1}",Modifier.fillMaxSize().graphicsLayer {
                        val turned=current.rotation%180!=0
                        // Mismo encaje que el PDF: al girar, la foto se ajusta a la nueva orientación.
                        val w=if(turned)bmp.height.toFloat() else bmp.width.toFloat()
                        val h=if(turned)bmp.width.toFloat() else bmp.height.toFloat()
                        val fit=minOf(size.width/w,size.height/h)/minOf(size.width/bmp.width,size.height/bmp.height)
                        scaleX=current.zoom*fit;scaleY=current.zoom*fit
                        rotationZ=current.rotation.toFloat()
                        translationX=current.horizontal*size.width*.35f
                        translationY=current.vertical*size.height*.35f
                    },contentScale=ContentScale.Fit)
                    else CircularProgressIndicator()
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    IconAction(Ph.caretLeft,"Mover antes",filled=true,enabled=selected>0){move(-1)}
                    IconAction(Ph.caretRight,"Mover después",filled=true,enabled=selected<images.lastIndex){move(1)}
                    IconAction(Ph.arrowClockwise,"Girar",filled=true){change{it.copy(rotation=(it.rotation+90)%360)}}
                    IconAction(Ph.arrowCounterClockwise,"Restablecer ajustes",filled=true){change{PhotoLayout(it.uri)}}
                    IconAction(Ph.trash,"Quitar foto",filled=true){
                        images=images.filterIndexed{i,_->i!=selected}
                        selected=selected.coerceAtMost((images.size-1).coerceAtLeast(0))
                    }
                }
                Panel(spacing=2.dp) {
                    listOf(Triple("Tamaño",current.zoom,.5f..2.5f),Triple("Horizontal",current.horizontal,-1f..1f),
                        Triple("Vertical",current.vertical,-1f..1f)).forEachIndexed {index,(name,value,range)->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(name,Modifier.width(88.dp),style=MaterialTheme.typography.labelLarge)
                            Slider(value,{v->change{when(index){0->it.copy(zoom=v);1->it.copy(horizontal=v);else->it.copy(vertical=v)}}},valueRange=range)
                        }
                    }
                }
            }
            Picker(PhotoGrid.entries,grid,label={it.title}){grid=it}
            MainButton(if(busy)"Creando PDF…" else "Guardar PDF",Modifier.fillMaxWidth(),Ph.filePdf,enabled=!busy){
                export.launch("Fotos-Todo-en-Uno.pdf")
            }
        }
        if(status.isNotBlank())Note(status)
    }
}
