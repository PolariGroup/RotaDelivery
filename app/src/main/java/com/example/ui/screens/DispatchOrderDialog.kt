package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.formatTimeShort
import com.example.core.formatWaitDuration
import com.example.data.model.Courier
import com.example.data.model.CourierStatus
import com.example.data.model.Order
import com.example.data.model.waitingQueueFifo
import com.example.ui.components.StatusPill
import com.example.ui.theme.AiIndigo
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Dialog shown whenever the merchant dispatches an order.
 * Always highlights and pre-selects the 1st courier in the FIFO waiting queue (oldest arrival at store),
 * followed by the rest of the waiting queue in exact arrival order.
 */
@Composable
fun DispatchOrderDialog(
    order: Order,
    couriers: List<Courier>,
    onDismiss: () -> Unit,
    onDispatch: (courier: Courier, queuePosition: Int?) -> Unit
) {
    val waitingQueue = remember(couriers) { couriers.waitingQueueFifo() }
    val queuedIds = remember(waitingQueue) { waitingQueue.map { it.courierUid }.toSet() }
    val otherCouriers = remember(couriers, queuedIds) {
        couriers.filterNot { queuedIds.contains(it.courierUid) }
            .sortedBy { it.displayName.lowercase() }
    }
    val nowMs = remember { System.currentTimeMillis() }

    val defaultCourier = remember(waitingQueue, otherCouriers) {
        waitingQueue.firstOrNull()
            ?: otherCouriers.firstOrNull { it.statusEnum == CourierStatus.AVAILABLE }
            ?: otherCouriers.firstOrNull()
    }
    var selectedUid by remember(order.id, defaultCourier?.courierUid) {
        mutableStateOf(defaultCourier?.courierUid.orEmpty())
    }

    val selectedCourier = remember(selectedUid, waitingQueue, otherCouriers) {
        (waitingQueue + otherCouriers).firstOrNull { it.courierUid == selectedUid }
    }
    val selectedPosition = remember(selectedUid, waitingQueue) {
        val idx = waitingQueue.indexOfFirst { it.courierUid == selectedUid }
        if (idx >= 0) idx + 1 else null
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Despachar ${order.orderNumber}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${order.customerName} • ${order.neighborhood.ifBlank { order.deliveryAddress }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (couriers.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Nenhum motoboy afiliado ainda. Compartilhe o código da loja na aba Equipe.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    if (waitingQueue.isNotEmpty()) {
                        val first = waitingQueue.first()
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, EmeraldSuccess),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldSuccess
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "1º da lista de espera: ${first.displayName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Chegou às ${formatTimeShort(first.queueJoinedAt)} • esperando há ${formatWaitDuration(first.queueJoinedAt, nowMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldSuccess,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Lista de espera por ordem de chegada (${waitingQueue.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))

                        waitingQueue.forEachIndexed { index, courier ->
                            val pos = index + 1
                            val isSelected = selectedUid == courier.courierUid
                            DispatchCourierOptionRow(
                                courier = courier,
                                positionBadge = "${pos}º",
                                subtitle = "Chegou às ${formatTimeShort(courier.queueJoinedAt)} • há ${formatWaitDuration(courier.queueJoinedAt, nowMs)}",
                                isFirstInQueue = pos == 1,
                                isSelected = isSelected,
                                onSelect = { selectedUid = courier.courierUid },
                                testTag = "dispatch_queue_item_$pos"
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = AiIndigo)
                                Text(
                                    text = "Nenhum motoboy confirmou chegada na loja ainda. Peça para tocar em \"Cheguei na loja\" no app dele ou escolha manualmente abaixo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    if (otherCouriers.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Outros motoboys (fora da fila)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        otherCouriers.forEach { courier ->
                            val isSelected = selectedUid == courier.courierUid
                            val extra = when (courier.statusEnum) {
                                CourierStatus.AVAILABLE -> "Aguardando confirmar chegada na loja"
                                CourierStatus.ON_DELIVERY -> "Em entrega no momento"
                                CourierStatus.OFFLINE -> "Offline"
                            }
                            DispatchCourierOptionRow(
                                courier = courier,
                                positionBadge = null,
                                subtitle = "${courier.vehiclePlate.ifBlank { "Moto" }} • $extra",
                                isFirstInQueue = false,
                                isSelected = isSelected,
                                onSelect = { selectedUid = courier.courierUid },
                                testTag = "dispatch_other_item_${courier.courierUid}"
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            selectedCourier?.let { onDispatch(it, selectedPosition) }
                        },
                        enabled = selectedCourier != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedPosition == 1) EmeraldSuccess else CoralPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("confirm_dispatch_button")
                    ) {
                        Icon(Icons.Rounded.DeliveryDining, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        val label = when {
                            selectedCourier == null -> "Selecione um motoboy"
                            selectedPosition != null -> "Despachar para ${selectedCourier.displayName} (${selectedPosition}º da fila)"
                            else -> "Despachar para ${selectedCourier.displayName}"
                        }
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DispatchCourierOptionRow(
    courier: Courier,
    positionBadge: String?,
    subtitle: String,
    isFirstInQueue: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    testTag: String
) {
    Surface(
        color = when {
            isSelected && isFirstInQueue -> EmeraldSuccess.copy(alpha = 0.14f)
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelected && isFirstInQueue -> EmeraldSuccess
                isSelected -> CoralPrimary
                else -> MaterialTheme.colorScheme.outline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onSelect,
                colors = RadioButtonDefaults.colors(
                    selectedColor = if (isFirstInQueue) EmeraldSuccess else CoralPrimary
                )
            )
            if (positionBadge != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isFirstInQueue) EmeraldSuccess else CoralPrimary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = positionBadge,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isFirstInQueue) Color.White else CoralPrimary
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = courier.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (isFirstInQueue) {
                        StatusPill(
                            label = "Próximo",
                            containerColor = EmeraldSuccess,
                            contentColor = Color.White
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
