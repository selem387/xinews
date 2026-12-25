package mx.com.informadorweb.mxnews.noticias

import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import mx.com.informadorweb.mxnews.lanzador.HomeActivity
import mx.com.informadorweb.mxnews.ui.Tema
import mx.com.informadorweb.mxnews.widget.Refresco
import mx.com.informadorweb.mxnews.widget.Widget42
import mx.com.informadorweb.mxnews.widget.Widget44

/** Portal, secciones y notas. Las rutas son "portal", "portal/Ciencia" y "nota/123". */
open class PortalActivity : ComponentActivity() {
    private val pila = mutableStateListOf<String>()
    private var esInicio by mutableStateOf(false)

    private val pedirInicio = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        esInicio = esPantallaDeInicio(this)
        // Android suele abrir el escritorio nuevo por su cuenta. Entonces esta respuesta llega mucho después,
        // cuando la persona ya volvió a abrir una nota, y no hay que sacarla de ahí.
        if (esInicio && HomeActivity.abiertaEn < pedidoEn) irAlEscritorio()
    }
    private var pedidoEn = 0L

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        pila.addAll(s?.getStringArrayList("pila") ?: arrayListOf(rutaDe(intent) ?: "portal"))
        lifecycleScope.launch {
            if (Refresco.hayWidgets(this@PortalActivity)) { Refresco.programar(this@PortalActivity); runCatching { Refresco.traer(this@PortalActivity) } }
            else Refresco.preparar(this@PortalActivity)
        }
        setContent {
            Tema {
                val estados = rememberSaveableStateHolder()
                val ruta = pila.last()
                BackHandler(enabled = pila.size > 1) { atras() }
                // La llave incluye la profundidad: la misma nota abierta dos veces no comparte posición.
                estados.SaveableStateProvider("${pila.size}/$ruta") {
                    if (ruta.startsWith("nota/")) Nota(ruta.removePrefix("nota/").toLongOrNull() ?: 0L, ::abrir, ::atras)
                    else Portal(ruta.substringAfter("portal/", "").ifEmpty { null }, esInicio, ::abrir, ::activarInicio, ::agregarWidget)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        esInicio = esPantallaDeInicio(this)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        setIntent(i)
        rutaDe(i)?.let { pila.clear(); pila.add(it) }
    }

    override fun onSaveInstanceState(o: Bundle) {
        super.onSaveInstanceState(o)
        o.putStringArrayList("pila", ArrayList(pila))
    }

    private fun abrir(ruta: String) {
        if (ruta.startsWith("portal") && pila.last().startsWith("portal")) pila[pila.lastIndex] = ruta else pila.add(ruta)
    }

    private fun atras() { if (pila.size > 1) pila.removeAt(pila.lastIndex) else finish() }

    private fun irAlEscritorio() = startActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun activarInicio() {
        if (esInicio) return irAlEscritorio()
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                pedidoEn = SystemClock.elapsedRealtime()
                val bien = runCatching { pedirInicio.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }.isSuccess
                if (bien) return
            }
        }
        // Antes de Android 10: si nadie está fijado, el propio sistema pregunta al ir al inicio.
        val actual = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        if (actual == null || actual.activityInfo.packageName == "android") irAlEscritorio() else abrirAjustesDeInicio(this)
    }

    private fun agregarWidget(grande: Boolean) {
        val m = AppWidgetManager.getInstance(this)
        val clase = if (grande) Widget44::class.java else Widget42::class.java
        val pedido = m.isRequestPinAppWidgetSupported && runCatching { m.requestPinAppWidget(ComponentName(this, clase), null, null) }.getOrDefault(false)
        if (!pedido) Toast.makeText(
            this, "Deja presionado un espacio vacío de tu pantalla de inicio, toca Widgets y busca MX News.", Toast.LENGTH_LONG,
        ).show()
    }

    companion object {
        fun intento(c: Context, ruta: String): Intent =
            Intent(c, if (ruta.startsWith("nota/")) NotaActivity::class.java else PortalActivity::class.java)
            .setAction(Intent.ACTION_VIEW).setData(Uri.parse("mxnews://app/$ruta"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        private val RUTA = Regex("""portal(/[^/]{1,40})?|nota/\d{1,12}""")

        private fun rutaDe(i: Intent?): String? =
            i?.data?.takeIf { it.scheme == "mxnews" }?.path?.removePrefix("/")?.takeIf { RUTA.matches(it) }

        fun esPantallaDeInicio(c: Context): Boolean = c.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName == c.packageName

        fun abrirAjustesDeInicio(c: Context) {
            for (a in listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)) {
                if (runCatching { c.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
            }
        }
    }
}

/** Las notas abiertas desde el widget o la pantalla menos uno van aparte: al volver se regresa ahí, y el ícono de la app siempre abre el portal. */
class NotaActivity : PortalActivity()
