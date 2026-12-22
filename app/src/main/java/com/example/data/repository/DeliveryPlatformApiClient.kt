package com.example.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class TokenCheckResult(
    val reachable: Boolean,
    val statusCode: Int,
    val message: String
)

class DeliveryPlatformApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun verifyIfoodToken(merchantId: String, accessToken: String): TokenCheckResult =
        withContext(Dispatchers.IO) {
            if (accessToken.isBlank() || merchantId.isBlank()) {
                return@withContext TokenCheckResult(
                    false,
                    0,
                    "Preencha o Merchant ID e o Token Bearer do iFood."
                )
            }
            try {
                val req = Request.Builder()
                    .url("https://merchant-api.ifood.com.br/merchant/v1.0/merchants/${merchantId.trim()}")
                    .addHeader("Authorization", "Bearer ${accessToken.trim()}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        in 200..299 -> TokenCheckResult(true, resp.code, "Token iFood validado com sucesso (HTTP ${resp.code}).")
                        401, 403 -> TokenCheckResult(false, resp.code, "Token iFood salvo, mas recusado pela API (HTTP ${resp.code}). Verifique o token Bearer.")
                        else -> TokenCheckResult(false, resp.code, "API iFood respondeu HTTP ${resp.code}. Credenciais salvas para revisão.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TokenCheckResult(false, 0, "Sem resposta da API iFood (${e.localizedMessage ?: "verifique a internet"}). Token salvo com segurança.")
            }
        }

    suspend fun verifyFood99Token(storeId: String, accessToken: String): TokenCheckResult =
        withContext(Dispatchers.IO) {
            if (accessToken.isBlank() || storeId.isBlank()) {
                return@withContext TokenCheckResult(
                    false,
                    0,
                    "Preencha o Store ID e o Token da API 99Food."
                )
            }
            try {
                val req = Request.Builder()
                    .url("https://openapi.99app.com/v1/store/detail?store_id=${storeId.trim()}")
                    .addHeader("Authorization", "Bearer ${accessToken.trim()}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        in 200..299 -> TokenCheckResult(true, resp.code, "Token 99Food validado com sucesso (HTTP ${resp.code}).")
                        401, 403 -> TokenCheckResult(false, resp.code, "Token 99Food salvo, mas recusado pela API (HTTP ${resp.code}).")
                        else -> TokenCheckResult(false, resp.code, "API 99Food respondeu HTTP ${resp.code}. Credenciais salvas.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TokenCheckResult(false, 0, "Sem resposta da API 99Food (${e.localizedMessage ?: "verifique a internet"}). Token salvo com segurança.")
            }
        }
}
