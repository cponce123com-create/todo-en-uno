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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics


@Composable
fun PeriodicTableScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedNumber by rememberSaveable { mutableStateOf(1) }
    val selected=PeriodicElements.byNumber(selectedNumber)!!
    ToolColumn {
        Panel(color=MaterialTheme.colorScheme.primaryContainer) {
            val ink=MaterialTheme.colorScheme.onPrimaryContainer
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                Text(selected.symbol,fontSize=58.sp,lineHeight=64.sp,fontWeight=FontWeight.Bold,color=ink)
                Column {
                    Text(selected.name,style=MaterialTheme.typography.titleLarge,color=ink)
                    Text("Número atómico ${selected.atomicNumber}",color=ink)
                    Text("Grupo ${selected.group} · Período ${selected.period}",color=ink)
                    Text(selected.family.label,color=ink)
                }
            }
        }
        Field(query,{query=it.take(40)},"Símbolo, nombre o número",leading=Ph.magnifyingGlass)
        if(query.isNotBlank()) {
            val found=PeriodicElements.find(query)
            if(found.isEmpty()) Text("No encontramos elementos.")
            found.take(25).forEach { element ->
                Panel(onClick={selectedNumber=element.atomicNumber},padding=4.dp) {
                    Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        ElementTile(element){selectedNumber=element.atomicNumber}
                        Column {
                            Text(element.name,style=MaterialTheme.typography.titleMedium)
                            Text("Número atómico: ${element.atomicNumber}")
                        }
                    }
                }
            }
        } else {
            Text("Desliza hacia los lados y toca un elemento",
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Column(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(3.dp)
            ) {
                Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    (1..18).forEach { group ->
                        Box(Modifier.width(59.dp),contentAlignment=Alignment.Center) {
                            Text("$group",style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                for(period in 1..7) {
                    val periodElements=PeriodicElements.all.filter { it.period==period &&
                        it.family!=ElementFamily.LANTHANIDE && it.family!=ElementFamily.ACTINIDE }
                        .associateBy { it.group }
                    Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                        for(group in 1..18) {
                            val element=periodElements[group]
                            if(element==null) Spacer(Modifier.width(59.dp))
                            else ElementTile(element){selectedNumber=element.atomicNumber}
                        }
                    }
                }
            }
            Text("Lantánidos",style=MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                PeriodicElements.all.filter{it.family==ElementFamily.LANTHANIDE}.forEach { element ->
                    ElementTile(element){selectedNumber=element.atomicNumber}
                }
            }
            Text("Actínidos",style=MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                PeriodicElements.all.filter{it.family==ElementFamily.ACTINIDE}.forEach { element ->
                    ElementTile(element){selectedNumber=element.atomicNumber}
                }
            }
        }
    }
}

@Composable
private fun ElementTile(element: Element,onClick:()->Unit) {
    val tone=when(element.family) {
        ElementFamily.NOBLE->Tone.VIOLET
        ElementFamily.HALOGEN->Tone.CYAN
        ElementFamily.ALKALI->Tone.RED
        ElementFamily.ALKALINE->Tone.ORANGE
        ElementFamily.METALLOID->Tone.GREEN
        ElementFamily.LANTHANIDE->Tone.PINK
        ElementFamily.ACTINIDE->Tone.CLAY
        else->Tone.SLATE
    }
    val background=lerp(MaterialTheme.colorScheme.surfaceContainer,tone.from,if(LocalDark.current).32f else .24f)
    val foreground=MaterialTheme.colorScheme.onSurface
    Column(
        modifier=Modifier.width(59.dp).height(66.dp)
            .background(background,RoundedCornerShape(8.dp))
            .clickable(onClick=onClick)
            .semantics { contentDescription="${element.atomicNumber}: ${element.name}, ${element.family.label}" }
            .padding(4.dp),
        horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.SpaceBetween
    ) {
        Text("${element.atomicNumber}",style=MaterialTheme.typography.labelSmall,color=foreground)
        Text(element.symbol,fontSize=19.sp,fontWeight=FontWeight.Bold,color=foreground)
        Text(element.name,fontSize=8.sp,softWrap=false,maxLines=1,color=foreground)
    }
}
