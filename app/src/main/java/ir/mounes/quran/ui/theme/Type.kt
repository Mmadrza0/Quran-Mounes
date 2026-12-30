package ir.mounes.quran.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

 
fun mounesTypography(uiSp: Float, family: FontFamily): Typography {
    val base = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal)
    return Typography(
        displaySmall = base.copy(fontSize = (uiSp + 10).sp, lineHeight = (uiSp + 18).sp),
        headlineSmall = base.copy(fontSize = (uiSp + 6).sp, lineHeight = (uiSp + 13).sp, fontWeight = FontWeight.Medium),
        titleLarge = base.copy(fontSize = (uiSp + 4).sp, lineHeight = (uiSp + 11).sp, fontWeight = FontWeight.Medium),
        titleMedium = base.copy(fontSize = (uiSp + 2).sp, lineHeight = (uiSp + 9).sp, fontWeight = FontWeight.Medium),
        titleSmall = base.copy(fontSize = uiSp.sp, lineHeight = (uiSp + 7).sp, fontWeight = FontWeight.Medium),
        bodyLarge = base.copy(fontSize = (uiSp + 1).sp, lineHeight = (uiSp + 9).sp),
        bodyMedium = base.copy(fontSize = uiSp.sp, lineHeight = (uiSp + 7).sp),
        bodySmall = base.copy(fontSize = (uiSp - 1).sp, lineHeight = (uiSp + 5).sp),
        labelLarge = base.copy(fontSize = uiSp.sp, lineHeight = (uiSp + 5).sp, fontWeight = FontWeight.Medium),
        labelMedium = base.copy(fontSize = (uiSp - 1).sp, lineHeight = (uiSp + 4).sp, fontWeight = FontWeight.Medium),
        labelSmall = base.copy(fontSize = (uiSp - 2).sp, lineHeight = (uiSp + 3).sp)
    )
}
