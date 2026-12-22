package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.formatBrl
import com.example.core.formatYearMonthLabel
import com.example.data.model.PaymentStatus
import com.example.data.model.Store
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SubscriptionStatus
import com.example.ui.components.PaymentStatusPill
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
internal fun EditStoreSubscriptionDialog(
    store: Store,
    payments: List<SubscriptionPayment>,
    onDismiss: () -> Unit,
    onSave: (SubscriptionStatus, String, Long, Long) -> Unit
) {
    var status by remember(store.id) { mutableStateOf(store.statusEnum) }
    var planName by remember(store.id) { mutableStateOf(store.planName) }
    var feeText by remember(store.id) {
        mutableStateOf(String.format(Locale.US, "%.2f", store.monthlyFeeCents / 100.0).replace(".", ","))
    }
    var dueDayText by remember(store.id) { mutableStateOf(store.dueDay.toString()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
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
                    Text(
                        text = store.name,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }
                Text(
                    text = "Código ${store.storeCode} • ${store.address}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (store.phone.isNotBlank()) {
                    Text(
                        text = "Telefone: ${store.phone}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text("Status da assinatura", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubscriptionStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = planName,
                    onValueChange = { planName = it },
                    label = { Text("Nome do plano") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it },
                        label = { Text("Mensalidade (R$)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it },
                        label = { Text("Dia venc.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.7f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                if (payments.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("Histórico de pagamentos", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    payments.take(6).forEach { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${formatYearMonthLabel(p.referenceMonth)} • ${formatBrl(p.amountCents)}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                val detail = buildString {
                                    if (p.paidAtLabel.isNotBlank()) append("Pago em ${p.paidAtLabel}")
                                    if (p.notes.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(p.notes)
                                    }
                                }
                                if (detail.isNotBlank()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            PaymentStatusPill(p.statusEnum)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        val feeCents = ((feeText.replace(",", ".").toDoubleOrNull() ?: (store.monthlyFeeCents / 100.0)) * 100).toLong()
                        val dueDay = dueDayText.toLongOrNull()?.coerceIn(1L, 31L) ?: 10L
                        onSave(status, planName, feeCents, dueDay)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_subscription_button")
                ) {
                    Text("Salvar alterações", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun CustomPaymentDialog(
    store: Store,
    referenceMonth: String,
    existingPayment: SubscriptionPayment?,
    onDismiss: () -> Unit,
    onSave: (PaymentStatus, Long, String) -> Unit
) {
    val initialAmount = existingPayment?.amountCents ?: store.monthlyFeeCents
    var selectedStatus by remember(store.id, referenceMonth) {
        mutableStateOf(existingPayment?.statusEnum ?: PaymentStatus.PAID)
    }
    var amountText by remember(store.id, referenceMonth) {
        mutableStateOf(String.format(Locale.US, "%.2f", initialAmount / 100.0).replace(".", ","))
    }
    var notes by remember(store.id, referenceMonth) {
        mutableStateOf(existingPayment?.notes.orEmpty())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Registrar pagamento", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "${store.name} • ${formatYearMonthLabel(referenceMonth)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Situação", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Valor cobrado / recebido (R$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observação (ex: PIX, comprovante)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        val cents = ((amountText.replace(",", ".").toDoubleOrNull() ?: (initialAmount / 100.0)) * 100).toLong()
                        onSave(selectedStatus, cents.coerceAtLeast(0L), notes)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_custom_payment_button")
                ) {
                    Text("Salvar pagamento", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun WebPortalLinkDialog(
    initialUrl: String,
    initialLabel: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var label by remember(initialLabel) { mutableStateOf(initialLabel.ifBlank { "Painel Web do Lojista" }) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Link para computador", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Esse link aparece automaticamente para todos os lojistas no app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Título exibido") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        errorText = null
                    },
                    label = { Text("Link HTTPS (ex: https://...)") },
                    placeholder = { Text("https://seusite.com.br") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_url_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                errorText?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        val raw = url.trim()
                        val normalized = when {
                            raw.isEmpty() -> ""
                            raw.startsWith("https://", ignoreCase = true) -> "https://" + raw.substring(8)
                            raw.startsWith("http://", ignoreCase = true) -> raw
                            raw.contains("://") || raw.startsWith("javascript:", ignoreCase = true) -> raw
                            raw.contains(".") && !raw.contains(" ") -> "https://$raw"
                            else -> raw
                        }
                        if (normalized.isNotEmpty() && !normalized.startsWith("https://")) {
                            errorText = "Informe um link válido começando com https://"
                        } else {
                            onSave(normalized, label.trim())
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_portal_url_button")
                ) {
                    Text("Salvar link", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
