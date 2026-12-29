package design.forge

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val LocalForgeColors = staticCompositionLocalOf { ForgeDarkColors }

val forgeColors: ForgeColors
    @Composable get() = LocalForgeColors.current

/**
 * Forge theme wrapper. Uses system fonts as fallback since Bound Sans/Mono TTFs
 * are not bundled in this project. To enable Bound fonts:
 *   1. Drop bound_sans.ttf and bound_mono.ttf into app/src/main/res/font/
 *   2. Replace forgeFallbackFonts() with forgeFonts(R.font.bound_sans, R.font.bound_mono, dark)
 */
@Composable
fun ForgeTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = remember(dark) {
        if (dark) ForgeDarkColors.toDarkMaterial() else ForgeLightColors.toLightMaterial()
    }
    val colors = if (dark) ForgeDarkColors else ForgeLightColors
    val type = remember(dark) { ForgeType(forgeFallbackFonts()) }
    CompositionLocalProvider(LocalForgeColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = type.toMaterial(),
            content = content,
        )
    }
}

private fun forgeFallbackFonts(): ForgeFonts = ForgeFonts(
    sans = FontFamily.Default,
    mono = FontFamily.Monospace,
    monoMicro = FontFamily.Monospace,
)

data class ForgeNavItem(val label: String, val icon: ImageVector)

@Composable
fun ForgeBottomNav(
    items: List<ForgeNavItem>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val c = forgeColors
    Surface(color = c.surface) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, item ->
                val active = i == currentIndex
                Column(
                    Modifier.weight(1f).clickable { onSelect(i) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(width = 64.dp, height = 32.dp)
                            .background(if (active) c.primary else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            tint = if (active) c.onPrimary else c.textMuted,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) c.text else c.textMuted,
                        fontWeight = if (active) FontWeight.W600 else FontWeight.W500,
                    )
                }
            }
        }
    }
}

@Composable
fun ForgeRail(
    items: List<ForgeNavItem>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onSettings: () -> Unit,
    onNew: () -> Unit,
) {
    val c = forgeColors
    Surface(Modifier.fillMaxHeight().width(64.dp), color = c.surface) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(c.primary, CircleShape)
                    .clip(CircleShape)
                    .clickable { onNew() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New project", tint = c.onPrimary)
            }
            Spacer(Modifier.height(8.dp))
            items.forEachIndexed { i, item ->
                val active = i == currentIndex
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) c.primarySoft else Color.Transparent)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = if (active) c.text else c.textMuted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onSettings() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textMuted)
            }
        }
    }
}
