package com.stockline.fieldsales.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.RiceBowl
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stockline.fieldsales.R

@Composable
fun CosmoDeliveryVanBadge(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft ground shadow
            drawOval(
                color = Color(0x45000000),
                topLeft = Offset(w * 0.08f, h * 0.78f),
                size = Size(w * 0.86f, h * 0.16f),
            )

            // Cargo body + cab silhouette
            val bodyPath = Path().apply {
                moveTo(w * 0.08f, h * 0.68f)
                lineTo(w * 0.08f, h * 0.48f)
                lineTo(w * 0.23f, h * 0.24f)
                lineTo(w * 0.42f, h * 0.14f)
                lineTo(w * 0.88f, h * 0.14f)
                lineTo(w * 0.94f, h * 0.20f)
                lineTo(w * 0.94f, h * 0.68f)
                close()
            }
            drawPath(
                path = bodyPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFE7EFF1), Color(0xFFD5E3E6)),
                ),
            )

            // Side shading divider
            drawLine(
                color = Color(0xFFB5C7CC),
                start = Offset(w * 0.43f, h * 0.17f),
                end = Offset(w * 0.43f, h * 0.67f),
                strokeWidth = 2f,
            )

            // Windshield
            val windshield = Path().apply {
                moveTo(w * 0.15f, h * 0.45f)
                lineTo(w * 0.26f, h * 0.27f)
                lineTo(w * 0.40f, h * 0.25f)
                lineTo(w * 0.37f, h * 0.45f)
                close()
            }
            drawPath(
                path = windshield,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF1F3C46), Color(0xFF476C78)),
                    start = Offset(w * 0.15f, h * 0.25f),
                    end = Offset(w * 0.40f, h * 0.45f),
                ),
            )

            // Front bumper + grille
            drawRoundRect(
                color = Color(0xFF28373D),
                topLeft = Offset(w * 0.08f, h * 0.56f),
                size = Size(w * 0.16f, h * 0.07f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            // Headlight
            drawRoundRect(
                color = Color(0xFFFDFCE5),
                topLeft = Offset(w * 0.085f, h * 0.49f),
                size = Size(w * 0.06f, h * 0.05f),
                cornerRadius = CornerRadius(4f, 4f),
            )

            // Wheels
            listOf(w * 0.26f, w * 0.77f).forEach { cx ->
                val r = h * 0.155f
                val cy = h * 0.71f
                drawCircle(color = Color(0xFF182226), radius = r, center = Offset(cx, cy))
                drawCircle(color = Color(0xFFBAC8CE), radius = r * 0.54f, center = Offset(cx, cy))
                drawCircle(color = Color(0xFF546870), radius = r * 0.18f, center = Offset(cx, cy))
            }
        }

        // Crisp real Cosmo logo + text badge on van side panel
        Row(
            modifier = Modifier
                .padding(end = 10.dp, bottom = 14.dp)
                .background(Color(0xF5FFFFFF), RoundedCornerShape(6.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.cosmo_icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.width(3.dp))
            Column {
                Text("Cosmo", fontSize = 8.sp, lineHeight = 8.sp, fontWeight = FontWeight.ExtraBold, color = StocklineColors.ForestGreen)
                Text("Stock", fontSize = 7.sp, lineHeight = 7.sp, fontWeight = FontWeight.Bold, color = StocklineColors.PrimaryGreen)
            }
        }
    }
}

@Composable
fun SignInLandscapeFooter(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft horizon hills
            val farHill = Path().apply {
                moveTo(0f, h * 0.45f)
                quadraticTo(w * 0.28f, h * 0.20f, w * 0.58f, h * 0.42f)
                quadraticTo(w * 0.82f, h * 0.14f, w, h * 0.30f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = farHill,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFCDE5D6), Color(0xFFEAF5EE)),
                ),
            )

            val midHill = Path().apply {
                moveTo(0f, h * 0.62f)
                quadraticTo(w * 0.32f, h * 0.38f, w * 0.66f, h * 0.58f)
                quadraticTo(w * 0.86f, h * 0.45f, w, h * 0.55f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = midHill,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFA7D3B9), Color(0xFFD6EDE0)),
                ),
            )

            // Highway curve
            val road = Path().apply {
                moveTo(0f, h * 0.82f)
                quadraticTo(w * 0.48f, h * 0.64f, w, h * 0.78f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = road,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFD0DDD7), Color(0xFFB5C7BF)),
                ),
            )

            // Road lane dashes
            drawPath(
                path = Path().apply {
                    moveTo(w * 0.08f, h * 0.88f)
                    quadraticTo(w * 0.52f, h * 0.73f, w * 0.96f, h * 0.84f)
                },
                color = Color(0xAAFFFFFF),
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f),
                    cap = StrokeCap.Round,
                ),
            )

            // Dotted delivery route from pin to distant pin
            drawPath(
                path = Path().apply {
                    moveTo(w * 0.21f, h * 0.48f)
                    quadraticTo(w * 0.31f, h * 0.28f, w * 0.43f, h * 0.31f)
                },
                color = Color(0xFF428B6D),
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                    cap = StrokeCap.Round,
                ),
            )

            // Bottom emerald sweeping corner curve
            val frontWave = Path().apply {
                moveTo(0f, h * 0.68f)
                quadraticTo(w * 0.22f, h * 0.78f, w * 0.46f, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = frontWave,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF147551), Color(0xFF43BA7B)),
                ),
            )
            val rightWave = Path().apply {
                moveTo(w * 0.48f, h)
                quadraticTo(w * 0.78f, h * 0.86f, w, h * 0.90f)
                lineTo(w, h)
                close()
            }
            drawPath(
                path = rightWave,
                color = Color(0xFF186B4D),
            )
        }

        // Left Storefront green circular pin
        Surface(
            color = Color(0xFF188356),
            shape = CircleShape,
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 56.dp, y = 34.dp)
                .size(44.dp)
                .border(2.dp, Color.White, CircleShape),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Distant route destination pin
        Icon(
            imageVector = Icons.Default.LocationOn,
            contentDescription = null,
            tint = Color(0xFF1A8458),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(x = (-22).dp, y = 26.dp)
                .size(24.dp),
        )

        // Delivery Van on right side of road
        CosmoDeliveryVanBadge(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 26.dp, bottom = 14.dp)
                .size(width = 166.dp, height = 88.dp),
        )
    }
}

@Composable
fun ProductCategoryThumbnail(
    category: String?,
    productName: String,
    modifier: Modifier = Modifier,
) {
    val key = "${category.orEmpty()} $productName".lowercase()
    val (bgColor, tintColor, icon) = when {
        key.contains("tea") || key.contains("beverag") || key.contains("coffee") ->
            Triple(Color(0xFFE3F3E7), Color(0xFF0D644D), Icons.Default.LocalCafe)
        key.contains("oil") || key.contains("liquid") || key.contains("drink") ->
            Triple(Color(0xFFFFF4DC), Color(0xFF9C650C), Icons.Default.Opacity)
        key.contains("sugar") || key.contains("rice") || key.contains("dry") || key.contains("flour") ->
            Triple(Color(0xFFF7EEE4), Color(0xFF7B4E23), Icons.Default.RiceBowl)
        else ->
            Triple(Color(0xFFE5F0EB), Color(0xFF165B46), Icons.Default.Inventory2)
    }

    Box(
        modifier = modifier
            .size(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, Color(0x14092E25), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size(26.dp),
        )
    }
}
