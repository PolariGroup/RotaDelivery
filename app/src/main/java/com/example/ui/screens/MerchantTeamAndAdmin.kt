package com.example.ui.screens

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.formatBrl
import com.example.core.formatTimeShort
import com.example.core.formatWaitDuration
import com.example.data.model.Courier
import com.example.data.model.CourierStatus
import com.example.data.model.IntegrationStatus
import com.example.data.model.Store
import com.example.data.model.StoreIntegrations
import com.example.data.model.SubscriptionPayment
import com.example.data.model.WebPortalConfig
import com.example.data.model.waitingQueueFifo
import com.example.data.repository.PairedPrinter
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.components.SubscriptionStatusPill
import com.example.ui.components.WebPortalAccessCard
import com.example.ui.theme.AiIndigo
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.Food99Amber
import com.example.ui.theme.IfoodRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.CopilotState

@Composable
fun MerchantTeamTab(
    store: Store?,
    couriers: List<Courier>,
    onCopiedMessage: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val code = store?.storeCode.orEmpty()
    val waitingQueue = remember(couriers) { couriers.waitingQueueFifo() }
    val queuePositionMap = remember(waitingQueue) {
        waitingQueue.mapIndexed { idx, c -> c.courierUid to (idx + 1) }.toMap()
    }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(waitingQueue.isNotEmpty()) {
        while (waitingQueue.isNotEmpty()) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(30_000L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.onBackground,
                contentColor = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        "Código exclusivo para motoboys",
                        style = MaterialTheme.typography.labelMedium,
                        color = CoralPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = code.ifBlank { "---" },
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Envie este código aos seus motoboys. Eles informam o código no cadastro para se afiliar automaticamente à sua loja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (code.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(code))
                                    onCopiedMessage()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_store_code_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copiar")
                        }
                        OutlinedButton(
                            onClick = {
                                if (code.isNotBlank()) {
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Cadastre-se como motoboy na loja ${store?.name ?: "RotaIA"} usando o código: $code"
                                        )
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Compartilhar código da loja"))
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Enviar", color = Color.White)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Lista de espera (${waitingQueue.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                StatusPill(
                    label = "Ordem de chegada",
                    containerColor = EmeraldSuccess.copy(alpha = 0.14f),
                    contentColor = EmeraldSuccess
                )
            }
        }

        if (waitingQueue.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().testTag("team_empty_waiting_queue")
                ) {
                    Text(
                        text = "Nenhum motoboy confirmou chegada na loja ainda. Assim que o entregador tocar em \"Cheguei na loja\" no app dele, ele aparecerá aqui em ordem de chegada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(waitingQueue.size, key = { idx -> "queue_${waitingQueue[idx].courierUid}" }) { index ->
                val courier = waitingQueue[index]
                val pos = index + 1
                val isFirst = pos == 1
                Surface(
                    color = if (isFirst) EmeraldSuccess.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        if (isFirst) 1.5.dp else 1.dp,
                        if (isFirst) EmeraldSuccess else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("team_queue_item_$pos")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isFirst) EmeraldSuccess else CoralPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${pos}º",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isFirst) Color.White else CoralPrimary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(courier.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Chegou às ${formatTimeShort(courier.queueJoinedAt)} • esperando há ${formatWaitDuration(courier.queueJoinedAt, nowMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isFirst) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isFirst) {
                            StatusPill(
                                label = "Próximo",
                                containerColor = EmeraldSuccess,
                                contentColor = Color.White
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Motoboys afiliados (${couriers.size})",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (couriers.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.DeliveryDining,
                            contentDescription = null,
                            tint = CoralPrimary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Nenhum motoboy conectado", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Compartilhe o código $code acima para receber seus entregadores aqui.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(couriers, key = { it.courierUid }) { courier ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(CoralPrimary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.DeliveryDining, contentDescription = null, tint = CoralPrimary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(courier.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${courier.vehiclePlate.ifBlank { "Moto" }} • ${courier.completedDeliveries} entregas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val qPos = queuePositionMap[courier.courierUid]
                        val (pillLabel, bg, fg) = when {
                            qPos != null -> Triple("${qPos}º na fila", EmeraldSuccess.copy(alpha = 0.16f), EmeraldSuccess)
                            courier.statusEnum == CourierStatus.AVAILABLE -> Triple("Fora da fila", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            courier.statusEnum == CourierStatus.ON_DELIVERY -> Triple(courier.statusEnum.label, AiIndigo.copy(alpha = 0.14f), AiIndigo)
                            else -> Triple(courier.statusEnum.label, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(label = pillLabel, containerColor = bg, contentColor = fg)
                    }
                }
            }
        }
    }
}

@Composable
fun MerchantAdminTab(
    store: Store?,
    integrations: StoreIntegrations?,
    payments: List<SubscriptionPayment>,
    webPortalConfig: WebPortalConfig?,
    pairedPrinters: List<PairedPrinter>,
    supportsRuntimeBluetooth: Boolean,
    copilotState: CopilotState,
    apiTestStatus: String?,
    isBusy: Boolean,
    onRefreshPrinters: () -> Unit,
    onSavePrinter: (Boolean, String, String, Long) -> Unit,
    onSaveIntegrations: (Boolean, String, String, String, Boolean, String, String, String, Boolean) -> Unit,
    onAskCopilot: (String) -> Unit,
    onPortalLinkCopied: () -> Unit,
    onSignOut: () -> Unit
) {
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onRefreshPrinters()
    }

    // Printer state synced with store
    var autoPrint by remember(store?.autoPrintEnabled) { mutableStateOf(store?.autoPrintEnabled ?: true) }
    var paperWidth by remember(store?.paperWidthMm) { mutableLongStateOf(store?.paperWidthMm ?: 80L) }
    var printerName by remember(store?.printerName) { mutableStateOf(store?.printerName.orEmpty()) }
    var printerAddress by remember(store?.printerAddress) { mutableStateOf(store?.printerAddress.orEmpty()) }

    // Integrations state
    var ifoodEnabled by remember(store?.ifoodEnabled) { mutableStateOf(store?.ifoodEnabled ?: false) }
    var ifoodClientId by remember(integrations?.ifoodClientId) { mutableStateOf(integrations?.ifoodClientId.orEmpty()) }
    var ifoodMerchantId by remember(integrations?.ifoodMerchantId) { mutableStateOf(integrations?.ifoodMerchantId.orEmpty()) }
    var ifoodToken by remember(integrations?.ifoodToken) { mutableStateOf(integrations?.ifoodToken.orEmpty()) }
    var showIfoodToken by remember { mutableStateOf(false) }

    var food99Enabled by remember(store?.food99Enabled) { mutableStateOf(store?.food99Enabled ?: false) }
    var food99AppId by remember(integrations?.food99AppId) { mutableStateOf(integrations?.food99AppId.orEmpty()) }
    var food99StoreId by remember(integrations?.food99StoreId) { mutableStateOf(integrations?.food99StoreId.orEmpty()) }
    var food99Token by remember(integrations?.food99Token) { mutableStateOf(integrations?.food99Token.orEmpty()) }
    var showFood99Token by remember { mutableStateOf(false) }

    var copilotInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (!supportsRuntimeBluetooth) {
            // Legacy devices can list bonded printers immediately without runtime permission
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. AI Copilot Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AiIndigo)
                        Spacer(Modifier.width(8.dp))
                        Text("Copiloto IA da Loja", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Pergunte sobre operação, horários de pico, metas de entrega ou otimização.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = copilotInput,
                            onValueChange = { copilotInput = it },
                            placeholder = { Text("Ex: Como agilizar entregas hoje?") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("copilot_prompt_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = {
                                onAskCopilot(copilotInput)
                                copilotInput = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AiIndigo),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(54.dp).testTag("copilot_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar pergunta")
                        }
                    }
                    when (copilotState) {
                        CopilotState.Idle -> {}
                        CopilotState.Loading -> {
                            Spacer(Modifier.height(10.dp))
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AiIndigo, strokeWidth = 2.dp)
                        }
                        is CopilotState.Streaming -> {
                            Spacer(Modifier.height(10.dp))
                            Text(copilotState.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        is CopilotState.Success -> {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(copilotState.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                            }
                        }
                        is CopilotState.Error -> {
                            Spacer(Modifier.height(10.dp))
                            Text(copilotState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // 1b. Computer / Web Access Link
        item {
            WebPortalAccessCard(
                title = webPortalConfig?.label ?: "Painel Web do Lojista",
                url = webPortalConfig?.url.orEmpty(),
                emptyDescription = "O link para acessar pelo computador ainda não foi configurado pelo administrador.",
                onCopied = onPortalLinkCopied
            )
        }

        // 2. Thermal Printer & Auto-Comanda
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Print, contentDescription = null, tint = CoralPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Impressora & Auto-Comanda", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Imprimir ao chegar novo pedido", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Dispara comanda automática na térmica vinculada.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoPrint,
                            onCheckedChange = {
                                autoPrint = it
                                onSavePrinter(it, printerName, printerAddress, paperWidth)
                            },
                            modifier = Modifier.testTag("auto_print_switch")
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Largura da bobina", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(58L, 80L).forEach { w ->
                            FilterChip(
                                selected = paperWidth == w,
                                onClick = { paperWidth = w },
                                label = { Text("${w}mm") }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (printerName.isNotBlank()) "Vinculada: $printerName ($printerAddress)"
                        else "Nenhuma impressora Bluetooth vinculada",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (supportsRuntimeBluetooth) {
                                    bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    onRefreshPrinters()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("scan_printers_button")
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buscar")
                        }
                        Button(
                            onClick = { onSavePrinter(autoPrint, printerName, printerAddress, paperWidth) },
                            colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Salvar")
                        }
                    }

                    if (pairedPrinters.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("Impressoras pareadas:", style = MaterialTheme.typography.labelMedium)
                        pairedPrinters.forEach { p ->
                            OutlinedButton(
                                onClick = {
                                    printerName = p.name
                                    printerAddress = p.address
                                    onSavePrinter(autoPrint, p.name, p.address, paperWidth)
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("${p.name} • ${p.address}")
                            }
                        }
                    }
                }
            }
        }

        // 3. iFood & 99Food API Tokens
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = AiIndigo)
                        Spacer(Modifier.width(8.dp))
                        Text("Tokens API iFood & 99Food", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Armazenados em cofre privado isolado da sua loja no banco em nuvem.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    // iFood Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("iFood", IfoodRed.copy(alpha = 0.14f), IfoodRed)
                            Text(integrations?.ifoodStatusEnum?.label ?: IntegrationStatus.DISCONNECTED.label, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = ifoodEnabled, onCheckedChange = { ifoodEnabled = it })
                    }
                    if (ifoodEnabled) {
                        OutlinedTextField(
                            value = ifoodClientId,
                            onValueChange = { ifoodClientId = it },
                            label = { Text("iFood Client ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = ifoodMerchantId,
                            onValueChange = { ifoodMerchantId = it },
                            label = { Text("iFood Merchant ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = ifoodToken,
                            onValueChange = { ifoodToken = it },
                            label = { Text("iFood Bearer Token") },
                            singleLine = true,
                            visualTransformation = if (showIfoodToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showIfoodToken = !showIfoodToken }) {
                                    Icon(
                                        if (showIfoodToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Mostrar token"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("ifood_token_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))

                    // 99Food Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("99Food", Food99Amber.copy(alpha = 0.22f), Color(0xFF92400E))
                            Text(integrations?.food99StatusEnum?.label ?: IntegrationStatus.DISCONNECTED.label, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = food99Enabled, onCheckedChange = { food99Enabled = it })
                    }
                    if (food99Enabled) {
                        OutlinedTextField(
                            value = food99AppId,
                            onValueChange = { food99AppId = it },
                            label = { Text("99Food App ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = food99StoreId,
                            onValueChange = { food99StoreId = it },
                            label = { Text("99Food Store ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = food99Token,
                            onValueChange = { food99Token = it },
                            label = { Text("99Food Access Token") },
                            singleLine = true,
                            visualTransformation = if (showFood99Token) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showFood99Token = !showFood99Token }) {
                                    Icon(
                                        if (showFood99Token) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Mostrar token"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("food99_token_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    apiTestStatus?.let { msg ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onSaveIntegrations(
                                    ifoodEnabled, ifoodClientId, ifoodToken, ifoodMerchantId,
                                    food99Enabled, food99AppId, food99Token, food99StoreId, false
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Salvar") }
                        Button(
                            onClick = {
                                onSaveIntegrations(
                                    ifoodEnabled, ifoodClientId, ifoodToken, ifoodMerchantId,
                                    food99Enabled, food99AppId, food99Token, food99StoreId, true
                                )
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = AiIndigo),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.3f).height(48.dp).testTag("test_apis_button")
                        ) { Text("Testar e Salvar") }
                    }
                }
            }
        }

        // 4. Subscription / Billing Overview
        if (store != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = EmeraldSuccess)
                                Spacer(Modifier.width(8.dp))
                                Text("Minha mensalidade", style = MaterialTheme.typography.titleLarge)
                            }
                            SubscriptionStatusPill(store.statusEnum)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${store.planName} • ${formatBrl(store.monthlyFeeCents)}/mês • Vence dia ${store.dueDay}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (payments.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            payments.take(3).forEach { pay ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${pay.referenceMonth} • ${formatBrl(pay.amountCents)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    PaymentStatusPill(pay.statusEnum)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("merchant_sign_out_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sair da conta")
            }
        }
    }
}
