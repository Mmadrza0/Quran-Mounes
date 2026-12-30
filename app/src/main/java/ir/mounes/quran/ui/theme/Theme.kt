package ir.mounes.quran.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import ir.mounes.quran.AppSettings
import ir.mounes.quran.FontProvider

private val MounesLight = lightColorScheme(
    primary = JadePrimary,
    onPrimary = Color.White,
    primaryContainer = JadeContainer,
    onPrimaryContainer = JadeOnContainer,
    secondary = Color(0xFF7A6A45),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E7D2),
    onSecondaryContainer = Color(0xFF4A3F26),
    tertiary = GoldAccent,
    onTertiary = Color.White,
    background = IvoryBackground,
    onBackground = InkText,
    surface = IvorySurface,
    onSurface = InkText,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkSoft,
    outline = OutlineLight,
    outlineVariant = Color(0xFFEAE2D2),
    error = Color(0xFFB3261E),
    onError = Color.White
)

private val MounesDark = darkColorScheme(
    primary = JadeLight,
    onPrimary = Color(0xFF0C2B21),
    primaryContainer = JadeDarkContainer,
    onPrimaryContainer = JadeLightOnContainer,
    secondary = Color(0xFFC9B98A),
    onSecondary = Color(0xFF332B17),
    secondaryContainer = Color(0xFF3A3423),
    onSecondaryContainer = Color(0xFFE5DBBE),
    tertiary = GoldDark,
    onTertiary = Color(0xFF3A2E10),
    background = NightBackground,
    onBackground = CreamText,
    surface = NightSurface,
    onSurface = CreamText,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = CreamSoft,
    outline = OutlineDark,
    outlineVariant = Color(0xFF2A322E),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410)
)

@Composable
fun MounesTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        AppSettings.THEME_LIGHT -> false
        AppSettings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val uiFamily = FontProvider.fontFamily(context, settings.uiFont)
    MaterialTheme(
        colorScheme = if (dark) MounesDark else MounesLight,
        typography = mounesTypography(settings.uiSp, uiFamily),
        content = content
    )
}
