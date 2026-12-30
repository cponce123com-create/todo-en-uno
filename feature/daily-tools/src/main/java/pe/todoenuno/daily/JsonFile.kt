package pe.todoenuno.daily

import android.content.Context
import android.util.AtomicFile
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Lista guardada en un archivo privado, con escritura atómica. */
class JsonFile<T>(context: Context, val name: String, private val read: (JSONObject) -> T, private val write: (T) -> JSONObject) {
    private val file = File(context.applicationContext.filesDir, name)

    /** Lanza una excepción si el archivo existe pero no se entiende: así nunca se pisa con una lista vacía. */
    @Synchronized
    fun load(): List<T> {
        if (!file.exists() && !File(file.path + ".bak").exists()) return emptyList()
        val array = JSONArray(AtomicFile(file).openRead().bufferedReader().use { it.readText() })
        return (0 until array.length()).map { read(array.getJSONObject(it)) }
    }

    @Synchronized
    fun save(items: List<T>) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(JSONArray().apply { items.forEach { put(write(it)) } }.toString().toByteArray())
            atomic.finishWrite(stream)
        } catch (error: Throwable) {
            atomic.failWrite(stream)
            throw error
        }
    }
}
