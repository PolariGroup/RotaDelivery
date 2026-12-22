package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.Courier
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.ui.theme.AiIndigo
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import kotlin.math.roundToInt

private const val MAP_CENTER_LAT = -23.5505
private const val MAP_CENTER_LNG = -46.6333

@Immutable
private data class MapPalette(
    val background: Color,
    val block: Color,
    val park: Color,
    val road: Color,
    val majorRoad: Color,
    val water: Color
)

private fun mapPalette(isDark: Boolean): MapPalette =
    if (isDark) {
        MapPalette(
            background = Color(0xFF0E1726),
            block = Color(0xFF162235),
            park = Color(0xFF132D2B),
            road = Color(0xFF24334C),
            majorRoad = Color(0xFF334766),
            water = Color(0xFF122845)
        )
    } else {
        MapPalette(
            background = Color(0xFFEFF3F7),
            block = Color(0xFFE3E9F0),
            park = Color(0xFFD5ECE2),
            road = Color(0xFFFFFFFF),
            majorRoad = Color(0xFFFFF8EC),
            water = Color(0xFFCFE4FA)
        )
    }

private fun projectGeo(lat: Double, lng: Double, widthPx: Float, heightPx: Float): Offset {
    val normX = ((lng - MAP_CENTER_LNG) / 0.064 + 0.5).coerceIn(0.08, 0.92)
    val normY = (0.5 - (lat - MAP_CENTER_LAT) / 0.056).coerceIn(0.10, 0.88)
    return Offset((normX * widthPx).toFloat(), (normY * heightPx).toFloat())
}

/**
 * Interactive vector urban dispatch map built natively on Jetpack Compose Canvas.
 * Visualizes store hub, active order routes, and courier positions cleanly without external map keys.
 */
@Composable
fun InteractiveDeliveryMap(
    storeName: String,
    orders: List<Order>,
    couriers: List<Courier> = emptyList(),
    selectedOrderId: String? = null,
    onSelectOrder: (Order) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val palette = remember(isDark) { mapPalette(isDark) }
    val activeOrders = remember(orders) {
        orders.filter {
            it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.CANCELLED
        }
    }

    val pulse by rememberInfiniteTransition(label = "mapPulse").animateFloat(
        initialValue = 0.85f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulseScale"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.background)
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        DeliveryMapCanvas(
            palette = palette,
            activeOrders = activeOrders,
            selectedOrderId = selectedOrderId,
            pulse = pulse
        )

        StoreHubPin(
            storeName = storeName,
            hubPos = Offset(widthPx * 0.5f, heightPx * 0.5f)
        )

        CourierMapPins(
            couriers = couriers,
            widthPx = widthPx,
            heightPx = heightPx
        )

        OrderMapPins(
            activeOrders = activeOrders,
            selectedOrderId = selectedOrderId,
            widthPx = widthPx,
            heightPx = heightPx,
            onSelectOrder = onSelectOrder
        )

        MapLegendOverlay(
            courierCount = couriers.size,
            orderCount = activeOrders.size,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        )

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.MyLocation,
                    contentDescription = "Centralizado na loja",
                    tint = CoralPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DeliveryMapCanvas(
    palette: MapPalette,
    activeOrders: List<Order>,
    selectedOrderId: String?,
    pulse: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cols = 6
        val rows = 8
        val cellW = size.width / cols
        val cellH = size.height / rows
        val pad = 8.dp.toPx()
        val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val isPark = (r == 1 && c == 4) || (r == 5 && c == 1)
                drawRoundRect(
                    color = if (isPark) palette.park else palette.block,
                    topLeft = Offset(c * cellW + pad, r * cellH + pad),
                    size = Size(cellW - pad * 2, cellH - pad * 2),
                    cornerRadius = corner
                )
            }
        }

        val riverPath = Path().apply {
            moveTo(0f, size.height * 0.78f)
            cubicTo(
                size.width * 0.3f, size.height * 0.65f,
                size.width * 0.65f, size.height * 0.90f,
                size.width, size.height * 0.70f
            )
        }
        drawPath(
            path = riverPath,
            color = palette.water,
            style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Round)
        )

        for (c in 1 until cols) {
            drawLine(palette.road, Offset(c * cellW, 0f), Offset(c * cellW, size.height), strokeWidth = 5.dp.toPx())
        }
        for (r in 1 until rows) {
            drawLine(palette.road, Offset(0f, r * cellH), Offset(size.width, r * cellH), strokeWidth = 5.dp.toPx())
        }

        drawLine(palette.majorRoad, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 10.dp.toPx())
        drawLine(palette.majorRoad, Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), strokeWidth = 10.dp.toPx())

        val hub = Offset(size.width * 0.5f, size.height * 0.5f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
        activeOrders.forEach { order ->
            val target = projectGeo(order.destLat, order.destLng, size.width, size.height)
            val isSelected = order.id == selectedOrderId
            val routePath = Path().apply {
                moveTo(hub.x, hub.y)
                quadraticTo(
                    (hub.x + target.x) * 0.5f + 26f,
                    (hub.y + target.y) * 0.5f - 28f,
                    target.x,
                    target.y
                )
            }
            drawPath(
                path = routePath,
                color = if (isSelected) CoralPrimary else AiIndigo.copy(alpha = 0.75f),
                style = Stroke(
                    width = if (isSelected) 5.dp.toPx() else 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = dash
                )
            )
        }

        drawCircle(
            color = CoralPrimary.copy(alpha = 0.16f),
            radius = 28.dp.toPx() * pulse,
            center = hub
        )
    }
}

@Composable
private fun StoreHubPin(storeName: String, hubPos: Offset) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.offset {
            IntOffset((hubPos.x - 52f).roundToInt(), (hubPos.y - 52f).roundToInt())
        }
    ) {
        Surface(
            shape = CircleShape,
            color = CoralPrimary,
            shadowElevation = 6.dp,
            border = BorderStroke(2.5.dp, Color.White),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Storefront,
                    contentDescription = storeName,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CourierMapPins(
    couriers: List<Courier>,
    widthPx: Float,
    heightPx: Float
) {
    couriers.forEachIndexed { idx, courier ->
        val latOffset = if (courier.currentLat == MAP_CENTER_LAT && idx > 0) (idx - 0.5) * 0.008 else 0.0
        val lngOffset = if (courier.currentLng == MAP_CENTER_LNG && idx > 0) (idx * 0.009 - 0.006) else 0.0
        val pos = projectGeo(courier.currentLat + latOffset, courier.currentLng + lngOffset, widthPx, heightPx)
        Surface(
            shape = CircleShape,
            color = EmeraldSuccess,
            border = BorderStroke(2.dp, Color.White),
            shadowElevation = 4.dp,
            modifier = Modifier
                .size(34.dp)
                .offset { IntOffset((pos.x - 38f).roundToInt(), (pos.y - 38f).roundToInt()) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.DeliveryDining,
                    contentDescription = courier.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OrderMapPins(
    activeOrders: List<Order>,
    selectedOrderId: String?,
    widthPx: Float,
    heightPx: Float,
    onSelectOrder: (Order) -> Unit
) {
    activeOrders.forEach { order ->
        val pos = projectGeo(order.destLat, order.destLng, widthPx, heightPx)
        val isSelected = order.id == selectedOrderId
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isSelected) CoralPrimary else MaterialTheme.colorScheme.surface,
            contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.5.dp, if (isSelected) Color.White else CoralPrimary),
            shadowElevation = 5.dp,
            modifier = Modifier
                .offset { IntOffset((pos.x - 56f).roundToInt(), (pos.y - 34f).roundToInt()) }
                .clickable { onSelectOrder(order) }
                .testTag("map_pin_${order.id}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.LocationOn,
                    contentDescription = order.orderNumber,
                    tint = if (isSelected) Color.White else CoralPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = order.orderNumber,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MapLegendOverlay(
    courierCount: Int,
    orderCount: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LegendDot(color = CoralPrimary, label = "Loja")
            LegendDot(color = EmeraldSuccess, label = "Motoboys ($courierCount)")
            LegendDot(color = AiIndigo, label = "Rotas ($orderCount)")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
