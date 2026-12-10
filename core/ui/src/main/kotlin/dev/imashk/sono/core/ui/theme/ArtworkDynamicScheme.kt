package dev.imashk.sono.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.animateColorScheme

internal fun computeAlbumColorScheme(
    seedColor: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    style: PaletteStyle = PaletteStyle.Expressive,
): ColorScheme = dynamicColorScheme(
    seedColor = seedColor,
    isDark = isDark,
    isAmoled = isAmoled,
    style = style,
    specVersion = ColorSpec.SpecVersion.SPEC_2025,
)

@Composable
fun rememberAlbumColorScheme(
    seedColor: Color,
    enabled: Boolean = LocalSonoThemeConfig.current.albumDynamicColor,
    isDark: Boolean = LocalSonoThemeConfig.current.isDark,
    isAmoled: Boolean = LocalSonoThemeConfig.current.amoledBlack,
    animate: Boolean = true,
): ColorScheme {
    val baseScheme = MaterialTheme.colorScheme
    if (!enabled) {
        return baseScheme
    }

    val targetScheme = remember(seedColor, isDark, isAmoled) {
        computeAlbumColorScheme(
            seedColor = seedColor,
            isDark = isDark,
            isAmoled = isAmoled,
        )
    }

    return if (animate) {
        val effectsSpec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
        animateColorScheme(
            colorScheme = targetScheme,
            animationSpec = { effectsSpec },
            label = "albumDynamicColorScheme",
        )
    } else {
        targetScheme
    }
}
