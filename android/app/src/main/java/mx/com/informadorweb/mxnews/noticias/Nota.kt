package mx.com.informadorweb.mxnews.noticias

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import mx.com.informadorweb.mxnews.BuildConfig
import mx.com.informadorweb.mxnews.R
import mx.com.informadorweb.mxnews.app
import mx.com.informadorweb.mxnews.datos.Anuncio
import mx.com.informadorweb.mxnews.datos.Detalle
import mx.com.informadorweb.mxnews.datos.Item
import mx.com.informadorweb.mxnews.datos.Noticia
import mx.com.informadorweb.mxnews.datos.bloques
import mx.com.informadorweb.mxnews.ui.Marino
import mx.com.informadorweb.mxnews.ui.Rojo
import mx.com.informadorweb.mxnews.ui.c
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular

@Composable
fun Nota(id: Long, abrir: (String) -> Unit, atras: () -> Unit) {
    val ctx = LocalContext.current
    var d by remember(id) { mutableStateOf<Detalle?>(null) }
    var otras by remember(id) { mutableStateOf(emptyList<Item>()) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var deCache by remember(id) { mutableStateOf(false) }
    var intento by remember { mutableIntStateOf(0) }

    LaunchedEffect(id, intento) {
        try {
            val r = ctx.app.api.nota(id)
            d = r.datos; deCache = r.deCache; error = null
            if (!r.deCache) ctx.app.metricas.vistaNota(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { error = mensajeError(e) }
        runCatching { ctx.app.api.feed(12) }.onSuccess { otras = it.datos }
    }

    Column(Modifier.fillMaxSize().background(c.papel)) {
        Row(Modifier.fillMaxWidth().background(Marino).statusBarsPadding(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(Modifier.clickable(onClick = atras).padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_volver), null, Modifier.size(24.dp), tint = Color.White)
                Text("Volver", color = Color.White, style = texto(15.sp, FontWeight.SemiBold))
            }
            Marca(20.sp, Color.White, Modifier.clickable { abrir("portal") }.padding(horizontal = 16.dp, vertical = 12.dp))
        }
        val x = d
        when {
            x != null -> Cuerpo(x, otras, deCache, abrir)
            error != null -> Aviso(error!!, Modifier.padding(14.dp), "Reintentar") { error = null; intento++ }
            else -> Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(130.dp, 18.dp).background(c.linea, RoundedCornerShape(6.dp)))
                Box(Modifier.fillMaxWidth().height(84.dp).background(c.linea, RoundedCornerShape(8.dp)))
                Box(Modifier.fillMaxWidth().height(230.dp).background(c.linea, RoundedCornerShape(8.dp)))
            }
        }
    }
}

@Composable
private fun Cuerpo(d: Detalle, otras: List<Item>, deCache: Boolean, abrir: (String) -> Unit) {
    val ctx = LocalContext.current
    val n = d.noticia
    val parrafos = remember(d) { bloques(d.cuerpoHtml) }
    val anuncios = otras.filterIsInstance<Anuncio>()
    val anuncio = d.anuncio ?: anuncios.firstOrNull()
    val segundo = anuncios.firstOrNull { it.id != anuncio?.id }
    val relacionadas = otras.filterIsInstance<Noticia>().filter { it.id != n.id }.take(4)
    val enlaces = TextLinkStyles(SpanStyle(color = c.tinta, textDecoration = TextDecoration.Underline))

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 32.dp)) {
        if (deCache) item { SinConexion() }
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                Antetitulo(n)
                Text(n.titulo, color = c.tinta, style = titular(31.sp, interlinea = 1.05f))
                Meta(n)
            }
            Foto(n.imagen, n.titulo, Modifier.fillMaxWidth().aspectRatio(1.5f))
            Text(
                n.credito + if (d.galeria.size > 1) " · Galería de ${d.galeria.size} fotos" else "",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), color = c.gris, style = texto(12.5.sp, FontWeight.SemiBold),
            )
        }
        itemsIndexed(parrafos) { i, b ->
            Text(
                AnnotatedString.fromHtml(b.html, enlaces), Modifier.padding(start = 16.dp, end = 16.dp, top = if (b.esTitulo) 20.dp else 14.dp),
                color = c.tinta, style = if (b.esTitulo) titular(22.sp) else texto(17.sp, interlinea = 1.55f),
            )
            if (i == 1 && anuncio != null) TarjetaAnuncio(anuncio, "nota-p2", Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp))
        }
        if (parrafos.size < 2 && anuncio != null) item { TarjetaAnuncio(anuncio, "nota-p2", Modifier.padding(16.dp)) }
        if (d.galeria.size > 1) item {
            LazyRow(Modifier.padding(top = 20.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(d.galeria) { g ->
                    Column(Modifier.width(280.dp)) {
                        Foto(g.imagen, g.pie, Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(12.dp)))
                        Text(listOfNotNull(g.pie, "(${g.credito})").joinToString(" "), Modifier.padding(top = 6.dp), color = c.gris, style = texto(12.5.sp))
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp), Arrangement.spacedBy(10.dp)) {
                Boton("Compartir en WhatsApp", { ctx.compartir(n) }, Modifier.weight(1.4f), Color(0xFF14803C))
                n.url?.let { u -> Boton("Ver original", { ctx.abrirWeb(u) }, Modifier.weight(1f)) }
            }
            val sitio = n.url?.let { Uri.parse(it).host }
            Text(
                "Fuente: Agencia de Noticias Xinhua." + (sitio?.let { " Publicado vía $it." } ?: ""),
                Modifier.padding(16.dp).fillMaxWidth().background(c.fondo, RoundedCornerShape(12.dp)).padding(14.dp), color = c.gris, style = texto(12.5.sp, interlinea = 1.45f),
            )
        }
        if (relacionadas.isNotEmpty()) item {
            Column(Modifier.background(c.fondo).padding(horizontal = 14.dp, vertical = 18.dp), Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(4.dp, 18.dp).background(Rojo, RoundedCornerShape(2.dp)))
                    Text("TE PUEDE INTERESAR", color = c.tinta, style = titular(21.sp))
                }
                relacionadas.forEachIndexed { i, r ->
                    if (i == 2 && segundo != null) TarjetaAnuncio(segundo, "nota-rel")
                    NotaChica(r) { abrir("nota/${it.id}") }
                }
                Text(PIE, Modifier.fillMaxWidth().padding(top = 8.dp), color = c.gris2, textAlign = TextAlign.Center, style = texto(11.5.sp, interlinea = 1.5f))
            }
        }
    }
}

private fun Context.compartir(n: Noticia) {
    val t = "${n.titulo} · ${BuildConfig.PORTAL}/#/nota/${n.id}"
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(Intent(i).setPackage("com.whatsapp"))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent.createChooser(i, "Compartir nota").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
