package io.github.kenny322.mono

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

internal val studioColors = darkColorScheme(
    background = Color(0xFF151612), onBackground = Color(0xFFE7E6DE),
    surface = Color(0xFF20211D), onSurface = Color(0xFFE7E6DE),
    surfaceVariant = Color(0xFF30312C), onSurfaceVariant = Color(0xFFC2C1B5),
    surfaceContainer = Color(0xFF282924), surfaceContainerHigh = Color(0xFF30312C),
    surfaceContainerHighest = Color(0xFF373830),
    primary = Color(0xFFD8CCA9), onPrimary = Color(0xFF29251A),
    primaryContainer = Color(0xFFCEC09D), onPrimaryContainer = Color(0xFF28251D),
    secondary = Color(0xFFC9C6B8), onSecondary = Color(0xFF2D2C25),
    secondaryContainer = Color(0xFF393930), onSecondaryContainer = Color(0xFFE8E3D3),
    outline = Color(0xFF9C998B), outlineVariant = Color(0xFF4A4B40)
)

internal val studioLightColors = lightColorScheme(
    background = Color(0xFFF7F5EF), onBackground = Color(0xFF272822),
    surface = Color(0xFFFDFBF6), onSurface = Color(0xFF272822),
    surfaceVariant = Color(0xFFE9E6DC), onSurfaceVariant = Color(0xFF55564B),
    surfaceContainer = Color(0xFFF0EDE4), surfaceContainerHigh = Color(0xFFEAE7DE),
    surfaceContainerHighest = Color(0xFFE6E2D6),
    primary = Color(0xFF5C5033), onPrimary = Color(0xFFFFF8E8),
    primaryContainer = Color(0xFF514731), onPrimaryContainer = Color(0xFFFFF8E8),
    secondaryContainer = Color(0xFFE8E1D2), onSecondaryContainer = Color(0xFF312C22),
    outline = Color(0xFF767568), outlineVariant = Color(0xFFC9C5B8)
)

@Composable
internal fun studioBackground() = Brush.verticalGradient(
    listOf(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.background)
)

@Composable
internal fun studioButtonColors() = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
)
