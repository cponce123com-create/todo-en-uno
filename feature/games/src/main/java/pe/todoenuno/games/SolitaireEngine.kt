package pe.todoenuno.games

import kotlin.random.Random

/** Carta 0..51: palo = carta / 13 (♠ ♥ ♣ ♦) y valor = carta % 13 + 1. */
val Int.suit get() = this / 13
val Int.rank get() = this % 13 + 1
val Int.red get() = suit % 2 == 1

data class Pile(val down: List<Int>, val up: List<Int>)

/** De dónde sale o a dónde llega una jugada. */
sealed interface Spot {
    data object Waste : Spot
    data class Home(val suit: Int) : Spot
    data class Table(val pile: Int, val index: Int = 0) : Spot
}

data class SolitaireState(val stock: List<Int>, val waste: List<Int>, val homes: List<Int>, val table: List<Pile>,
                          val draw: Int = 1, val moves: Int = 0, val seconds: Int = 0) {
    val won get() = homes.all { it == 13 }
    /** Con todo a la vista, el final es automático. */
    val solved get() = !won && stock.isEmpty() && waste.isEmpty() && table.all { it.down.isEmpty() }

    fun cards(from: Spot): List<Int> = when (from) {
        Spot.Waste -> waste.takeLast(1)
        is Spot.Home -> if (homes[from.suit] > 0) listOf(from.suit * 13 + homes[from.suit] - 1) else emptyList()
        is Spot.Table -> table[from.pile].up.drop(from.index)
    }

    fun deal(): SolitaireState = when {
        stock.isNotEmpty() -> copy(stock = stock.dropLast(draw), waste = waste + stock.takeLast(draw).reversed(), moves = moves + 1)
        waste.isNotEmpty() -> copy(stock = waste.reversed(), waste = emptyList(), moves = moves + 1)
        else -> this
    }

    fun accepts(cards: List<Int>, to: Spot): Boolean {
        val card = cards.firstOrNull() ?: return false
        return when (to) {
            Spot.Waste -> false
            is Spot.Home -> cards.size == 1 && card.suit == to.suit && card.rank == homes[to.suit] + 1
            is Spot.Table -> table[to.pile].let { pile ->
                val last = pile.up.lastOrNull()
                if (last == null) pile.down.isEmpty() && card.rank == 13 else last.red != card.red && last.rank == card.rank + 1
            }
        }
    }

    fun move(from: Spot, to: Spot): SolitaireState? {
        val cards = cards(from)
        if (from is Spot.Table && to is Spot.Table && from.pile == to.pile) return null
        if (from is Spot.Home && to is Spot.Home || !accepts(cards, to)) return null
        var next = copy(moves = moves + 1)
        next = when (from) {
            Spot.Waste -> next.copy(waste = waste.dropLast(1))
            is Spot.Home -> next.copy(homes = homes.toMutableList().also { it[from.suit]-- })
            is Spot.Table -> next.copy(table = table.toMutableList().also {
                val pile = it[from.pile]
                val rest = pile.up.take(from.index)
                it[from.pile] = if (rest.isEmpty() && pile.down.isNotEmpty()) Pile(pile.down.dropLast(1), pile.down.takeLast(1)) else Pile(pile.down, rest)
            })
        }
        return when (to) {
            is Spot.Home -> next.copy(homes = next.homes.toMutableList().also { it[to.suit]++ })
            is Spot.Table -> next.copy(table = next.table.toMutableList().also { it[to.pile] = it[to.pile].copy(up = it[to.pile].up + cards) })
            Spot.Waste -> null
        }
    }

    /** Mejor destino al tocar una carta: primero su casa y después otra columna. */
    fun target(from: Spot): Spot? {
        val cards = cards(from)
        val card = cards.firstOrNull() ?: return null
        if (from !is Spot.Home) Spot.Home(card.suit).let { if (accepts(cards, it)) return it }
        val piles = table.indices.filter { from !is Spot.Table || from.pile != it }.map { Spot.Table(it) }.filter { accepts(cards, it) }
        return piles.firstOrNull { table[it.pile].up.isNotEmpty() } ?: piles.firstOrNull().takeIf { from !is Spot.Table || from.index > 0 || table[from.pile].down.isNotEmpty() }
    }

    /** Una jugada útil, o null si solo queda robar o no hay nada que hacer. */
    fun hint(): Pair<Spot, Spot>? {
        for (i in table.indices) if (table[i].up.isNotEmpty()) {
            val last = Spot.Table(i, table[i].up.lastIndex)
            val home = Spot.Home(cards(last).first().suit)
            if (accepts(cards(last), home)) return last to home
        }
        for (i in table.indices) if (table[i].up.isNotEmpty() && table[i].down.isNotEmpty()) target(Spot.Table(i))?.let { return Spot.Table(i) to it }
        if (waste.isNotEmpty()) target(Spot.Waste)?.let { return Spot.Waste to it }
        return null
    }

    fun finishStep(): SolitaireState? = table.indices.firstNotNullOfOrNull { i ->
        table[i].up.lastOrNull()?.let { move(Spot.Table(i, table[i].up.lastIndex), Spot.Home(it.suit)) }
    }

    fun encode() = listOf(stock.joinToString(","), waste.joinToString(","), homes.joinToString(","),
        table.joinToString("|") { it.down.joinToString(",") + ":" + it.up.joinToString(",") }, draw, moves, seconds).joinToString(";")

    companion object {
        fun start(draw: Int, random: Random = Random.Default): SolitaireState {
            val deck = (0 until 52).shuffled(random)
            var at = 0
            val table = List(7) { i -> Pile(deck.subList(at, at + i), listOf(deck[at + i])).also { at += i + 1 } }
            return SolitaireState(deck.drop(28), emptyList(), List(4) { 0 }, table, draw)
        }
        fun decode(raw: String?): SolitaireState? = runCatching {
            val p = raw!!.split(';')
            fun list(text: String) = if (text.isEmpty()) emptyList() else text.split(',').map { it.toInt() }
            val s = SolitaireState(list(p[0]), list(p[1]), list(p[2]), p[3].split('|').map { pile -> pile.split(':').let { Pile(list(it[0]), list(it[1])) } }, p[4].toInt(), p[5].toInt(), p[6].toInt())
            require(s.homes.size == 4 && s.homes.all { it in 0..13 } && s.table.size == 7 && s.draw in listOf(1, 3))
            val all = s.stock + s.waste + s.table.flatMap { it.down + it.up } + s.homes.flatMapIndexed { suit, n -> List(n) { suit * 13 + it } }
            require(all.sorted() == (0 until 52).toList())
            s
        }.getOrNull()
    }
}
