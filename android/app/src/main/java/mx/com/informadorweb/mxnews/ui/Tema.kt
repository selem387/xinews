package mx.com.informadorweb.mxnews.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import mx.com.informadorweb.mxnews.R

val Rojo = Color(0xFFC3141E)
val Marino = Color(0xFF0F2340)

data class Colores(
    val tinta: Color, val gris: Color, val gris2: Color, val linea: Color,
    val fondo: Color, val papel: Color, val patro: Color, val patroBorde: Color, val patroTexto: Color, val marca: Color,
)

private val Claro = Colores(
    Color(0xFF141821), Color(0xFF5E6675), Color(0xFF717989), Color(0xFFE4E7EC),
    Color(0xFFF4F5F7), Color.White, Color(0xFFFFF8E6), Color(0xFFE9D9A6), Color(0xFF8A6A00), Marino,
)
private val Oscuro = Colores(
    Color(0xFFEEF1F6), Color(0xFFA7AFBD), Color(0xFF8D96A5), Color(0xFF2A3446),
    Color(0xFF0B1220), Color(0xFF131C2E), Color(0xFF2A2412), Color(0xFF5A4B1E), Color(0xFFE0B84A), Color(0xFFEEF1F6),
)

val LocalColores = staticCompositionLocalOf { Claro }
val c: Colores @Composable get() = LocalColores.current

val Titular = FontFamily(
    Font(R.font.barlow_condensed_500, FontWeight.Medium),
    Font(R.font.barlow_condensed_600, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_700, FontWeight.Bold),
)
val Texto = FontFamily(
    Font(R.font.source_sans_400, FontWeight.Normal),
    Font(R.font.source_sans_600, FontWeight.SemiBold),
    Font(R.font.source_sans_700, FontWeight.Bold),
)

fun titular(tam: TextUnit, peso: FontWeight = FontWeight.Bold, interlinea: Float = 1.08f) =
    TextStyle(fontFamily = Titular, fontSize = tam, fontWeight = peso, lineHeight = tam * interlinea)

fun texto(tam: TextUnit, peso: FontWeight = FontWeight.Normal, interlinea: Float = 1.25f) =
    TextStyle(fontFamily = Texto, fontSize = tam, fontWeight = peso, lineHeight = tam * interlinea)

@Composable
fun Tema(contenido: @Composable () -> Unit) {
    val oscuro = isSystemInDarkTheme()
    val k = if (oscuro) Oscuro else Claro
    val esquema = if (oscuro) darkColorScheme(primary = Color(0xFF9DB7E4), surface = k.papel, background = k.fondo, onSurface = k.tinta)
    else lightColorScheme(primary = Marino, surface = k.papel, background = k.fondo, onSurface = k.tinta)
    MaterialTheme(colorScheme = esquema) {
        CompositionLocalProvider(LocalColores provides k, contenido)
    }
}

val Etiqueta = texto(10.5.sp, FontWeight.Bold).copy(letterSpacing = 0.9.sp)
