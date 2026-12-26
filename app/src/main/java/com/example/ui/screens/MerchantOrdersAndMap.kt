package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.formatBrl
import com.example.core.formatTimeShort
import com.example.core.formatWaitDuration
import com.example.data.model.Courier
import com.example.data.model.Order
import com.example.data.model.OrderChannel
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.Store
import com.example.data.model.waitingQueueFifo
import com.example.ui.components.AiBadge
import com.example.ui.components.ChannelBadge
import com.example.ui.components.InteractiveDeliveryMap
import com.example.ui.components.MetricCard
import com.example.ui.components.OrderStatusPill
import com.example.ui.theme.AiIndigo
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun MerchantOrdersTab(
    store: Store?,
    orders: List<Order>,
    couriers: List<Courier>,
    onAdvanceStatus: (Order, OrderStatus) -> Unit,
    onAutoDispatch: (Order) -> Unit,
    onRunAiTriage: (Order) -> Unit,
    onOpenReceipt: (Order) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ATIVOS") }
    val waitingQueue = remember(couriers) { couriers.waitingQueueFifo() }
    val activeOrders = remember(orders) {
        orders.filter { it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.CANCELLED }
    }
    val totalRevenueCents = remember(orders) {
        orders.filter { it.statusEnum != OrderStatus.CANCELLED }.sumOf { it.totalCents }
    }
    val filteredOrders = remember(orders, selectedFilter) {
        when (selectedFilter) {
            "ATIVOS" -> activeOrders
            "IFOOD" -> orders.filter { it.channelEnum == OrderChannel.IFOOD }
            "FOOD99" -> orders.filter { it.channelEnum == OrderChannel.FOOD99 }
            "CONCLUIDOS" -> orders.filter { it.statusEnum == OrderStatus.DELIVERED }
            else -> orders
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "Ativos",
                    value = activeOrders.size.toString(),
                    icon = Icons.Rounded.ReceiptLong,
                    accent = CoralPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Vendas",
                    value = formatBrl(totalRevenueCents),
                    icon = Icons.Rounded.Payments,
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1.3f)
                )
                MetricCard(
                    title = "Motoboys",
                    value = couriers.size.toString(),
                    icon = Icons.Rounded.DeliveryDining,
                    accent = AiIndigo,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (store != null) {
            item {
                Surface(
                    color = if (store.autoPrintEnabled) EmeraldSuccess.copy(alpha = 0.12f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = null,
                                tint = if (store.autoPrintEnabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (store.autoPrintEnabled) {
                                    "Comanda automática ativa (${store.printerName.ifBlank { "prévia pronta" }})"
                                } else "Impressão automática pausada",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${store.paperWidthMm}mm",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            val firstInQueue = waitingQueue.firstOrNull()
            Surface(
                color = if (firstInQueue != null) EmeraldSuccess.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                border = if (firstInQueue != null) BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)) else null,
                modifier = Modifier.fillMaxWidth().testTag("orders_waiting_queue_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.DeliveryDining,
                            contentDescription = null,
                            tint = if (firstInQueue != null) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (firstInQueue != null) {
                                "1º da fila: ${firstInQueue.displayName} • há ${formatWaitDuration(firstInQueue.queueJoinedAt)}"
                            } else {
                                "Fila de espera vazia • aguardando motoboys confirmarem chegada"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (firstInQueue != null) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (waitingQueue.isNotEmpty()) {
                        Text(
                            text = "${waitingQueue.size} na fila",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldSuccess
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ATIVOS" to "Ativos (${activeOrders.size})",
                    "TODOS" to "Todos (${orders.size})",
                    "IFOOD" to "iFood",
                    "FOOD99" to "99Food",
                    "CONCLUIDOS" to "Entregues"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = CoralPrimary
                        ),
                        modifier = Modifier.testTag("orders_filter_$key")
                    )
                }
            }
        }

        if (filteredOrders.isEmpty()) {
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
                            painter = painterResource(id = R.drawable.img_empty_orders_1797930386223),
                            contentDescription = "Sem pedidos no momento",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Nenhum pedido por aqui ainda",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Toque em + Novo pedido para testar a triagem por IA e a impressão automática da comanda.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredOrders, key = { it.id }) { order ->
                MerchantOrderCard(
                    order = order,
                    onAdvanceStatus = { next -> onAdvanceStatus(order, next) },
                    onAutoDispatch = { onAutoDispatch(order) },
                    onRunAiTriage = { onRunAiTriage(order) },
                    onOpenReceipt = { onOpenReceipt(order) }
                )
            }
        }
    }
}

@Composable
private fun MerchantOrderCard(
    order: Order,
    onAdvanceStatus: (OrderStatus) -> Unit,
    onAutoDispatch: () -> Unit,
    onRunAiTriage: () -> Unit,
    onOpenReceipt: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = order.orderNumber,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    ChannelBadge(order.channelEnum)
                    if (order.printed) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Comanda impressa",
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                OrderStatusPill(order.statusEnum)
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = order.customerName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${order.deliveryAddress}${if (order.neighborhood.isNotBlank()) " • ${order.neighborhood}" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = order.itemsSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${formatTimeShort(order.createdAt)} • ${order.paymentMethodEnum.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatBrl(order.totalCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CoralPrimary
                )
            }

            if (order.aiNote.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                AiBadge(text = "Prioridade ${order.aiPriorityScore}/100 • ${order.aiNote}")
            }

            if (order.assignedCourierName.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.DeliveryDining,
                        contentDescription = null,
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Motoboy: ${order.assignedCourierName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSuccess,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenReceipt,
                    modifier = Modifier.testTag("print_order_${order.id}")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = "Ver e imprimir comanda", tint = CoralPrimary)
                }
                IconButton(
                    onClick = onRunAiTriage,
                    modifier = Modifier.testTag("ai_triage_${order.id}")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Analisar pedido com IA", tint = AiIndigo)
                }

                Spacer(Modifier.weight(1f))

                if (order.assignedCourierUid.isBlank() &&
                    order.statusEnum != OrderStatus.DELIVERED &&
                    order.statusEnum != OrderStatus.CANCELLED
                ) {
                    OutlinedButton(
                        onClick = onAutoDispatch,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("dispatch_order_${order.id}")
                    ) {
                        Text("Despachar")
                    }
                }

                val nextStatus = when (order.statusEnum) {
                    OrderStatus.NEW -> OrderStatus.PREPARING to "Preparar"
                    OrderStatus.PREPARING -> OrderStatus.READY to "Pronto"
                    OrderStatus.READY -> OrderStatus.OUT_FOR_DELIVERY to "Enviar"
                    OrderStatus.OUT_FOR_DELIVERY -> OrderStatus.DELIVERED to "Entregar"
                    else -> null
                }
                if (nextStatus != null) {
                    Button(
                        onClick = { onAdvanceStatus(nextStatus.first) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(nextStatus.second)
                    }
                }
            }
        }
    }
}

@Composable
fun MerchantMapTab(
    storeName: String,
    storeLat: Double? = null,
    storeLng: Double? = null,
    orders: List<Order>,
    couriers: List<Courier>,
    onAutoDispatch: (Order) -> Unit,
    onOpenReceipt: (Order) -> Unit
) {
    val context = LocalContext.current
    var selectedOrder by remember { mutableStateOf<Order?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        InteractiveDeliveryMap(
            storeName = storeName,
            orders = orders,
            couriers = couriers,
            storeLat = storeLat,
            storeLng = storeLng,
            selectedOrderId = selectedOrder?.id,
            onSelectOrder = { selectedOrder = it }
        )

        selectedOrder?.let { order ->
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(order.orderNumber, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                            OrderStatusPill(order.statusEnum)
                        }
                        IconButton(onClick = { selectedOrder = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Fechar detalhe")
                        }
                    }
                    Text(order.customerName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        order.deliveryAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val query = if (order.destLat != 0.0 && order.destLng != 0.0) {
                                    "geo:${order.destLat},${order.destLng}?q=${Uri.encode("${order.deliveryAddress}, ${order.neighborhood}")}"
                                } else {
                                    "geo:0,0?q=${Uri.encode("${order.deliveryAddress}, ${order.neighborhood}")}"
                                }
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(query))) }
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Ver no GPS")
                        }
                        OutlinedButton(
                            onClick = { onOpenReceipt(order) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Comanda")
                        }
                    }
                    if (order.assignedCourierUid.isBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onAutoDispatch(order); selectedOrder = null },
                            colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("map_dispatch_order_button")
                        ) {
                            Text("Despachar pedido")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NewOrderDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        channel: OrderChannel,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        neighborhood: String,
        itemsSummary: String,
        totalCents: Long,
        deliveryFeeCents: Long,
        paymentMethod: PaymentMethod,
        notes: String
    ) -> Unit
) {
    var channel by remember { mutableStateOf(OrderChannel.DIRECT) }
    var payment by remember { mutableStateOf(PaymentMethod.PIX) }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var neighborhood by remember { mutableStateOf("") }
    var itemsSummary by remember { mutableStateOf("") }
    var totalStr by remember { mutableStateOf("54,90") }
    var feeStr by remember { mutableStateOf("8,00") }
    var notes by remember { mutableStateOf("") }

    fun parseCents(raw: String): Long {
        val normalized = raw.replace("R$", "").replace(".", "").replace(",", ".").trim()
        val value = normalized.toDoubleOrNull() ?: 0.0
        return (value * 100).toLong().coerceAtLeast(0L)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Novo pedido", style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }
                Text(
                    "Ao salvar, a IA prioriza o pedido e a comanda é impressa automaticamente se ativada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Text("Canal de origem", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrderChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch.label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Nome do cliente *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_order_customer_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it },
                    label = { Text("Telefone do cliente") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Endereço de entrega *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_order_address_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = neighborhood,
                    onValueChange = { neighborhood = it },
                    label = { Text("Bairro") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = itemsSummary,
                    onValueChange = { itemsSummary = it },
                    label = { Text("Itens do pedido *") },
                    placeholder = { Text("Ex: 2x X-Bacon, 1x Batata G, 1x Coca 2L") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("new_order_items_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = totalStr,
                        onValueChange = { totalStr = it },
                        label = { Text("Total (R$)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = feeStr,
                        onValueChange = { feeStr = it },
                        label = { Text("Taxa (R$)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Pagamento", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = payment == pm,
                            onClick = { payment = pm },
                            label = { Text(pm.label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observações para cozinha / motoboy") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        onSubmit(
                            channel,
                            customerName,
                            customerPhone,
                            address,
                            neighborhood,
                            itemsSummary,
                            parseCents(totalStr),
                            parseCents(feeStr),
                            payment,
                            notes
                        )
                    },
                    enabled = !isBusy && customerName.trim().length >= 2 && address.trim().length >= 5 && itemsSummary.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_new_order_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary)
                ) {
                    Text("Criar pedido e imprimir comanda", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
