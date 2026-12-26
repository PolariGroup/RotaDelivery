package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.friendlyErrorMessage
import com.example.core.generateStoreCode
import com.example.core.handleFirestoreError
import com.example.data.model.Courier
import com.example.data.model.CourierStatus
import com.example.data.model.IntegrationStatus
import com.example.data.model.Order
import com.example.data.model.OrderChannel
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.Store
import com.example.data.model.StoreCodeDoc
import com.example.data.model.StoreIntegrations
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WebPortalConfig
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class RotaIaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Usuário não autenticado.")

    private fun unwrapIfCancellation(error: Throwable, uid: String, op: OperationType, path: String) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val exc = fsError ?: (error as? Exception)
        if (exc != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exc, op, path)
        }
    }

    // ---- User Profile ----
    fun observeUserProfile(uid: String): Flow<UserProfile?> {
        val path = "users/$uid"
        return db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else null
            }
            .catch { err ->
                unwrapIfCancellation(err, uid, OperationType.GET, path)
                throw err
            }
    }

    suspend fun registerMerchant(
        displayName: String,
        email: String,
        phone: String,
        storeName: String,
        category: String,
        address: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Não autenticado."))
        val cleanDisplay = displayName.trim()
        val cleanStore = storeName.trim()
        val cleanCategory = category.trim().ifBlank { "Restaurante" }
        val cleanAddress = address.trim()
        val cleanPhone = phone.trim()

        if (cleanDisplay.length < 2) return Result.failure(IllegalArgumentException("Informe seu nome."))
        if (cleanStore.length < 2) return Result.failure(IllegalArgumentException("Informe o nome da loja."))
        if (cleanAddress.length < 5) return Result.failure(IllegalArgumentException("Informe o endereço completo da loja."))

        val code = generateStoreCode(cleanStore)
        return try {
            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            val storeRef = db.collection("stores").document(uid)
            val codeRef = db.collection("store_codes").document(code)

            val userPayload = mapOf(
                "userId" to uid,
                "displayName" to cleanDisplay.take(80),
                "email" to email.trim().ifBlank { "lojista@rotaia.app" }.take(120),
                "phone" to cleanPhone.take(30),
                "role" to UserRole.MERCHANT.name,
                "storeId" to uid,
                "storeCode" to code,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val storePayload = mapOf(
                "ownerId" to uid,
                "name" to cleanStore.take(80),
                "category" to cleanCategory.take(40),
                "address" to cleanAddress.take(180),
                "phone" to cleanPhone.take(30),
                "storeCode" to code,
                "subscriptionStatus" to SubscriptionStatus.TRIAL.name,
                "planName" to "Plano Pro IA",
                "monthlyFeeCents" to 14990L,
                "dueDay" to 10L,
                "autoPrintEnabled" to true,
                "paperWidthMm" to 80L,
                "ifoodEnabled" to false,
                "food99Enabled" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val codePayload = mapOf(
                "storeId" to uid,
                "ownerId" to uid,
                "storeName" to cleanStore.take(80),
                "category" to cleanCategory.take(40),
                "createdAt" to FieldValue.serverTimestamp()
            )
            batch.set(codeRef, codePayload)
            batch.set(storeRef, storePayload)
            batch.set(userRef, userPayload)
            batch.commit().await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stores/$uid")
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun lookupStoreCode(rawCode: String): Result<StoreCodeDoc> {
        val code = rawCode.trim().uppercase(Locale.ROOT)
        if (code.length < 4 || !code.matches(Regex("^[A-Z0-9\\-]+$"))) {
            return Result.failure(IllegalArgumentException("Código da loja inválido. Use o formato ABC-1234."))
        }
        return try {
            val snap = db.collection("store_codes").document(code).get().await()
            if (!snap.exists()) {
                Result.failure(IllegalArgumentException("Nenhuma loja encontrada com o código $code."))
            } else {
                val doc = snap.toObject(StoreCodeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return Result.failure(IllegalStateException("Erro ao ler dados da loja."))
                Result.success(doc)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "store_codes/$code")
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun registerCourier(
        displayName: String,
        email: String,
        phone: String,
        vehiclePlate: String,
        rawStoreCode: String
    ): Result<StoreCodeDoc> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Não autenticado."))
        val cleanDisplay = displayName.trim()
        val cleanPhone = phone.trim()
        val cleanPlate = vehiclePlate.trim().uppercase(Locale.ROOT)
        val code = rawStoreCode.trim().uppercase(Locale.ROOT)

        if (cleanDisplay.length < 2) return Result.failure(IllegalArgumentException("Informe seu nome."))
        if (code.length < 4) return Result.failure(IllegalArgumentException("Informe o código do lojista."))

        val storeLookup = lookupStoreCode(code)
        val storeDoc = storeLookup.getOrElse { return Result.failure(it) }

        return try {
            val batch = db.batch()
            val courierRef = db.collection("stores").document(storeDoc.storeId)
                .collection("couriers").document(uid)
            val userRef = db.collection("users").document(uid)

            val courierPayload = mapOf(
                "courierUid" to uid,
                "storeId" to storeDoc.storeId,
                "storeCode" to code,
                "displayName" to cleanDisplay.take(80),
                "phone" to cleanPhone.take(30),
                "vehiclePlate" to cleanPlate.take(20),
                "status" to CourierStatus.AVAILABLE.name,
                "currentLat" to -23.5505,
                "currentLng" to -46.6333,
                "completedDeliveries" to 0L,
                "inWaitingQueue" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val userPayload = mapOf(
                "userId" to uid,
                "displayName" to cleanDisplay.take(80),
                "email" to email.trim().ifBlank { "motoboy@rotaia.app" }.take(120),
                "phone" to cleanPhone.take(30),
                "role" to UserRole.COURIER.name,
                "storeId" to storeDoc.storeId,
                "storeCode" to code,
                "vehiclePlate" to cleanPlate.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(courierRef, courierPayload)
            batch.set(userRef, userPayload)
            batch.commit().await()
            Result.success(storeDoc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stores/${storeDoc.storeId}/couriers/$uid")
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun registerSuperAdmin(displayName: String, email: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Não autenticado."))
        return try {
            val payload = mapOf(
                "userId" to uid,
                "displayName" to displayName.trim().ifBlank { "Super Administrador" }.take(80),
                "email" to email.trim().take(120),
                "role" to UserRole.SUPER_ADMIN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid")
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    // ---- Store (Merchant & Super Admin) ----
    fun observeStore(storeId: String): Flow<Store?> {
        val path = "stores/$storeId"
        return db.collection("stores").document(storeId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(Store::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.GET, path)
                throw err
            }
    }

    fun observeAllStoresForSuperAdmin(): Flow<List<Store>> {
        val path = "stores"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(Store::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.LIST, path)
                throw err
            }
    }

    suspend fun updateStorePrinterConfig(
        storeId: String,
        autoPrintEnabled: Boolean,
        printerName: String,
        printerAddress: String,
        paperWidthMm: Long
    ): Result<Unit> {
        val path = "stores/$storeId"
        return try {
            requireUserId()
            val width = if (paperWidthMm == 58L) 58L else 80L
            db.document(path).update(
                mapOf(
                    "autoPrintEnabled" to autoPrintEnabled,
                    "printerName" to printerName.take(80),
                    "printerAddress" to printerAddress.take(40),
                    "paperWidthMm" to width,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    // ---- Private Integrations (iFood & 99Food) ----
    fun observeIntegrations(storeId: String): Flow<StoreIntegrations?> {
        val path = "stores/$storeId/secrets/integrations"
        return db.document(path)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(StoreIntegrations::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.GET, path)
                throw err
            }
    }

    suspend fun saveIntegrations(
        storeId: String,
        ifoodEnabled: Boolean,
        ifoodClientId: String,
        ifoodToken: String,
        ifoodMerchantId: String,
        ifoodStatus: IntegrationStatus,
        food99Enabled: Boolean,
        food99AppId: String,
        food99Token: String,
        food99StoreId: String,
        food99Status: IntegrationStatus
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val secretsPath = "stores/$storeId/secrets/integrations"
        return try {
            val batch = db.batch()
            val secretsRef = db.document(secretsPath)
            val storeRef = db.collection("stores").document(storeId)
            val payload = mapOf(
                "ownerId" to uid,
                "ifoodClientId" to ifoodClientId.trim().take(200),
                "ifoodToken" to ifoodToken.trim().take(1200),
                "ifoodMerchantId" to ifoodMerchantId.trim().take(120),
                "food99AppId" to food99AppId.trim().take(200),
                "food99Token" to food99Token.trim().take(1200),
                "food99StoreId" to food99StoreId.trim().take(120),
                "ifoodStatus" to ifoodStatus.name,
                "food99Status" to food99Status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(secretsRef, payload)
            batch.update(
                storeRef,
                mapOf(
                    "ifoodEnabled" to ifoodEnabled,
                    "food99Enabled" to food99Enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, secretsPath)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    // ---- Couriers ----
    fun observeCouriers(storeId: String): Flow<List<Courier>> {
        val path = "stores/$storeId/couriers"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(Courier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.displayName }
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.LIST, path)
                throw err
            }
    }

    fun observeCourierSelf(storeId: String, courierUid: String): Flow<Courier?> {
        val path = "stores/$storeId/couriers/$courierUid"
        return db.document(path)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(Courier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.GET, path)
                throw err
            }
    }

    suspend fun updateCourierStatus(
        storeId: String,
        courierUid: String,
        status: CourierStatus,
        lat: Double? = null,
        lng: Double? = null
    ): Result<Unit> {
        val path = "stores/$storeId/couriers/$courierUid"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status == CourierStatus.OFFLINE || status == CourierStatus.ON_DELIVERY) {
                updates["inWaitingQueue"] = false
                updates["queueJoinedAt"] = FieldValue.delete()
            }
            if (lat != null && lng != null) {
                updates["currentLat"] = lat.coerceIn(-90.0, 90.0)
                updates["currentLng"] = lng.coerceIn(-180.0, 180.0)
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun confirmCourierArrivalAtStore(
        storeId: String,
        courierUid: String,
        lat: Double? = null,
        lng: Double? = null
    ): Result<Unit> {
        val path = "stores/$storeId/couriers/$courierUid"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to CourierStatus.AVAILABLE.name,
                "inWaitingQueue" to true,
                "queueJoinedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (lat != null && lng != null) {
                updates["currentLat"] = lat.coerceIn(-90.0, 90.0)
                updates["currentLng"] = lng.coerceIn(-180.0, 180.0)
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun leaveWaitingQueue(
        storeId: String,
        courierUid: String
    ): Result<Unit> {
        val path = "stores/$storeId/couriers/$courierUid"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "inWaitingQueue" to false,
                    "queueJoinedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun updateCourierLocation(
        storeId: String,
        courierUid: String,
        lat: Double,
        lng: Double
    ): Result<Unit> {
        val path = "stores/$storeId/couriers/$courierUid"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "currentLat" to lat.coerceIn(-90.0, 90.0),
                    "currentLng" to lng.coerceIn(-180.0, 180.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    // ---- Orders ----
    fun observeStoreOrders(storeId: String): Flow<List<Order>> {
        val path = "stores/$storeId/orders"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.LIST, path)
                throw err
            }
    }

    fun observeCourierOrders(storeId: String, courierUid: String): Flow<List<Order>> {
        val path = "stores/$storeId/orders"
        return db.collection(path)
            .whereEqualTo("assignedCourierUid", courierUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.LIST, path)
                throw err
            }
    }

    suspend fun createOrder(
        storeId: String,
        orderNumber: String,
        channel: OrderChannel,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        neighborhood: String,
        destLat: Double,
        destLng: Double,
        itemsSummary: String,
        totalCents: Long,
        deliveryFeeCents: Long,
        paymentMethod: PaymentMethod,
        notes: String,
        aiPriorityScore: Long = 55L,
        aiNote: String = ""
    ): Result<Order> {
        val cleanCustomer = customerName.trim()
        val cleanAddr = deliveryAddress.trim()
        val cleanItems = itemsSummary.trim()
        if (cleanCustomer.length < 2) return Result.failure(IllegalArgumentException("Nome do cliente muito curto."))
        if (cleanAddr.length < 5) return Result.failure(IllegalArgumentException("Endereço de entrega muito curto."))
        if (cleanItems.isBlank()) return Result.failure(IllegalArgumentException("Informe os itens do pedido."))

        val path = "stores/$storeId/orders"
        return try {
            requireUserId()
            val docRef = db.collection(path).document()
            val payload = mapOf(
                "storeId" to storeId,
                "storeOwnerId" to storeId,
                "orderNumber" to orderNumber.trim().take(24),
                "channel" to channel.name,
                "customerName" to cleanCustomer.take(80),
                "customerPhone" to customerPhone.trim().take(30),
                "deliveryAddress" to cleanAddr.take(180),
                "neighborhood" to neighborhood.trim().take(80),
                "destLat" to destLat.coerceIn(-90.0, 90.0),
                "destLng" to destLng.coerceIn(-180.0, 180.0),
                "itemsSummary" to cleanItems.take(600),
                "totalCents" to totalCents.coerceIn(0L, 10_000_000L),
                "deliveryFeeCents" to deliveryFeeCents.coerceIn(0L, 1_000_000L),
                "paymentMethod" to paymentMethod.name,
                "notes" to notes.trim().take(300),
                "status" to OrderStatus.NEW.name,
                "assignedCourierUid" to "",
                "assignedCourierName" to "",
                "printed" to false,
                "aiPriorityScore" to aiPriorityScore.coerceIn(0L, 100L),
                "aiNote" to aiNote.trim().take(400),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val created = Order(
                id = docRef.id,
                storeId = storeId,
                storeOwnerId = storeId,
                orderNumber = orderNumber.trim().take(24),
                channel = channel.name,
                customerName = cleanCustomer.take(80),
                customerPhone = customerPhone.trim().take(30),
                deliveryAddress = cleanAddr.take(180),
                neighborhood = neighborhood.trim().take(80),
                destLat = destLat,
                destLng = destLng,
                itemsSummary = cleanItems.take(600),
                totalCents = totalCents,
                deliveryFeeCents = deliveryFeeCents,
                paymentMethod = paymentMethod.name,
                notes = notes.trim().take(300),
                status = OrderStatus.NEW.name,
                printed = false,
                aiPriorityScore = aiPriorityScore,
                aiNote = aiNote.trim().take(400)
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun updateOrderStatus(
        storeId: String,
        orderId: String,
        status: OrderStatus,
        note: String? = null
    ): Result<Unit> {
        val path = "stores/$storeId/orders/$orderId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (note != null) {
                updates["notes"] = note.trim().take(300)
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun markOrderPrinted(storeId: String, orderId: String): Result<Unit> {
        val path = "stores/$storeId/orders/$orderId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "printed" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun dispatchOrderToCourier(
        storeId: String,
        orderId: String,
        courierUid: String,
        courierName: String,
        aiNote: String? = null
    ): Result<Unit> {
        val orderPath = "stores/$storeId/orders/$orderId"
        return try {
            requireUserId()
            val batch = db.batch()
            val orderUpdates = mutableMapOf<String, Any>(
                "assignedCourierUid" to courierUid.take(128),
                "assignedCourierName" to courierName.take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (aiNote != null) {
                orderUpdates["aiNote"] = aiNote.take(400)
            }
            batch.update(db.document(orderPath), orderUpdates)
            batch.update(
                db.collection("stores").document(storeId).collection("couriers").document(courierUid),
                mapOf(
                    "status" to CourierStatus.ON_DELIVERY.name,
                    "inWaitingQueue" to false,
                    "queueJoinedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, orderPath)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun updateOrderAiTriage(
        storeId: String,
        orderId: String,
        priorityScore: Long,
        aiNote: String
    ): Result<Unit> {
        val path = "stores/$storeId/orders/$orderId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "aiPriorityScore" to priorityScore.coerceIn(0L, 100L),
                    "aiNote" to aiNote.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun completeCourierDelivery(
        storeId: String,
        orderId: String,
        courierUid: String
    ): Result<Unit> {
        val orderPath = "stores/$storeId/orders/$orderId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                db.document(orderPath),
                mapOf(
                    "status" to OrderStatus.DELIVERED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("stores").document(storeId).collection("couriers").document(courierUid),
                mapOf(
                    "completedDeliveries" to FieldValue.increment(1L),
                    "status" to CourierStatus.AVAILABLE.name,
                    "inWaitingQueue" to false,
                    "queueJoinedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, orderPath)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    // ---- Super Admin Payments (Mensalidades) ----
    fun observeStorePayments(storeId: String): Flow<List<SubscriptionPayment>> {
        val path = "stores/$storeId/payments"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(SubscriptionPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.referenceMonth }
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.LIST, path)
                throw err
            }
    }

    fun observeStorePaymentForMonth(storeId: String, referenceMonth: String): Flow<SubscriptionPayment?> {
        val cleanMonth = referenceMonth.trim().take(10)
        val path = "stores/$storeId/payments/$cleanMonth"
        return db.document(path)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(SubscriptionPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.GET, path)
                emit(null)
            }
    }

    suspend fun updateStoreSubscription(
        storeId: String,
        status: SubscriptionStatus,
        planName: String,
        monthlyFeeCents: Long,
        dueDay: Long
    ): Result<Unit> {
        val path = "stores/$storeId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "subscriptionStatus" to status.name,
                    "planName" to planName.trim().ifBlank { "Plano Pro IA" }.take(40),
                    "monthlyFeeCents" to monthlyFeeCents.coerceIn(0L, 10_000_000L),
                    "dueDay" to dueDay.coerceIn(1L, 31L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun upsertMonthlyPayment(
        storeId: String,
        referenceMonth: String,
        amountCents: Long,
        status: PaymentStatus,
        dueDate: String,
        paidAtLabel: String = "",
        notes: String = ""
    ): Result<Unit> {
        val cleanMonth = referenceMonth.trim().take(10)
        val path = "stores/$storeId/payments/$cleanMonth"
        return try {
            requireUserId()
            val docRef = db.document(path)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "referenceMonth" to cleanMonth,
                        "amountCents" to amountCents.coerceIn(0L, 10_000_000L),
                        "status" to status.name,
                        "dueDate" to dueDate.trim().take(20),
                        "paidAtLabel" to paidAtLabel.trim().take(40),
                        "notes" to notes.trim().take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "storeId" to storeId,
                        "referenceMonth" to cleanMonth,
                        "amountCents" to amountCents.coerceIn(0L, 10_000_000L),
                        "status" to status.name,
                        "dueDate" to dueDate.trim().take(20),
                        "paidAtLabel" to paidAtLabel.trim().take(40),
                        "notes" to notes.trim().take(240),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    // ---- Global Web Portal Config (Super Admin writes; Merchants read) ----
    fun observeWebPortalConfig(): Flow<WebPortalConfig?> {
        val path = "config/portal"
        return db.document(path)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(WebPortalConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { err ->
                unwrapIfCancellation(err, requireUserIdSafe(), OperationType.GET, path)
                emit(null)
            }
    }

    suspend fun saveWebPortalConfig(rawUrl: String, rawLabel: String): Result<Unit> {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Use um link seguro começando com https://"))
        }
        if (cleanUrl.length > 300) {
            return Result.failure(IllegalArgumentException("O link deve ter no máximo 300 caracteres."))
        }
        val cleanLabel = rawLabel.trim().ifBlank { "Painel Web do Lojista" }.take(80)
        val path = "config/portal"
        return try {
            requireUserId()
            db.document(path).set(
                mapOf(
                    "url" to cleanUrl,
                    "label" to cleanLabel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    private fun requireUserIdSafe(): String = auth.currentUser?.uid ?: ""
}
