package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.formatBrl
import com.example.core.formatYearMonthLabel
import com.example.data.model.PaymentStatus
import com.example.data.model.Store
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UiState
import com.example.data.model.WebPortalConfig
import com.example.ui.components.MetricCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.components.SubscriptionStatusPill
import com.example.ui.components.WebPortalAccessCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.SuperAdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    viewModel: SuperAdminViewModel,
    ownerEmail: String = "",
    switchToRoleLabel: String? = null,
    onSwitchToRole: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val storesState by viewModel.storesState.collectAsStateWithLifecycle()
    val webPortalConfig by viewModel.webPortalConfig.collectAsStateWithLifecycle()
    val paymentsState by viewModel.selectedStorePayments.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val monthPayments by viewModel.monthPayments.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<SubscriptionStatus?>(null) }
    var editingStore by remember { mutableStateOf<Store?>(null) }
    var paymentDialogStore by remember { mutableStateOf<Store?>(null) }
    var showPortalLinkDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val stores = (storesState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()

    val openPhoneDialer: (String) -> Unit = { phone ->
        val digits = phone.filter { it.isDigit() || it == '+' }
        if (digits.isNotBlank()) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
            runCatching { context.startActivity(intent) }
        }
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
                            text = "Super Dono • RotaIA",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = ownerEmail.ifBlank { "Gestão de lojistas e mensalidades" },
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (onSwitchToRole != null && !switchToRoleLabel.isNullOrBlank()) {
                        FilledTonalButton(
                            onClick = onSwitchToRole,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("switch_to_store_button")
                        ) {
                            Icon(
                                Icons.Rounded.Storefront,
                                contentDescription = switchToRoleLabel,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(switchToRoleLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("admin_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sair")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(if (selectedTab == 0) Icons.Rounded.Storefront else Icons.Outlined.Storefront, contentDescription = "Lojistas") },
                    label = { Text("Lojistas") },
                    modifier = Modifier.testTag("admin_tab_stores")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(if (selectedTab == 1) Icons.Rounded.CreditCard else Icons.Outlined.CreditCard, contentDescription = "Pagamentos") },
                    label = { Text("Pagamentos") },
                    modifier = Modifier.testTag("admin_tab_billing")
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (storesState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CoralPrimary)
                }
                is UiState.Error -> Box(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text((storesState as UiState.Error).message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    if (selectedTab == 0) {
                        SuperAdminMerchantsTab(
                            stores = stores,
                            webPortalConfig = webPortalConfig,
                            onEditPortalLink = { showPortalLinkDialog = true },
                            onPortalLinkCopied = { viewModel.showMessage("Link copiado!") },
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            statusFilter = statusFilter,
                            onFilterChange = { statusFilter = it },
                            onEditStore = { store ->
                                viewModel.selectStore(store.id)
                                editingStore = store
                            },
                            onToggleSuspend = viewModel::quickToggleSuspend,
                            onCallStore = openPhoneDialer
                        )
                    } else {
                        SuperAdminBillingTab(
                            stores = stores,
                            selectedMonth = selectedMonth,
                            monthPayments = monthPayments,
                            onPreviousMonth = viewModel::selectPreviousMonth,
                            onNextMonth = viewModel::selectNextMonth,
                            onQuickPayment = { store, status ->
                                viewModel.registerPayment(store, selectedMonth, status)
                            },
                            onOpenCustomPayment = { store -> paymentDialogStore = store }
                        )
                    }
                }
            }
        }
    }

    editingStore?.let { store ->
        EditStoreSubscriptionDialog(
            store = store,
            payments = payments,
            onDismiss = { editingStore = null },
            onSave = { status, planName, feeCents, dueDay ->
                viewModel.updateSubscription(store, status, planName, feeCents, dueDay)
                editingStore = null
            }
        )
    }

    paymentDialogStore?.let { store ->
        CustomPaymentDialog(
            store = store,
            referenceMonth = selectedMonth,
            existingPayment = monthPayments[store.id],
            onDismiss = { paymentDialogStore = null },
            onSave = { status, amountCents, notes ->
                viewModel.registerPayment(store, selectedMonth, status, amountCents, notes)
                paymentDialogStore = null
            }
        )
    }

    if (showPortalLinkDialog) {
        WebPortalLinkDialog(
            initialUrl = webPortalConfig?.url.orEmpty(),
            initialLabel = webPortalConfig?.label.orEmpty(),
            onDismiss = { showPortalLinkDialog = false },
            onSave = { url, label ->
                viewModel.saveWebPortalConfig(url, label)
                showPortalLinkDialog = false
            }
        )
    }
}

@Composable
private fun SuperAdminMerchantsTab(
    stores: List<Store>,
    webPortalConfig: WebPortalConfig?,
    onEditPortalLink: () -> Unit,
    onPortalLinkCopied: () -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    statusFilter: SubscriptionStatus?,
    onFilterChange: (SubscriptionStatus?) -> Unit,
    onEditStore: (Store) -> Unit,
    onToggleSuspend: (Store) -> Unit,
    onCallStore: (String) -> Unit
) {
    val pendingCount = stores.count {
        it.statusEnum == SubscriptionStatus.PAST_DUE || it.statusEnum == SubscriptionStatus.SUSPENDED
    }
    val mrrCents = stores
        .filter { it.statusEnum == SubscriptionStatus.ACTIVE || it.statusEnum == SubscriptionStatus.TRIAL }
        .sumOf { it.monthlyFeeCents }

    val filteredStores = remember(stores, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        stores.filter { store ->
            val matchesStatus = statusFilter == null || store.statusEnum == statusFilter
            val matchesQuery = q.isEmpty() ||
                store.name.lowercase().contains(q) ||
                store.storeCode.lowercase().contains(q) ||
                store.category.lowercase().contains(q)
            matchesStatus && matchesQuery
        }
    }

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
                MetricCard("Lojistas", stores.size.toString(), Icons.Rounded.Storefront, CoralPrimary, Modifier.weight(1f))
                MetricCard("MRR", formatBrl(mrrCents), Icons.Rounded.Payments, EmeraldSuccess, Modifier.weight(1.3f))
                MetricCard("Atrasos", pendingCount.toString(), Icons.Rounded.WarningAmber, AmberWarning, Modifier.weight(1f))
            }
        }

        item {
            WebPortalAccessCard(
                title = webPortalConfig?.label ?: "Painel Web do Lojista",
                url = webPortalConfig?.url.orEmpty(),
                emptyDescription = "Toque em Configurar para cadastrar o link HTTPS que os lojistas usarão para acessar pelo computador.",
                onCopied = onPortalLinkCopied,
                onEditClick = onEditPortalLink
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar loja, categoria ou código") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Buscar") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { onFilterChange(null) },
                    label = { Text("Todos (${stores.size})") }
                )
                SubscriptionStatus.entries.forEach { st ->
                    val count = stores.count { it.statusEnum == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { onFilterChange(st) },
                        label = { Text("${st.label} ($count)") }
                    )
                }
            }
        }

        if (filteredStores.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (stores.isEmpty()) {
                            "Nenhum lojista cadastrado ainda. Assim que novas lojas se cadastrarem, elas aparecerão aqui para gestão de planos e pagamentos."
                        } else {
                            "Nenhum lojista encontrado com esse filtro."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(filteredStores, key = { it.id }) { store ->
                MerchantAdminCard(
                    store = store,
                    onEdit = { onEditStore(store) },
                    onToggleSuspend = { onToggleSuspend(store) },
                    onCall = { onCallStore(store.phone) }
                )
            }
        }
    }
}

@Composable
private fun MerchantAdminCard(
    store: Store,
    onEdit: () -> Unit,
    onToggleSuspend: () -> Unit,
    onCall: () -> Unit
) {
    val isSuspended = store.statusEnum == SubscriptionStatus.SUSPENDED
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("admin_store_card_${store.storeCode}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(store.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${store.category} • Código ${store.storeCode}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SubscriptionStatusPill(store.statusEnum)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${store.planName} • Vence dia ${store.dueDay}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${formatBrl(store.monthlyFeeCents)}/mês",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CoralPrimary
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Plano")
                }
                OutlinedButton(
                    onClick = onToggleSuspend,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = if (isSuspended) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                        contentDescription = null,
                        tint = if (isSuspended) EmeraldSuccess else DangerRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSuspended) "Reativar" else "Suspender",
                        color = if (isSuspended) EmeraldSuccess else DangerRed
                    )
                }
                if (store.phone.isNotBlank()) {
                    IconButton(onClick = onCall) {
                        Icon(
                            Icons.Rounded.Call,
                            contentDescription = "Ligar para ${store.name}",
                            tint = CoralPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuperAdminBillingTab(
    stores: List<Store>,
    selectedMonth: String,
    monthPayments: Map<String, SubscriptionPayment>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onQuickPayment: (Store, PaymentStatus) -> Unit,
    onOpenCustomPayment: (Store) -> Unit
) {
    val monthLabel = remember(selectedMonth) { formatYearMonthLabel(selectedMonth) }
    val paidPayments = monthPayments.values.filter { it.statusEnum == PaymentStatus.PAID }
    val totalReceivedCents = paidPayments.sumOf { it.amountCents }
    val expectedTotalCents = stores.sumOf { monthPayments[it.id]?.amountCents ?: it.monthlyFeeCents }
    val overdueCount = monthPayments.values.count { it.statusEnum == PaymentStatus.OVERDUE }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPreviousMonth,
                        modifier = Modifier.testTag("billing_prev_month_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Mês anterior")
                    }
                    Text(
                        text = monthLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onNextMonth,
                        modifier = Modifier.testTag("billing_next_month_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Próximo mês")
                    }
                }
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.onBackground,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Recebido em $monthLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = CoralPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatBrl(totalReceivedCents),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${paidPayments.size} de ${stores.size} lojistas pagos • Previsto: ${formatBrl(expectedTotalCents)}" +
                            if (overdueCount > 0) " • $overdueCount em atraso" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }

        if (stores.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cadastre ou aguarde lojistas entrarem no app para controlar as mensalidades.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(stores, key = { it.id }) { store ->
                val payment = monthPayments[store.id]
                val amountCents = payment?.amountCents ?: store.monthlyFeeCents
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(store.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${formatBrl(amountCents)} • Vence dia ${store.dueDay}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (payment != null) {
                                PaymentStatusPill(payment.statusEnum)
                            } else {
                                StatusPill(
                                    label = "Em aberto",
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (payment != null && (payment.paidAtLabel.isNotBlank() || payment.notes.isNotBlank())) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = listOfNotNull(
                                    payment.paidAtLabel.takeIf { it.isNotBlank() }?.let { "Pago em $it" },
                                    payment.notes.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onQuickPayment(store, PaymentStatus.PAID) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) { Text("Pago", maxLines = 1) }
                            OutlinedButton(
                                onClick = { onQuickPayment(store, PaymentStatus.PENDING) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) { Text("Pendente", maxLines = 1) }
                            OutlinedButton(
                                onClick = { onQuickPayment(store, PaymentStatus.OVERDUE) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) { Text("Atraso", color = DangerRed, maxLines = 1) }
                        }
                        TextButton(
                            onClick = { onOpenCustomPayment(store) },
                            modifier = Modifier
                                .align(Alignment.End)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Editar valor / observação")
                        }
                    }
                }
            }
        }
    }
}
