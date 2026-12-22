package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.currentYearMonth
import com.example.core.shiftYearMonth
import com.example.core.todayBr
import com.example.data.model.PaymentStatus
import com.example.data.model.Store
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UiState
import com.example.data.model.WebPortalConfig
import com.example.data.repository.RotaIaRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SuperAdminViewModel(
    private val repository: RotaIaRepository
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

    val storesState: StateFlow<UiState<List<Store>>> = repository.observeAllStoresForSuperAdmin()
        .map<List<Store>, UiState<List<Store>>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, "Erro ao listar lojistas")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val webPortalConfig: StateFlow<WebPortalConfig?> = repository.observeWebPortalConfig()
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _selectedMonth = MutableStateFlow(currentYearMonth())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    val monthPayments: StateFlow<Map<String, SubscriptionPayment>> = combine(
        storesState,
        _selectedMonth
    ) { state, month ->
        val storeIds = (state as? UiState.Success)?.data?.map { it.id }.orEmpty()
        storeIds to month
    }.flatMapLatest { (storeIds, month) ->
        if (storeIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            val flows = storeIds.map { storeId ->
                repository.observeStorePaymentForMonth(storeId, month)
                    .map { payment -> storeId to payment }
            }
            combine(flows) { entries ->
                entries.mapNotNull { (storeId, payment) ->
                    payment?.let { storeId to it }
                }.toMap()
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    private val _selectedStoreId = MutableStateFlow<String?>(null)
    val selectedStoreId: StateFlow<String?> = _selectedStoreId.asStateFlow()

    val selectedStorePayments: StateFlow<UiState<List<SubscriptionPayment>>> = _selectedStoreId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf<UiState<List<SubscriptionPayment>>>(UiState.Success(emptyList()))
            else repository.observeStorePayments(id)
                .map<List<SubscriptionPayment>, UiState<List<SubscriptionPayment>>> { UiState.Success(it) }
                .catch { emit(unwrapError(it, "Erro ao carregar mensalidades")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun selectStore(storeId: String) {
        _selectedStoreId.value = storeId
    }

    fun selectPreviousMonth() {
        _selectedMonth.value = shiftYearMonth(_selectedMonth.value, -1)
    }

    fun selectNextMonth() {
        _selectedMonth.value = shiftYearMonth(_selectedMonth.value, 1)
    }

    fun clearMessage() {
        _message.value = null
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun saveWebPortalConfig(url: String, label: String) {
        viewModelScope.launch {
            repository.saveWebPortalConfig(url, label)
                .onSuccess {
                    _message.value = if (url.trim().isEmpty()) {
                        "Link de acesso pelo computador removido."
                    } else {
                        "Link salvo e liberado para todos os lojistas!"
                    }
                }
                .onFailure {
                    _message.value = it.localizedMessage ?: "Erro ao salvar link."
                }
        }
    }

    fun quickToggleSuspend(store: Store) {
        val nextStatus = if (store.statusEnum == SubscriptionStatus.SUSPENDED) {
            SubscriptionStatus.ACTIVE
        } else {
            SubscriptionStatus.SUSPENDED
        }
        updateSubscription(
            store = store,
            status = nextStatus,
            planName = store.planName,
            monthlyFeeCents = store.monthlyFeeCents,
            dueDay = store.dueDay
        )
    }

    fun updateSubscription(
        store: Store,
        status: SubscriptionStatus,
        planName: String,
        monthlyFeeCents: Long,
        dueDay: Long
    ) {
        viewModelScope.launch {
            repository.updateStoreSubscription(store.id, status, planName, monthlyFeeCents, dueDay)
                .onSuccess { _message.value = "Assinatura de ${store.name} atualizada para ${status.label}." }
                .onFailure { _message.value = it.localizedMessage ?: "Erro ao atualizar assinatura." }
        }
    }

    fun registerPayment(
        store: Store,
        referenceMonth: String = _selectedMonth.value,
        status: PaymentStatus,
        amountCents: Long = store.monthlyFeeCents,
        notes: String = ""
    ) {
        viewModelScope.launch {
            val dueStr = "${referenceMonth}-${store.dueDay.toString().padStart(2, '0')}"
            val paidLabel = if (status == PaymentStatus.PAID) todayBr() else ""
            repository.upsertMonthlyPayment(
                storeId = store.id,
                referenceMonth = referenceMonth,
                amountCents = amountCents,
                status = status,
                dueDate = dueStr,
                paidAtLabel = paidLabel,
                notes = notes
            ).onSuccess {
                if (status == PaymentStatus.PAID) {
                    repository.updateStoreSubscription(
                        store.id,
                        SubscriptionStatus.ACTIVE,
                        store.planName,
                        store.monthlyFeeCents,
                        store.dueDay
                    )
                } else if (status == PaymentStatus.OVERDUE) {
                    repository.updateStoreSubscription(
                        store.id,
                        SubscriptionStatus.PAST_DUE,
                        store.planName,
                        store.monthlyFeeCents,
                        store.dueDay
                    )
                }
                _message.value = "Mensalidade $referenceMonth de ${store.name} marcada como ${status.label}."
            }.onFailure {
                _message.value = it.localizedMessage ?: "Erro ao registrar mensalidade."
            }
        }
    }

    private companion object {
        const val TAG = "SuperAdminVM"
    }
}
