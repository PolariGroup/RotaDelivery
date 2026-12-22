package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Courier
import com.example.data.model.CourierStatus
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.UiState
import com.example.data.repository.AiAutomationService
import com.example.data.repository.AiRoutePlan
import com.example.data.repository.RotaIaRepository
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

class CourierViewModel(
    private val repository: RotaIaRepository,
    private val aiService: AiAutomationService,
    val storeId: String,
    val courierUid: String
) : ViewModel() {

    private fun unwrapError(error: Throwable, fallback: String): UiState.Error {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w(TAG, fallback, root)
        return UiState.Error(root.localizedMessage ?: fallback)
    }

    val courierState: StateFlow<UiState<Courier?>> =
        repository.observeCourierSelf(storeId, courierUid)
            .map<Courier?, UiState<Courier?>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "Erro ao carregar perfil do motoboy")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val ordersState: StateFlow<UiState<List<Order>>> =
        repository.observeCourierOrders(storeId, courierUid)
            .map<List<Order>, UiState<List<Order>>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "Erro ao carregar rotas atribuídas")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _routePlan = MutableStateFlow<AiRoutePlan?>(null)
    val routePlan: StateFlow<AiRoutePlan?> = _routePlan.asStateFlow()

    private val _isOptimizing = MutableStateFlow(false)
    val isOptimizing: StateFlow<Boolean> = _isOptimizing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun setAvailability(status: CourierStatus) {
        viewModelScope.launch {
            repository.updateCourierStatus(storeId, courierUid, status)
                .onSuccess { _message.value = "Status alterado para ${status.label}." }
                .onFailure { _message.value = it.localizedMessage ?: "Erro ao atualizar status." }
        }
    }

    fun startRoute(order: Order) {
        viewModelScope.launch {
            repository.updateOrderStatus(storeId, order.id, OrderStatus.OUT_FOR_DELIVERY)
                .onSuccess {
                    repository.updateCourierStatus(storeId, courierUid, CourierStatus.ON_DELIVERY)
                    _message.value = "Rota iniciada para pedido ${order.orderNumber}!"
                }
                .onFailure { _message.value = it.localizedMessage ?: "Erro ao iniciar rota." }
        }
    }

    fun finishDelivery(order: Order) {
        viewModelScope.launch {
            repository.completeCourierDelivery(storeId, order.id, courierUid)
                .onSuccess { _message.value = "Entrega ${order.orderNumber} finalizada! Bom trabalho." }
                .onFailure { _message.value = it.localizedMessage ?: "Erro ao finalizar entrega." }
        }
    }

    fun optimizeActiveRoutesWithAi() {
        val activeOrders = (ordersState.value as? UiState.Success)?.data
            ?.filter { it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.CANCELLED }
            .orEmpty()
        if (activeOrders.isEmpty()) {
            _message.value = "Nenhuma entrega ativa para otimizar no momento."
            return
        }
        viewModelScope.launch {
            _isOptimizing.value = true
            aiService.optimizeRoutes(activeOrders)
                .onSuccess { plan ->
                    _routePlan.value = plan
                    _message.value = "Sequência de rotas otimizada pela IA!"
                }
                .onFailure { err ->
                    _message.value = "IA indisponível: ${err.localizedMessage ?: "tente novamente."}"
                }
            _isOptimizing.value = false
        }
    }

    private companion object {
        const val TAG = "CourierVM"
    }
}
