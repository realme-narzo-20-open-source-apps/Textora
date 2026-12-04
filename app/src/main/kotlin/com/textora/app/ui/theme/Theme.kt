package com.textora.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
  primary = CrimsonRed,
  onPrimary = Color.White,
  primaryContainer = Color(0xFF5C111B),
  onPrimaryContainer = Color(0xFFFFDAD9),
  secondary = EmeraldAccent,
  onSecondary = Color(0xFF002112),
  background = CharcoalBg,
  onBackground = TextPrimaryDark,
  surface = CharcoalSurface,
  onSurface = TextPrimaryDark,
  surfaceVariant = CharcoalSurfaceVariant,
  onSurfaceVariant = TextSecondaryDark,
  outline = CharcoalOutline,
  outlineVariant = CharcoalOutlineVariant,
  error = Color(0xFFFF6B6B),
  secondaryContainer = Color(0xFF2E3541),
  onSecondaryContainer = TextPrimaryDark,
  surfaceTint = CrimsonRed,
  surfaceDim = CharcoalBg,
  surfaceBright = Color(0xFF2F3540),
  surfaceContainerLowest = Color(0xFF0B0D10),
  surfaceContainerLow = CharcoalSurface,
  surfaceContainer = Color(0xFF1B1F27),
  surfaceContainerHigh = Color(0xFF262B35),
  surfaceContainerHighest = Color(0xFF2F3540),
  inverseSurface = TextPrimaryDark,
  inverseOnSurface = CharcoalSurface,
  inversePrimary = CrimsonRedDark,
)

private val LightColorScheme = lightColorScheme(
  primary = CrimsonRedDark,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFFFDAD9),
  onPrimaryContainer = Color(0xFF410008),
  secondary = EmeraldDark,
  onSecondary = Color.White,
  background = LightBg,
  onBackground = TextPrimaryLight,
  surface = LightSurface,
  onSurface = TextPrimaryLight,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = TextSecondaryLight,
  outline = LightOutline,
  outlineVariant = LightOutlineVariant,
  error = Color(0xFFBA1A1A),
  secondaryContainer = Color(0xFFDDE2EA),
  onSecondaryContainer = TextPrimaryLight,
  surfaceTint = CrimsonRedDark,
  surfaceDim = Color(0xFFE4E8EE),
  surfaceBright = LightSurface,
  surfaceContainerLowest = LightSurface,
  surfaceContainerLow = Color(0xFFFAFBFC),
  surfaceContainer = Color(0xFFF6F7FA),
  surfaceContainerHigh = Color(0xFFF4F6F9),
  surfaceContainerHighest = Color(0xFFE4E8EE),
  inverseSurface = Color(0xFF262B34),
  inverseOnSurface = TextPrimaryDark,
  inversePrimary = Color(0xFFFF8A93),
)

val TextoraTypography = Typography(
  titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
  titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
  titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp),
  bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp),
  bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
  bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
  labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
  labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
)

@Composable
fun TextoraTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val view = LocalView.current
  if (!view.isInEditMode) {
    DisposableEffect(view, darkTheme) {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
      }
      onDispose { }
    }
  }
  MaterialTheme(
    colorScheme = colorScheme,
    typography = TextoraTypography,
    content = content,
  )
}
