package com.lockdown.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Ink {
    val Bg = Color(0xFF0B0B0B)      // screen background
    val Surface = Color(0xFF141414) // card fill
    val Line = Color(0xFFF2F2F2)    // outlines, shadows, primary text, inverted fills
    val Muted = Color(0xFF8C8C8C)   // secondary text
    val Dim = Color(0xFF2A2A2A)     // tracks, disabled fills
}

@OptIn(ExperimentalTextApi::class)
val InterFamily: FontFamily = FontFamily(
    Font(R.font.inter, weight = FontWeight(400), variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, weight = FontWeight(500), variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, weight = FontWeight(600), variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.inter, weight = FontWeight(700), variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.inter, weight = FontWeight(800), variationSettings = FontVariation.Settings(FontVariation.weight(800))),
)

private val DefaultTypography = Typography()

val BrutalTypography: Typography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
    ),
    displayMedium = DefaultTypography.displayMedium.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
    ),
    displaySmall = DefaultTypography.displaySmall.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    headlineLarge = DefaultTypography.headlineLarge.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    headlineMedium = DefaultTypography.headlineMedium.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    headlineSmall = DefaultTypography.headlineSmall.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    titleLarge = DefaultTypography.titleLarge.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = DefaultTypography.titleMedium.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = DefaultTypography.titleSmall.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = DefaultTypography.bodyLarge.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = DefaultTypography.bodyMedium.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = DefaultTypography.bodySmall.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = DefaultTypography.labelLarge.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    labelMedium = DefaultTypography.labelMedium.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
    ),
    labelSmall = DefaultTypography.labelSmall.copy(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
    ),
)

private val BrutalColorScheme = darkColorScheme(
    primary = Ink.Line,
    onPrimary = Ink.Bg,
    primaryContainer = Ink.Line,
    onPrimaryContainer = Ink.Bg,
    inversePrimary = Ink.Bg,
    secondary = Ink.Line,
    onSecondary = Ink.Bg,
    secondaryContainer = Ink.Line,
    onSecondaryContainer = Ink.Bg,
    tertiary = Ink.Line,
    onTertiary = Ink.Bg,
    tertiaryContainer = Ink.Surface,
    onTertiaryContainer = Ink.Line,
    background = Ink.Bg,
    onBackground = Ink.Line,
    surface = Ink.Bg,
    onSurface = Ink.Line,
    surfaceVariant = Ink.Surface,
    onSurfaceVariant = Ink.Muted,
    surfaceTint = Color.Transparent,
    inverseSurface = Ink.Line,
    inverseOnSurface = Ink.Bg,
    error = Ink.Line,
    onError = Ink.Bg,
    errorContainer = Ink.Line,
    onErrorContainer = Ink.Bg,
    outline = Ink.Line,
    outlineVariant = Ink.Dim,
    scrim = Ink.Bg,
    surfaceContainerLowest = Ink.Surface,
    surfaceContainerLow = Ink.Surface,
    surfaceContainer = Ink.Surface,
    surfaceContainerHigh = Ink.Surface,
    surfaceContainerHighest = Ink.Surface,
)

@Composable
fun BrutalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BrutalColorScheme,
        typography = BrutalTypography,
        content = content,
    )
}

fun Modifier.brutal(
    shape: Shape = RoundedCornerShape(16.dp),
    fill: Color = Ink.Surface,
    shadow: Dp = 4.dp,
    border: Dp = 2.dp,
    pressed: Boolean = false,
): Modifier {
    val safeShadow = shadow.coerceAtLeast(0.dp)
    return this
        .padding(end = safeShadow, bottom = safeShadow)
        .drawBehind {
            if (!pressed && safeShadow > 0.dp) {
                val offsetPx = safeShadow.toPx()
                val outline = shape.createOutline(size, layoutDirection, this)
                translate(left = offsetPx, top = offsetPx) {
                    drawOutline(outline = outline, color = Ink.Line)
                }
            }
        }
        .graphicsLayer {
            if (pressed && safeShadow > 0.dp) {
                val offsetPx = safeShadow.toPx()
                translationX = offsetPx
                translationY = offsetPx
            }
        }
        .background(color = fill, shape = shape)
        // inverted (light) boxes get a dark edge, or they melt into their own light shadow
        .then(if (border > 0.dp) Modifier.border(border, if (fill == Ink.Line) Ink.Bg else Ink.Line, shape) else Modifier)
        .clip(shape)
}

private const val SQRT2 = 1.4142135f

fun DrawScope.drawHatch(
    color: Color = Ink.Line,
    spacing: Dp = 9.dp,
    stroke: Dp = 2.5.dp,
) {
    val spacingPx = spacing.toPx()
    val strokePx = stroke.toPx()
    if (spacingPx <= 0f || strokePx <= 0f || size.width <= 0f || size.height <= 0f) return

    val step = spacingPx * SQRT2
    val w = size.width
    val h = size.height
    clipRect {
        var c = -strokePx
        val limit = w + h + strokePx
        while (c <= limit) {
            drawLine(
                color = color,
                start = Offset(c - h - strokePx, h + strokePx),
                end = Offset(c + strokePx, -strokePx),
                strokeWidth = strokePx,
            )
            c += step
        }
    }
}


@Composable
fun BrutalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inverted: Boolean = false,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val fill = when {
        !enabled -> Ink.Dim
        inverted -> Ink.Line
        else -> Ink.Surface
    }
    val contentColor = when {
        !enabled -> Ink.Muted
        inverted -> Ink.Bg
        else -> Ink.Line
    }

    Box(
        modifier = modifier
            .height(56.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .brutal(
                shape = RoundedCornerShape(14.dp),
                fill = fill,
                shadow = if (enabled) 4.dp else 0.dp,
                pressed = enabled && pressed,
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return

    val pill = RoundedCornerShape(50)
    // selected outside options (e.g. a custom dial value) = nothing highlighted
    val hasSelection = selected in options.indices
    val safeSelected = selected.coerceIn(0, options.lastIndex)
    val animatedIndex by animateFloatAsState(
        targetValue = safeSelected.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "segmentedSelection",
    )

    Box(
        modifier = modifier
            .height(52.dp)
            .brutal(shape = pill, fill = Ink.Surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .selectableGroup()
                .drawBehind {
                    if (!hasSelection) return@drawBehind
                    val slotWidth = size.width / options.size
                    val left = slotWidth * animatedIndex
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = Ink.Line,
                        topLeft = Offset(left, 0f),
                        size = Size(slotWidth, size.height),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selected
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) Ink.Bg else Ink.Line,
                    label = "segmentedTextColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pill)
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}
