package mx.com.informadorweb.mxnews.lanzador

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mx.com.informadorweb.mxnews.R
import mx.com.informadorweb.mxnews.ui.c
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular

/** Cierra la hoja cuando se jala hacia abajo estando hasta arriba. */
@Composable
private fun Modifier.jalarParaCerrar(cerrar: () -> Unit): Modifier {
    val umbral = with(LocalDensity.current) { 90.dp.toPx() }
    var jalado by remember { mutableFloatStateOf(0f) }
    val con = remember(cerrar) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    jalado = if (available.y > 0) jalado + available.y else 0f
                    if (jalado > umbral) { jalado = 0f; cerrar() }
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { jalado = 0f; return Velocity.Zero }
        }
    }
    return nestedScroll(con)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Cajon(apps: List<AppInstalada>, repo: Repositorio, acciones: Acciones, desde: Int, cerrar: () -> Unit) {
    val ctx = LocalContext.current
    var busca by remember { mutableStateOf("") }
    val clave = sinAcentos(busca.trim())
    val lista = if (clave.isEmpty()) apps else apps.filter { it.busqueda.contains(clave) }
    fun abrir(a: AppInstalada) { repo.abrir(ctx, a.componente, a.usuario, null); cerrar() }

    Column(
        Modifier.fillMaxSize().background(c.fondo.copy(alpha = .98f)).clickable(remember { MutableInteractionSource() }, null) {}
            .statusBarsPadding().imePadding().jalarParaCerrar(cerrar),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp).fillMaxWidth().heightIn(min = 50.dp).background(c.papel, CircleShape).padding(horizontal = 16.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_buscar), null, Modifier.size(20.dp), tint = c.gris)
            BasicTextField(
                busca, { busca = it }, Modifier.weight(1f).semantics { contentDescription = "Buscar apps" }, singleLine = true,
                textStyle = texto(16.sp).copy(color = c.tinta), cursorBrush = SolidColor(c.tinta),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { lista.firstOrNull()?.let(::abrir) },
                decorationBox = { campo -> Box(contentAlignment = Alignment.CenterStart) { if (busca.isEmpty()) Text("Buscar apps", color = c.gris2, style = texto(16.sp)); campo() } },
            )
        }
        if (lista.isEmpty()) Text(
            if (apps.isEmpty()) "Cargando tus apps…" else "No hay apps con ese nombre.", Modifier.fillMaxWidth().padding(32.dp),
            color = c.gris, style = texto(15.sp), textAlign = TextAlign.Center,
        )
        LazyVerticalGrid(
            GridCells.Fixed(4), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
        ) {
            items(lista, key = { it.clave }) { a ->
                var menu by remember { mutableStateOf(false) }
                Box {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = { menu = true }) { abrir(a) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(a.icono, null, Modifier.size(54.dp))
                        Text(a.nombre, Modifier.padding(top = 6.dp), color = c.tinta, style = texto(12.sp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(menu, { menu = false }, containerColor = c.papel) {
                        val e = Elemento(0, Tipo.APP, 0, 0, 0, destino = a.componente.flattenToString(), usuario = a.serie, titulo = a.nombre)
                        @Composable
                        fun opcion(t: String, f: () -> Unit) = DropdownMenuItem({ Text(t, color = c.tinta, style = texto(16.sp)) }, { menu = false; f() })
                        opcion("Agregar al inicio") { repo.cambiar { it.agregar(e, desde) }; cerrar() }
                        opcion("Agregar al dock") {
                            if ((repo.escritorio.value?.dock?.size ?: 0) >= Escritorio.COLUMNAS) Toast.makeText(ctx, "El dock está lleno: quita una app primero", Toast.LENGTH_SHORT).show()
                            else { repo.cambiar { it.agregarAlDock(e) }; cerrar() }
                        }
                        opcion("Información de la app") { acciones.informacion(a) }
                        opcion("Desinstalar") { acciones.desinstalar(a) }
                    }
                }
            }
        }
    }
}

private class Oferta(val info: AppWidgetProviderInfo, val app: String, val nombre: String, val celdas: Pair<Int, Int>)

@Composable
fun SelectorWidgets(repo: Repositorio, cerrar: () -> Unit, elegir: (AppWidgetProviderInfo, String) -> Unit) {
    val ctx = LocalContext.current
    val ofertas by produceState<List<Oferta>?>(null) {
        value = withContext(Dispatchers.IO) {
            val m = AppWidgetManager.getInstance(ctx); val pm = ctx.packageManager
            repo.launcherApps.profiles.flatMap { u -> runCatching { m.getInstalledProvidersForProfile(u) }.getOrDefault(emptyList()) }
                .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
                .map { i ->
                    val app = runCatching { pm.getApplicationInfo(i.provider.packageName, 0).loadLabel(pm).toString() }
                        .getOrElse { repo.apps.value.firstOrNull { a -> a.componente.packageName == i.provider.packageName }?.nombre ?: i.provider.packageName }
                    val e = AltaWidget.elemento(i, 0, repo, ctx.resources.displayMetrics.density, "")
                    Oferta(i, app, i.loadLabel(pm), e.ancho to e.alto)
                }
                .sortedWith(compareBy({ it.info.provider.packageName != ctx.packageName }, { sinAcentos(it.app) }, { it.celdas.second }, { it.nombre }))
        }
    }
    Column(
        Modifier.fillMaxSize().background(c.fondo).clickable(remember { MutableInteractionSource() }, null) {}.statusBarsPadding().jalarParaCerrar(cerrar),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Widgets", color = c.tinta, style = titular(28.sp))
            Icon(painterResource(R.drawable.ic_cerrar), "Cerrar widgets", Modifier.clip(CircleShape).clickable(onClick = cerrar).padding(14.dp).size(22.dp), tint = c.tinta)
        }
        val l = ofertas
        if (l == null) Text("Buscando widgets…", Modifier.padding(16.dp), color = c.gris, style = texto(15.sp))
        else LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(l) { o ->
                val previa by produceState<ImageBitmap?>(null, o) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            (o.info.loadPreviewImage(ctx, 0) ?: o.info.loadIcon(ctx, 0))
                                ?.let { d -> d.toBitmap(d.intrinsicWidth.coerceIn(48, 480), d.intrinsicHeight.coerceIn(48, 480)).asImageBitmap() }
                        }.getOrNull()
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.papel).clickable { elegir(o.info, o.nombre) }.padding(12.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(96.dp, 72.dp), Alignment.Center) { previa?.let { Image(it, null, Modifier.fillMaxSize()) } }
                    Column(Modifier.weight(1f)) {
                        Text(o.nombre, color = c.tinta, style = texto(16.sp, FontWeight.Bold))
                        Text("${o.app} · ${o.celdas.first}×${o.celdas.second}", color = c.gris, style = texto(13.sp))
                    }
                }
            }
        }
    }
}
