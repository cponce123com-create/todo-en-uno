package pe.todoenuno.utilities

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
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Contenidos estándar que reconocen las cámaras de los teléfonos. */
object QrContent {
    private fun wifiEscape(value: String) = value.replace(Regex("([\\\\;,:\"])"), "\\\\$1")
    private fun cardEscape(value: String) = value.replace(Regex("([\\\\;,])"), "\\\\$1").replace("\n", " ")

    fun wifi(name: String, key: String): String =
        if (key.isEmpty()) "WIFI:T:nopass;S:${wifiEscape(name)};;"
        else "WIFI:T:WPA;S:${wifiEscape(name)};P:${wifiEscape(key)};;"

    /** Un celular peruano de nueve dígitos recibe el prefijo 51. */
    fun phone(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        return if (digits.length == 9 && digits.startsWith("9") && !raw.trim().startsWith("+")) "51$digits" else digits
    }
    fun whatsapp(number: String, message: String): String = "https://wa.me/${phone(number)}" +
        if (message.isBlank()) "" else "?text=" + URLEncoder.encode(message, "UTF-8").replace("+", "%20")

    fun contact(name: String, number: String, email: String): String = buildString {
        append("BEGIN:VCARD\nVERSION:3.0\nN:;${cardEscape(name)};;;\nFN:${cardEscape(name)}\n")
        if (number.isNotBlank()) append("TEL;TYPE=CELL:${cardEscape(number)}\n")
        if (email.isNotBlank()) append("EMAIL:${cardEscape(email)}\n")
        append("END:VCARD")
    }
}

private enum class QrKind(val title: String, val icon: Int) {
    TEXT("Texto o enlace", Ph.linkSimple), WIFI("Wi-Fi", Ph.wifiHigh),
    WHATSAPP("WhatsApp", Ph.whatsappLogo), CONTACT("Contacto", Ph.addressBook)
}

@Composable
fun QrGeneratorScreen() {
    val context = LocalContext.current
    var kind by rememberSaveable { mutableStateOf(QrKind.TEXT) }
    var a by rememberSaveable(kind) { mutableStateOf("") }
    var b by rememberSaveable(kind) { mutableStateOf("") }
    var c by rememberSaveable(kind) { mutableStateOf("") }
    val content = if (a.isBlank()) "" else when (kind) {
        QrKind.TEXT -> a
        QrKind.WIFI -> QrContent.wifi(a, b)
        QrKind.WHATSAPP -> QrContent.whatsapp(a, b)
        QrKind.CONTACT -> QrContent.contact(a, b, c)
    }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(content) {
        bitmap = if (content.isEmpty()) null
            else withContext(Dispatchers.Default) { runCatching { makeQr(content) }.getOrNull() }
    }
    fun png(): ByteArray? = bitmap?.let { image ->
        ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
    fun share() {
        val file = File(context.shareFolder(), "codigo-qr.png")
        png()?.let { file.writeBytes(it); context.shareFile(file, "image/png") }
    }
    ToolColumn {
        Picker(QrKind.entries, kind, label = { it.title }, icon = { it.icon }) { kind = it }
        when (kind) {
            QrKind.TEXT -> Field(a, { a = it.take(900) }, "Texto o enlace", singleLine = false, minLines = 2, maxLines = 5)
            QrKind.WIFI -> {
                Field(a, { a = it.take(32) }, "Nombre de la red")
                Field(b, { b = it.take(63) }, "Clave (vacía si es abierta)")
            }
            QrKind.WHATSAPP -> {
                Field(a, { a = it.take(18) }, "Celular", keyboard = KeyboardType.Phone)
                Field(b, { b = it.take(300) }, "Mensaje inicial (opcional)", singleLine = false)
            }
            QrKind.CONTACT -> {
                Field(a, { a = it.take(80) }, "Nombre")
                Field(b, { b = it.take(20) }, "Teléfono", keyboard = KeyboardType.Phone)
                Field(c, { c = it.take(80) }, "Correo (opcional)", keyboard = KeyboardType.Email)
            }
        }
        val image = bitmap
        if (image == null) EmptyState(Ph.qrCode, "Tu código aparecerá aquí")
        else {
            // El fondo se queda blanco también de noche: así lo leen todas las cámaras.
            Box(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(26.dp)).background(Color.White).padding(14.dp)) {
                Image(image.asImageBitmap(), "Código QR generado", Modifier.size(260.dp), filterQuality = FilterQuality.None)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MainButton("Guardar", Modifier.weight(1f), Ph.downloadSimple) {
                    if (png()?.let { context.saveImage("QR-${System.currentTimeMillis()}.png", "image/png", it) } == true)
                        context.say("Guardado en tu galería") else share()
                }
                SoftButton("Compartir", Modifier.weight(1f).height(54.dp), Ph.shareNetwork) { share() }
            }
        }
    }
}

private fun makeQr(text: String): Bitmap {
    val side = 720
    val matrix = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, side, side, mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2,
        EncodeHintType.CHARACTER_SET to "UTF-8"))
    val pixels = IntArray(side * side) { i ->
        if (matrix.get(i % side, i / side)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
}
