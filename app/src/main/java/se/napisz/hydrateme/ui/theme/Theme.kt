package se.napisz.hydrateme.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1757C4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCAE8FC),
    onPrimaryContainer = Color(0xFF142A4B),
    secondary = Color(0xFF46617E),
    secondaryContainer = Color(0xFFE0F0FF),
    onSecondaryContainer = Color(0xFF142A4B),
    background = Color(0xFFECF7FF),
    onBackground = Color(0xFF142A4B),
    surface = Color.White,
    onSurface = Color(0xFF142A4B),
    onSurfaceVariant = Color(0xFF46617E),
    outline = Color(0xFF7893AC)
)

@Composable
fun HydrateMeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}