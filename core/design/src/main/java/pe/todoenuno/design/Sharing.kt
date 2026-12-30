package pe.todoenuno.design

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PersistableBundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

fun Context.say(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

/** Copia al portapapeles. Android 13+ ya muestra su propia confirmación. */
fun Context.copyText(label: String, text: String, sensitive: Boolean = false) {
    val clip = ClipData.newPlainText(label, text)
    if (sensitive && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
    }
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) say("Copiado")
}

fun Context.shareText(text: String) = launch(Intent.createChooser(
    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Compartir"))

/** Abre otra aplicación; si no hay ninguna que responda, avisa en vez de cerrarse. */
fun Context.launch(intent: Intent, missing: String = "No hay una aplicación para abrir esto") {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        say(missing)
    }
}

fun Context.openUrl(url: String) = launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

/** Carpeta temporal compartible mediante FileProvider. */
fun Context.shareFolder(): File = File(cacheDir, "compartir").apply { mkdirs() }

fun Context.shareFile(file: File, mime: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.compartir", file)
    val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    launch(Intent.createChooser(send, "Compartir").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

fun Context.shareFiles(files: List<File>, mime: String) {
    if (files.size == 1) return shareFile(files[0], mime)
    val uris = files.map { FileProvider.getUriForFile(this, "$packageName.compartir", it) }
    if (uris.isEmpty()) return
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    send.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    launch(Intent.createChooser(send, "Compartir").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

/**
 * Guarda una imagen en la galería sin pedir permisos (Android 10+).
 * Devuelve falso en versiones anteriores, donde conviene usar [shareFile].
 */
fun Context.saveImage(name: String, mime: String, bytes: ByteArray): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, mime)
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Todo en Uno")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        checkNotNull(contentResolver.openOutputStream(uri)).use { it.write(bytes) }
        contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        true
    } catch (_: Exception) {
        contentResolver.delete(uri, null, null)
        false
    }
}
