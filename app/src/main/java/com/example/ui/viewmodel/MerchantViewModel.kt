package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Courier
import com.example.data.model.CourierStatus
import com.example.data.model.IntegrationStatus
import com.example.data.model.Order
import com.example.data.model.OrderChannel
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.Store
import com.example.data.model.StoreIntegrations
import com.example.data.model.SubscriptionPayment
import com.example.data.model.UiState
import com.example.data.model.WebPortalConfig
import com.example.data.model.waitingQueueFifo
import com.example.data.repository.AddressGeocoder
import com.example.data.repository.AiAutomationService
import com.example.data.repository.DeliveryPlatformApiClient
import com.example.data.repository.GeoCoords
import com.example.data.repository.PairedPrinter
import com.example.data.repository.RotaIaRepository
import com.example.data.repository.ThermalPrinterManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MerchantBannerMessage(
    val text: String,
    val isError: Boolean = false
)

sealed interface CopilotState {
    data object Idle : CopilotState
    data object Loading : CopilotState
    data class Streaming(val text: String) : CopilotState
    data class Success(val text: String) : CopilotState
    data class Error(val message: String) : CopilotState
}

class MerchantViewModel(
    private val repository: RotaIaRepository,
    private val aiService: AiAutomationService,
    private val printerManager: ThermalPrinterManager,
    private val apiClient: DeliveryPlatformApiClient,
    private val geocoder: AddressGeocoder,
    val storeId: String
) : ViewModel() {

    private fun unwrapError(
        error: Throwable,
        tag: String,
        fallback: String
    ): UiState.Error {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w(tag, fallback, root)
        return UiState.Error(root.localizedMessage ?: fallback)
    }

    val storeState: StateFlow<UiState<Store?>> = repository.observeStore(storeId)
        .map<Store?, UiState<Store?>> { store ->
            resolveStoreLocationIfNeeded(store?.address.orEmpty())
            UiState.Success(store)
        }
        .catch { emit(unwrapError(it, TAG, "Erro ao carregar loja")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val ordersState: StateFlow<UiState<List<Order>>> = repository.observeStoreOrders(storeId)
        .map<List<Order>, UiState<List<Order>>> { list ->
            autoPrintIncomingOrdersIfNeeded(list)
            UiState.Success(list)
        }
        .catch { emit(unwrapError(it, TAG, "Erro ao carregar pedidos")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val couriersState: StateFlow<UiState<List<Courier>>> = repository.observeCouriers(storeId)
        .map<List<Courier>, UiState<List<Courier>>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, TAG, "Erro ao carregar motoboys")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val integrationsState: StateFlow<UiState<StoreIntegrations?>> = repository.observeIntegrations(storeId)
        .map<StoreIntegrations?, UiState<StoreIntegrations?>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, TAG, "Erro ao carregar integrações")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val paymentsState: StateFlow<UiState<List<SubscriptionPayment>>> = repository.observeStorePayments(storeId)
        .map<List<SubscriptionPayment>, UiState<List<SubscriptionPayment>>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, TAG, "Erro ao carregar mensalidades")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val webPortalConfig: StateFlow<WebPortalConfig?> = repository.observeWebPortalConfig()
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _storeLocation = MutableStateFlow<GeoCoords?>(null)
    val storeLocation: StateFlow<GeoCoords?> = _storeLocation.asStateFlow()

    private var lastGeocodedStoreAddress: String = ""

    private val _banner = MutableStateFlow<MerchantBannerMessage?>(null)
    val banner: StateFlow<MerchantBannerMessage?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _pairedPrinters = MutableStateFlow<List<PairedPrinter>>(emptyList())
    val pairedPrinters: StateFlow<List<PairedPrinter>> = _pairedPrinters.asStateFlow()

    private val _receiptPreviewOrder = MutableStateFlow<Order?>(null)
    val receiptPreviewOrder: StateFlow<Order?> = _receiptPreviewOrder.asStateFlow()

    private val _copilotState = MutableStateFlow<CopilotState>(CopilotState.Idle)
    val copilotState: StateFlow<CopilotState> = _copilotState.asStateFlow()

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    // Track already auto-printed order IDs during this session to prevent duplicate printing
    private val autoPrintedIds = mutableSetOf<String>()

    fun clearBanner() {
        _banner.value = null
    }

    fun showInfoBanner(text: String) {
        _banner.value = MerchantBannerMessage(text)
    }

    fun openReceiptPreview(order: Order) {
        _receiptPreviewOrder.value = order
    }

    fun closeReceiptPreview() {
        _receiptPreviewOrder.value = null
    }

    fun buildReceiptText(order: Order): String {
        val store = (storeState.value as? UiState.Success)?.data
        return printerManager.formatReceiptText(
            storeName = store?.name ?: "RotaIA Loja",
            order = order,
            widthMm = (store?.paperWidthMm ?: 80L).toInt()
        )
    }

    private fun autoPrintIncomingOrdersIfNeeded(orders: List<Order>) {
        val store = (storeState.value as? UiState.Success)?.data ?: return
        if (!store.autoPrintEnabled) return
        val pending = orders.filter {
            !it.printed &&
                it.statusEnum == OrderStatus.NEW &&
                it.id.isNotBlank() &&
                !autoPrintedIds.contains(it.id)
        }
        if (pending.isEmpty()) return

        pending.forEach { order ->
            autoPrintedIds.add(order.id)
            viewModelScope.launch {
                val width = store.paperWidthMm.toInt()
                if (store.printerAddress.isNotBlank()) {
                    val res = printerManager.printViaBluetooth(
                        printerAddress = store.printerAddress,
                        storeName = store.name,
                        order = order,
                        paperWidthMm = width
                    )
                    if (res.isSuccess) {
                        repository.markOrderPrinted(storeId, order.id)
                        _banner.value = MerchantBannerMessage("Comanda ${order.orderNumber} impressa automaticamente!")
                    } else {
                        _receiptPreviewOrder.value = order
                        _banner.value = MerchantBannerMessage(
                            "Novo pedido ${order.orderNumber}: falha na impressora Bluetooth. Comanda aberta para impressão.",
                            isError = true
                        )
                    }
                } else {
                    // Mark printed in cloud only when user prints, or open preview automatically!
                    _receiptPreviewOrder.value = order
                    _banner.value = MerchantBannerMessage(
                        "Novo pedido ${order.orderNumber}! Vincule uma impressora Bluetooth ou imprima a comanda."
                    )
                }
            }
        }
    }

    private fun resolveStoreLocationIfNeeded(address: String) {
        val clean = address.trim()
        if (clean.length < 5 || clean == lastGeocodedStoreAddress) return
        lastGeocodedStoreAddress = clean
        viewModelScope.launch {
            val coords = geocoder.geocodeAddress(clean)
            if (coords != null) {
                _storeLocation.value = coords
            }
        }
    }

    fun createNewOrder(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val existingCount = ((ordersState.value as? UiState.Success)?.data?.size ?: 0)
            val orderNum = "#${1041 + existingCount}"
            val storeAddress = (storeState.value as? UiState.Success)?.data?.address.orEmpty()
            val resolvedCoords = geocoder.geocodeAddress(
                address = deliveryAddress,
                neighborhood = neighborhood,
                cityHint = storeAddress
            )
            val fallbackCoords = _storeLocation.value ?: GeoCoords(-23.5505, -46.6333)
            val finalCoords = resolvedCoords ?: fallbackCoords

            val result = repository.createOrder(
                storeId = storeId,
                orderNumber = orderNum,
                channel = channel,
                customerName = customerName,
                customerPhone = customerPhone,
                deliveryAddress = deliveryAddress,
                neighborhood = neighborhood,
                destLat = finalCoords.lat,
                destLng = finalCoords.lng,
                itemsSummary = itemsSummary,
                totalCents = totalCents,
                deliveryFeeCents = deliveryFeeCents,
                paymentMethod = paymentMethod,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess { created ->
                _banner.value = MerchantBannerMessage(
                    if (resolvedCoords != null) {
                        "Pedido ${created.orderNumber} localizado no mapa! Analisando com IA..."
                    } else {
                        "Pedido ${created.orderNumber} criado (endereço aproximado — confira rua e cidade)."
                    }
                )
                runAiTriageForOrder(created)
            }.onFailure { err ->
                _banner.value = MerchantBannerMessage(err.localizedMessage ?: "Erro ao criar pedido.", true)
            }
        }
    }

    fun runAiTriageForOrder(order: Order) {
        viewModelScope.launch {
            aiService.triageOrder(order)
                .onSuccess { triage ->
                    val aiText = "${triage.prepMinutes} min • ${triage.kitchenTip}"
                    repository.updateOrderAiTriage(
                        storeId = storeId,
                        orderId = order.id,
                        priorityScore = triage.priorityScore.toLong(),
                        aiNote = aiText
                    )
                    _banner.value = MerchantBannerMessage("IA classificou ${order.orderNumber}: prioridade ${triage.priorityScore}/100.")
                }
                .onFailure { err ->
                    _banner.value = MerchantBannerMessage(
                        "IA indisponível: ${err.localizedMessage ?: "verifique sua conexão."}",
                        isError = true
                    )
                }
        }
    }

    fun advanceOrderStatus(order: Order, nextStatus: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(storeId, order.id, nextStatus)
                .onSuccess {
                    _banner.value = MerchantBannerMessage("Pedido ${order.orderNumber} atualizado para ${nextStatus.label}.")
                }
                .onFailure { err ->
                    _banner.value = MerchantBannerMessage(err.localizedMessage ?: "Erro ao atualizar pedido.", true)
                }
        }
    }

    fun assignCourier(
        order: Order,
        courier: Courier,
        queuePosition: Int? = null,
        aiNote: String? = null
    ) {
        val note = aiNote ?: if (queuePosition != null) {
            "Despachado pela ordem de chegada (${queuePosition}º da fila: ${courier.displayName})."
        } else {
            "Despachado manualmente para ${courier.displayName}."
        }
        viewModelScope.launch {
            repository.dispatchOrderToCourier(
                storeId = storeId,
                orderId = order.id,
                courierUid = courier.courierUid,
                courierName = courier.displayName,
                aiNote = note
            ).onSuccess {
                val posSuffix = if (queuePosition != null) " (${queuePosition}º da fila)" else ""
                _banner.value = MerchantBannerMessage("${courier.displayName}$posSuffix despachado para ${order.orderNumber}!")
            }.onFailure { err ->
                _banner.value = MerchantBannerMessage(err.localizedMessage ?: "Erro ao despachar motoboy.", true)
            }
        }
    }

    fun smartAutoDispatch(order: Order) {
        val couriers = (couriersState.value as? UiState.Success)?.data.orEmpty()
        if (couriers.isEmpty()) {
            _banner.value = MerchantBannerMessage("Nenhum motoboy afiliado ainda. Compartilhe o código da loja!", true)
            return
        }
        val queue = couriers.waitingQueueFifo()
        if (queue.isNotEmpty()) {
            val first = queue.first()
            assignCourier(order = order, courier = first, queuePosition = 1)
            return
        }
        val fallback = couriers
            .filter { it.statusEnum == CourierStatus.AVAILABLE }
            .minByOrNull { it.completedDeliveries }
            ?: couriers.minByOrNull { it.completedDeliveries }
            ?: return
        assignCourier(
            order = order,
            courier = fallback,
            queuePosition = null,
            aiNote = "Nenhum motoboy na fila de espera; despachado manualmente para ${fallback.displayName}."
        )
    }

    fun printOrderManual(order: Order, useSystemSpooler: Boolean = false) {
        val store = (storeState.value as? UiState.Success)?.data
        val storeName = store?.name ?: "RotaIA Loja"
        val width = (store?.paperWidthMm ?: 80L).toInt()
        viewModelScope.launch {
            if (!useSystemSpooler && !store?.printerAddress.isNullOrBlank()) {
                _isBusy.value = true
                val res = printerManager.printViaBluetooth(
                    printerAddress = store!!.printerAddress,
                    storeName = storeName,
                    order = order,
                    paperWidthMm = width
                )
                _isBusy.value = false
                if (res.isSuccess) {
                    repository.markOrderPrinted(storeId, order.id)
                    _banner.value = MerchantBannerMessage("Comanda ${order.orderNumber} enviada para ${store.printerName}!")
                } else {
                    _banner.value = MerchantBannerMessage(
                        res.exceptionOrNull()?.localizedMessage ?: "Falha na impressora Bluetooth.",
                        isError = true
                    )
                }
            } else {
                printerManager.printViaSystemSpooler(storeName, order, width)
                repository.markOrderPrinted(storeId, order.id)
                _banner.value = MerchantBannerMessage("Comanda ${order.orderNumber} enviada para impressão do sistema.")
            }
        }
    }

    fun refreshPairedPrinters() {
        printerManager.listPairedPrinters()
            .onSuccess { list ->
                _pairedPrinters.value = list
                if (list.isEmpty()) {
                    _banner.value = MerchantBannerMessage("Nenhuma impressora Bluetooth pareada encontrada nas configurações do Android.")
                }
            }
            .onFailure { err ->
                _banner.value = MerchantBannerMessage(err.localizedMessage ?: "Erro ao listar Bluetooth.", true)
            }
    }

    fun savePrinterSettings(
        autoPrintEnabled: Boolean,
        printerName: String,
        printerAddress: String,
        paperWidthMm: Long
    ) {
        viewModelScope.launch {
            repository.updateStorePrinterConfig(storeId, autoPrintEnabled, printerName, printerAddress, paperWidthMm)
                .onSuccess {
                    _banner.value = MerchantBannerMessage("Configuração de comanda e impressora salva!")
                }
                .onFailure { err ->
                    _banner.value = MerchantBannerMessage(err.localizedMessage ?: "Erro ao salvar impressora.", true)
                }
        }
    }

    fun saveAndTestIntegrations(
        ifoodEnabled: Boolean,
        ifoodClientId: String,
        ifoodToken: String,
        ifoodMerchantId: String,
        food99Enabled: Boolean,
        food99AppId: String,
        food99Token: String,
        food99StoreId: String,
        testNow: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _apiTestStatus.value = null
            var ifoodStatus = if (ifoodEnabled && ifoodToken.isNotBlank()) IntegrationStatus.CONNECTED else IntegrationStatus.DISCONNECTED
            var food99Status = if (food99Enabled && food99Token.isNotBlank()) IntegrationStatus.CONNECTED else IntegrationStatus.DISCONNECTED
            val messages = mutableListOf<String>()

            if (testNow && ifoodEnabled) {
                val check = apiClient.verifyIfoodToken(ifoodMerchantId, ifoodToken)
                ifoodStatus = if (check.reachable) IntegrationStatus.CONNECTED else IntegrationStatus.ERROR
                messages.add(check.message)
            }
            if (testNow && food99Enabled) {
                val check = apiClient.verifyFood99Token(food99StoreId, food99Token)
                food99Status = if (check.reachable) IntegrationStatus.CONNECTED else IntegrationStatus.ERROR
                messages.add(check.message)
            }

            repository.saveIntegrations(
                storeId = storeId,
                ifoodEnabled = ifoodEnabled,
                ifoodClientId = ifoodClientId,
                ifoodToken = ifoodToken,
                ifoodMerchantId = ifoodMerchantId,
                ifoodStatus = ifoodStatus,
                food99Enabled = food99Enabled,
                food99AppId = food99AppId,
                food99Token = food99Token,
                food99StoreId = food99StoreId,
                food99Status = food99Status
            ).onSuccess {
                val feedback = if (messages.isNotEmpty()) messages.joinToString("\n") else "Tokens iFood e 99Food salvos com segurança."
                _apiTestStatus.value = feedback
                _banner.value = MerchantBannerMessage(if (testNow) "Verificação de APIs concluída." else "Credenciais salvas!")
            }.onFailure { err ->
                _banner.value = MerchantBannerMessage(err.localizedMessage ?: "Erro ao salvar integrações.", true)
            }
            _isBusy.value = false
        }
    }

    fun askCopilot(question: String) {
        val clean = question.trim()
        if (clean.isBlank()) return
        val storeName = (storeState.value as? UiState.Success)?.data?.name ?: "Minha Loja"
        val orders = (ordersState.value as? UiState.Success)?.data.orEmpty()
        val courierCount = (couriersState.value as? UiState.Success)?.data?.size ?: 0
        viewModelScope.launch {
            _copilotState.value = CopilotState.Loading
            try {
                var last = ""
                aiService.streamMerchantCopilot(clean, storeName, orders, courierCount)
                    .collect { partial ->
                        last = partial
                        _copilotState.value = CopilotState.Streaming(partial)
                    }
                if (last.isNotBlank()) {
                    _copilotState.value = CopilotState.Success(last)
                } else {
                    _copilotState.value = CopilotState.Error("A IA não retornou resposta.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Copilot error", e)
                _copilotState.value = CopilotState.Error(e.localizedMessage ?: "Falha ao consultar Copiloto IA.")
            }
        }
    }

    fun supportsRuntimeBluetooth(): Boolean = printerManager.supportsRuntimeBluetoothConnect()

    private companion object {
        const val TAG = "MerchantVM"
    }
}
