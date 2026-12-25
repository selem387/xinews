package mx.com.informadorweb.mxnews.noticias

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import mx.com.informadorweb.mxnews.R
import mx.com.informadorweb.mxnews.app
import mx.com.informadorweb.mxnews.datos.Anuncio
import mx.com.informadorweb.mxnews.datos.ES_MX
import mx.com.informadorweb.mxnews.datos.Noticia
import mx.com.informadorweb.mxnews.datos.meta
import mx.com.informadorweb.mxnews.ui.Etiqueta
import mx.com.informadorweb.mxnews.ui.Marino
import mx.com.informadorweb.mxnews.ui.Rojo
import mx.com.informadorweb.mxnews.ui.c
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular

const val PIE = "Contenido: Agencia de Noticias Xinhua. Los anuncios marcados como \"Ejemplo de pauta\" son ilustrativos y no representan campañas contratadas."

fun Context.abrirWeb(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "No hay un navegador para abrir el enlace", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun Marca(tam: TextUnit, color: Color, modifier: Modifier = Modifier) = Text(
    buildAnnotatedString { append("MX "); withStyle(SpanStyle(color = Rojo)) { append("News") } },
    modifier, color = color, style = titular(tam),
)

/** Quien apagó las animaciones en su teléfono no ve nada moverse solo. */
@Composable
fun sinAnimaciones(): Boolean {
    val ctx = LocalContext.current
    return remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** El punto solo late cuando se está viendo: en el escritorio, fuera de la vista, no debe gastar batería. */
@Composable
fun EnVivo(color: Color, punto: Color = color, activo: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (activo && !sinAnimaciones()) {
            val a = rememberInfiniteTransition(label = "vivo").animateFloat(1f, 0.35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "vivo")
            Box(Modifier.size(8.dp).graphicsLayer { alpha = a.value }.background(punto, CircleShape))
        } else Box(Modifier.size(8.dp).background(punto, CircleShape))
        Text("EN VIVO", color = color, style = texto(11.sp, FontWeight.Bold).copy(letterSpacing = 0.9.sp))
    }
}

@Composable
fun Foto(url: String?, descripcion: String?, modifier: Modifier, escala: ContentScale = ContentScale.Crop) {
    val marcador = painterResource(R.drawable.ic_frente)
    AsyncImage(
        model = url, contentDescription = descripcion, contentScale = escala, error = marcador, fallback = marcador,
        modifier = modifier.background(if (url == null) Marino else c.linea),
    )
}

@Composable
fun Antetitulo(n: Noticia) = Text(n.antetitulo.uppercase(ES_MX), color = Rojo, style = Etiqueta, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun Meta(n: Noticia) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(n.meta(), color = c.gris2, style = texto(12.sp))
    if (n.hd) {
        Spacer(Modifier.width(6.dp))
        Text("HD", Modifier.background(Marino, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 1.dp), color = Color.White, style = texto(9.sp, FontWeight.Bold))
    }
}

@Composable
fun EtiquetaAnuncio(a: Anuncio, color: Color = c.patroTexto) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(Modifier.size(6.dp).background(Color(0xFFD9A400), CircleShape))
    Text("PATROCINADO · ${a.etiqueta.uppercase(ES_MX)}", color = color, style = texto(10.sp, FontWeight.Bold).copy(letterSpacing = 0.6.sp), maxLines = 1)
}

/** Avisa una sola vez cuando al menos la mitad del anuncio está a la vista. */
@Composable
fun Modifier.contarImpresion(a: Anuncio, superficie: String, activa: Boolean = true): Modifier {
    val ctx = LocalContext.current
    val hecha = remember(a.id, superficie) { booleanArrayOf(false) }
    if (!activa) return this
    return onGloballyPositioned { p ->
        if (hecha[0] || p.size.height == 0) return@onGloballyPositioned
        val visible: Rect = p.boundsInWindow()
        if (visible.width * visible.height >= p.size.width * p.size.height * 0.5f) {
            hecha[0] = true
            ctx.app.metricas.impresion(a.id, superficie)
        }
    }
}

@Composable
fun TarjetaAnuncio(a: Anuncio, superficie: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val forma = RoundedCornerShape(14.dp)
    Column(
        modifier.fillMaxWidth().contarImpresion(a, superficie).clip(forma).background(c.patro).border(1.dp, c.patroBorde, forma)
            .clickable { ctx.abrirWeb(a.enlace(superficie)) },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(a.marca, color = c.tinta, style = texto(12.5.sp, FontWeight.Bold))
            EtiquetaAnuncio(a)
        }
        Foto(a.imagen, a.marca, Modifier.fillMaxWidth().heightIn(max = 260.dp).aspectRatio(16f / 9f))
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(a.titular, Modifier.weight(1f), color = c.tinta, style = texto(15.sp, FontWeight.Bold))
            Text("Ver más", Modifier.background(Marino, CircleShape).padding(horizontal = 12.dp, vertical = 8.dp), color = Color.White, style = texto(13.sp, FontWeight.Bold))
        }
    }
}

@Composable
fun NotaChica(n: Noticia, alTocar: (Noticia) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.papel).clickable { alTocar(n) }.padding(10.dp),
    Arrangement.spacedBy(12.dp),
) {
    Foto(n.miniatura ?: n.imagen, null, Modifier.size(96.dp, 72.dp).clip(RoundedCornerShape(10.dp)))
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Antetitulo(n)
        Text(n.titulo, color = c.tinta, style = texto(15.5.sp, FontWeight.Bold), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Meta(n)
    }
}

@Composable
fun Aviso(t: String, modifier: Modifier = Modifier, boton: String? = null, alTocar: () -> Unit = {}) = Column(
    modifier.fillMaxWidth().background(c.papel, RoundedCornerShape(14.dp)).padding(16.dp), Arrangement.spacedBy(10.dp),
) {
    Text(t, color = c.tinta, style = texto(15.sp))
    if (boton != null) Boton(boton, alTocar)
}

@Composable
fun Boton(t: String, alTocar: () -> Unit, modifier: Modifier = Modifier, fondo: Color = Marino) = Box(
    modifier.clip(CircleShape).background(fondo).clickable(onClick = alTocar).heightIn(min = 44.dp).padding(horizontal = 18.dp, vertical = 11.dp),
    Alignment.Center,
) { Text(t, color = Color.White, style = texto(14.5.sp, FontWeight.Bold)) }

@Composable
fun SinConexion() = Text(
    "Sin conexión · mostrando lo guardado",
    Modifier.fillMaxWidth().background(c.linea).padding(horizontal = 16.dp, vertical = 6.dp), color = c.tinta, style = texto(12.5.sp, FontWeight.SemiBold),
)

fun mensajeError(e: Throwable): String = when (e) {
    is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException ->
        "No hay conexión a internet. Revisa tu red y vuelve a intentar."
    else -> "No se pudieron cargar las noticias. Vuelve a intentar en un momento."
}
