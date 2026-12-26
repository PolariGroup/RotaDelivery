package com.example.data.repository

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class GeoCoords(
    val lat: Double,
    val lng: Double
)

/**
 * Resolves real Brazilian street addresses into latitude/longitude coordinates.
 * Uses Android Geocoder first, falling back to OpenStreetMap Nominatim over HTTPS.
 */
class AddressGeocoder(
    context: Context
) {
    private val appContext = context.applicationContext
    private val cache = ConcurrentHashMap<String, GeoCoords>()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun geocodeAddress(
        address: String,
        neighborhood: String = "",
        cityHint: String = ""
    ): GeoCoords? = withContext(Dispatchers.IO) {
        val queries = buildList {
            val full = listOf(address.trim(), neighborhood.trim(), cityHint.trim())
                .filter { it.isNotBlank() }
                .joinToString(", ")
            if (full.isNotBlank()) add(full)
            val addrOnly = address.trim()
            if (addrOnly.isNotBlank() && addrOnly != full) add(addrOnly)
            if (neighborhood.isNotBlank()) {
                val nQuery = listOf(neighborhood.trim(), cityHint.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                if (nQuery.isNotBlank() && nQuery !in this) add(nQuery)
            }
        }

        for (rawQuery in queries) {
            val key = rawQuery.lowercase(Locale.ROOT)
            cache[key]?.let { return@withContext it }

            val queryWithCountry = if (rawQuery.contains("brasil", ignoreCase = true) || rawQuery.contains("brazil", ignoreCase = true)) {
                rawQuery
            } else {
                "$rawQuery, Brasil"
            }

            val fromAndroid = geocodeWithPlatform(queryWithCountry)
            if (fromAndroid != null) {
                cache[key] = fromAndroid
                return@withContext fromAndroid
            }

            val fromNominatim = geocodeWithNominatim(queryWithCountry)
            if (fromNominatim != null) {
                cache[key] = fromNominatim
                return@withContext fromNominatim
            }
        }
        null
    }

    private suspend fun geocodeWithPlatform(query: String): GeoCoords? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.forLanguageTag("pt-BR"))
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(
                        query,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                val first = addresses.firstOrNull()
                                cont.resume(
                                    first?.let { GeoCoords(it.latitude, it.longitude) }
                                )
                            }

                            override fun onError(errorMessage: String?) {
                                Log.w(TAG, "Platform Geocoder error: $errorMessage")
                                cont.resume(null)
                            }
                        }
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocationName(query, 1)
                list?.firstOrNull()?.let { GeoCoords(it.latitude, it.longitude) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Platform Geocoder failed for '$query': ${e.message}")
            null
        }
    }

    private fun geocodeWithNominatim(query: String): GeoCoords? {
        return try {
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=br&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "RotaIA-Delivery/1.0 (${appContext.packageName})")
                .header("Accept-Language", "pt-BR,pt;q=0.9")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val arr = JSONArray(body)
                if (arr.length() == 0) return null
                val obj = arr.getJSONObject(0)
                val lat = obj.optString("lat").toDoubleOrNull() ?: return null
                val lon = obj.optString("lon").toDoubleOrNull() ?: return null
                if (lat in -90.0..90.0 && lon in -180.0..180.0) GeoCoords(lat, lon) else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim geocoding failed for '$query': ${e.message}")
            null
        }
    }

    private companion object {
        const val TAG = "AddressGeocoder"
    }
}
