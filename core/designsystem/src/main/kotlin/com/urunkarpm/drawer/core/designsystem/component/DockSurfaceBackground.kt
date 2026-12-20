package com.urunkarpm.drawer.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.urunkarpm.drawer.core.designsystem.theme.CinematicPalettes
import com.urunkarpm.drawer.core.designsystem.theme.LocalDrawerThemeTokens
import com.urunkarpm.drawer.core.designsystem.theme.toMonochrome

@Composable
fun DockSurfaceBackground(
    backgroundStyle: String,
    shape: Shape,
    surfaceOpacity: Float,
    surfaceBlurRadius: Float,
    surfaceStrokeOpacity: Float,
    isDropTarget: Boolean = false,
    isMesmerizingGlow: Boolean = true,
    cinematicPaletteId: String = "DEFAULT",
    modifier: Modifier = Modifier
) {
    val opacity = surfaceOpacity.coerceIn(0.10f, 1.0f)
    val strokeAlpha = surfaceStrokeOpacity.coerceIn(0.0f, 1.0f)
    val isMonochrome = LocalMonochromeIcons.current
    val themeTokens = LocalDrawerThemeTokens.current
    val palette = CinematicPalettes.find(cinematicPaletteId)
    val isCinematic = palette.id != CinematicPalettes.ID_DEFAULT

    val rawRimStart = if (isCinematic) palette.rimStart else Color(0x99FFBE98)
    val rawRimEnd = if (isCinematic) palette.rimEnd else Color(0x806667AB)
    val rimStartColor = if (isMonochrome) rawRimStart.toMonochrome() else rawRimStart
    val rimEndColor = if (isMonochrome) rawRimEnd.toMonochrome() else rawRimEnd
    val surfaceBaseColor = (if (isCinematic) palette.surfaceColor else themeTokens.glassSurface).let { if (isMonochrome) it.toMonochrome() else it }
    val surfaceContainerColor = (if (isCinematic) palette.surfaceColor else themeTokens.dockSurface).let { if (isMonochrome) it.toMonochrome() else it }

    when {
        isDropTarget -> {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f),
                shadowElevation = 8.dp,
                border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                modifier = modifier
            ) {}
        }

        backgroundStyle == "TRANSPARENT" -> {
            // Completely clear floating dock with zero chrome
            Box(modifier = modifier)
        }

        backgroundStyle == "HAIRLINE" -> {
            // ponytail: directional top-lit specular hairline edge with subtle frosted body; ceiling: single vertical light vector; upgrade path: accelerometer-driven specular reflection angles.
            val hairlineGradient = Brush.verticalGradient(
                colors = listOf(
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceVariant).copy(alpha = (0.50f * opacity).coerceIn(0f, 1f)),
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceContainer).copy(alpha = (0.75f * opacity).coerceIn(0f, 1f))
                )
            )
            val hairlineBorder = BorderStroke(
                0.75.dp,
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (0.45f * strokeAlpha).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.08f * strokeAlpha).coerceIn(0f, 1f)),
                        Color.Transparent
                    )
                )
            )
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(hairlineGradient)
                    .border(hairlineBorder, shape)
            )
        }

        backgroundStyle == "SOLID" -> {
            // 100% opaque, physical Material 3 shelf with elevation and crisp border
            val solidColor = if (isCinematic) palette.surfaceColor else themeTokens.dockSurface
            val solidBorder = if (isCinematic) {
                BorderStroke(1.5.dp, palette.primaryAccent.copy(alpha = 0.60f))
            } else {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f))
            }
            Surface(
                shape = shape,
                color = solidColor,
                shadowElevation = 10.dp,
                tonalElevation = 6.dp,
                border = solidBorder,
                modifier = modifier
            ) {}
        }

        backgroundStyle == "BLUR" -> {
            // Frosted glass / Acrylic: milky diffusion wash + soft translucent frosted border
            val frostedGradient = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = (0.28f * opacity).coerceIn(0f, 1f)),
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceVariant).copy(alpha = (0.75f * opacity).coerceIn(0f, 1f)),
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceContainer).copy(alpha = (0.85f * opacity).coerceIn(0f, 1f))
                )
            )
            val frostedBorder = BorderStroke(
                1.5.dp,
                Brush.verticalGradient(
                    colors = if (isCinematic) listOf(
                        rimStartColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.60f * opacity).coerceIn(0f, 1f)),
                        rimEndColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f))
                    ) else if (isMesmerizingGlow) listOf(
                        (if (isMonochrome) Color(0x99FFBE98).toMonochrome() else Color(0x99FFBE98)), // Ambient rim
                        Color.White.copy(alpha = (0.60f * opacity).coerceIn(0f, 1f)),
                        (if (isMonochrome) Color(0x806667AB).toMonochrome() else Color(0x806667AB))  // Ambient base
                    ) else listOf(
                        Color.White.copy(alpha = (0.50f * opacity).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.15f * opacity).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.35f * opacity).coerceIn(0f, 1f))
                    )
                )
            )

            Box(
                modifier = modifier
                    .clip(shape)
                    .background(frostedGradient)
                    .border(frostedBorder, shape)
            ) {
                // Subtle frosted inner diffuse overlay with chromatic refraction
                if (isCinematic || isMesmerizingGlow) {
                    val rawInnerStart = if (isCinematic) palette.glowColor.copy(alpha = 0.15f) else Color(0x18FFBE98)
                    val rawInnerEnd = if (isCinematic) palette.secondaryAccent.copy(alpha = 0.15f) else Color(0x186667AB)
                    val innerStart = if (isMonochrome) rawInnerStart.toMonochrome() else rawInnerStart
                    val innerEnd = if (isMonochrome) rawInnerEnd.toMonochrome() else rawInnerEnd
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        innerStart,
                                        Color.Transparent,
                                        innerEnd
                                    )
                                )
                            )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.05f))
                    )
                }
            }
        }

        else -> {
            // "LIQUID_GLASS": Specular multi-stop glass gradient, top rim shine, gleaming border
            val glassGradient = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = (0.30f * opacity).coerceIn(0f, 1f)),
                    surfaceBaseColor.copy(alpha = (0.60f * opacity).coerceIn(0f, 1f)),
                    surfaceContainerColor.copy(alpha = (0.85f * opacity).coerceIn(0f, 1f))
                )
            )
            val glassBorder = BorderStroke(
                1.5.dp,
                Brush.verticalGradient(
                    colors = if (isCinematic) listOf(
                        Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                        rimStartColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                        rimEndColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f))
                    ) else if (isMesmerizingGlow) listOf(
                        Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                        (if (isMonochrome) Color(0xB3FFBE98).toMonochrome() else Color(0xB3FFBE98)), // Prismatic refraction
                        (if (isMonochrome) Color(0x996667AB).toMonochrome() else Color(0x996667AB))  // Luminous glow
                    ) else listOf(
                        Color.White.copy(alpha = (0.90f * strokeAlpha).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.25f * strokeAlpha).coerceIn(0f, 1f)),
                        MaterialTheme.colorScheme.primary.copy(alpha = (0.45f * strokeAlpha).coerceIn(0f, 1f))
                    )
                )
            )

            Box(
                modifier = modifier
                    .clip(shape)
                    .background(glassGradient)
                    .border(glassBorder, shape)
            ) {
                // Specular chromatic top light sweep line across the top rim of the liquid glass
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isCinematic) listOf(
                                    Color.Transparent,
                                    rimStartColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                                    Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                                    rimEndColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                                    Color.Transparent
                                ) else if (isMesmerizingGlow) listOf(
                                    Color.Transparent,
                                    (if (isMonochrome) Color(0xB3FFBE98).toMonochrome() else Color(0xB3FFBE98)),
                                    Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                                    (if (isMonochrome) Color(0xB36667AB).toMonochrome() else Color(0xB36667AB)),
                                    Color.Transparent
                                ) else listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = (0.75f * strokeAlpha).coerceIn(0f, 1f)),
                                    Color.Transparent
                                )
                            )
                        )
                        .align(Alignment.TopCenter)
                )
            }
        }
    }
}

// ponytail: Unified drawer surface theme matching the dock surface engine.
// Supports LIQUID_GLASS (specular shine + glass rim), BLUR (frosted acrylic), SOLID (physical M3 shelf), and TRANSPARENT (clear).
@Composable
fun DrawerSurfaceBackground(
    surfaceThemeStyle: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    accentColor: Color? = null,
    isDropTarget: Boolean = false,
    isMesmerizingGlow: Boolean = true,
    surfaceOpacity: Float = 0.65f,
    surfaceStrokeOpacity: Float = 0.40f,
    cinematicPaletteId: String = "DEFAULT"
) {
    val opacity = surfaceOpacity.coerceIn(0.10f, 1.0f)
    val strokeAlpha = surfaceStrokeOpacity.coerceIn(0.0f, 1.0f)
    val isMonochrome = LocalMonochromeIcons.current
    val themeTokens = LocalDrawerThemeTokens.current
    val palette = CinematicPalettes.find(cinematicPaletteId)
    val isCinematic = palette.id != CinematicPalettes.ID_DEFAULT

    val rawRimStart = if (isCinematic) palette.rimStart else Color(0x99FFBE98)
    val rawRimEnd = if (isCinematic) palette.rimEnd else Color(0x806667AB)
    val rimStartColor = if (isMonochrome) rawRimStart.toMonochrome() else rawRimStart
    val rimEndColor = if (isMonochrome) rawRimEnd.toMonochrome() else rawRimEnd
    val surfaceBaseColor = (if (isCinematic) palette.surfaceColor else themeTokens.glassSurface).let { if (isMonochrome) it.toMonochrome() else it }
    val surfaceContainerColor = (if (isCinematic) palette.surfaceColor else themeTokens.dockSurface).let { if (isMonochrome) it.toMonochrome() else it }

    when {
        isDropTarget -> {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f),
                shadowElevation = 8.dp,
                border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                modifier = modifier
            ) {}
        }

        surfaceThemeStyle == "TRANSPARENT" -> {
            val bgAlpha = if (isExpanded) 0.35f else 0.10f * opacity
            val borderAlpha = if (isExpanded) 0.35f else 0.18f * strokeAlpha
            val effectiveAccent = if (isCinematic) palette.primaryAccent else accentColor
            val borderColor = effectiveAccent?.copy(alpha = borderAlpha)
                ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = borderAlpha)
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(surfaceBaseColor.copy(alpha = bgAlpha))
                    .border(BorderStroke(1.dp, borderColor), shape)
            )
        }

        surfaceThemeStyle == "HAIRLINE" -> {
            // ponytail: ultra-sleek directional hairline glass for category drawers; ceiling: single vertical light angle; upgrade path: ambient sensor reactive luminescence.
            val hairlineGradient = Brush.verticalGradient(
                colors = listOf(
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceVariant).copy(alpha = ((if (isExpanded) 0.85f else 0.45f) * opacity).coerceIn(0f, 1f)),
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceContainer).copy(alpha = ((if (isExpanded) 0.95f else 0.70f) * opacity).coerceIn(0f, 1f))
                )
            )
            val topRimColor = if (isExpanded && (accentColor != null || isCinematic)) {
                (if (isCinematic) palette.primaryAccent else accentColor!!).copy(alpha = (0.70f * strokeAlpha).coerceIn(0f, 1f))
            } else {
                Color.White.copy(alpha = (0.45f * strokeAlpha).coerceIn(0f, 1f))
            }
            val hairlineBorder = BorderStroke(
                0.75.dp,
                Brush.verticalGradient(
                    colors = listOf(
                        topRimColor,
                        Color.White.copy(alpha = (0.08f * strokeAlpha).coerceIn(0f, 1f)),
                        Color.Transparent
                    )
                )
            )
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(hairlineGradient)
                    .border(hairlineBorder, shape)
            )
        }

        surfaceThemeStyle == "SOLID" -> {
            val containerColor = if (isCinematic) {
                palette.surfaceColor
            } else if (isExpanded) {
                themeTokens.glassSurface
            } else {
                themeTokens.dockSurface
            }
            val effectiveAccent = if (isCinematic) palette.primaryAccent else accentColor
            val borderColor = if (isExpanded && effectiveAccent != null) {
                effectiveAccent.copy(alpha = 0.60f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
            }
            Surface(
                shape = shape,
                color = containerColor,
                shadowElevation = if (isExpanded) 10.dp else 4.dp,
                tonalElevation = if (isExpanded) 6.dp else 2.dp,
                border = BorderStroke(1.5.dp, borderColor),
                modifier = modifier
            ) {}
        }

        surfaceThemeStyle == "BLUR" -> {
            val frostedGradient = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = ((if (isExpanded) 0.06f else 0.28f) * opacity).coerceIn(0f, 1f)),
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceVariant).copy(alpha = ((if (isExpanded) 0.90f else 0.75f) * opacity).coerceIn(0f, 1f)),
                    (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surfaceContainer).copy(alpha = ((if (isExpanded) 0.98f else 0.85f) * opacity).coerceIn(0f, 1f))
                )
            )
            val frostedBorder = BorderStroke(
                1.5.dp,
                Brush.verticalGradient(
                    colors = if (isExpanded && (accentColor != null || isCinematic)) {
                        val accent1 = (if (isCinematic) palette.primaryAccent else accentColor!!).let { if (isMonochrome) it.toMonochrome() else it }
                        val accent2 = (if (isCinematic) palette.secondaryAccent else accentColor!!).let { if (isMonochrome) it.toMonochrome() else it }
                        listOf(
                            Color.White.copy(alpha = (0.65f * opacity).coerceIn(0f, 1f)),
                            accent1.copy(alpha = 0.50f),
                            accent2.copy(alpha = 0.30f)
                        )
                    } else if (isCinematic) listOf(
                        rimStartColor.copy(alpha = (0.75f * opacity).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.60f * opacity).coerceIn(0f, 1f)),
                        rimEndColor.copy(alpha = (0.75f * opacity).coerceIn(0f, 1f))
                    ) else if (isMesmerizingGlow) listOf(
                        (if (isMonochrome) Color(0x99FFBE98).toMonochrome() else Color(0x99FFBE98)),
                        Color.White.copy(alpha = (0.60f * opacity).coerceIn(0f, 1f)),
                        (if (isMonochrome) Color(0x806667AB).toMonochrome() else Color(0x806667AB))
                    ) else listOf(
                        Color.White.copy(alpha = (0.50f * opacity).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.15f * opacity).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.35f * opacity).coerceIn(0f, 1f))
                    )
                )
            )

            Box(
                modifier = modifier
                    .clip(shape)
                    .background(frostedGradient)
                    .border(frostedBorder, shape)
            ) {
                if (isCinematic || isMesmerizingGlow) {
                    val rawInnerStart = if (isCinematic) palette.glowColor.copy(alpha = 0.12f) else Color(0x14FFBE98)
                    val rawInnerEnd = if (isCinematic) palette.secondaryAccent.copy(alpha = 0.12f) else Color(0x146667AB)
                    val innerStart = if (isMonochrome) rawInnerStart.toMonochrome() else rawInnerStart
                    val innerEnd = if (isMonochrome) rawInnerEnd.toMonochrome() else rawInnerEnd
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        innerStart,
                                        Color.Transparent,
                                        innerEnd
                                    )
                                )
                            )
                    )
                }
            }
        }

        else -> {
            // "LIQUID_GLASS": Specular multi-stop glass gradient, top rim shine, gleaming border
            val topSpecular = if (isExpanded) 0.08f * opacity else 0.30f * opacity
            val glassGradient = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = topSpecular.coerceIn(0f, 1f)),
                    surfaceBaseColor.copy(alpha = ((if (isExpanded) 0.90f else 0.60f) * opacity).coerceIn(0f, 1f)),
                    surfaceContainerColor.copy(alpha = ((if (isExpanded) 0.98f else 0.85f) * opacity).coerceIn(0f, 1f))
                )
            )
            val glassBorder = BorderStroke(
                1.5.dp,
                Brush.verticalGradient(
                    colors = if (isExpanded && (accentColor != null || isCinematic)) {
                        val accent1 = (if (isCinematic) palette.primaryAccent else accentColor!!).let { if (isMonochrome) it.toMonochrome() else it }
                        val accent2 = (if (isCinematic) palette.secondaryAccent else accentColor!!).let { if (isMonochrome) it.toMonochrome() else it }
                        listOf(
                            Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                            accent1.copy(alpha = 0.65f),
                            accent2.copy(alpha = 0.35f)
                        )
                    } else if (isCinematic) listOf(
                        Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                        rimStartColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                        rimEndColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f))
                    ) else if (isMesmerizingGlow) listOf(
                        Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                        (if (isMonochrome) Color(0xB3FFBE98).toMonochrome() else Color(0xB3FFBE98)),
                        (if (isMonochrome) Color(0x996667AB).toMonochrome() else Color(0x996667AB))
                    ) else listOf(
                        Color.White.copy(alpha = (0.90f * strokeAlpha).coerceIn(0f, 1f)),
                        Color.White.copy(alpha = (0.25f * strokeAlpha).coerceIn(0f, 1f)),
                        MaterialTheme.colorScheme.primary.copy(alpha = (0.45f * strokeAlpha).coerceIn(0f, 1f))
                    )
                )
            )

            Box(
                modifier = modifier
                    .clip(shape)
                    .background(glassGradient)
                    .border(glassBorder, shape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isCinematic) listOf(
                                    Color.Transparent,
                                    rimStartColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                                    Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                                    rimEndColor.copy(alpha = (0.85f * strokeAlpha).coerceIn(0f, 1f)),
                                    Color.Transparent
                                ) else if (isMesmerizingGlow) listOf(
                                    Color.Transparent,
                                    (if (isMonochrome) Color(0xB3FFBE98).toMonochrome() else Color(0xB3FFBE98)),
                                    Color.White.copy(alpha = (0.95f * strokeAlpha).coerceIn(0f, 1f)),
                                    (if (isMonochrome) Color(0xB36667AB).toMonochrome() else Color(0xB36667AB)),
                                    Color.Transparent
                                ) else listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = (0.75f * strokeAlpha).coerceIn(0f, 1f)),
                                    Color.Transparent
                                )
                            )
                        )
                        .align(Alignment.TopCenter)
                )
            }
        }
    }
}
