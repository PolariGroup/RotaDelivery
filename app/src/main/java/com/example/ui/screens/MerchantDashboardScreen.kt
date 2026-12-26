package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Order
import com.example.data.model.UiState
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.theme.CoralPrimary
import com.example.ui.viewmodel.MerchantViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantDashboardScreen(
    viewModel: MerchantViewModel,
    onOpenSuperAdmin: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val storeState by viewModel.storeState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val couriersState by viewModel.couriersState.collectAsStateWithLifecycle()
    val integrationsState by viewModel.integrationsState.collectAsStateWithLifecycle()
    val paymentsState by viewModel.paymentsState.collectAsStateWithLifecycle()
    val webPortalConfig by viewModel.webPortalConfig.collectAsStateWithLifecycle()
    val storeLocation by viewModel.storeLocation.collectAsStateWithLifecycle()
    val pairedPrinters by viewModel.pairedPrinters.collectAsStateWithLifecycle()
    val receiptPreview by viewModel.receiptPreviewOrder.collectAsStateWithLifecycle()
    val copilotState by viewModel.copilotState.collectAsStateWithLifecycle()
    val apiTestStatus by viewModel.apiTestStatus.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewOrderDialog by remember { mutableStateOf(false) }
    var dispatchTargetOrder by remember { mutableStateOf<Order?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it.text)
            viewModel.clearBanner()
        }
    }

    val store = (storeState as? UiState.Success)?.data
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val couriers = (couriersState as? UiState.Success)?.data.orEmpty()
    val integrations = (integrationsState as? UiState.Success)?.data
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()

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
                            text = store?.name ?: "RotaIA Lojista",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (!store?.storeCode.isNullOrBlank()) "Código: ${store?.storeCode}" else "Carregando loja...",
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
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { showNewOrderDialog = true },
                    containerColor = CoralPrimary,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Novo pedido") },
                    modifier = Modifier.testTag("fab_new_order")
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(if (selectedTab == 0) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong, contentDescription = "Pedidos") },
                    label = { Text("Pedidos") },
                    modifier = Modifier.testTag("merchant_tab_orders")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(if (selectedTab == 1) Icons.Rounded.Map else Icons.Outlined.Map, contentDescription = "Mapa") },
                    label = { Text("Mapa") },
                    modifier = Modifier.testTag("merchant_tab_map")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(if (selectedTab == 2) Icons.Rounded.Groups else Icons.Outlined.Groups, contentDescription = "Equipe") },
                    label = { Text("Equipe") },
                    modifier = Modifier.testTag("merchant_tab_team")
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(if (selectedTab == 3) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard, contentDescription = "Painel") },
                    label = { Text("Painel") },
                    modifier = Modifier.testTag("merchant_tab_admin")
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
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CoralPrimary)
                    }
                }
                is UiState.Error -> {
                    val err = (ordersState as UiState.Error).message
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(err, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    when (selectedTab) {
                        0 -> MerchantOrdersTab(
                            store = store,
                            orders = orders,
                            couriers = couriers,
                            onAdvanceStatus = viewModel::advanceOrderStatus,
                            onAutoDispatch = { order -> dispatchTargetOrder = order },
                            onRunAiTriage = viewModel::runAiTriageForOrder,
                            onOpenReceipt = viewModel::openReceiptPreview
                        )
                        1 -> MerchantMapTab(
                            storeName = store?.name ?: "Minha Loja",
                            storeLat = storeLocation?.lat,
                            storeLng = storeLocation?.lng,
                            orders = orders,
                            couriers = couriers,
                            onAutoDispatch = { order -> dispatchTargetOrder = order },
                            onOpenReceipt = viewModel::openReceiptPreview
                        )
                        2 -> MerchantTeamTab(
                            store = store,
                            couriers = couriers,
                            onCopiedMessage = { /* Feedback via clipboard */ }
                        )
                        3 -> MerchantAdminTab(
                            store = store,
                            integrations = integrations,
                            payments = payments,
                            webPortalConfig = webPortalConfig,
                            pairedPrinters = pairedPrinters,
                            supportsRuntimeBluetooth = viewModel.supportsRuntimeBluetooth(),
                            copilotState = copilotState,
                            apiTestStatus = apiTestStatus,
                            isBusy = isBusy,
                            onRefreshPrinters = viewModel::refreshPairedPrinters,
                            onSavePrinter = viewModel::savePrinterSettings,
                            onSaveIntegrations = viewModel::saveAndTestIntegrations,
                            onAskCopilot = viewModel::askCopilot,
                            onPortalLinkCopied = { viewModel.showInfoBanner("Link copiado! Cole no navegador do computador.") },
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }

    if (showNewOrderDialog) {
        NewOrderDialog(
            isBusy = isBusy,
            onDismiss = { showNewOrderDialog = false },
            onSubmit = { ch, cust, phone, addr, neigh, items, total, fee, pay, notes ->
                viewModel.createNewOrder(ch, cust, phone, addr, neigh, items, total, fee, pay, notes)
                showNewOrderDialog = false
            }
        )
    }

    receiptPreview?.let { order ->
        ReceiptPreviewDialog(
            order = order,
            receiptText = viewModel.buildReceiptText(order),
            printerLinkedName = store?.printerName.orEmpty(),
            onPrintBluetooth = {
                viewModel.printOrderManual(order, useSystemSpooler = false)
                viewModel.closeReceiptPreview()
            },
            onPrintSystem = {
                viewModel.printOrderManual(order, useSystemSpooler = true)
                viewModel.closeReceiptPreview()
            },
            onDismiss = viewModel::closeReceiptPreview
        )
    }

    dispatchTargetOrder?.let { order ->
        DispatchOrderDialog(
            order = order,
            couriers = couriers,
            onDismiss = { dispatchTargetOrder = null },
            onDispatch = { courier, queuePos ->
                viewModel.assignCourier(order = order, courier = courier, queuePosition = queuePos)
                dispatchTargetOrder = null
            }
        )
    }
}
