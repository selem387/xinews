package mx.com.informadorweb.mxnews.lanzador

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.view.ViewGroup
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mx.com.informadorweb.mxnews.R
import mx.com.informadorweb.mxnews.app
import mx.com.informadorweb.mxnews.datos.Clima
import mx.com.informadorweb.mxnews.datos.fechaLarga
import mx.com.informadorweb.mxnews.noticias.MenosUno
import mx.com.informadorweb.mxnews.ui.Marino
import mx.com.informadorweb.mxnews.ui.Rojo
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular
import java.time.ZonedDateTime
import kotlin.math.roundToInt

private val Sombra = Shadow(Color.Black.copy(alpha = .55f), Offset(0f, 1f), 6f)

@Composable
fun Inicio(repo: Repositorio, alta: AltaWidget, alInicio: Int, ventana: Window, acciones: Acciones) {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    val escritorio by repo.escritorio.collectAsState()
    val apps by repo.apps.collectAsState()
    var editando by remember { mutableStateOf(false) }
    var cajon by remember { mutableStateOf(false) }
    var widgets by remember { mutableStateOf(false) }
    val ahora = rememberHora()
    var clima by remember { mutableStateOf<String?>(null) }
    var enPantalla by remember { mutableStateOf(true) }

    val datos = escritorio ?: Escritorio()
    val extra = if (editando) 1 else 0
    val pager = rememberPagerState(initialPage = 1) { 1 + datos.paginas + extra }
    val enMenosUno by remember { derivedStateOf { pager.settledPage == 0 } }
    val mirandoNoticias by remember { derivedStateOf { pager.currentPage == 0 } }
    val oscuro = isSystemInDarkTheme()

    LifecycleResumeEffect(Unit) {
        enPantalla = true
        ambito.launch { clima = Clima.texto(ctx.app.http) ?: clima }
        onPauseOrDispose { enPantalla = false }
    }
    LaunchedEffect(alInicio) {
        if (alInicio == 0) return@LaunchedEffect
        editando = false; cajon = false; widgets = false
        val fuera = { pager.currentPage != 1 || pager.currentPageOffsetFraction != 0f }
        // Otro toque al botón o un dedo en la pantalla pueden cortar la animación a medio camino:
        // el botón de inicio siempre termina en la página principal.
        if (fuera()) try { pager.animateScrollToPage(1) } catch (e: CancellationException) { currentCoroutineContext().ensureActive() }
        if (fuera()) pager.requestScrollToPage(1)
    }
    // Sobre las noticias en tema claro la hora del sistema va oscura; sobre el fondo de pantalla, blanca.
    SideEffect {
        val oscuros = !oscuro && (mirandoNoticias || cajon || widgets)
        WindowCompat.getInsetsController(ventana, ventana.decorView).apply {
            isAppearanceLightStatusBars = oscuros; isAppearanceLightNavigationBars = oscuros
        }
    }
    BackHandler { // Atrás nunca sale de la pantalla de inicio.
        when {
            widgets -> widgets = false
            cajon -> cajon = false
            editando -> editando = false
            pager.currentPage != 1 -> ambito.launch { pager.animateScrollToPage(1) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(.32f), .22f to Color.Transparent, .72f to Color.Transparent, 1f to Color.Black.copy(.42f)),
            ),
        )
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = !cajon && !widgets, key = { it }) { p ->
            if (p == 0) {
                MenosUno(enMenosUno && enPantalla, clima, ahora, acciones.abrirNoticias)
            } else {
                Pagina(
                    p - 1, datos, apps, repo, editando, ahora, clima,
                    alEditar = { editando = true }, abrirCajon = { cajon = true }, verNoticias = { ambito.launch { pager.animateScrollToPage(0) } },
                    alMoverPagina = { id, destino -> repo.cambiar { it.moverAPagina(id, destino) }; ambito.launch { pager.animateScrollToPage(destino + 1) } },
                )
            }
        }
        // El dock y los puntos se quedan fijos y se van con el escritorio al entrar a las noticias.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .offset { IntOffset(((1f - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(0f, 1f) * pager.layoutInfo.pageSize).roundToInt(), 0) }
                .navigationBarsPadding(),
        ) {
            if (editando) BarraEdicion({ widgets = true }, acciones.fondo, acciones.pantallaDeInicio, acciones.ajustes) { editando = false }
            else Puntos(pager.currentPage, 1 + datos.paginas) { ambito.launch { pager.animateScrollToPage(it) } }
            Dock(datos.dock, apps, repo, editando) { cajon = true }
        }
        AnimatedVisibility(cajon, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
            Cajon(apps, repo, acciones, desde = (pager.currentPage - 1).coerceAtLeast(0)) { cajon = false }
        }
        AnimatedVisibility(widgets, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
            SelectorWidgets(repo, { widgets = false }) { info, nombre ->
                alta.empezar(info) { id ->
                    if (id != null) {
                        val e = AltaWidget.elemento(info, id, repo, ctx.resources.displayMetrics.density, nombre)
                        val desde = (pager.currentPage - 1).coerceAtLeast(0)
                        val destino = datosActuales(repo).hueco(e.ancho, e.alto, desde).first
                        repo.cambiar { it.agregar(e, desde) }
                        widgets = false; editando = false
                        ambito.launch { kotlinx.coroutines.delay(250); pager.animateScrollToPage(destino + 1) }
                    }
                }
            }
        }
    }
}

private fun datosActuales(r: Repositorio) = r.escritorio.value ?: Escritorio()

/** La hora del teléfono, sin gastar batería: avanza con el aviso de minuto del sistema. */
@Composable
private fun rememberHora(): ZonedDateTime {
    val ctx = LocalContext.current
    var t by remember { mutableStateOf(ZonedDateTime.now()) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { t = ZonedDateTime.now() } }
        val f = IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) }
        ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(r) }
    }
    LifecycleResumeEffect(Unit) { t = ZonedDateTime.now(); onPauseOrDispose { } }
    return t
}

@Composable
private fun Pagina(
    numero: Int, datos: Escritorio, apps: List<AppInstalada>, repo: Repositorio, editando: Boolean, ahora: ZonedDateTime, clima: String?,
    alEditar: () -> Unit, abrirCajon: () -> Unit, verNoticias: () -> Unit, alMoverPagina: (Long, Int) -> Unit,
) {
    val vibrar = LocalHapticFeedback.current
    val editar by rememberUpdatedState { vibrar.performHapticFeedback(HapticFeedbackType.LongPress); alEditar() }
    val cajon by rememberUpdatedState(abrirCajon)
    val mios = datos.elementos.filter { it.pagina == numero }
    BoxWithConstraints(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 146.dp)
            .then(
                if (editando) Modifier else Modifier
                    .pointerInput(Unit) {
                        // Dejar presionado en cualquier parte, también sobre un widget, entra al modo de edición.
                        awaitEachGesture {
                            val inicio = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val solto = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    val d = e.changes.firstOrNull { it.id == inicio.id } ?: break
                                    if (!d.pressed || e.changes.size > 1 || (d.position - inicio.position).getDistance() > viewConfiguration.touchSlop) break
                                }
                                true
                            }
                            if (solto == null) {
                                editar()
                                do {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    e.changes.forEach { it.consume() }
                                } while (e.changes.any { it.pressed })
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(onDragStart = { total = 0f }) { _, dy ->
                            val antes = total; total += dy
                            val umbral = -56.dp.toPx()
                            if (antes > umbral && total <= umbral) cajon()
                        }
                    },
            ),
    ) {
        val celdaA = maxWidth / Escritorio.COLUMNAS
        val celdaH = maxHeight / Escritorio.FILAS
        if (editando && mios.isEmpty()) Text(
            "Página vacía", Modifier.align(Alignment.Center), color = Color.White.copy(.8f), style = texto(15.sp).copy(shadow = Sombra),
        )
        mios.forEach { e ->
            androidx.compose.runtime.key(e.id) {
                var arrastre by remember(e.x, e.y, e.pagina, editando) { mutableStateOf(Offset.Zero) }
                val d = LocalDensity.current
                val modificador = Modifier
                    .offset { IntOffset((celdaA * e.x).roundToPx() + arrastre.x.roundToInt(), (celdaH * e.y).roundToPx() + arrastre.y.roundToInt()) }
                    .size(celdaA * e.ancho, celdaH * e.alto)
                Box(modificador) {
                    ContenidoElemento(e, apps, repo, celdaA * e.ancho, celdaH * e.alto, ahora, clima, verNoticias)
                    if (editando) {
                        Box(
                            Modifier.fillMaxSize().padding(3.dp).border(1.5.dp, Color.White.copy(.65f), RoundedCornerShape(20.dp))
                                .semantics { contentDescription = "Mover ${nombreDe(e)}" }
                                .pointerInput(e, datos) {
                                    detectDragGestures(onDragEnd = {
                                        val cw = with(d) { celdaA.toPx() }; val ch = with(d) { celdaH.toPx() }
                                        val centro = e.x * cw + arrastre.x + e.ancho * cw / 2
                                        val borde = 14.dp.toPx()
                                        when {
                                            centro > cw * Escritorio.COLUMNAS - borde -> alMoverPagina(e.id, numero + 1)
                                            centro < borde && numero > 0 -> alMoverPagina(e.id, numero - 1)
                                            else -> {
                                                val x = (e.x + arrastre.x / cw).roundToInt().coerceIn(0, Escritorio.COLUMNAS - e.ancho)
                                                val y = (e.y + arrastre.y / ch).roundToInt().coerceIn(0, Escritorio.FILAS - e.alto)
                                                if ((x != e.x || y != e.y) && datos.cabe(numero, x, y, e.ancho, e.alto, e.id)) repo.cambiar { it.mover(e.id, numero, x, y) }
                                                else arrastre = Offset.Zero
                                            }
                                        }
                                    }, onDragCancel = { arrastre = Offset.Zero }) { cambio, dd -> cambio.consume(); arrastre += dd }
                                },
                        )
                        Quitar("Quitar ${nombreDe(e)}", Modifier.align(Alignment.TopEnd)) {
                            if (e.tipo == Tipo.WIDGET) repo.anfitrion.borrar(e.widgetId)
                            repo.cambiar { it.quitar(e.id) }
                        }
                    }
                }
            }
        }
    }
}

private fun nombreDe(e: Elemento) = if (e.tipo == Tipo.RELOJ) "reloj" else e.titulo

@Composable
private fun Quitar(descripcion: String, modifier: Modifier, alTocar: () -> Unit) = Box(
    modifier.clip(CircleShape).clickable(onClickLabel = descripcion, onClick = alTocar).semantics { contentDescription = descripcion }.padding(6.dp)
        .size(24.dp).background(Rojo, CircleShape),
    Alignment.Center,
) { Icon(painterResource(R.drawable.ic_cerrar), null, Modifier.size(15.dp), tint = Color.White) }

@Composable
private fun ContenidoElemento(
    e: Elemento, apps: List<AppInstalada>, repo: Repositorio, ancho: Dp, alto: Dp, ahora: ZonedDateTime, clima: String?, verNoticias: () -> Unit,
) {
    val ctx = LocalContext.current
    when (e.tipo) {
        Tipo.RELOJ -> Reloj(ahora, clima, verNoticias)
        Tipo.APP -> {
            val app = apps.firstOrNull { it.serie == e.usuario && it.componente.flattenToString() == e.destino }
                ?: apps.firstOrNull { it.serie == e.usuario && it.componente.packageName == e.destino.substringBefore('/') }
            if (app != null) Icono(app.icono, app.nombre) { r -> repo.abrir(ctx, app.componente, app.usuario, r) }
        }
        Tipo.ATAJO -> {
            val icono by produceState<ImageBitmap?>(null, e.atajo) { value = withContext(Dispatchers.IO) { repo.iconoAtajo(e) } }
            Icono(icono, e.titulo) { r -> repo.abrirAtajo(ctx, e, r) }
        }
        Tipo.WIDGET -> Alojado(e, repo, ancho, alto)
    }
}

@Composable
private fun Alojado(e: Elemento, repo: Repositorio, ancho: Dp, alto: Dp) {
    val ctx = LocalContext.current
    val info = remember(e.widgetId) { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(e.widgetId) }
    val margen = 5.dp
    if (info == null) {
        Box(Modifier.fillMaxSize().padding(margen).background(Color.Black.copy(.35f), RoundedCornerShape(22.dp)), Alignment.Center) {
            Text("Este widget ya no está disponible", color = Color.White, style = texto(13.sp), textAlign = TextAlign.Center)
        }
        return
    }
    val a = (ancho - margen * 2).value.toInt(); val h = (alto - margen * 2).value.toInt()
    val vista = remember(e.widgetId) { repo.anfitrion.vista(ctx, e.widgetId, info) }
    LaunchedEffect(a, h) { vista.avisarTamano(a, h) }
    AndroidView(
        factory = { (vista.parent as? ViewGroup)?.removeView(vista); vista },
        modifier = Modifier.fillMaxSize().padding(margen).clip(RoundedCornerShape(22.dp)),
    )
}

@Composable
private fun Reloj(ahora: ZonedDateTime, clima: String?, verNoticias: () -> Unit) = Column(
    Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Ver noticias", onClick = verNoticias).padding(horizontal = 10.dp),
    Arrangement.Center,
) {
    Text("%02d:%02d".format(ahora.hour, ahora.minute), color = Color.White, style = titular(60.sp, FontWeight.Medium, .95f).copy(shadow = Sombra), maxLines = 1)
    Text(fechaLarga(ahora) + (clima?.let { "   $it" } ?: ""), color = Color.White, style = texto(14.sp).copy(shadow = Sombra), maxLines = 1)
}

@Composable
fun Icono(icono: ImageBitmap?, nombre: String, conNombre: Boolean = true, tam: Dp = 54.dp, alTocar: (Rect) -> Unit) {
    var lugar by remember { mutableStateOf(Rect()) }
    Column(
        Modifier.fillMaxSize().onGloballyPositioned { p -> p.boundsInWindow().let { lugar = Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) } }
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Abrir") { alTocar(lugar) }
            .semantics(mergeDescendants = true) { if (!conNombre) contentDescription = nombre },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        if (icono != null) Image(icono, null, Modifier.size(tam)) else Box(Modifier.size(tam).background(Color.White.copy(.2f), RoundedCornerShape(16.dp)))
        if (conNombre) Text(
            nombre, Modifier.padding(top = 5.dp, start = 3.dp, end = 3.dp), color = Color.White,
            style = texto(12.sp, FontWeight.SemiBold).copy(shadow = Sombra), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Puntos(actual: Int, total: Int, ir: (Int) -> Unit) = Row(Modifier.fillMaxWidth().height(34.dp), Arrangement.Center, Alignment.CenterVertically) {
    repeat(total) { i ->
        val on = i == actual
        Box(
            Modifier.clip(CircleShape).clickable(onClickLabel = if (i == 0) "Abrir MX News" else "Página $i") { ir(i) }
                .semantics { contentDescription = if (i == 0) "Abrir MX News" else "Página $i de inicio" }.size(30.dp),
            Alignment.Center,
        ) {
            if (i == 0) Icon(painterResource(R.drawable.ic_feed), null, Modifier.size(16.dp), tint = Color.White.copy(if (on) 1f else .75f))
            else Box(Modifier.size(7.dp).background(Color.White.copy(if (on) 1f else .5f), CircleShape))
        }
    }
}

@Composable
private fun Dock(dock: List<Elemento>, apps: List<AppInstalada>, repo: Repositorio, editando: Boolean, abrirCajon: () -> Unit) {
    val ctx = LocalContext.current
    val cajon by rememberUpdatedState(abrirCajon)
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).height(88.dp).background(Color.White.copy(.16f), RoundedCornerShape(30.dp))
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }) { _, dy ->
                    val antes = total; total += dy
                    if (antes > -40.dp.toPx() && total <= -40.dp.toPx()) cajon()
                }
            }.padding(horizontal = 6.dp),
        Arrangement.SpaceEvenly, Alignment.CenterVertically,
    ) {
        dock.forEach { e ->
            val app = apps.firstOrNull { it.serie == e.usuario && it.componente.flattenToString() == e.destino }
                ?: apps.firstOrNull { it.serie == e.usuario && it.componente.packageName == e.destino.substringBefore('/') }
            Box(Modifier.weight(1f).height(80.dp)) {
                if (app != null) Icono(app.icono, app.nombre, conNombre = false) { r -> if (!editando) repo.abrir(ctx, app.componente, app.usuario, r) }
                if (editando) Quitar("Quitar ${e.titulo} del dock", Modifier.align(Alignment.TopEnd)) { repo.cambiar { it.quitar(e.id) } }
            }
        }
        if (dock.isEmpty()) Text("Desliza hacia arriba para ver tus apps", color = Color.White, style = texto(14.sp))
    }
}

@Composable
private fun BarraEdicion(widgets: () -> Unit, fondo: () -> Unit, inicio: () -> Unit, ajustes: () -> Unit, listo: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    listOf("Widgets" to widgets, "Fondo" to fondo, "Otro inicio" to inicio, "Ajustes" to ajustes, "Listo" to listo).forEach { (t, f) ->
        Text(
            t, Modifier.clip(CircleShape).background(if (t == "Listo") Color.White else Marino).clickable(onClick = f).padding(horizontal = 12.dp, vertical = 9.dp),
            color = if (t == "Listo") Marino else Color.White, style = texto(13.sp, FontWeight.Bold), maxLines = 1,
        )
    }
}
