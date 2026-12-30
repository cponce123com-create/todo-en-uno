package pe.todoenuno.personal

import android.content.Context
import android.util.AtomicFile
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class QuickNote(val id:String,val title:String,val text:String,val updated:Long,
                     val pinned:Boolean=false,val tone:String="")

class NoteStore(private val context:Context) {
    companion object { private val lock=Any() }
    private val file get()=File(context.filesDir,"quick_notes.json")
    fun load():List<QuickNote> = synchronized(lock) {
        val atomic=AtomicFile(file)
        if(!file.exists() && !File(file.path+".bak").exists())return@synchronized emptyList()
        val arr=JSONArray(atomic.openRead().bufferedReader().use{it.readText()})
        (0 until arr.length()).map{index->
            val x=arr.getJSONObject(index)
            QuickNote(x.getString("id"),x.optString("title"),
                x.optString("text"),x.optLong("updated"),
                x.optBoolean("pinned"),x.optString("tone"))
        }
    }
    fun save(notes:List<QuickNote>) = synchronized(lock) {
        val arr=JSONArray()
        require(notes.size<=300){"Máximo 300 notas. Elimina una antes de crear otra."}
        notes.forEach { n->
            arr.put(JSONObject().put("id",n.id).put("title",n.title)
                .put("text",n.text).put("updated",n.updated)
                .put("pinned",n.pinned).put("tone",n.tone))
        }
        val atomic=AtomicFile(file)
        val stream=atomic.startWrite()
        try {
            stream.write(arr.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch(t:Throwable) {
            atomic.failWrite(stream)
            throw t
        }
    }
}
