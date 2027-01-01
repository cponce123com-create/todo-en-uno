package pe.todoenuno.games

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*

/** Ficha de un juego: lo que se ve en su portada y en su menú. */
class GameInfo(val id: String, val title: String, val goal: String, val arcade: Boolean, val landscape: Boolean,
               val sky: Color, val ground: Color, val accent: Color, val ink: Color, val howTo: List<Pair<Int, String>>)

object Games {
    private val Dark = Color(0xFF0B1020)
    val all = listOf(
        GameInfo("snake", "Serpiente", "Come, crece y no te muerdas la cola.", true, false, Color(0xFF0E3B33), Color(0xFF071A1B), Color(0xFF5BE38C), Dark,
            listOf(Ph.joystick to "Gira con la cruceta o deslizando el dedo", Ph.lightning to "Mantén Turbo para correr", Ph.star to "La estrella vale más si llegas rápido")),
        GameInfo("breakout", "Rompebloques", "Rompe todos los bloques sin dejar caer la bola.", true, false, Color(0xFF33195E), Color(0xFF120B2B), Color(0xFFFF8AC9), Dark,
            listOf(Ph.handSwipeRight to "Arrastra el dedo o usa las flechas", Ph.arrowUp to "Lanza la bola y dispara con el láser", Ph.star to "Atrapa los premios que caen")),
        GameInfo("shooter", "Nave espacial", "Resiste las oleadas y derrota a los jefes.", true, false, Color(0xFF14204F), Color(0xFF060815), Color(0xFF6FD6FF), Dark,
            listOf(Ph.joystick to "Mueve con la palanca o arrastrando la nave", Ph.crosshairSimple to "Mantén Fuego para disparar sin parar", Ph.bomb to "La bomba limpia la pantalla")),
        GameInfo("race", "Carrera", "Adelanta autos y llega a cada control antes de que se acabe el tiempo.", true, true, Color(0xFFE8633C), Color(0xFF2B1747), Color(0xFFFFC93D), Color(0xFF3A2200),
            listOf(Ph.arrowsLeftRight to "Gira con las flechas; acelera solo", Ph.lightning to "Turbo gasta la barra, que se recarga", Ph.flag to "Cada control suma segundos")),
        GameInfo("llama", "Llama veloz", "Cruza los Andes saltando piedras y esquivando cóndores.", true, true, Color(0xFF2E8FD0), Color(0xFF8AD4E8), Color(0xFFFFCF4A), Color(0xFF3A2200),
            listOf(Ph.arrowUp to "Salta; otra vez en el aire para doble salto", Ph.arrowDown to "Agáchate cuando venga un cóndor", Ph.coins to "Junta monedas")),
        GameInfo("hockey", "Hockey de mesa", "El primero en meter siete goles gana.", true, false, Color(0xFF0D3C66), Color(0xFF071A33), Color(0xFF59C2FF), Dark,
            listOf(Ph.handTap to "Mueve tu mazo con el dedo", Ph.users to "Dos personas pueden jugar en el mismo teléfono")),
        GameInfo("2048", "2048", "Junta números iguales hasta llegar a 2048.", false, false, Color(0xFF4A2A12), Color(0xFF1B0F0B), Color(0xFFFFB347), Color(0xFF3A1C00),
            listOf(Ph.handSwipeRight to "Desliza o usa la cruceta", Ph.arrowUUpLeft to "Puedes deshacer tus jugadas")),
        GameInfo("blocks", "Encaja bloques", "Coloca las piezas y completa filas o columnas.", false, false, Color(0xFF1B2D6B), Color(0xFF0B1232), Color(0xFF8FA8FF), Dark,
            listOf(Ph.handTap to "Arrastra cada pieza al tablero", Ph.star to "Limpiar varias líneas seguidas multiplica los puntos")),
        GameInfo("mines", "Buscaminas", "Abre todas las casillas sin pisar una mina.", false, false, Color(0xFF274B5C), Color(0xFF0D1E29), Color(0xFF7FE3D4), Dark,
            listOf(Ph.shovel to "Elige Cavar o Bandera y toca una casilla", Ph.handTap to "Mantener pulsado hace lo contrario", Ph.numpad to "El número dice cuántas minas hay alrededor")),
        GameInfo("sudoku", "Sudoku", "Completa cada fila, columna y bloque con los números del 1 al 9.", false, false, Color(0xFF3B2C6E), Color(0xFF130F2A), Color(0xFFC2A8FF), Dark,
            listOf(Ph.handTap to "Toca una casilla y elige el número", Ph.pencilSimple to "Notas apunta posibilidades", Ph.warning to "Con tres errores se acaba")),
        GameInfo("solitaire", "Solitario", "Ordena los cuatro palos del as al rey.", false, false, Color(0xFF0F5A43), Color(0xFF062A21), Color(0xFFFFD873), Color(0xFF3A2200),
            listOf(Ph.handTap to "Toca una carta para moverla sola, o arrástrala", Ph.arrowUUpLeft to "Puedes deshacer sin límite", Ph.lightbulb to "Pide una pista si te trabas")),
        GameInfo("four", "Cuatro en línea", "Junta cuatro fichas seguidas antes que tu rival.", false, false, Color(0xFF17408F), Color(0xFF0A1A44), Color(0xFFFFD23F), Color(0xFF3A2200),
            listOf(Ph.handTap to "Toca la columna donde quieres soltar la ficha", Ph.users to "Juega contra el teléfono o con otra persona")),
    )
    fun find(id: String) = all.firstOrNull { it.id == id }
}
