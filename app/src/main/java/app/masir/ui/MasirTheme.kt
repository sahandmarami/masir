package app.masir.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import app.masir.R

// پالت سند معماری: سرمه‌ای + فیروزه‌ای
object MasirColors {
    val Navy = Color(0xFF0F172A)
    val Navy2 = Color(0xFF131E33)
    val Card = Color(0xFF17223A)
    val Card2 = Color(0xFF1C2A45)
    val Teal = Color(0xFF2DD4BF)
    val TealDeep = Color(0xFF0D9488)
    val Amber = Color(0xFFF5A623)
    val Red = Color(0xFFF87171)
    val Text = Color(0xFFE7EEF9)
    val Muted = Color(0xFF8CA0B8)
    val Line = Color(0x2693A5BC)
}

@Composable
fun masirFontFamily(): FontFamily = FontFamily(
    Font(R.font.vazirmatn_regular),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
)

@Composable
fun MasirTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = MasirColors.Teal,
            secondary = MasirColors.TealDeep,
            background = MasirColors.Navy,
            surface = MasirColors.Card,
            onPrimary = Color(0xFF04211E),
            onBackground = MasirColors.Text,
            onSurface = MasirColors.Text,
            outline = MasirColors.Line,
        ),
        typography = MaterialTheme.typography.copy(
            titleLarge = TextStyle(fontFamily = masirFontFamily(), fontWeight = FontWeight.Bold),
            bodyLarge = TextStyle(fontFamily = masirFontFamily()),
            bodyMedium = TextStyle(fontFamily = masirFontFamily()),
            labelMedium = TextStyle(fontFamily = masirFontFamily()),
        ),
        content = content,
    )
}
