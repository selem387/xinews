package mx.com.informadorweb.mxnews.lanzador

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import mx.com.informadorweb.mxnews.noticias.PortalActivity
import mx.com.informadorweb.mxnews.ui.Tema

/** La pantalla de inicio: página 0 = menos uno (noticias), página 1 = escritorio principal, 2… = más escritorios. */
class HomeActivity : ComponentActivity() {
    private val repo by lazy { Repositorio.de(this) }
    val alta by lazy { AltaWidget(this) }

    /** Sube cada vez que se toca el botón de inicio estando ya aquí: la interfaz vuelve a la página principal. */
    private var alInicio by mutableIntStateOf(0)

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        // Sin velo del sistema en la barra de navegación: el fondo de pantalla llega hasta abajo.
        val nada = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.auto(nada, nada), SystemBarStyle.auto(nada, nada))
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent {
            Tema {
                Inicio(
                    repo = repo, alta = alta, alInicio = alInicio, ventana = window,
                    acciones = Acciones(
                        abrirNoticias = { startActivity(PortalActivity.intento(this, it)) },
                        fondo = {
                            runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo de pantalla")) }
                        },
                        pantallaDeInicio = { PortalActivity.abrirAjustesDeInicio(this) },
                        informacion = { a ->
                            runCatching { repo.launcherApps.startAppDetailsActivity(a.componente, a.usuario, null, null) }
                        },
                        desinstalar = { a ->
                            runCatching {
                                startActivity(
                                    Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.componente.packageName, null)).putExtra(Intent.EXTRA_USER, a.usuario),
                                )
                            }.onFailure { Toast.makeText(this, "No se puede desinstalar", Toast.LENGTH_SHORT).show() }
                        },
                        ajustes = { startActivity(Intent(Settings.ACTION_SETTINGS)) },
                    ),
                )
            }
        }
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.action == Intent.ACTION_MAIN) alInicio++
    }

    override fun onStart() { super.onStart(); abiertaEn = android.os.SystemClock.elapsedRealtime(); runCatching { repo.anfitrion.startListening() } }
    override fun onStop() { super.onStop(); runCatching { repo.anfitrion.stopListening() } }
    override fun onDestroy() { repo.anfitrion.olvidar(); super.onDestroy() }

    @Deprecated("startAppWidgetConfigureActivityForResult solo responde por aquí")
    override fun onActivityResult(codigo: Int, resultado: Int, datos: Intent?) {
        if (!alta.resultado(codigo, resultado)) @Suppress("DEPRECATION") super.onActivityResult(codigo, resultado, datos)
    }

    companion object { /** Última vez que el escritorio salió a la vista, en tiempo del sistema. */ var abiertaEn = 0L }
}

class Acciones(
    val abrirNoticias: (String) -> Unit,
    val fondo: () -> Unit,
    val pantallaDeInicio: () -> Unit,
    val informacion: (AppInstalada) -> Unit,
    val desinstalar: (AppInstalada) -> Unit,
    val ajustes: () -> Unit,
)
