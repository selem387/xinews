package mx.com.informadorweb.mxnews.widget

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mx.com.informadorweb.mxnews.R
import mx.com.informadorweb.mxnews.app
import mx.com.informadorweb.mxnews.datos.Anuncio
import mx.com.informadorweb.mxnews.datos.Item
import mx.com.informadorweb.mxnews.datos.Noticia
import mx.com.informadorweb.mxnews.datos.Portada
import mx.com.informadorweb.mxnews.datos.hace
import mx.com.informadorweb.mxnews.noticias.PortalActivity
import okhttp3.Request
import java.io.File
import kotlin.math.max

private const val ACCION_REFRESCAR = "mx.com.informadorweb.mxnews.REFRESCAR"
private const val TRABAJO_PERIODICO = 1
private const val TRABAJO_AHORA = 2

class Widget42 : WidgetNoticias()
class Widget44 : WidgetNoticias()

abstract class WidgetNoticias : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        Refresco.programar(c)
        enSegundoPlano(c) {
            Pintor.pintar(c, m, javaClass, ids)
            Refresco.intentar(c)
        }
    }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) =
        enSegundoPlano(c) { Pintor.pintar(c, m, javaClass, intArrayOf(id)) }

    override fun onReceive(c: Context, i: Intent) {
        if (i.action == ACCION_REFRESCAR) enSegundoPlano(c) { Refresco.intentar(c) }
        else super.onReceive(c, i)
    }

    override fun onDisabled(c: Context) {
        if (!Refresco.hayWidgets(c)) c.getSystemService(JobScheduler::class.java).cancel(TRABAJO_PERIODICO)
    }

    private fun enSegundoPlano(c: Context, tarea: suspend () -> Unit) {
        val espera = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { runCatching { tarea() } } finally { espera.finish() }
        }
    }
}

object Refresco {
    private val turno = Mutex()
    private val aparte = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Se intenta en este momento; si tarda o no hay red, queda encargado al sistema.
     * Android da 10 segundos para contestar el toque en un widget. Una conexión colgada no se puede interrumpir,
     * así que corre aparte: si se esperara, Android cerraría la app y dejaría de tenerla como pantalla de inicio.
     */
    suspend fun intentar(c: Context) {
        val intento = aparte.async { runCatching { traer(c) }.getOrDefault(false) }
        if (withTimeoutOrNull(5_000) { intento.await() } != true) ahora(c)
    }

    /** Baja la portada y sus fotos, y vuelve a dibujar los widgets. Devuelve false si hay que reintentar. */
    suspend fun traer(c: Context): Boolean = turno.withLock {
        if (!hayWidgets(c)) return@withLock true
        val r = c.app.api.portada()
        withContext(Dispatchers.IO) { Fotos.bajar(c, r.datos) }
        val m = AppWidgetManager.getInstance(c)
        for (clase in listOf(Widget42::class.java, Widget44::class.java)) {
            val ids = ids(c, clase)
            if (ids.isEmpty()) continue
            Pintor.pintar(c, m, clase, ids)
            // Android no avisa si el widget está a la vista: se cuenta una impresión por actualización con la pantalla encendida.
            val anuncio = r.datos.anuncio
            if (!r.deCache && anuncio != null && c.getSystemService(PowerManager::class.java).isInteractive) {
                c.app.metricas.impresionWidget(anuncio.id, Pintor.superficie(clase))
            }
        }
        !r.deCache
    }

    /** Deja listas las noticias antes de que el widget exista, para que aparezca ya lleno. */
    suspend fun preparar(c: Context) { runCatching { val r = c.app.api.portada(); withContext(Dispatchers.IO) { Fotos.bajar(c, r.datos) } } }

    fun ids(c: Context, clase: Class<*>): IntArray =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, clase))

    fun hayWidgets(c: Context) = ids(c, Widget42::class.java).isNotEmpty() || ids(c, Widget44::class.java).isNotEmpty()

    private fun trabajo(c: Context, id: Int) =
        JobInfo.Builder(id, ComponentName(c, RefrescoJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)

    fun programar(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(TRABAJO_PERIODICO) != null) return
        js.schedule(trabajo(c, TRABAJO_PERIODICO).setPeriodic(30 * 60_000L).setPersisted(true).build())
    }

    fun ahora(c: Context) {
        val b = trabajo(c, TRABAJO_AHORA)
        if (Build.VERSION.SDK_INT >= 31) b.setExpedited(true)
        val js = c.getSystemService(JobScheduler::class.java)
        if (js.schedule(b.build()) != JobScheduler.RESULT_SUCCESS) js.schedule(trabajo(c, TRABAJO_AHORA).build())
    }
}

class RefrescoJob : JobService() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val enCurso = HashMap<Int, Job>()

    override fun onStartJob(p: JobParameters): Boolean {
        enCurso[p.jobId] = ambito.launch {
            val bien = runCatching { Refresco.traer(this@RefrescoJob) }.getOrDefault(false)
            jobFinished(p, !bien)
        }
        return true
    }

    override fun onStopJob(p: JobParameters): Boolean { enCurso.remove(p.jobId)?.cancel(); return true }
    override fun onDestroy() { ambito.cancel(); super.onDestroy() }
}

/** Fotos ya reducidas, en disco: el widget se vuelve a dibujar sin red al reiniciar o cambiar de tamaño. */
object Fotos {
    private fun archivo(c: Context, url: String) = File(File(c.filesDir, "widget"), Integer.toHexString(url.hashCode()) + ".jpg")

    fun bajar(c: Context, p: Portada) {
        val urls = (listOfNotNull(p.destacada) + p.titulares).mapNotNull { it.imagen ?: it.miniatura } + listOfNotNull(p.anuncio?.imagen)
        val vigentes = urls.map { archivo(c, it) }.toSet()
        for (u in urls) {
            val destino = archivo(c, u)
            if (destino.exists()) continue
            runCatching {
                val datos = c.app.http.newCall(Request.Builder().url(u).build()).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching
                    r.body!!.bytes()
                }
                val foto = reducir(datos, 640) ?: return@runCatching
                destino.parentFile!!.mkdirs()
                val temporal = File(destino.path + ".tmp")
                temporal.outputStream().use { foto.compress(Bitmap.CompressFormat.JPEG, 86, it) }
                temporal.renameTo(destino)
            }
        }
        destino(c).listFiles()?.filter { it !in vigentes }?.forEach { it.delete() }
    }

    private fun destino(c: Context) = File(c.filesDir, "widget")

    fun leer(c: Context, url: String?, ancho: Int): Bitmap? {
        val f = url?.let { archivo(c, it) }?.takeIf { it.exists() } ?: return null
        return runCatching { reducir(f.readBytes(), ancho) }.getOrNull()
    }

    private fun reducir(datos: ByteArray, ancho: Int): Bitmap? {
        val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(datos, 0, datos.size, medida)
        if (medida.outWidth <= 0) return null
        val op = BitmapFactory.Options().apply { inSampleSize = max(1, Integer.highestOneBit(max(1, medida.outWidth / ancho))) }
        val b = BitmapFactory.decodeByteArray(datos, 0, datos.size, op) ?: return null
        if (b.width <= ancho) return b
        return Bitmap.createScaledBitmap(b, ancho, max(1, b.height * ancho / b.width), true)
    }
}

object Pintor {
    fun superficie(clase: Class<*>) = if (clase == Widget42::class.java) "widget42" else "widget44"

    fun pintar(c: Context, m: AppWidgetManager, clase: Class<*>, ids: IntArray) {
        val portada = c.app.api.portadaGuardada()
        for (id in ids) {
            val vista = when {
                portada?.destacada == null -> vacio(c, clase)
                clase == Widget42::class.java -> chico(c, portada)
                else -> grande(c, portada, m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0))
            }
            m.updateAppWidget(id, vista)
        }
    }

    private fun vacio(c: Context, clase: Class<*>) = RemoteViews(c.packageName, R.layout.w_cargando).apply {
        setTextViewText(R.id.aviso, "Cargando noticias…\nToca para reintentar")
        setOnClickPendingIntent(
            android.R.id.background,
            PendingIntent.getBroadcast(c, 0, Intent(c, clase).setAction(ACCION_REFRESCAR), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
    }

    private fun abrir(c: Context, ruta: String): PendingIntent = PendingIntent.getActivity(
        c, 0, PortalActivity.intento(c, ruta), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun abrirAnuncio(c: Context, a: Anuncio, sup: String): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(Intent.ACTION_VIEW, Uri.parse(a.enlace(sup))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun RemoteViews.foto(c: Context, url: String?, ancho: Int) {
        val b = Fotos.leer(c, url, ancho)
        if (b != null) setImageViewBitmap(R.id.foto, b) else setImageViewResource(R.id.foto, R.drawable.marcador)
    }

    private fun foto(n: Noticia) = n.imagen ?: n.miniatura

    private fun chico(c: Context, p: Portada): RemoteViews {
        val hojas: MutableList<Item> = (listOfNotNull(p.destacada) + p.titulares).take(4).toMutableList()
        p.anuncio?.let { hojas.add(minOf(2, hojas.size), it) }
        return RemoteViews(c.packageName, R.layout.w42).apply {
            removeAllViews(R.id.carrusel)
            hojas.forEachIndexed { i, x -> addView(R.id.carrusel, hoja(c, x, i, hojas.size)) }
        }
    }

    private fun hoja(c: Context, x: Item, i: Int, total: Int) = RemoteViews(c.packageName, R.layout.w42_hoja).apply {
        when (x) {
            is Noticia -> {
                foto(c, foto(x), 600)
                setTextViewText(R.id.ante, x.antetitulo)
                setTextViewText(R.id.titulo, x.titulo)
                setTextViewText(R.id.meta, "Xinhua · ${hace(x.publicadoAt)}")
                setOnClickPendingIntent(R.id.hoja, abrir(c, "nota/${x.id}"))
            }
            is Anuncio -> {
                foto(c, x.imagen, 600)
                setViewVisibility(R.id.ante, View.GONE)
                setViewVisibility(R.id.patro, View.VISIBLE)
                setTextViewText(R.id.patro, "● Patrocinado · ${x.etiqueta}")
                setTextViewText(R.id.titulo, x.titular)
                setTextViewText(R.id.meta, x.marca)
                setOnClickPendingIntent(R.id.hoja, abrirAnuncio(c, x, "widget42"))
            }
        }
        removeAllViews(R.id.puntos)
        repeat(total) { k -> addView(R.id.puntos, RemoteViews(c.packageName, if (k == i) R.layout.w42_punto_on else R.layout.w42_punto)) }
    }

    private fun grande(c: Context, p: Portada, alto: Int): RemoteViews {
        val n = p.destacada!!
        val filas = Reparto.filas(p, alto)
        val ultima = p.titulares.getOrNull(3) ?: p.titulares.firstOrNull()
        return RemoteViews(c.packageName, R.layout.w44).apply {
            setOnClickPendingIntent(R.id.cabeza, abrir(c, "portal"))
            if (ultima != null) {
                setTextViewText(R.id.ultima_texto, ultima.titulo)
                setOnClickPendingIntent(R.id.ultima, abrir(c, "nota/${ultima.id}"))
            } else setViewVisibility(R.id.ultima, View.GONE)
            foto(c, foto(n), 640)
            setTextViewText(R.id.ante, n.antetitulo)
            setTextViewText(R.id.titulo, n.titulo)
            setOnClickPendingIntent(R.id.princ, abrir(c, "nota/${n.id}"))
            removeAllViews(R.id.filas)
            filas.forEach { addView(R.id.filas, fila(c, it)) }
            setViewVisibility(R.id.chips, if (Reparto.conChips(alto, filas.size)) View.VISIBLE else View.GONE)
            listOf(R.id.chip_internacional to "Internacional", R.id.chip_ciencia to "Ciencia", R.id.chip_finanzas to "Finanzas", R.id.chip_deportes to "Deportes")
                .forEach { (v, s) -> setOnClickPendingIntent(v, abrir(c, "portal/" + Uri.encode(s))) }
        }
    }

    private fun fila(c: Context, x: Item) = RemoteViews(c.packageName, R.layout.w44_fila).apply {
        when (x) {
            is Noticia -> {
                foto(c, foto(x), 160)
                setTextViewText(R.id.ante, x.antetitulo)
                setTextViewText(R.id.titulo, x.titulo)
                setOnClickPendingIntent(R.id.fila, abrir(c, "nota/${x.id}"))
            }
            is Anuncio -> {
                foto(c, x.imagen, 160)
                setInt(R.id.fila, "setBackgroundResource", R.color.w_patro)
                setTextViewText(R.id.ante, "● Patrocinado · ${x.etiqueta}")
                setTextColor(R.id.ante, c.getColor(R.color.w_patro_texto))
                setTextViewText(R.id.titulo, "${x.marca} · ${x.titular}")
                setOnClickPendingIntent(R.id.fila, abrirAnuncio(c, x, "widget44"))
            }
        }
    }
}

/** Cuántas filas caben en el widget 4×4 según el alto que le da cada teléfono. */
object Reparto {
    private const val CABEZA = 72
    private const val PRINCIPAL = 116
    private const val FILA = 60
    private const val CHIPS = 44

    fun cuantas(alto: Int): Int = if (alto <= 0) 3 else ((alto - CABEZA - PRINCIPAL) / FILA).coerceIn(0, 4)

    fun conChips(alto: Int, filas: Int) = alto - CABEZA - PRINCIPAL - filas * FILA >= CHIPS

    fun filas(p: Portada, alto: Int): List<Item> {
        val n = cuantas(alto)
        val notas = p.titulares.take(3)
        val anuncio = p.anuncio ?: return notas.take(n)
        if (n == 0) return emptyList()
        // El anuncio va en la tercera fila; si caben menos, ocupa la última.
        return notas.take(n - 1).toMutableList<Item>().apply { add(minOf(2, size), anuncio) }
    }
}
