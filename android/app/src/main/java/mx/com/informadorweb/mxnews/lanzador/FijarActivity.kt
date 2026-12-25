package mx.com.informadorweb.mxnews.lanzador

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import mx.com.informadorweb.mxnews.noticias.Boton
import mx.com.informadorweb.mxnews.ui.Rojo
import mx.com.informadorweb.mxnews.ui.Tema
import mx.com.informadorweb.mxnews.ui.c
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular

/** Pregunta antes de poner en el escritorio un widget o acceso directo que pidió una app. */
class FijarActivity : ComponentActivity() {
    private val alta by lazy { AltaWidget(this) }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        val repo = Repositorio.de(this)
        val pedido = repo.launcherApps.getPinItemRequest(intent)
        if (pedido == null || !pedido.isValid) return finish()
        val info = if (pedido.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET) pedido.getAppWidgetProviderInfo(this) else null
        val atajo = pedido.shortcutInfo
        if (info == null && atajo == null) return finish()

        val nombre = info?.loadLabel(packageManager) ?: (atajo?.shortLabel ?: "").toString()
        val dibujo: ImageBitmap? = runCatching {
            (info?.let { it.loadPreviewImage(this, 0) ?: it.loadIcon(this, 0) } ?: repo.launcherApps.getShortcutIconDrawable(atajo!!, 0))
                ?.let { d -> d.toBitmap(d.intrinsicWidth.coerceIn(96, 900), d.intrinsicHeight.coerceIn(96, 900)).asImageBitmap() }
        }.getOrNull()

        fun agregar() {
            if (info != null) alta.empezar(info) { id ->
                if (id != null && pedido.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) })) {
                    repo.cambiar { it.agregar(AltaWidget.elemento(info, id, repo, resources.displayMetrics.density, nombre)) }
                    listo()
                } else finish()
            } else if (atajo != null && pedido.accept()) {
                repo.cambiar {
                    it.agregar(Elemento(0, Tipo.ATAJO, 0, 0, 0, destino = atajo.`package`, usuario = repo.serie(atajo.userHandle), atajo = atajo.id, titulo = nombre))
                }
                listo()
            } else finish()
        }

        setContent {
            Tema {
                Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { finish() }, Alignment.BottomCenter) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding().background(c.papel, RoundedCornerShape(26.dp))
                            .clickable(remember { MutableInteractionSource() }, null) {}.padding(20.dp),
                        Arrangement.spacedBy(14.dp),
                    ) {
                        Text("¿Agregar a la pantalla de inicio?", color = c.tinta, style = titular(24.sp))
                        Text(nombre, color = c.gris, style = texto(15.sp))
                        dibujo?.let { Image(it, null, Modifier.align(Alignment.CenterHorizontally).heightIn(max = 220.dp).clip(RoundedCornerShape(18.dp))) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Boton("Agregar", ::agregar, fondo = Rojo)
                            Text("Cancelar", Modifier.clip(CircleShape).clickable { finish() }.padding(horizontal = 16.dp, vertical = 12.dp), color = c.tinta, style = texto(14.5.sp, FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }

    private fun listo() {
        Toast.makeText(this, "Agregado a tu pantalla de inicio", Toast.LENGTH_SHORT).show()
        setResult(Activity.RESULT_OK)
        finish()
    }

    @Deprecated("startAppWidgetConfigureActivityForResult solo responde por aquí")
    override fun onActivityResult(codigo: Int, resultado: Int, datos: Intent?) {
        if (!alta.resultado(codigo, resultado)) @Suppress("DEPRECATION") super.onActivityResult(codigo, resultado, datos)
    }
}
