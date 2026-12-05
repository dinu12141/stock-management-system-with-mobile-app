package com.stockline.fieldsales.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.model.SyncStatus

object StocklineColors {
    val ForestGreen = Color(0xFF092E25)
    val PrimaryGreen = Color(0xFF0D644D)
    val LimeAccent = Color(0xFFB9E66B)
    val SurfaceBg = Color(0xFFF0F5F2)
    val CardWhite = Color(0xFFFFFFFF)
    val BorderSoft = Color(0xFFD7E4DC)
    val MutedText = Color(0xFF4E685D)
    val DarkText = Color(0xFF132C25)

    val SuccessBg = Color(0xFFDAEEE5)
    val SuccessFg = Color(0xFF134E3C)
    val WarningBg = Color(0xFFFFF0D5)
    val WarningFg = Color(0xFF834713)
    val ErrorBg = Color(0xFFFBECE9)
    val ErrorFg = Color(0xFF8A261B)
}

private val StocklineLightScheme = lightColorScheme(
    primary = StocklineColors.PrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = StocklineColors.SuccessBg,
    onPrimaryContainer = StocklineColors.ForestGreen,
    secondary = StocklineColors.ForestGreen,
    onSecondary = Color.White,
    secondaryContainer = StocklineColors.LimeAccent,
    onSecondaryContainer = StocklineColors.ForestGreen,
    background = StocklineColors.SurfaceBg,
    onBackground = StocklineColors.DarkText,
    surface = StocklineColors.CardWhite,
    onSurface = StocklineColors.DarkText,
    surfaceVariant = Color(0xFFE5EFE9),
    onSurfaceVariant = StocklineColors.MutedText,
    outline = StocklineColors.BorderSoft,
    error = StocklineColors.ErrorFg,
    onError = Color.White,
    errorContainer = StocklineColors.ErrorBg,
    onErrorContainer = StocklineColors.ErrorFg,
)

@Composable
fun StocklineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StocklineLightScheme,
        content = content,
    )
}

@Composable
fun StatusPill(
    text: String,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = background,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(foreground, CircleShape),
            )
            Text(
                text = text,
                color = foreground,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun SyncStatusBadge(status: SyncStatus, modifier: Modifier = Modifier) {
    when (status) {
        SyncStatus.SYNCED -> StatusPill(
            text = "Synced",
            background = StocklineColors.SuccessBg,
            foreground = StocklineColors.SuccessFg,
            modifier = modifier,
        )
        SyncStatus.PENDING -> StatusPill(
            text = "Pending sync",
            background = StocklineColors.WarningBg,
            foreground = StocklineColors.WarningFg,
            modifier = modifier,
        )
        SyncStatus.NEEDS_REVIEW -> StatusPill(
            text = "Needs review",
            background = StocklineColors.ErrorBg,
            foreground = StocklineColors.ErrorFg,
            modifier = modifier,
        )
    }
}
