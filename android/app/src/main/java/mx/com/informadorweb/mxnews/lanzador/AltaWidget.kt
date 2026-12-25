package mx.com.informadorweb.mxnews.lanzador

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/** Los pasos de Android para poner un widget: apartar un número, pedir permiso y, si el widget lo pide, configurarlo. */
class AltaWidget(private val a: Activity) {
    private val repo = Repositorio.de(a)
    private var pendiente: AppWidgetProviderInfo? = null
    private var id = 0
    private var alTerminar: (Int?) -> Unit = {}

    fun empezar(info: AppWidgetProviderInfo, fin: (Int?) -> Unit) {
        pendiente = info; alTerminar = fin
        id = repo.anfitrion.allocateAppWidgetId()
        val m = AppWidgetManager.getInstance(a)
        if (m.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) return configurar()
        val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        @Suppress("DEPRECATION")
        runCatching { a.startActivityForResult(i, PERMISO) }.onFailure { cancelar() }
    }

    fun resultado(codigo: Int, resultado: Int): Boolean {
        if (codigo != PERMISO && codigo != CONFIGURAR) return false
        if (pendiente == null) return true
        when {
            resultado != Activity.RESULT_OK -> cancelar()
            codigo == PERMISO -> configurar()
            else -> terminar(id)
        }
        return true
    }

    private fun configurar() {
        val info = pendiente ?: return
        val opcional = Build.VERSION.SDK_INT >= 28 && info.widgetFeatures and OPCIONAL == OPCIONAL
        if (info.configure == null || opcional) return terminar(id)
        runCatching { repo.anfitrion.startAppWidgetConfigureActivityForResult(a, id, 0, CONFIGURAR, null as Bundle?) }.onFailure {
            Toast.makeText(a, "No se pudo configurar este widget", Toast.LENGTH_SHORT).show()
            cancelar()
        }
    }

    private fun cancelar() { repo.anfitrion.borrar(id); terminar(null) }
    private fun terminar(r: Int?) { pendiente = null; alTerminar(r) }

    companion object {
        private const val PERMISO = 11
        private const val CONFIGURAR = 12
        private const val OPCIONAL = AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE or 4 // CONFIGURATION_OPTIONAL (API 31)

        fun elemento(info: AppWidgetProviderInfo, id: Int, repo: Repositorio, densidad: Float, nombre: String): Elemento {
            val (w, h) = if (Build.VERSION.SDK_INT >= 31) info.targetCellWidth to info.targetCellHeight else propias(info)
            val (ca, ch) = Escritorio.celdas((info.minWidth / densidad).toInt(), (info.minHeight / densidad).toInt(), w, h)
            return Elemento(0, Tipo.WIDGET, 0, 0, 0, ca, ch, info.provider.flattenToString(), repo.serie(info.profile), titulo = nombre, widgetId = id)
        }

        /** Antes de Android 12 el sistema no lee las celdas declaradas; los nuestros se conocen por nombre. */
        private fun propias(info: AppWidgetProviderInfo) = when (info.provider.className.substringAfterLast('.')) {
            "Widget42" -> 4 to 2
            "Widget44" -> 4 to 4
            else -> 0 to 0
        }
    }
}
