package pe.todoenuno.personal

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
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Bóveda local. Las fotos se guardan SOLO cifradas con AES-256-GCM en noBackupFilesDir.
 * La clave vive en Android Keystore y no se exporta.
 * El acceso a la interfaz requiere credencial del bloqueo de pantalla.
 */
class LocalIdVault(private val context:Context) {
    companion object { private val storageLock=Any() }
    private val alias="todo_en_uno_private_id_aes_v1"
    private fun file(side:String):File {
        require(side=="front"||side=="back")
        return File(context.noBackupFilesDir,"protected_id_$side.bin")
    }
    fun exists(side:String)=file(side).exists()

    private fun key():SecretKey = synchronized(storageLock) {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return@synchronized it}
        val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        generator.generateKey()
    }
    fun save(side:String,raw:ByteArray) = synchronized(storageLock) {
        require(raw.isNotEmpty() && raw.size<=12*1024*1024) {
            "La imagen no debe superar 12 MB."
        }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val encrypted=cipher.doFinal(raw)
        val temp=File(file(side).parentFile,file(side).name+".tmp")
        temp.outputStream().use{
            it.write(cipher.iv.size)
            it.write(cipher.iv)
            it.write(encrypted)
        }
        require(temp.renameTo(file(side))) { "No se pudo guardar el archivo cifrado." }
    }
    fun load(side:String):ByteArray? = synchronized(storageLock) {
        val source=file(side)
        if(!source.exists())return@synchronized null
        val bytes=source.readBytes()
        require(bytes.size>30 && bytes.size<=13*1024*1024)
        val ivSize=bytes[0].toInt() and 0xFF
        require(ivSize==12)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(1,1+ivSize)))
        cipher.doFinal(bytes.copyOfRange(1+ivSize,bytes.size))
    }
    fun delete(side:String)=synchronized(storageLock){file(side).delete()}
}

@Composable
fun IdVaultScreen() {
    val context=LocalContext.current
    val activity=context as? android.app.Activity
    val keyguard=remember(context){
        context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    }
    val secure=keyguard.isDeviceSecure
    val lifecycle=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val vault=remember(context){LocalIdVault(context.applicationContext)}
    var unlocked by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf("front")}
    var front by remember{mutableStateOf(vault.exists("front"))}
    var back by remember{mutableStateOf(vault.exists("back"))}
    var bitmap by remember{mutableStateOf<Bitmap?>(null)}
    var status by remember{mutableStateOf("")}
    val requests=remember{VaultRequests()}
    var loadJob by remember{mutableStateOf<Job?>(null)}
    var importing by remember{mutableStateOf(false)}
    var importSide by remember{mutableStateOf<String?>(null)}
    fun lock() {
        requests.invalidate()
        loadJob?.cancel()
        unlocked=false
        bitmap=null
    }
    DisposableEffect(activity,lifecycle) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val observer=LifecycleEventObserver{_,event ->
            if(event==Lifecycle.Event.ON_STOP)lock()
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose {
            lock()
            lifecycle.lifecycle.removeObserver(observer)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    fun show(side:String) {
        if(!unlocked)return
        selected=side
        bitmap=null
        val ticket=requests.next()
        loadJob?.cancel()
        loadJob=scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val data=vault.load(side)?:return@withContext null
                    try {
                        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        BitmapFactory.decodeByteArray(data,0,data.size,bounds)
                        var sampling=1
                        while(maxOf(bounds.outWidth,bounds.outHeight)/sampling>1600)sampling*=2
                        val opts=BitmapFactory.Options().apply{inSampleSize=sampling}
                        BitmapFactory.decodeByteArray(data,0,data.size,opts)
                    } finally {data.fill(0)}
                }
            }.onSuccess {bmp ->
                if(!unlocked || !requests.isCurrent(ticket))return@onSuccess
                bitmap=bmp
                status=if(bmp==null)"No hay imagen guardada." else ""
            }.onFailure{
                if(it is CancellationException)throw it
                if(unlocked && requests.isCurrent(ticket))status="No se pudo abrir la imagen cifrada."
            }
        }
    }
    var pendingPhoto by remember{mutableStateOf<android.net.Uri?>(null)}
    var pendingSide by remember{mutableStateOf<String?>(null)}
    fun importPhoto(uri:android.net.Uri,side:String) {
        if(importing)return
        importing=true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw=context.contentResolver.openInputStream(uri)?.use{input ->
                        val output=ByteArrayOutputStream()
                        val chunk=ByteArray(8192)
                        while(true) {
                            val count=input.read(chunk)
                            if(count<0)break
                            require(output.size()+count<=12*1024*1024){"La imagen es demasiado grande."}
                            output.write(chunk,0,count)
                        }
                        output.toByteArray()
                    }?:error("No se pudo abrir la foto.")
                    try {vault.save(side,raw)} finally{raw.fill(0)}
                }
            }.onSuccess {
                front=vault.exists("front")
                back=vault.exists("back")
                status="Foto guardada cifrada, únicamente en este teléfono."
                if(unlocked && selected==side)show(side)
            }.onFailure{
                if(it is CancellationException)throw it
                status="No se pudo guardar: ${it.message}"
            }
            importing=false
        }
    }
    val verify=rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ){result ->
        if(result.resultCode==android.app.Activity.RESULT_OK) {
            unlocked=true
            val uri=pendingPhoto
            val side=pendingSide
            pendingPhoto=null;pendingSide=null
            if(uri!=null && side!=null)importPhoto(uri,side) else show(selected)
        } else {
            pendingPhoto=null;pendingSide=null
            status="No se autorizó el acceso."
        }
    }
    val pick=rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ){uri ->
        val side=importSide
        importSide=null
        if(uri!=null && side!=null) {
            if(unlocked)importPhoto(uri,side)
            else {
                pendingPhoto=uri;pendingSide=side
                status="Desbloquea la bóveda para guardar la foto seleccionada."
            }
        }
    }
    var deleting by remember{mutableStateOf(false)}
    ToolColumn {
        if(!secure){
            PermissionCard(Ph.lockKey,"Para guardar tu DNI, primero activa un PIN, patrón o huella en tu teléfono.","Abrir ajustes") {
                context.launch(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            }
        } else if(!unlocked) {
            PermissionCard(Ph.identificationCard,"Fotos de tu DNI, cifradas y solo en este teléfono. Desbloquéalas con tu huella o PIN.","Desbloquear") {
                @Suppress("DEPRECATION")
                val intent=keyguard.createConfirmDeviceCredentialIntent(
                    "Verificar identidad","Desbloquea el teléfono para ver tu DNI")
                if(intent!=null)verify.launch(intent)
                else status="No se pudo iniciar la verificación del dispositivo."
            }
        } else {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Picker(listOf("front","back"),selected,Modifier.weight(1f),label={if(it=="front")"Frente" else "Reverso"}) {
                    if(!importing)show(it)
                }
                IconAction(Ph.lockKey,"Bloquear",filled=true){lock()}
            }
            Box(Modifier.fillMaxWidth().aspectRatio(1.586f).clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),contentAlignment=Alignment.Center) {
                val current=bitmap
                if(current!=null && !current.isRecycled) Image(current.asImageBitmap(),"Foto del DNI",
                    Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                else Ico(Ph.identificationCard,size=64.dp,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val saved=if(selected=="front")front else back
            MainButton(when{importing->"Guardando…";saved->"Cambiar foto";else->"Elegir foto"},Modifier.fillMaxWidth(),Ph.image,enabled=!importing) {
                importSide=selected;pick.launch("image/*")
            }
            if(saved)SoftButton("Borrar esta foto",Modifier.fillMaxWidth(),Ph.trash,enabled=!importing){deleting=true}
        }
        if(status.isNotBlank())Note(status)
        Note("Si desinstalas la app se borran, y no se incluyen en la copia de seguridad. La foto no reemplaza al DNI físico.")
    }
    if(deleting)AlertDialog({deleting=false},{
        TextButton({
            vault.delete(selected)
            front=vault.exists("front");back=vault.exists("back")
            bitmap=null;deleting=false;status="Foto borrada."
        }){Text("Borrar",color=MaterialTheme.colorScheme.error)}
    },dismissButton={TextButton({deleting=false}){Text("Cancelar")}},title={Text("¿Borrar esta foto?")})
}
