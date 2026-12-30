package pe.todoenuno.app

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pe.todoenuno.alerts.Alerts

/**
 * Copia de lo que la persona escribió: notas, listas, gastos, contactos, recordatorios y favoritos.
 * El DNI queda fuera a propósito: está cifrado con una clave que no sale del teléfono.
 */
object Backup {
    private const val MARK = "todo-en-uno"
    val files = listOf("quick_notes.json", "lists.json", "expenses.json", "contacts.json", Alerts.FILE)

    fun pack(contents: Map<String, String>, favorites: Set<String>, quick: String?): String = JSONObject()
        .put("app", MARK).put("version", 1).put("files", JSONObject(contents))
        .put("favorites", JSONArray(favorites.toList())).put("quick", quick ?: JSONObject.NULL).toString()

    /** Valida todo antes de tocar un solo archivo. */
    fun unpack(raw: String): Triple<Map<String, String>, Set<String>, String?> {
        val root = JSONObject(raw)
        require(root.optString("app") == MARK) { "Ese archivo no es una copia de Todo en Uno" }
        require(root.optInt("version") == 1) { "La copia es de una versión más nueva. Actualiza la app." }
        val source = root.getJSONObject("files")
        val contents = files.filter(source::has).associateWith { name -> source.getString(name).also { JSONArray(it) } }
        val favorites = root.optJSONArray("favorites")?.let { list -> (0 until list.length()).map(list::getString).toSet() }.orEmpty()
        return Triple(contents, favorites, root.optString("quick").takeIf { it.isNotBlank() && it != "null" })
    }

    suspend fun export(context: Context, target: Uri) = withContext(Dispatchers.IO) {
        val contents = files.map { it to File(context.filesDir, it) }.filter { it.second.exists() }
            .associate { (name, file) -> name to AtomicFile(file).openRead().bufferedReader().use { it.readText() } }
        val text = pack(contents, FavoritesStore(context).favorites.first(), HomePrefs.raw(context))
        checkNotNull(context.contentResolver.openOutputStream(target, "wt")) { "No se pudo crear el archivo" }.use { it.write(text.toByteArray()) }
    }

    suspend fun restore(context: Context, source: Uri) = withContext(Dispatchers.IO) {
        val raw = checkNotNull(context.contentResolver.openInputStream(source)) { "No se pudo abrir el archivo" }
            .bufferedReader().use { it.readText() }
        val (contents, favorites, quick) = unpack(raw)
        contents.forEach { (name, text) ->
            val atomic = AtomicFile(File(context.filesDir, name))
            val stream = atomic.startWrite()
            try { stream.write(text.toByteArray()); atomic.finishWrite(stream) } catch (error: Exception) { atomic.failWrite(stream); throw error }
        }
        if (favorites.isNotEmpty()) FavoritesStore(context).replace(favorites)
        if (quick != null) HomePrefs.saveRaw(context, quick)
        Alerts.restore(context)
    }
}
