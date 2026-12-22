package com.example.data.repository

import android.util.Log
import com.example.data.model.Order
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAutomationService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiOrderTriage(
    val priorityScore: Int,
    val prepMinutes: Int,
    val kitchenTip: String
)

data class AiRoutePlan(
    val summary: String,
    val orderedStops: List<String>,
    val estimatedMinutes: Int
)

class AiAutomationService {
    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val triageSchema = Schema.obj(
        properties = mapOf(
            "priorityScore" to Schema.integer(description = "Pontuacao de prioridade de 0 a 100"),
            "prepMinutes" to Schema.integer(description = "Tempo estimado de preparo em minutos"),
            "kitchenTip" to Schema.string(description = "Instrucao curta em portugues para cozinha e entrega")
        )
    )

    private fun triageConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = triageSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTriageModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = triageConfig(ThinkingLevel.LOW))
    }

    private val fallbackTriageModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = triageConfig(ThinkingLevel.MINIMAL))
    }

    private val routeSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Resumo da estrategia de rota otimizada"),
            "orderedStops" to Schema.array(
                items = Schema.string(),
                description = "Lista ordenada de paradas usando numero do pedido e bairro"
            ),
            "estimatedMinutes" to Schema.integer(description = "Tempo total estimado em minutos")
        )
    )

    private fun routeConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = routeSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryRouteModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = routeConfig(ThinkingLevel.LOW))
    }

    private val fallbackRouteModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = routeConfig(ThinkingLevel.MINIMAL))
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun triageOrder(order: Order): Result<AiOrderTriage> = try {
        val prompt = """
            Você é um assistente de automação de delivery em português do Brasil.
            Analise o pedido abaixo e gere prioridade (0-100), tempo de preparo estimado (minutos) e uma dica objetiva (máx. 140 caracteres) para a cozinha e motoboy.
            Canal: ${order.channelEnum.label}
            Cliente: ${order.customerName}
            Endereço: ${order.deliveryAddress} (${order.neighborhood})
            Itens: ${order.itemsSummary}
            Pagamento: ${order.paymentMethodEnum.label}
            Observações: ${order.notes.ifBlank { "Nenhuma" }}
        """.trimIndent()

        val jsonStr = runWithFallback(primaryTriageModel, fallbackTriageModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonStr.isBlank()) {
            Result.failure(IllegalStateException("A IA retornou uma resposta vazia."))
        } else {
            val json = JSONObject(jsonStr)
            Result.success(
                AiOrderTriage(
                    priorityScore = json.optInt("priorityScore", 70).coerceIn(0, 100),
                    prepMinutes = json.optInt("prepMinutes", 20).coerceIn(5, 120),
                    kitchenTip = json.optString("kitchenTip", "Priorizar embalagem térmica e conferência.").take(350)
                )
            )
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "triageOrder timed out", e)
        Result.failure(Exception("Tempo esgotado ao consultar a IA. Tente novamente."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "triageOrder failed", e)
        Result.failure(e)
    }

    suspend fun optimizeRoutes(orders: List<Order>): Result<AiRoutePlan> = try {
        val listDesc = orders.joinToString("\n") { o ->
            "- Pedido ${o.orderNumber} | Bairro: ${o.neighborhood.ifBlank { "Centro" }} | Endereço: ${o.deliveryAddress} | Prioridade: ${o.aiPriorityScore}"
        }
        val prompt = """
            Você é um otimizador logístico de entregas de moto em português do Brasil.
            Organize as entregas abaixo na melhor sequência possível considerando urgência e agrupamento de bairros.
            Entregas ativas:
            $listDesc
        """.trimIndent()

        val jsonStr = runWithFallback(primaryRouteModel, fallbackRouteModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonStr.isBlank()) {
            Result.failure(IllegalStateException("A IA retornou um plano vazio."))
        } else {
            val json = JSONObject(jsonStr)
            val arr = json.optJSONArray("orderedStops")
            val stops = if (arr != null) {
                (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
            } else emptyList()
            Result.success(
                AiRoutePlan(
                    summary = json.optString("summary", "Rota priorizada por proximidade e urgência."),
                    orderedStops = stops,
                    estimatedMinutes = json.optInt("estimatedMinutes", orders.size * 12).coerceAtLeast(5)
                )
            )
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "optimizeRoutes timed out", e)
        Result.failure(Exception("Tempo esgotado ao otimizar rota com IA."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "optimizeRoutes failed", e)
        Result.failure(e)
    }

    fun streamMerchantCopilot(
        question: String,
        storeName: String,
        orders: List<Order>,
        courierCount: Int
    ): Flow<String> = flow {
        val active = orders.count { it.status != "DELIVERED" && it.status != "CANCELLED" }
        val revenue = orders.filter { it.status != "CANCELLED" }.sumOf { it.totalCents } / 100.0
        val contextPrompt = """
            Você é o Copiloto IA do app RotaIA para a loja "$storeName".
            Responda de forma clara, moderna, direta e em português do Brasil (máximo 4 frases curtas).
            Resumo operacional atual:
            - Total de pedidos: ${orders.size} ($active ativos)
            - Faturamento acumulado: R$ ${String.format("%.2f", revenue)}
            - Motoboys afiliados: $courierCount
            - Canais: ${orders.groupBy { it.channelEnum.label }.entries.joinToString { "${it.key}: ${it.value.size}" }.ifBlank { "Nenhum pedido ainda" }}

            Pergunta do lojista: $question
        """.trimIndent()

        var usedFallback = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val acc = StringBuilder()
                primaryTextModel.generateContentStream(contextPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            usedFallback = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            usedFallback = true
        }

        if (usedFallback) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val acc = StringBuilder()
                fallbackTextModel.generateContentStream(contextPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString())
                    }
                }
            }
        }
    }
}
