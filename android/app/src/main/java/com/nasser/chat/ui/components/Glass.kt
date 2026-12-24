package com.nasser.chat.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.NasserColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Glass look without a real backdrop blur: a translucent fill, a bright rim that
// catches the light, and a soft aurora behind the screens so the panes have something to show through.

private fun glassFill(isDark: Boolean): Brush =
    if (isDark) {
        Brush.verticalGradient(
            listOf(Color(0xFFC084FC).copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.56f)),
        )
    }

private fun glassRim(isDark: Boolean): Brush =
    if (isDark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.45f), Color(0xFFC084FC).copy(alpha = 0.10f)),
        )
    } else {
        Brush.verticalGradient(listOf(Color.White, Color(0xFFDDD6FE)))
    }

/** A translucent rounded pane with a light rim. Use it for cards, pills and floating bars. */
fun Modifier.glassSurface(isDark: Boolean, shape: Shape = RoundedCornerShape(24.dp)): Modifier =
    this
        .clip(shape)
        .background(glassFill(isDark))
        .border(width = 1.dp, brush = glassRim(isDark), shape = shape)

/** A translucent top bar. Pair it with a transparent container color on the bar itself. */
fun Modifier.glassHeader(colors: NasserColors): Modifier {
    val top = colors.topBar.copy(alpha = if (colors.isDark) 0.82f else 0.94f)
    val bottom = colors.topBar.copy(alpha = if (colors.isDark) 0.52f else 0.72f)
    val hairline = Color.White.copy(alpha = if (colors.isDark) 0.10f else 0.50f)
    return this
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .drawBehind {
            drawLine(
                color = hairline,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.dp.toPx(),
            )
        }
}

/** Soft violet light that drifts slowly behind the whole screen. Place it first in a Box. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val colors = LocalNasserColors.current
    val transition = rememberInfiniteTransition(label = "aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aurora-phase",
    )
    val strength = if (colors.isDark) 0.34f else 0.16f
    val violet = colors.accent.copy(alpha = strength)
    val lilac = colors.accentLight.copy(alpha = strength * 0.7f)
    val sky = Color(0xFF38BDF8).copy(alpha = strength * 0.45f)

    Canvas(modifier = modifier.fillMaxSize()) {
        // The phase is read only while drawing, so the animation never recomposes the screen.
        val angle = phase * 2f * PI.toFloat()
        val reach = maxOf(size.width, size.height) * 0.75f
        drawRect(color = colors.background)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(violet, violet.copy(alpha = 0f)),
                center = Offset(
                    size.width * (0.25f + 0.10f * cos(angle)),
                    size.height * (0.18f + 0.05f * sin(angle)),
                ),
                radius = reach,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(lilac, lilac.copy(alpha = 0f)),
                center = Offset(
                    size.width * (0.85f - 0.12f * sin(angle)),
                    size.height * (0.55f + 0.08f * cos(angle)),
                ),
                radius = reach,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(sky, sky.copy(alpha = 0f)),
                center = Offset(
                    size.width * (0.45f + 0.15f * cos(angle + 2f)),
                    size.height * (0.95f - 0.06f * sin(angle)),
                ),
                radius = reach,
            ),
        )
    }
}

/** A glass panel that stacks its content in a column. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalNasserColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(colors.isDark, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** A single-line glass input with a placeholder. */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    secret: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalNasserColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(colors.isDark, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(text = placeholder, color = colors.textMuted, fontSize = 15.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = keyboardOptions,
                visualTransformation = if (secret) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.accentLight),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** The main call to action: a violet gradient button with a spinner while [loading]. */
@Composable
fun PrimaryGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = LocalNasserColors.current
    val active = enabled && !loading
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(colors.accent, colors.accentLight)))
            .clickable(enabled = active, onClick = onClick),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Text(
                text = text,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
