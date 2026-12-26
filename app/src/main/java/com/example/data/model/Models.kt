package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val label: String) {
    MERCHANT("Lojista"),
    COURIER("Motoboy"),
    SUPER_ADMIN("Super Adm");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: MERCHANT
    }
}

enum class SubscriptionStatus(val label: String) {
    TRIAL("Período Teste"),
    ACTIVE("Em dia"),
    PAST_DUE("Pendente"),
    SUSPENDED("Suspensa");

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: TRIAL
    }
}

enum class IntegrationStatus(val label: String) {
    DISCONNECTED("Desconectado"),
    CONNECTED("Conectado"),
    ERROR("Erro");

    companion object {
        fun fromRaw(raw: String?): IntegrationStatus =
            entries.firstOrNull { it.name == raw } ?: DISCONNECTED
    }
}

enum class CourierStatus(val label: String) {
    AVAILABLE("Disponível"),
    ON_DELIVERY("Em entrega"),
    OFFLINE("Offline");

    companion object {
        fun fromRaw(raw: String?): CourierStatus =
            entries.firstOrNull { it.name == raw } ?: AVAILABLE
    }
}

enum class OrderChannel(val label: String) {
    DIRECT("Direto"),
    IFOOD("iFood"),
    FOOD99("99Food");

    companion object {
        fun fromRaw(raw: String?): OrderChannel =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class PaymentMethod(val label: String) {
    PIX("PIX"),
    CARD("Cartão"),
    CASH("Dinheiro"),
    ONLINE("Pago Online");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: PIX
    }
}

enum class OrderStatus(val label: String) {
    NEW("Novo"),
    PREPARING("Preparando"),
    READY("Pronto"),
    OUT_FOR_DELIVERY("Em rota"),
    DELIVERED("Entregue"),
    CANCELLED("Cancelado");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class PaymentStatus(val label: String) {
    PENDING("Pendente"),
    PAID("Pago"),
    OVERDUE("Atrasado");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = UserRole.MERCHANT.name,
    val storeId: String = "",
    val storeCode: String = "",
    val vehiclePlate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class StoreCodeDoc(
    @DocumentId val code: String = "",
    val storeId: String = "",
    val ownerId: String = "",
    val storeName: String = "",
    val category: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Store(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val category: String = "Restaurante",
    val address: String = "",
    val phone: String = "",
    val storeCode: String = "",
    val subscriptionStatus: String = SubscriptionStatus.TRIAL.name,
    val planName: String = "Plano Pro IA",
    val monthlyFeeCents: Long = 14990L,
    val dueDay: Long = 10L,
    val autoPrintEnabled: Boolean = true,
    val printerName: String = "",
    val printerAddress: String = "",
    val paperWidthMm: Long = 80L,
    val ifoodEnabled: Boolean = false,
    val food99Enabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: SubscriptionStatus get() = SubscriptionStatus.fromRaw(subscriptionStatus)
}

@Keep
@IgnoreExtraProperties
data class StoreIntegrations(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ifoodClientId: String = "",
    val ifoodToken: String = "",
    val ifoodMerchantId: String = "",
    val food99AppId: String = "",
    val food99Token: String = "",
    val food99StoreId: String = "",
    val ifoodStatus: String = IntegrationStatus.DISCONNECTED.name,
    val food99Status: String = IntegrationStatus.DISCONNECTED.name,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val ifoodStatusEnum: IntegrationStatus get() = IntegrationStatus.fromRaw(ifoodStatus)
    val food99StatusEnum: IntegrationStatus get() = IntegrationStatus.fromRaw(food99Status)
}

@Keep
@IgnoreExtraProperties
data class Courier(
    @DocumentId val id: String = "",
    val courierUid: String = "",
    val storeId: String = "",
    val storeCode: String = "",
    val displayName: String = "",
    val phone: String = "",
    val vehiclePlate: String = "",
    val status: String = CourierStatus.AVAILABLE.name,
    val currentLat: Double = -23.5505,
    val currentLng: Double = -46.6333,
    val completedDeliveries: Long = 0L,
    val inWaitingQueue: Boolean = false,
    val queueJoinedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: CourierStatus get() = CourierStatus.fromRaw(status)
    val isWaitingAtStore: Boolean
        get() = inWaitingQueue && statusEnum == CourierStatus.AVAILABLE
}

fun List<Courier>.waitingQueueFifo(): List<Courier> =
    filter { it.isWaitingAtStore }
        .sortedWith(
            compareBy<Courier> { it.queueJoinedAt?.toDate()?.time ?: Long.MAX_VALUE }
                .thenBy { it.displayName.lowercase() }
        )

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val storeOwnerId: String = "",
    val orderNumber: String = "",
    val channel: String = OrderChannel.DIRECT.name,
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val neighborhood: String = "",
    val destLat: Double = -23.5585,
    val destLng: Double = -46.6525,
    val itemsSummary: String = "",
    val totalCents: Long = 0L,
    val deliveryFeeCents: Long = 800L,
    val paymentMethod: String = PaymentMethod.PIX.name,
    val notes: String = "",
    val status: String = OrderStatus.NEW.name,
    val assignedCourierUid: String = "",
    val assignedCourierName: String = "",
    val printed: Boolean = false,
    val aiPriorityScore: Long = 50L,
    val aiNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val channelEnum: OrderChannel get() = OrderChannel.fromRaw(channel)
    val statusEnum: OrderStatus get() = OrderStatus.fromRaw(status)
    val paymentMethodEnum: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class SubscriptionPayment(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val referenceMonth: String = "",
    val amountCents: Long = 14990L,
    val status: String = PaymentStatus.PENDING.name,
    val dueDate: String = "",
    val paidAtLabel: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: PaymentStatus get() = PaymentStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class WebPortalConfig(
    @DocumentId val id: String = "",
    val url: String = "",
    val label: String = "Painel Web do Lojista",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
