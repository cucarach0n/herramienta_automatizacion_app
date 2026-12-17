package pe.gob.pronabec.smsnotificador.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import java.time.LocalDate

const val HOLIDAY_OFFICE_LABEL = "Oficina de Notificaciones"
const val HOLIDAY_GREETING = "Felices Fiestas · $HOLIDAY_OFFICE_LABEL"

/**
 * Regla de calendario institucional:
 * Activo automáticamente del 1 de diciembre al 6 de enero (inclusive).
 */
fun isChristmasSeason(date: LocalDate = LocalDate.now()): Boolean {
    val month = date.monthValue // 1..12
    val day = date.dayOfMonth   // 1..31
    return month == 12 || (month == 1 && day <= 6)
}

@Immutable
data class SgdExtendedColors(
    val isChristmas: Boolean,
    val headerBg: Color,
    val headerSubtitle: Color,
    val headerIconBoxBg: Color,
    val headerIconTint: Color,
    val loginGradient: List<Color>,
    val pageBg: Color,
    val primaryButton: Color,
    val accentText: Color,
    val accentIcon: Color,
    val navContainer: Color,
    val navIndicator: Color,
    val navSelectedContent: Color,
    val navUnselectedContent: Color,
    val festivePillBg: Color,
    val festivePillBorder: Color,
    val festivePillText: Color,
    val festiveHatRed: Color,
    val cardBorder: Color,
)

val DefaultSgdColors = SgdExtendedColors(
    isChristmas = false,
    headerBg = Color(0xFF0F172A),
    headerSubtitle = Color(0xFFBAE6FD),
    headerIconBoxBg = Color(0x3338BDF8),
    headerIconTint = Color(0xFF7DD3FC),
    loginGradient = listOf(Color(0xFF020617), Color(0xFF0F172A), Color(0xFF1E3A5F)),
    pageBg = Color(0xFFF1F5F9),
    primaryButton = Color(0xFF0F172A),
    accentText = Color(0xFF0369A1),
    accentIcon = Color(0xFF0284C7),
    navContainer = Color.White,
    navIndicator = Color(0xFFE0F2FE),
    navSelectedContent = Color(0xFF0F172A),
    navUnselectedContent = Color(0xFF64748B),
    festivePillBg = Color(0x2638BDF8),
    festivePillBorder = Color(0x557DD3FC),
    festivePillText = Color(0xFFBAE6FD),
    festiveHatRed = Color(0xFFC81E1E),
    cardBorder = Color(0xFFE2E8F0),
)

// Opción A aprobada: Pino Nocturno & Oro Institucional
val ChristmasSgdColors = SgdExtendedColors(
    isChristmas = true,
    headerBg = Color(0xFF0B2E23),
    headerSubtitle = Color(0xFFFDE68A),
    headerIconBoxBg = Color(0x2EEAB308),
    headerIconTint = Color(0xFFFDE68A),
    loginGradient = listOf(Color(0xFF061E17), Color(0xFF0F3D2E), Color(0xFF165B43)),
    pageBg = Color(0xFFF8FAF8),
    primaryButton = Color(0xFF14532D),
    accentText = Color(0xFF14532D),
    accentIcon = Color(0xFF166534),
    navContainer = Color.White,
    navIndicator = Color(0xFFDCFCE7),
    navSelectedContent = Color(0xFF0B2E23),
    navUnselectedContent = Color(0xFF64748B),
    festivePillBg = Color(0x2EEAB308),
    festivePillBorder = Color(0x66FDE68A),
    festivePillText = Color(0xFFFEF3C7),
    festiveHatRed = Color(0xFFC81E1E),
    cardBorder = Color(0xFFE2E8E4),
)

val LocalSgdColors = staticCompositionLocalOf { DefaultSgdColors }

object SgdTheme {
    val colors: SgdExtendedColors
        @Composable
        get() = LocalSgdColors.current
}
