package mx.com.informadorweb.mxnews.lanzador

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.text.Collator
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import mx.com.informadorweb.mxnews.datos.ES_MX

class AppInstalada(val nombre: String, val componente: ComponentName, val usuario: UserHandle, val serie: Long, val icono: ImageBitmap) {
    val clave = componente.flattenToString() + "#" + serie
    val busqueda = sinAcentos(nombre)
}

fun sinAcentos(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(ES_MX)

/** Apps instaladas y contenido del escritorio. Una sola instancia para todo el proceso. */
class Repositorio private constructor(private val ctx: Context) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val candado = Mutex()
    val launcherApps: LauncherApps = ctx.getSystemService(LauncherApps::class.java)
    private val usuarios = ctx.getSystemService(UserManager::class.java)
    private val archivo = File(ctx.filesDir, "escritorio.json")
    private val iconosAtajo = ConcurrentHashMap<String, ImageBitmap>()

    private val _apps = MutableStateFlow<List<AppInstalada>>(emptyList())
    val apps: StateFlow<List<AppInstalada>> = _apps
    private val _escritorio = MutableStateFlow<Escritorio?>(null)
    val escritorio: StateFlow<Escritorio?> = _escritorio

    val anfitrion = Anfitrion(ctx)

    init {
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) = recargar(quitado = p to serie(u))
            override fun onPackageAdded(p: String, u: UserHandle) = recargar()
            override fun onPackageChanged(p: String, u: UserHandle) = recargar()
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = recargar()
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = recargar()
        }, android.os.Handler(android.os.Looper.getMainLooper()))
        recargar()
    }

    fun serie(u: UserHandle) = usuarios.getSerialNumberForUser(u)
    fun usuario(serie: Long): UserHandle = usuarios.getUserForSerialNumber(serie) ?: Process.myUserHandle()

    private fun recargar(quitado: Pair<String, Long>? = null) {
        ambito.launch {
            candado.withLock {
                val previas = _apps.value.associateBy { it.clave }
                val orden = Collator.getInstance(ES_MX)
                val lista = launcherApps.profiles.flatMap { u ->
                    val s = serie(u)
                    runCatching { launcherApps.getActivityList(null, u) }.getOrDefault(emptyList()).mapNotNull { a ->
                        runCatching {
                            AppInstalada(a.label.toString(), a.componentName, u, s, a.getBadgedIcon(0).toBitmap(TAM_ICONO, TAM_ICONO).asImageBitmap())
                        }.getOrElse { previas[a.componentName.flattenToString() + "#" + s] }
                    }
                }.sortedWith { a, b -> orden.compare(a.nombre, b.nombre) }
                _apps.value = lista
                if (_escritorio.value == null) _escritorio.value = leer() ?: inicial(lista).also(::guardar)
                if (quitado != null) aplicar { d -> d.depurar { p, s -> p != quitado.first || s != quitado.second } }
            }
        }
    }

    private fun leer(): Escritorio? = runCatching { archivo.takeIf { it.exists() }?.readText()?.let(Escritorio::deJson) }.getOrNull()

    private fun guardar(e: Escritorio) {
        val t = File(archivo.path + ".tmp")
        t.writeText(e.aJson())
        t.renameTo(archivo)
    }

    private fun aplicar(f: (Escritorio) -> Escritorio) {
        val nuevo = f(_escritorio.value ?: leer() ?: Escritorio())
        if (nuevo == _escritorio.value) return
        _escritorio.value = nuevo
        guardar(nuevo)
    }

    fun cambiar(f: (Escritorio) -> Escritorio) { ambito.launch { candado.withLock { aplicar(f) } } }

    /** Primer escritorio: el reloj arriba, cuatro apps abajo y el dock con lo básico del teléfono. */
    private fun inicial(apps: List<AppInstalada>): Escritorio {
        fun de(i: Intent): AppInstalada? {
            val r = ctx.packageManager.resolveActivity(i, 0)?.activityInfo ?: return null
            return apps.firstOrNull { it.componente.packageName == r.packageName && it.componente.className == r.name }
                ?: apps.firstOrNull { it.componente.packageName == r.packageName }
        }
        fun categoria(c: String) = de(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, c))
        fun elemento(a: AppInstalada, id: Long, x: Int = 0, y: Int = 0) =
            Elemento(id, Tipo.APP, 0, x, y, destino = a.componente.flattenToString(), usuario = a.serie, titulo = a.nombre)

        val dock = listOfNotNull(
            de(Intent(Intent.ACTION_DIAL)),
            categoria(Intent.CATEGORY_APP_MESSAGING),
            de(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://informadorweb.com.mx"))) ?: categoria(Intent.CATEGORY_APP_BROWSER),
            de(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
        ).distinctBy { it.clave }
        val fila = listOfNotNull(
            apps.firstOrNull { it.componente.packageName == ctx.packageName },
            categoria(Intent.CATEGORY_APP_MAPS), categoria(Intent.CATEGORY_APP_GALLERY), categoria(Intent.CATEGORY_APP_MARKET),
            categoria(Intent.CATEGORY_APP_EMAIL), de(Intent(Settings.ACTION_SETTINGS)),
        ).distinctBy { it.clave }.filter { a -> dock.none { it.clave == a.clave } }
        val ajustes = de(Intent(Settings.ACTION_SETTINGS))
        val abajo = (fila.filter { it.clave != ajustes?.clave }.take(3) + listOfNotNull(ajustes)).distinctBy { it.clave }
        return Escritorio(
            elementos = listOf(Elemento(1, Tipo.RELOJ, 0, 0, 0, 4, 1)) +
                abajo.mapIndexed { i, a -> elemento(a, 2L + i, i, Escritorio.FILAS - 1) },
            dock = dock.mapIndexed { i, a -> elemento(a, 10L + i) },
        )
    }

    fun abrir(c: Context, componente: ComponentName, usuario: UserHandle, lugar: Rect?) {
        runCatching { launcherApps.startMainActivity(componente, usuario, lugar, null) }.onFailure {
            Toast.makeText(c, "Esta app no está disponible", Toast.LENGTH_SHORT).show()
        }
    }

    fun abrirAtajo(c: Context, e: Elemento, lugar: Rect?) {
        runCatching { launcherApps.startShortcut(e.destino, e.atajo, lugar, null, usuario(e.usuario)) }.onFailure {
            Toast.makeText(c, "Este acceso directo ya no está disponible", Toast.LENGTH_SHORT).show()
        }
    }

    fun iconoAtajo(e: Elemento): ImageBitmap? {
        val k = "${e.destino}/${e.atajo}#${e.usuario}"
        return iconosAtajo[k] ?: runCatching {
            val q = LauncherApps.ShortcutQuery().setPackage(e.destino).setShortcutIds(listOf(e.atajo))
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            launcherApps.getShortcuts(q, usuario(e.usuario))?.firstOrNull()
                ?.let { launcherApps.getShortcutBadgedIconDrawable(it, 0) }?.toBitmap(TAM_ICONO, TAM_ICONO)?.asImageBitmap()
        }.getOrNull()?.also { iconosAtajo[k] = it }
    }

    companion object {
        private const val TAM_ICONO = 168
        @Volatile private var unico: Repositorio? = null
        fun de(c: Context): Repositorio = unico ?: synchronized(this) {
            unico ?: Repositorio(c.applicationContext).also { unico = it }
        }
    }
}

/** Aloja los widgets de cualquier app. Conserva las vistas para no volver a crearlas al cambiar de página. */
class Anfitrion(ctx: Context) : AppWidgetHost(ctx, 1024) {
    private val vistas = HashMap<Int, AppWidgetHostView>()

    fun vista(c: Context, id: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        vistas.getOrPut(id) { createView(c, id, info).apply { setPadding(0, 0, 0, 0) } }

    fun olvidar() = vistas.clear()

    fun borrar(id: Int) { vistas.remove(id); deleteAppWidgetId(id) }
}

@Suppress("DEPRECATION")
fun AppWidgetHostView.avisarTamano(ancho: Int, alto: Int) = updateAppWidgetSize(Bundle(), ancho, alto, ancho, alto)
