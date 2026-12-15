package io.github.kenny322.mono

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

internal val studioColors = darkColorScheme(
    background = Color(0xFF141417),
    onBackground = Color(0xFFDCDCE1),
    surface = Color(0xFF202126),
    onSurface = Color(0xFFDCDCE1),
    surfaceVariant = Color(0xFF33343B),
    onSurfaceVariant = Color(0xFFBDBDC6),
    surfaceContainer = Color(0xFF292A31),
    surfaceContainerHigh = Color(0xFF303138),
    surfaceContainerHighest = Color(0xFF393A42),
    primary = Color(0xFFD0D1DB),
    onPrimary = Color(0xFF27282E),
    primaryContainer = Color(0xFF42444E),
    onPrimaryContainer = Color(0xFFE2E2E9),
    secondary = Color(0xFFC5C6D0),
    onSecondary = Color(0xFF282930),
    secondaryContainer = Color(0xFF3C3E48),
    onSecondaryContainer = Color(0xFFDCDCE1),
    outline = Color(0xFF9596A0),
    outlineVariant = Color(0xFF54565F)
)

internal val studioBackgroundStops = listOf(Color(0xFF28292F), Color(0xFF1E1F24), studioColors.background)
internal val studioPanelStops = listOf(Color(0x1CFFFFFF), Color(0x0BFFFFFF))
internal val studioBackground = Brush.verticalGradient(studioBackgroundStops)
internal val studioPanel = Brush.linearGradient(studioPanelStops)

@Composable
internal fun studioButtonColors() = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
)
