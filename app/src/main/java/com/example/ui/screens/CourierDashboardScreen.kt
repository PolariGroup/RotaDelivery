package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Route
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WhereToVote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.formatBrl
import com.example.core.formatDateTime
import com.example.core.formatTimeShort
import com.example.core.formatWaitDuration
import com.example.data.model.Courier
import com.example.data.model.CourierStatus
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.UiState
import com.example.ui.components.AiBadge
import com.example.ui.components.ChannelBadge
import com.example.ui.components.InteractiveDeliveryMap
import com.example.ui.components.MetricCard
import com.example.ui.components.OrderStatusPill
import com.example.ui.theme.AiIndigo
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.CourierViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourierDashboardScreen(
    viewModel: CourierViewModel,
    storeCode: String,
    onOpenSuperAdmin: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val courierState by viewModel.courierState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val routePlan by viewModel.routePlan.collectAsStateWithLifecycle()
    val isOptimizing by viewModel.isOptimizing.collectAsStateWithLifecycle()
    val isUpdatingQueue by viewModel.isUpdatingQueue.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var gpsActive by remember { mutableStateOf(false) }
    var selectedMapOrder by remember { mutableStateOf<Order?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val hasLocationPermission: () -> Boolean = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            gpsActive = true
            viewModel.showMessage("GPS ativado! Sua posição real aparece no mapa.")
        } else {
            viewModel.showMessage("Permissão de localização negada.")
        }
    }

    @SuppressLint("MissingPermission")
    DisposableEffect(gpsActive) {
        if (!gpsActive || !hasLocationPermission()) {
            return@DisposableEffect onDispose { }
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@DisposableEffect onDispose { }
        val listener = LocationListener { loc: Location ->
            viewModel.updateLiveLocation(loc.latitude, loc.longitude)
        }
        runCatching {
            val lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNet = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val best = lastGps ?: lastNet
            if (best != null) {
                viewModel.updateLiveLocation(best.latitude, best.longitude)
            }
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 8000L, 15f, listener)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 12000L, 25f, listener)
            }
        }
        onDispose {
            runCatching { lm.removeUpdates(listener) }
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val courier = (courierState as? UiState.Success)?.data
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val activeOrders = remember(orders) {
        orders.filter { it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.CANCELLED }
    }
    val completedOrders = remember(orders) {
        orders.filter { it.statusEnum == OrderStatus.DELIVERED }
    }

    fun openExternalMaps(order: Order) {
        val label = "${order.deliveryAddress}${if (order.neighborhood.isNotBlank()) ", ${order.neighborhood}" else ""}"
        val uri = if (order.destLat != 0.0 && order.destLng != 0.0) {
            Uri.parse("geo:${order.destLat},${order.destLng}?q=${Uri.encode(label)}")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(label)}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri)
        runCatching { context.startActivity(intent) }
    }

    fun openExternalMapsAddress(address: String) {
        val uri = Uri.parse("geo:0,0?q=${Uri.encode(address)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        runCatching { context.startActivity(intent) }
    }

    @SuppressLint("MissingPermission")
    fun confirmArrivalWithOptionalGps() {
        var lat: Double? = null
        var lng: Double? = null
        if (hasLocationPermission()) {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val best = runCatching {
                lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }.getOrNull()
            if (best != null) {
                lat = best.latitude
                lng = best.longitude
            }
        }
        viewModel.confirmArrivalAtStore(lat, lng)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(
                            text = courier?.displayName ?: "Motoboy RotaIA",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Loja afiliada: $storeCode",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralPrimary
                        )
                    }
                },
                actions = {
                    if (onOpenSuperAdmin != null) {
                        FilledTonalButton(
                            onClick = onOpenSuperAdmin,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .heightIn(min = 48.dp)
                                .testTag("open_super_admin_button")
                        ) {
                            Icon(
                                Icons.Rounded.AdminPanelSettings,
                                contentDescription = "Abrir painel Super Dono",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Super Dono", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(if (selectedTab == 0) Icons.Rounded.Route else Icons.Outlined.Route, contentDescription = "Rotas") },
                    label = { Text("Rotas") },
                    modifier = Modifier.testTag("courier_tab_routes")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(if (selectedTab == 1) Icons.Rounded.Map else Icons.Outlined.Map, contentDescription = "Mapa") },
                    label = { Text("Mapa") },
                    modifier = Modifier.testTag("courier_tab_map")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(if (selectedTab == 2) Icons.Rounded.History else Icons.Outlined.History, contentDescription = "Histórico") },
                    label = { Text("Histórico") },
                    modifier = Modifier.testTag("courier_tab_history")
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (ordersState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CoralPrimary)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text((ordersState as UiState.Error).message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    when (selectedTab) {
                        0 -> CourierRoutesTab(
                            courier = courier,
                            activeOrders = activeOrders,
                            routePlanSummary = routePlan?.summary,
                            routePlanStops = routePlan?.orderedStops.orEmpty(),
                            routePlanMinutes = routePlan?.estimatedMinutes,
                            isOptimizing = isOptimizing,
                            isUpdatingQueue = isUpdatingQueue,
                            onConfirmArrival = ::confirmArrivalWithOptionalGps,
                            onLeaveQueue = viewModel::leaveWaitingQueue,
                            onChangeStatus = viewModel::setAvailability,
                            onOptimizeWithAi = viewModel::optimizeActiveRoutesWithAi,
                            onStartRoute = viewModel::startRoute,
                            onFinishDelivery = viewModel::finishDelivery,
                            onOpenGps = ::openExternalMapsAddress
                        )
                        1 -> Box(Modifier.fillMaxSize().padding(16.dp)) {
                            InteractiveDeliveryMap(
                                storeName = "Loja $storeCode",
                                orders = activeOrders,
                                couriers = listOfNotNull(courier),
                                selectedOrderId = selectedMapOrder?.id,
                                onSelectOrder = { selectedMapOrder = it },
                                onRequestLocation = {
                                    if (hasLocationPermission()) {
                                        gpsActive = true
                                        viewModel.showMessage("GPS atualizado no mapa!")
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                }
                            )
                            selectedMapOrder?.let { ord ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(20.dp),
                                    shadowElevation = 8.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${ord.orderNumber} • ${ord.customerName}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            OrderStatusPill(ord.statusEnum)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${ord.deliveryAddress}${if (ord.neighborhood.isNotBlank()) " • ${ord.neighborhood}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { selectedMapOrder = null },
                                                modifier = Modifier.weight(1f).height(48.dp)
                                            ) { Text("Fechar") }
                                            Button(
                                                onClick = { openExternalMaps(ord) },
                                                colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                                                modifier = Modifier.weight(1.3f).height(48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Navegar GPS")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        2 -> CourierHistoryTab(
                            completedOrders = completedOrders,
                            totalEarningsCents = completedOrders.sumOf { it.deliveryFeeCents },
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CourierRoutesTab(
    courier: Courier?,
    activeOrders: List<Order>,
    routePlanSummary: String?,
    routePlanStops: List<String>,
    routePlanMinutes: Int?,
    isOptimizing: Boolean,
    isUpdatingQueue: Boolean,
    onConfirmArrival: () -> Unit,
    onLeaveQueue: () -> Unit,
    onChangeStatus: (CourierStatus) -> Unit,
    onOptimizeWithAi: () -> Unit,
    onStartRoute: (Order) -> Unit,
    onFinishDelivery: (Order) -> Unit,
    onOpenGps: (String) -> Unit
) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(courier?.inWaitingQueue) {
        while (courier?.isWaitingAtStore == true) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(30_000L)
        }
    }
    val hasActiveDelivery = activeOrders.isNotEmpty() || courier?.statusEnum == CourierStatus.ON_DELIVERY

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CourierStoreQueueCard(
                courier = courier,
                hasActiveDelivery = hasActiveDelivery,
                isUpdatingQueue = isUpdatingQueue,
                nowMs = nowMs,
                onConfirmArrival = onConfirmArrival,
                onLeaveQueue = onLeaveQueue
            )
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Seu status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CourierStatus.entries.forEach { st ->
                            FilterChip(
                                selected = courier?.statusEnum == st,
                                onClick = { onChangeStatus(st) },
                                label = { Text(st.label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onOptimizeWithAi,
                enabled = !isOptimizing && activeOrders.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = AiIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("optimize_route_ai_button")
            ) {
                if (isOptimizing) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Otimizar sequência de rotas com IA", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (!routePlanSummary.isNullOrBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        AiBadge("Plano IA • ~${routePlanMinutes ?: 20} min estimados")
                        Spacer(Modifier.height(8.dp))
                        Text(routePlanSummary, style = MaterialTheme.typography.bodyMedium)
                        if (routePlanStops.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            routePlanStops.forEachIndexed { i, stop ->
                                Text(
                                    "${i + 1}. $stop",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeOrders.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_routes_1797930386044),
                            contentDescription = "Sem rotas atribuídas",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(14.dp))
                        Text("Nenhuma entrega na fila", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Fique disponível para receber rotas automaticamente assim que o lojista despachar.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(activeOrders, key = { it.id }) { order ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(order.orderNumber, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                                ChannelBadge(order.channelEnum)
                            }
                            OrderStatusPill(order.statusEnum)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(order.customerName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${order.deliveryAddress}${if (order.neighborhood.isNotBlank()) " • ${order.neighborhood}" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Taxa: ${formatBrl(order.deliveryFeeCents)} • ${order.paymentMethodEnum.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (order.aiNote.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            AiBadge(order.aiNote)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenGps(order.deliveryAddress) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("GPS")
                            }
                            if (order.statusEnum != OrderStatus.OUT_FOR_DELIVERY) {
                                Button(
                                    onClick = { onStartRoute(order) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                                    modifier = Modifier.weight(1.3f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Iniciar rota")
                                }
                            } else {
                                Button(
                                    onClick = { onFinishDelivery(order) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                    modifier = Modifier.weight(1.3f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Entreguei")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourierHistoryTab(
    completedOrders: List<Order>,
    totalEarningsCents: Long,
    onSignOut: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "Entregas feitas",
                    value = completedOrders.size.toString(),
                    icon = Icons.Rounded.DeliveryDining,
                    accent = CoralPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Total em taxas",
                    value = formatBrl(totalEarningsCents),
                    icon = Icons.Rounded.Payments,
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (completedOrders.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Suas entregas concluídas aparecerão aqui.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(completedOrders, key = { it.id }) { order ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${order.orderNumber} • ${order.customerName}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                order.deliveryAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                formatDateTime(order.updatedAt ?: order.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            formatBrl(order.deliveryFeeCents),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldSuccess
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("courier_sign_out_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sair da conta")
            }
        }
    }
}

@Composable
private fun CourierStoreQueueCard(
    courier: Courier?,
    hasActiveDelivery: Boolean,
    isUpdatingQueue: Boolean,
    nowMs: Long,
    onConfirmArrival: () -> Unit,
    onLeaveQueue: () -> Unit
) {
    val isInQueue = courier?.isWaitingAtStore == true
    val bgColor = when {
        isInQueue -> EmeraldSuccess.copy(alpha = 0.12f)
        hasActiveDelivery -> AiIndigo.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    }
    val borderColor = when {
        isInQueue -> EmeraldSuccess
        hasActiveDelivery -> AiIndigo.copy(alpha = 0.5f)
        else -> CoralPrimary.copy(alpha = 0.6f)
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("courier_waiting_queue_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = when {
                        isInQueue -> Icons.Rounded.CheckCircle
                        hasActiveDelivery -> Icons.Rounded.DeliveryDining
                        else -> Icons.Rounded.Storefront
                    },
                    contentDescription = null,
                    tint = when {
                        isInQueue -> EmeraldSuccess
                        hasActiveDelivery -> AiIndigo
                        else -> CoralPrimary
                    },
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isInQueue -> "Você está na fila de espera"
                            hasActiveDelivery -> "Entrega em andamento"
                            else -> "Chegou no estabelecimento?"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            isInQueue -> {
                                val arrived = formatTimeShort(courier?.queueJoinedAt)
                                val wait = formatWaitDuration(courier?.queueJoinedAt, nowMs)
                                "Confirmado às $arrived • esperando há $wait"
                            }
                            hasActiveDelivery -> "Ao voltar para a loja, confirme sua chegada para entrar na fila."
                            else -> "Confirme sua chegada para entrar na lista de espera em ordem de chegada."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isInQueue) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "O motoboy que espera há mais tempo recebe o próximo pedido primeiro.",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSuccess,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onLeaveQueue,
                    enabled = !isUpdatingQueue,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("courier_leave_queue_button")
                ) {
                    if (isUpdatingQueue) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Sair da fila de espera")
                    }
                }
            } else if (!hasActiveDelivery) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onConfirmArrival,
                    enabled = !isUpdatingQueue && courier != null,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("courier_confirm_arrival_button")
                ) {
                    if (isUpdatingQueue) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.WhereToVote, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Cheguei na loja • Entrar na fila", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

