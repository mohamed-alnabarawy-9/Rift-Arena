package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
    primary = TacticalGold,
    onPrimary = ObsidianBlack,
    primaryContainer = TacticalGoldDim,
    onPrimaryContainer = PureWhite,
    secondary = DarkEmerald,
    onSecondary = PureWhite,
    secondaryContainer = TacticalEmerald,
    onSecondaryContainer = PureWhite,
    tertiary = IceBlueGloo,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = CharcoalSurface,
    onSurface = PureWhite,
    surfaceVariant = GunmetalCard,
    onSurfaceVariant = MutedSilver,
    error = DangerRed,
    onError = PureWhite,
    errorContainer = DangerRedDark,
    onErrorContainer = PureWhite,
    outline = SteelBorder,
    outlineVariant = GunmetalElevated
)

private val TacticalShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun ArBattleTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = TacticalDarkColorScheme,
            typography = Typography,
            shapes = TacticalShapes,
            content = content
        )
    }
}
