package com.mobileshop.invoice.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Brand700,
    onPrimary = White,
    primaryContainer = Gold100,
    onPrimaryContainer = Brand900,
    secondary = Gold500,
    onSecondary = Brand900,
    secondaryContainer = Gold050,
    onSecondaryContainer = Brand900,
    tertiary = Gold600,
    onTertiary = White,
    tertiaryContainer = Gold100,
    onTertiaryContainer = Brand900,
    background = Paper,
    onBackground = Ink,
    surface = CardWhite,
    onSurface = Ink,
    surfaceVariant = PaperWarm,
    onSurfaceVariant = InkMuted,
    surfaceTint = Brand700,
    inverseSurface = Brand900,
    inverseOnSurface = Gold050,
    error = ExpenseRed,
    onError = White,
    errorContainer = StatusUnpaidBg,
    onErrorContainer = StatusUnpaid,
    outline = LineStrong,
    outlineVariant = Line,
    scrim = Black
)

val ShopShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShopInvoiceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = ShopTypography,
        shapes = ShopShapes,
        content = content
    )
}
