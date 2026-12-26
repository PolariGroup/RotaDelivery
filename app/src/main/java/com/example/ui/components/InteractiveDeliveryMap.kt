package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.preference.PreferenceManager
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Courier
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.ui.theme.AiIndigo
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

private const val DEFAULT_BRAZIL_LAT = -23.5505
private const val DEFAULT_BRAZIL_LNG = -46.6333

/**
 * Esri World Imagery satellite tile source (real high-res satellite tiles, z/y/x ordering, no API key).
 */
private object EsriSatelliteTileSource : OnlineTileSourceBase(
    "EsriWorldImagery",
    1,
    19,
    256,
    ".jpg",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/")
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "${baseUrl}$z/$y/$x"
    }
}

/**
 * Esri transparent road & street names overlay for Hybrid Satellite mode.
 */
private object EsriTransportationOverlaySource : OnlineTileSourceBase(
    "EsriTransportation",
    1,
    19,
    256,
    ".png",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/")
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "${baseUrl}$z/$y/$x"
    }
}

/**
 * Esri transparent city/neighborhood/place labels overlay for Hybrid Satellite mode.
 */
private object EsriLabelsOverlaySource : OnlineTileSourceBase(
    "EsriBoundariesPlaces",
    1,
    19,
    256,
    ".png",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/")
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "${baseUrl}$z/$y/$x"
    }
}

private class MapCameraTracker(
    var hasFittedInitial: Boolean = false,
    var hadStoreLocation: Boolean = false,
    var lastOrderCount: Int = 0
)

/**
 * Real interactive satellite/street map powered by osmdroid + Esri World Imagery Hybrid (no API key).
 * Supports free pan, pinch-to-zoom, double-tap zoom, parent touch disambiguation,
 * instant Satellite/Street toggle, store pin, live courier GPS pins, geocoded customer pins,
 * and route polylines.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun InteractiveDeliveryMap(
    storeName: String,
    orders: List<Order>,
    couriers: List<Courier> = emptyList(),
    storeLat: Double? = null,
    storeLng: Double? = null,
    selectedOrderId: String? = null,
    onSelectOrder: (Order) -> Unit = {},
    onRequestLocation: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var satelliteMode by remember { mutableStateOf(true) }
    val cameraTracker = remember { MapCameraTracker() }

    val activeOrders = remember(orders) {
        orders.filter {
            it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.CANCELLED
        }
    }

    val hybridRoadsOverlay = remember(context) {
        initOsmdroidConfig(context)
        val provider = MapTileProviderBasic(context.applicationContext, EsriTransportationOverlaySource)
        TilesOverlay(provider, context.applicationContext).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
    }

    val hybridLabelsOverlay = remember(context) {
        initOsmdroidConfig(context)
        val provider = MapTileProviderBasic(context.applicationContext, EsriLabelsOverlaySource)
        TilesOverlay(provider, context.applicationContext).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
    }

    val mapView = remember(context) {
        initOsmdroidConfig(context)
        MapView(context).apply {
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            setTileSource(EsriSatelliteTileSource)
            setMultiTouchControls(true)
            setBuiltInZoomControls(false)
            isTilesScaledToDpi = true
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            val initialLat = storeLat ?: activeOrders.firstOrNull()?.destLat ?: couriers.firstOrNull()?.currentLat ?: DEFAULT_BRAZIL_LAT
            val initialLng = storeLng ?: activeOrders.firstOrNull()?.destLng ?: couriers.firstOrNull()?.currentLng ?: DEFAULT_BRAZIL_LNG
            controller.setZoom(16.0)
            controller.setCenter(GeoPoint(initialLat, initialLng))

            // Ensure Compose scrollable containers never intercept pan/pinch gestures on the map
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_POINTER_DOWN -> v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            hybridRoadsOverlay.onDetach(mapView)
            hybridLabelsOverlay.onDetach(mapView)
            mapView.onDetach()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("real_osm_map_view"),
            update = { view ->
                val targetSource = if (satelliteMode) EsriSatelliteTileSource else TileSourceFactory.MAPNIK
                if (view.tileProvider.tileSource.name() != targetSource.name()) {
                    view.setTileSource(targetSource)
                }
                renderOverlays(
                    context = context,
                    mapView = view,
                    satelliteMode = satelliteMode,
                    hybridRoadsOverlay = hybridRoadsOverlay,
                    hybridLabelsOverlay = hybridLabelsOverlay,
                    storeName = storeName,
                    storeLat = storeLat,
                    storeLng = storeLng,
                    activeOrders = activeOrders,
                    couriers = couriers,
                    selectedOrderId = selectedOrderId,
                    cameraTracker = cameraTracker,
                    onSelectOrder = onSelectOrder
                )
            }
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            MapLegendOverlay(
                courierCount = couriers.size,
                orderCount = activeOrders.size
            )

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 3.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    TextButton(
                        onClick = { satelliteMode = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_mode_satellite_button")
                    ) {
                        Icon(
                            Icons.Rounded.SatelliteAlt,
                            contentDescription = "Modo satélite",
                            tint = if (satelliteMode) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Satélite",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (satelliteMode) FontWeight.Bold else FontWeight.Medium,
                            color = if (satelliteMode) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { satelliteMode = false },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_mode_street_button")
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            contentDescription = "Modo ruas",
                            tint = if (!satelliteMode) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Ruas",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (!satelliteMode) FontWeight.Bold else FontWeight.Medium,
                            color = if (!satelliteMode) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            if (onRequestLocation != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 3.dp
                ) {
                    IconButton(
                        onClick = onRequestLocation,
                        modifier = Modifier.testTag("map_gps_button")
                    ) {
                        Icon(
                            Icons.Rounded.MyLocation,
                            contentDescription = "Ativar minha localização GPS",
                            tint = EmeraldSuccess
                        )
                    }
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 3.dp
            ) {
                IconButton(
                    onClick = {
                        fitAllPoints(
                            mapView = mapView,
                            storeLat = storeLat,
                            storeLng = storeLng,
                            orders = activeOrders,
                            couriers = couriers
                        )
                    },
                    modifier = Modifier.testTag("map_fit_all_button")
                ) {
                    Icon(
                        Icons.Rounded.CenterFocusStrong,
                        contentDescription = "Mostrar todos os pontos",
                        tint = CoralPrimary
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 3.dp
            ) {
                Column {
                    IconButton(
                        onClick = { mapView.controller.zoomIn() },
                        modifier = Modifier.testTag("map_zoom_in_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Aproximar mapa")
                    }
                    IconButton(
                        onClick = { mapView.controller.zoomOut() },
                        modifier = Modifier.testTag("map_zoom_out_button")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Afastar mapa")
                    }
                }
            }
        }

        // Compact attribution chip required by Esri/OSM tile providers
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
        ) {
            Text(
                text = if (satelliteMode) "Satélite © Esri" else "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Suppress("DEPRECATION")
private fun initOsmdroidConfig(context: Context) {
    val appCtx = context.applicationContext
    val config = Configuration.getInstance()
    config.load(appCtx, PreferenceManager.getDefaultSharedPreferences(appCtx))
    config.userAgentValue = "RotaIA-Delivery/1.0 (${appCtx.packageName})"
    config.expirationOverrideDuration = 1000L * 60 * 60 * 24 * 7
    val basePath = File(appCtx.cacheDir, "osmdroid").apply { mkdirs() }
    config.osmdroidBasePath = basePath
    config.osmdroidTileCache = File(basePath, "tiles").apply { mkdirs() }
}

private fun renderOverlays(
    context: Context,
    mapView: MapView,
    satelliteMode: Boolean,
    hybridRoadsOverlay: TilesOverlay,
    hybridLabelsOverlay: TilesOverlay,
    storeName: String,
    storeLat: Double?,
    storeLng: Double?,
    activeOrders: List<Order>,
    couriers: List<Courier>,
    selectedOrderId: String?,
    cameraTracker: MapCameraTracker,
    onSelectOrder: (Order) -> Unit
) {
    mapView.overlays.clear()

    // Hybrid street lines & neighborhood labels over real satellite imagery
    if (satelliteMode) {
        mapView.overlays.add(hybridRoadsOverlay)
        mapView.overlays.add(hybridLabelsOverlay)
    }

    val hasExplicitStore = storeLat != null && storeLng != null && isValidCoord(storeLat, storeLng)
    val hubPoint = when {
        hasExplicitStore -> GeoPoint(storeLat!!, storeLng!!)
        activeOrders.isNotEmpty() && isValidCoord(activeOrders.first().destLat, activeOrders.first().destLng) ->
            GeoPoint(activeOrders.first().destLat, activeOrders.first().destLng)
        couriers.isNotEmpty() && isValidCoord(couriers.first().currentLat, couriers.first().currentLng) ->
            GeoPoint(couriers.first().currentLat, couriers.first().currentLng)
        else -> GeoPoint(DEFAULT_BRAZIL_LAT, DEFAULT_BRAZIL_LNG)
    }

    val courierByUid = couriers.associateBy { it.courierUid }

    // 1. Route polylines connecting store/courier -> customer destination
    activeOrders.forEach { order ->
        if (!isValidCoord(order.destLat, order.destLng)) return@forEach
        val destPoint = GeoPoint(order.destLat, order.destLng)
        val assigned = courierByUid[order.assignedCourierUid]
        val startPoint = if (assigned != null && isValidCoord(assigned.currentLat, assigned.currentLng)) {
            GeoPoint(assigned.currentLat, assigned.currentLng)
        } else {
            hubPoint
        }
        val isSelected = order.id == selectedOrderId
        val line = Polyline(mapView).apply {
            setPoints(listOf(startPoint, destPoint))
            outlinePaint.color = (if (isSelected) CoralPrimary else if (satelliteMode) Color(0xFF60A5FA) else AiIndigo).toArgb()
            outlinePaint.strokeWidth = if (isSelected) 12f else 8f
            outlinePaint.isAntiAlias = true
            outlinePaint.strokeCap = Paint.Cap.ROUND
        }
        mapView.overlays.add(line)
    }

    // 2. Store hub marker
    if (hasExplicitStore) {
        val storeMarker = Marker(mapView).apply {
            position = hubPoint
            title = storeName
            snippet = "Loja"
            icon = createCircleBadgeIcon(context, "L", CoralPrimary.toArgb(), 112)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        mapView.overlays.add(storeMarker)
    }

    // 3. Courier live GPS markers
    couriers.forEach { courier ->
        if (!isValidCoord(courier.currentLat, courier.currentLng)) return@forEach
        val marker = Marker(mapView).apply {
            position = GeoPoint(courier.currentLat, courier.currentLng)
            title = courier.displayName
            snippet = if (courier.isWaitingAtStore) "Na fila de espera" else courier.statusEnum.label
            icon = createCircleBadgeIcon(context, "M", EmeraldSuccess.toArgb(), 100)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        mapView.overlays.add(marker)
    }

    // 4. Customer delivery order markers
    activeOrders.forEach { order ->
        if (!isValidCoord(order.destLat, order.destLng)) return@forEach
        val isSelected = order.id == selectedOrderId
        val marker = Marker(mapView).apply {
            position = GeoPoint(order.destLat, order.destLng)
            title = "${order.orderNumber} • ${order.customerName}"
            snippet = order.deliveryAddress
            icon = createOrderPillIcon(
                context = context,
                label = order.orderNumber.ifBlank { "Cliente" },
                bgColor = if (isSelected) CoralPrimary.toArgb() else android.graphics.Color.WHITE,
                textColor = if (isSelected) android.graphics.Color.WHITE else CoralPrimary.toArgb(),
                borderColor = if (isSelected) android.graphics.Color.WHITE else CoralPrimary.toArgb()
            )
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerClickListener { _, _ ->
                onSelectOrder(order)
                true
            }
        }
        mapView.overlays.add(marker)
    }

    val shouldFit = !cameraTracker.hasFittedInitial ||
        (!cameraTracker.hadStoreLocation && hasExplicitStore) ||
        (cameraTracker.lastOrderCount == 0 && activeOrders.isNotEmpty())
    if (shouldFit) {
        cameraTracker.hasFittedInitial = true
        cameraTracker.hadStoreLocation = hasExplicitStore
        cameraTracker.lastOrderCount = activeOrders.size
        mapView.post {
            fitAllPoints(mapView, storeLat, storeLng, activeOrders, couriers)
        }
    } else {
        cameraTracker.lastOrderCount = activeOrders.size
    }
    mapView.invalidate()
}

private fun fitAllPoints(
    mapView: MapView,
    storeLat: Double?,
    storeLng: Double?,
    orders: List<Order>,
    couriers: List<Courier>
) {
    val points = mutableListOf<GeoPoint>()
    if (storeLat != null && storeLng != null && isValidCoord(storeLat, storeLng)) {
        points.add(GeoPoint(storeLat, storeLng))
    }
    orders.forEach {
        if (isValidCoord(it.destLat, it.destLng)) points.add(GeoPoint(it.destLat, it.destLng))
    }
    couriers.forEach {
        if (isValidCoord(it.currentLat, it.currentLng)) points.add(GeoPoint(it.currentLat, it.currentLng))
    }

    when {
        points.isEmpty() -> {
            mapView.controller.setZoom(13.0)
            mapView.controller.animateTo(GeoPoint(DEFAULT_BRAZIL_LAT, DEFAULT_BRAZIL_LNG))
        }
        points.size == 1 -> {
            mapView.controller.setZoom(17.0)
            mapView.controller.animateTo(points.first())
        }
        else -> {
            val box = BoundingBox.fromGeoPoints(points)
            runCatching {
                mapView.zoomToBoundingBox(box, true, 120, 17.5, 450L)
            }.onFailure {
                mapView.controller.setZoom(15.0)
                mapView.controller.animateTo(points.first())
            }
        }
    }
}

private fun isValidCoord(lat: Double, lng: Double): Boolean {
    return lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)
}

private fun createCircleBadgeIcon(
    context: Context,
    letter: String,
    fillColor: Int,
    sizePx: Int
): Drawable {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val radius = sizePx / 2f

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(90, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(radius, radius + 3f, radius - 2f, shadowPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(radius, radius, radius - 3f, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(radius, radius, radius - 10f, fillPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = sizePx * 0.43f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val textY = radius - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(letter, radius, textY, textPaint)

    return BitmapDrawable(context.resources, bmp)
}

private fun createOrderPillIcon(
    context: Context,
    label: String,
    bgColor: Int,
    textColor: Int,
    borderColor: Int
): Drawable {
    val density = context.resources.displayMetrics.density
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = 12f * density
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val hPad = 10f * density
    val pillW = (textPaint.measureText(label) + hPad * 2f).coerceAtLeast(52f * density)
    val pillH = 28f * density
    val pointerH = 7f * density
    val totalH = (pillH + pointerH + 4f * density).toInt()
    val totalW = (pillW + 4f * density).toInt()

    val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val rect = RectF(2f * density, 2f * density, totalW - 2f * density, pillH + 2f * density)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, bgPaint)
    canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)

    val tri = android.graphics.Path().apply {
        val cx = totalW / 2f
        moveTo(cx - 5f * density, pillH + 1f * density)
        lineTo(cx + 5f * density, pillH + 1f * density)
        lineTo(cx, pillH + pointerH + 1f * density)
        close()
    }
    canvas.drawPath(tri, strokePaint)
    canvas.drawPath(tri, bgPaint)

    val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, rect.centerX(), textY, textPaint)

    return BitmapDrawable(context.resources, bmp)
}

@Composable
private fun MapLegendOverlay(
    courierCount: Int,
    orderCount: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LegendDot(color = CoralPrimary, label = "Loja")
            LegendDot(color = EmeraldSuccess, label = "Motos ($courierCount)")
            LegendDot(color = AiIndigo, label = "Clientes ($orderCount)")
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
